package com.example.util

import com.example.data.model.CallLogRecord
import com.example.data.model.CallLogType
import com.example.data.model.MessageDirection
import com.example.data.model.SharedNotification
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ParsedNotification(
    val senderDisplay: String,
    val body: String,
    val contactKey: String
)

sealed class ContactThreadEvent(val timestampMs: Long, val keyId: String) {
    data class MessageEvent(
        val notification: SharedNotification,
        val body: String,
        val direction: MessageDirection = MessageDirection.INCOMING
    ) : ContactThreadEvent(notification.timestampMs, "notif_${notification.id}") {
        val isOutgoing: Boolean get() = direction == MessageDirection.OUTGOING
    }

    data class CallEvent(
        val call: CallLogRecord
    ) : ContactThreadEvent(call.timestampMs, "call_${call.id}")
}

data class ContactChatThread(
    val contactKey: String,
    val displayName: String,
    val phoneNumber: String?,
    val appNames: List<String>,
    val latestTimestampMs: Long,
    val latestPreview: String,
    val notificationCount: Int,
    val callCount: Int,
    val incomingCount: Int = 0,
    val outgoingCount: Int = 0,
    val latestIsOutgoing: Boolean = false,
    val events: List<ContactThreadEvent>
)

object ContactThreadGrouper {

    private val OUTGOING_PREFIXES = setOf(
        "eu", "você", "voce", "you", "me", "enviada", "enviado"
    )

    private val PROTECTED_PREFIXES = listOf(
        "Conteúdo protegido automaticamente",
        "Notificação registada",
        "Nova notificação recebida"
    )

    fun normalizeContactKey(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return "name:desconhecido"
        val digits = cleaned.filter(Char::isDigit)
        val looksLikePhone = digits.length >= 9 && cleaned.all { it.isDigit() || it in "+- ()\u00A0" }
        return if (looksLikePhone) {
            "tel:${digits.takeLast(9)}"
        } else {
            "name:${cleaned.lowercase(Locale.getDefault()).replace(Regex("\\s+"), " ")}"
        }
    }

    fun parseNotification(contentPreview: String, fallbackAppName: String): ParsedNotification {
        val raw = contentPreview.trim()
        val appFallback = fallbackAppName.trim().ifBlank { "Aplicação" }

        if (raw.isBlank() || PROTECTED_PREFIXES.any { raw.startsWith(it, ignoreCase = true) }) {
            return ParsedNotification(
                senderDisplay = appFallback,
                body = raw.ifBlank { "Notificação recebida" },
                contactKey = normalizeContactKey(appFallback)
            )
        }

        val colonIndex = raw.indexOf(':')
        if (colonIndex in 1..55) {
            val candidateSender = raw.substring(0, colonIndex).trim()
            val candidateBody = raw.substring(colonIndex + 1).trim()
            val isTimestamp = candidateSender.all { it.isDigit() } && candidateSender.length <= 2
            val isUrl = candidateSender.equals("http", ignoreCase = true) ||
                candidateSender.equals("https", ignoreCase = true)

            if (candidateSender.isNotBlank() && candidateBody.isNotBlank() && !isTimestamp && !isUrl) {
                return ParsedNotification(
                    senderDisplay = candidateSender,
                    body = candidateBody,
                    contactKey = normalizeContactKey(candidateSender)
                )
            }
        }

        return ParsedNotification(
            senderDisplay = appFallback,
            body = raw,
            contactKey = normalizeContactKey(appFallback)
        )
    }

    fun resolveDirection(notif: SharedNotification): MessageDirection {
        if (notif.direction.equals(MessageDirection.OUTGOING.name, ignoreCase = true)) {
            return MessageDirection.OUTGOING
        }
        val raw = notif.contentPreview.trim()
        val colonIndex = raw.indexOf(':')
        if (colonIndex in 1..20) {
            val prefix = raw.substring(0, colonIndex).trim().lowercase(Locale.getDefault())
            if (prefix in OUTGOING_PREFIXES) {
                return MessageDirection.OUTGOING
            }
        }
        return MessageDirection.INCOMING
    }

