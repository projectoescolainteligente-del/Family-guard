package com.example.util

import com.example.data.model.CallLogRecord
import com.example.data.model.SharedNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactThreadGrouperTest {

    @Test
    fun groupsMessagesFromSameNameAcrossAppsAndCase() {
        val n1 = SharedNotification(
            id = "1",
            userId = "p",
            childId = "c1",
            appName = "WhatsApp",
            contentPreview = "João: oi",
            timestampMs = 1_000L
        )
        val n2 = SharedNotification(
            id = "2",
            userId = "p",
            childId = "c1",
            appName = "Instagram",
            contentPreview = "joão: tudo bem?",
            timestampMs = 2_000L
        )
        val n3 = SharedNotification(
            id = "3",
            userId = "p",
            childId = "c1",
            appName = "SMS",
            contentPreview = "Maria: chega cedo",
            timestampMs = 3_000L
        )

        val threads = ContactThreadGrouper.groupThreads(listOf(n1, n2, n3), emptyList())
        assertEquals(2, threads.size)
        // Most recent contact first
        assertEquals("Maria", threads[0].displayName)
        assertEquals(1, threads[0].notificationCount)

        assertEquals(2, threads[1].notificationCount)
        assertEquals(listOf("WhatsApp", "Instagram"), threads[1].appNames)
        val msgs = threads[1].events.filterIsInstance<ContactThreadEvent.MessageEvent>()
        assertEquals("oi", msgs[0].body)
        assertEquals("tudo bem?", msgs[1].body)
    }

    @Test
    fun normalizesMozambiquePhoneNumbersAndAttachesCalls() {
        val n1 = SharedNotification(
            id = "1",
            userId = "p",
            childId = "c1",
            appName = "SMS",
            contentPreview = "+258 84 123 4567: Olá!",
            timestampMs = 10_000L
        )
        val call = CallLogRecord(
            id = "call1",
            userId = "p",
            childId = "c1",
            phoneNumber = "841234567",
            contactName = null,
            callType = "INCOMING",
            durationSeconds = 95,
            timestampMs = 20_000L
        )

        val threads = ContactThreadGrouper.groupThreads(listOf(n1), listOf(call))
        assertEquals(1, threads.size)
        assertEquals(1, threads[0].notificationCount)
        assertEquals(1, threads[0].callCount)
        assertEquals(2, threads[0].events.size)
        assertTrue(threads[0].events.last() is ContactThreadEvent.CallEvent)
    }

    @Test
    fun protectedPreviewFallsBackToAppName() {
        val parsed = ContactThreadGrouper.parseNotification(
            contentPreview = "Conteúdo protegido automaticamente (dados sensíveis excluídos).",
            fallbackAppName = "SMS"
        )
        assertEquals("SMS", parsed.senderDisplay)
        assertTrue(parsed.contactKey.startsWith("name:"))
    }

    @Test
    fun distinguishesIncomingAndOutgoingInSameContactThread() {
        val received = SharedNotification(
            id = "r1",
            userId = "p",
            childId = "c1",
            appName = "WhatsApp",
            contentPreview = "João: oi, já saíste?",
            direction = "INCOMING",
            timestampMs = 1_000L
        )
        val sent = SharedNotification(
            id = "s1",
            userId = "p",
            childId = "c1",
            appName = "WhatsApp",
            contentPreview = "João: estou a chegar!",
            direction = "OUTGOING",
            timestampMs = 2_000L
        )

        val threads = ContactThreadGrouper.groupThreads(listOf(sent, received), emptyList())
        assertEquals(1, threads.size)
        val thread = threads.first()
        assertEquals(1, thread.incomingCount)
        assertEquals(1, thread.outgoingCount)
        assertTrue(thread.latestIsOutgoing)

        val msgs = thread.events.filterIsInstance<ContactThreadEvent.MessageEvent>()
        assertEquals(false, msgs[0].isOutgoing)
        assertEquals(true, msgs[1].isOutgoing)
    }

    @Test
    fun infersOutgoingFromLegacyPrefix() {
        val legacySent = SharedNotification(
            id = "l1",
            userId = "p",
            childId = "c1",
            appName = "SMS",
            contentPreview = "Eu: já vou",
            timestampMs = 5_000L
        )
        assertEquals(
            com.example.data.model.MessageDirection.OUTGOING,
            ContactThreadGrouper.resolveDirection(legacySent)
        )
    }

    @Test
    fun openedThreadClearsUnreadCountAndReappearsForNewMessage() {
        val j1 = SharedNotification(
            id = "j1", userId = "p", childId = "c1", appName = "WhatsApp",
            contentPreview = "João: oi", timestampMs = 1_000L
        )
        val j2 = SharedNotification(
            id = "j2", userId = "p", childId = "c1", appName = "WhatsApp",
            contentPreview = "João: estás aí?", timestampMs = 2_000L
        )
        val m1 = SharedNotification(
            id = "m1", userId = "p", childId = "c1", appName = "SMS",
            contentPreview = "Maria: chega cedo", timestampMs = 3_000L
        )
        val all = listOf(j1, j2, m1)
        val threads = ContactThreadGrouper.groupThreads(all, emptyList())
        val joaoThread = threads.first { it.displayName == "João" }

        assertEquals(3, ContactThreadGrouper.countUnreadNotifications(all, emptyMap()))
        assertEquals(2, ContactThreadGrouper.unreadCountForThread(joaoThread, emptyMap()))

        val watermarks = ContactThreadGrouper.buildReadUpdatesForThread(joaoThread, emptyMap())
        assertEquals(0, ContactThreadGrouper.unreadCountForThread(joaoThread, watermarks))
        assertEquals(1, ContactThreadGrouper.countUnreadNotifications(all, watermarks))

        // New message from João after reading increments unread back to 1
        val j3 = SharedNotification(
            id = "j3", userId = "p", childId = "c1", appName = "WhatsApp",
            contentPreview = "João: nova mensagem", timestampMs = 4_000L
        )
        val withNew = all + j3
        val updatedJoao = ContactThreadGrouper.groupThreads(withNew, emptyList())
            .first { it.displayName == "João" }
        assertEquals(1, ContactThreadGrouper.unreadCountForThread(updatedJoao, watermarks))
        assertEquals(2, ContactThreadGrouper.countUnreadNotifications(withNew, watermarks))
    }

    @Test
    fun readStateIsScopedPerChild() {
        val child1Msg = SharedNotification(
            id = "c1m", userId = "p", childId = "child1", appName = "WhatsApp",
            contentPreview = "João: oi", timestampMs = 5_000L
        )
        val child2Msg = SharedNotification(
            id = "c2m", userId = "p", childId = "child2", appName = "WhatsApp",
            contentPreview = "João: oi", timestampMs = 5_000L
        )
        val child1Thread = ContactThreadGrouper.groupThreads(listOf(child1Msg), emptyList()).first()
        val watermarks = ContactThreadGrouper.buildReadUpdatesForThread(child1Thread, emptyMap())

        assertEquals(0, ContactThreadGrouper.countUnreadNotifications(listOf(child1Msg), watermarks))
        assertEquals(1, ContactThreadGrouper.countUnreadNotifications(listOf(child2Msg), watermarks))
    }
}