    fun groupThreads(
        notifications: List<SharedNotification>,
        callLogs: List<CallLogRecord>
    ): List<ContactChatThread> {
        data class MutableThread(
            val key: String,
            var displayName: String,
            var phoneNumber: String? = null,
            val apps: LinkedHashSet<String> = linkedSetOf(),
            val events: MutableList<ContactThreadEvent> = mutableListOf(),
            var notifCount: Int = 0,
            var callCount: Int = 0,
            var incomingCount: Int = 0,
            var outgoingCount: Int = 0
        )

        val byKey = linkedMapOf<String, MutableThread>()

        for (notif in notifications) {
            val parsed = parseNotification(notif.contentPreview, notif.appName)
            val direction = resolveDirection(notif)
            val thread = byKey.getOrPut(parsed.contactKey) {
                MutableThread(
                    key = parsed.contactKey,
                    displayName = parsed.senderDisplay,
                    phoneNumber = if (parsed.contactKey.startsWith("tel:")) parsed.senderDisplay else null
                )
            }
            // Prefer a more readable display name over pure digits if seen later
            if (thread.phoneNumber != null && !parsed.contactKey.startsWith("tel:")) {
                thread.displayName = parsed.senderDisplay
            }
            thread.apps.add(notif.appName)
            thread.notifCount++
            if (direction == MessageDirection.OUTGOING) thread.outgoingCount++ else thread.incomingCount++
            thread.events.add(ContactThreadEvent.MessageEvent(notif, parsed.body, direction))
        }

        for (call in callLogs) {
            val name = call.contactName?.trim().orEmpty()
            val phone = call.phoneNumber.trim()
            val nameKey = if (name.isNotBlank()) normalizeContactKey(name) else null
            val phoneKey = if (phone.isNotBlank()) normalizeContactKey(phone) else null

            // Attach call to an existing notification thread by name OR phone if present
            val existing = (nameKey?.let { byKey[it] }) ?: (phoneKey?.let { byKey[it] })
            if (existing != null) {
                if (existing.phoneNumber == null && phone.isNotBlank()) existing.phoneNumber = phone
                existing.callCount++
                existing.events.add(ContactThreadEvent.CallEvent(call))
            }
        }

        return byKey.values.map { t ->
            val chronological = t.events.sortedBy { it.timestampMs }
            val latest = chronological.lastOrNull()
            val preview = when (latest) {
                is ContactThreadEvent.MessageEvent -> latest.body
                is ContactThreadEvent.CallEvent -> CallLogHelper.formatCallDuration(latest.call.durationSeconds)
                    .let { dur -> "Chamada ($dur)" }
                null -> ""
            }
            val latestIsOutgoing = when (latest) {
                is ContactThreadEvent.MessageEvent -> latest.isOutgoing
                is ContactThreadEvent.CallEvent -> latest.call.callType == CallLogType.OUTGOING.name
                null -> false
            }
            ContactChatThread(
                contactKey = t.key,
                displayName = t.displayName,
                phoneNumber = t.phoneNumber,
                appNames = t.apps.toList(),
                latestTimestampMs = latest?.timestampMs ?: 0L,
                latestPreview = preview,
                notificationCount = t.notifCount,
                callCount = t.callCount,
                incomingCount = t.incomingCount,
                outgoingCount = t.outgoingCount,
                latestIsOutgoing = latestIsOutgoing,
                events = chronological
            )
        }.sortedByDescending { it.latestTimestampMs }
    }

    fun buildThreadForCallContact(
        contactName: String?,
        phoneNumber: String,
        notifications: List<SharedNotification>,
        callLogs: List<CallLogRecord>
    ): ContactChatThread {
        val display = contactName?.takeIf { it.isNotBlank() } ?: phoneNumber.ifBlank { "Contacto" }
        val keys = buildSet {
            if (!contactName.isNullOrBlank()) add(normalizeContactKey(contactName))
            if (phoneNumber.isNotBlank()) add(normalizeContactKey(phoneNumber))
        }
        val matchingNotifs = notifications.filter {
            parseNotification(it.contentPreview, it.appName).contactKey in keys
        }
        val matchingCalls = callLogs.filter { c ->
            val cNameKey = c.contactName?.takeIf { it.isNotBlank() }?.let { normalizeContactKey(it) }
            val cPhoneKey = c.phoneNumber.takeIf { it.isNotBlank() }?.let { normalizeContactKey(it) }
            (cNameKey != null && cNameKey in keys) || (cPhoneKey != null && cPhoneKey in keys)
        }
        val msgEvents = matchingNotifs.map {
            ContactThreadEvent.MessageEvent(
                notification = it,
                body = parseNotification(it.contentPreview, it.appName).body,
                direction = resolveDirection(it)
            )
        }
        val events = (msgEvents + matchingCalls.map { ContactThreadEvent.CallEvent(it) })
            .sortedBy { it.timestampMs }
        val latest = events.lastOrNull()
        val latestIsOutgoing = when (latest) {
            is ContactThreadEvent.MessageEvent -> latest.isOutgoing
            is ContactThreadEvent.CallEvent -> latest.call.callType == CallLogType.OUTGOING.name
            null -> false
        }

        return ContactChatThread(
            contactKey = normalizeContactKey(display),
            displayName = display,
            phoneNumber = phoneNumber.takeIf { it.isNotBlank() },
            appNames = matchingNotifs.map { it.appName }.distinct(),
            latestTimestampMs = latest?.timestampMs ?: 0L,
            latestPreview = latest?.let {
                when (it) {
                    is ContactThreadEvent.MessageEvent -> it.body
                    is ContactThreadEvent.CallEvent -> "Chamada"
                }
            }.orEmpty(),
            notificationCount = matchingNotifs.size,
            callCount = matchingCalls.size,
            incomingCount = msgEvents.count { !it.isOutgoing },
            outgoingCount = msgEvents.count { it.isOutgoing },
            latestIsOutgoing = latestIsOutgoing,
            events = events
        )
    }

    fun threadReadKey(childId: String, contactKey: String): String =
        "${childId.trim()}|${contactKey.trim()}"

    fun unreadCountForThread(
        thread: ContactChatThread,
        readWatermarks: Map<String, Long>
    ): Int {
        return thread.events.count { event ->
            if (event !is ContactThreadEvent.MessageEvent) return@count false
            val parsed = parseNotification(event.notification.contentPreview, event.notification.appName)
            val watermark = readWatermarks[threadReadKey(event.notification.childId, parsed.contactKey)] ?: 0L
            event.timestampMs > watermark
        }
    }

    fun countUnreadNotifications(
        notifications: List<SharedNotification>,
        readWatermarks: Map<String, Long>
    ): Int {
        if (notifications.isEmpty()) return 0
        return notifications.count { notif ->
            val parsed = parseNotification(notif.contentPreview, notif.appName)
            val watermark = readWatermarks[threadReadKey(notif.childId, parsed.contactKey)] ?: 0L
            notif.timestampMs > watermark
        }
    }

    fun buildReadUpdatesForThread(
        thread: ContactChatThread,
        readWatermarks: Map<String, Long>
    ): Map<String, Long> {
        val updates = mutableMapOf<String, Long>()
        for (event in thread.events) {
            if (event !is ContactThreadEvent.MessageEvent) continue
            val parsed = parseNotification(event.notification.contentPreview, event.notification.appName)
            val key = threadReadKey(event.notification.childId, parsed.contactKey)
            val currentMax = maxOf(readWatermarks[key] ?: 0L, updates[key] ?: 0L)
            if (event.timestampMs > currentMax) {
                updates[key] = event.timestampMs
            }
        }
        return updates
    }

    fun formatMessageTime(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMs))
    }

    fun formatDayLabel(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (timestampMs <= 0L) return ""
        val calMsg = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
        val sameDay = calMsg.get(Calendar.YEAR) == calNow.get(Calendar.YEAR) &&
            calMsg.get(Calendar.DAY_OF_YEAR) == calNow.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return "Hoje"

        calNow.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = calMsg.get(Calendar.YEAR) == calNow.get(Calendar.YEAR) &&
            calMsg.get(Calendar.DAY_OF_YEAR) == calNow.get(Calendar.DAY_OF_YEAR)
        if (yesterday) return "Ontem"

        return SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(timestampMs))
    }

    fun formatListTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (timestampMs <= 0L) return ""
        val day = formatDayLabel(timestampMs, nowMs)
        return if (day == "Hoje") formatMessageTime(timestampMs) else day
    }
}
