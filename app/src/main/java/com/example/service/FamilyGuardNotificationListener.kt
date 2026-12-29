package com.example.service

import android.app.Notification
import android.content.ComponentName
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.local.AppPreferences
import com.example.data.local.FamilyGuardDatabase
import com.example.data.local.NotificationDedupStore
import com.example.data.local.PendingSyncEntity
import com.example.data.model.MessageDirection
import com.example.data.model.NotificationCategory
import com.example.security.SensitiveDataFilter
import com.example.util.CallLogHelper
import com.example.worker.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

private const val TAG = "FGNotificationListener"
private const val MAX_ONGOING_SIGNATURES = 300

/**
 * Transparent, opt-in NotificationListenerService.
 * Captures notifications from all apps on the device when explicitly authorized by the user
 * (excluding only Family Guard's own package to prevent self-notification loops), while keeping
 * SensitiveDataFilter active to mask passwords, OTP/2FA codes, and banking details in previews.
 */
class FamilyGuardNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var callLogObserver: ContentObserver? = null
    private var callSyncJob: Job? = null

    // Bounded in-memory cache of last seen content for ongoing notifications (e.g., active calls,
    // downloads, timers) so new or changed states are captured while identical repeated ticks do not
    // exhaust Firestore write quota.
    private val ongoingSignatures = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > MAX_ONGOING_SIGNATURES
        }
    }

    private val knownAppLabels = mapOf(
        "com.whatsapp" to ("WhatsApp" to NotificationCategory.MESSAGE),
        "com.whatsapp.w4b" to ("WhatsApp Business" to NotificationCategory.MESSAGE),
        "com.instagram.android" to ("Instagram" to NotificationCategory.SOCIAL),
        "com.facebook.katana" to ("Facebook" to NotificationCategory.SOCIAL),
        "com.facebook.orca" to ("Messenger" to NotificationCategory.MESSAGE),
        "com.facebook.mlite" to ("Messenger Lite" to NotificationCategory.MESSAGE),
        "com.zhiliaoapp.musically" to ("TikTok" to NotificationCategory.SOCIAL),
        "com.ss.android.ugc.trill" to ("TikTok" to NotificationCategory.SOCIAL),
        "com.zhiliaoapp.musically.go" to ("TikTok Lite" to NotificationCategory.SOCIAL),
        "org.telegram.messenger" to ("Telegram" to NotificationCategory.MESSAGE),
        "org.thunderdog.challegram" to ("Telegram X" to NotificationCategory.MESSAGE),
        "com.snapchat.android" to ("Snapchat" to NotificationCategory.SOCIAL),
        "com.google.android.apps.messaging" to ("SMS" to NotificationCategory.MESSAGE),
        "com.samsung.android.messaging" to ("SMS" to NotificationCategory.MESSAGE),
        "com.android.mms" to ("SMS" to NotificationCategory.MESSAGE),
        "org.thoughtcrime.securesms" to ("Signal" to NotificationCategory.MESSAGE),
        "com.viber.voip" to ("Viber" to NotificationCategory.MESSAGE),
        "com.discord" to ("Discord" to NotificationCategory.MESSAGE),
        "com.skype.raider" to ("Skype" to NotificationCategory.MESSAGE),
        "jp.naver.line.android" to ("LINE" to NotificationCategory.MESSAGE),
        "com.twitter.android" to ("X" to NotificationCategory.SOCIAL),
        "com.imo.android.imoim" to ("imo" to NotificationCategory.MESSAGE),
        "com.tencent.mm" to ("WeChat" to NotificationCategory.MESSAGE),
        "com.zing.zalo" to ("Zalo" to NotificationCategory.MESSAGE)
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        SyncWorker.schedulePeriodic(applicationContext)
        registerCallLogObserverIfPermitted()
        scheduleRealTimeCallSync(delayMs = 300L)
        try {
            activeNotifications?.forEach { sbn ->
                processNotification(sbn)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Skipped active notification backfill: ${e.message}")
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        try {
            requestRebind(ComponentName(this, FamilyGuardNotificationListener::class.java))
        } catch (e: Exception) {
            Log.w(TAG, "Skipped listener rebind: ${e.message}")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        processNotification(sbn)
        val rawCategory = sbn?.notification?.category
        if (rawCategory == Notification.CATEGORY_CALL || rawCategory == "missed_call") {
            registerCallLogObserverIfPermitted()
            scheduleRealTimeCallSync(delayMs = 1500L)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        val key = notificationKey(sbn, pkg)
        synchronized(ongoingSignatures) {
            ongoingSignatures.remove(key)
        }
    }

    private fun registerCallLogObserverIfPermitted() {
        if (callLogObserver != null) return
        if (!CallLogHelper.hasCallLogPermission(applicationContext)) return
        try {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    super.onChange(selfChange)
                    scheduleRealTimeCallSync(delayMs = 1200L)
                }
            }
            contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
            callLogObserver = observer
        } catch (e: Exception) {
            Log.w(TAG, "Skipped CallLog observer registration: ${e.message}")
        }
    }

    private fun scheduleRealTimeCallSync(delayMs: Long) {
        callSyncJob?.cancel()
        callSyncJob = scope.launch {
            delay(delayMs)
            try {
                if (!CallLogHelper.hasCallLogPermission(applicationContext)) return@launch
                val prefs = AppPreferences(applicationContext).prefsFlow.first()
                if (prefs.selectedRole != com.example.data.model.UserRole.CHILD.name) return@launch
                val parentUid = prefs.pairedParentUid ?: return@launch
                val childId = prefs.pairedChildId ?: return@launch
                val entries = CallLogHelper.readRecentCallLogs(applicationContext, limit = 500)
                if (entries.isEmpty()) return@launch
                val dao = FamilyGuardDatabase.getInstance(applicationContext).familyGuardDao()
                var enqueued = 0
                for (entry in entries.sortedBy { it.timestampMs }) {
                    val docId = CallLogHelper.buildCallDocId(entry)
                    if (NotificationDedupStore.contains(applicationContext, parentUid, childId, docId)) {
                        continue
                    }
                    val safeTs = entry.timestampMs.coerceAtLeast(1L)
                    val payload = JSONObject().apply {
                        put("childId", childId)
                        put("phoneNumber", entry.phoneNumber.take(40))
                        entry.contactName?.takeIf { it.isNotBlank() }?.let {
                            put("contactName", it.take(80))
                        }
                        put("callType", entry.callType.name)
                        put("durationSeconds", entry.durationSeconds.coerceIn(0, 86400))
                        put("timestampMs", safeTs)
                    }
                    dao.enqueueSyncEvent(
                        PendingSyncEntity(
                            dedupKey = docId,
                            eventType = "CALL_LOG",
                            payloadJson = payload.toString(),
                            targetOwnerUid = parentUid,
                            createdAtMs = System.currentTimeMillis()
                        )
                    )
                    enqueued++
                }
                if (enqueued > 0) {
                    SyncWorker.enqueueImmediate(applicationContext)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Skipped real-time call log queueing: ${e.message}")
            }
        }
    }

    private fun processNotification(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        // Exclude only Family Guard's own notifications to prevent an infinite capture/alert loop.
        if (pkg == applicationContext.packageName) return

        val notification = sbn.notification ?: return
        val appInfo = knownAppLabels[pkg]
            ?: (resolveAppLabel(pkg) to mapCategory(notification.category))
        val safeAppName = appInfo.first.trim().ifBlank { "Aplicação" }.take(60)
        val category = appInfo.second

        val messagingStyle = try {
            androidx.core.app.NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        } catch (_: Exception) {
            null
        }

        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
            .ifBlank { extras?.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString().orEmpty().trim() }
            .ifBlank { extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty().trim() }
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val textLines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
            ?.joinToString(" · ")
            .orEmpty()
        val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().trim()
        val summaryText = extras?.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString().orEmpty().trim()
        val tickerText = notification.tickerText?.toString().orEmpty().trim()

        val fallbackBody = listOf(bigText, textLines, text, summaryText, subText, tickerText)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()

        data class ExtractedEntry(
            val rawCombined: String,
            val direction: MessageDirection,
            val timestampMs: Long,
            val dedupKey: String
        )

        val entries = mutableListOf<ExtractedEntry>()
        if (messagingStyle != null && messagingStyle.messages.isNotEmpty()) {
            val selfUser = messagingStyle.user
            val selfName = selfUser.name?.toString()?.trim().orEmpty()
            val selfKey = selfUser.key?.trim().orEmpty()

            fun isSelf(person: androidx.core.app.Person?): Boolean {
                if (person == null) return true
                val pKey = person.key?.trim().orEmpty()
                val pName = person.name?.toString()?.trim().orEmpty()
                if (selfKey.isNotBlank() && pKey == selfKey) return true
                if (selfName.isNotBlank() && pName.equals(selfName, ignoreCase = true)) return true
                return pName.lowercase(Locale.getDefault()) in SELF_LABELS
            }

            val convTitle = messagingStyle.conversationTitle?.toString()?.trim().orEmpty()
            val lastPartnerName = messagingStyle.messages.asReversed()
                .firstOrNull { !isSelf(it.person) && !it.person?.name.isNullOrBlank() }
                ?.person?.name?.toString()?.trim().orEmpty()
            val safeTitlePartner = title.takeIf {
                it.isNotBlank() && it.lowercase(Locale.getDefault()) !in SELF_LABELS
            }.orEmpty()
            val partnerName = convTitle.ifBlank { lastPartnerName.ifBlank { safeTitlePartner } }

            for (msg in messagingStyle.messages.takeLast(50)) {
                val rawMsgText = msg.text?.toString()?.trim().orEmpty()
                val msgBody = rawMsgText.ifBlank {
                    if (!msg.dataMimeType.isNullOrBlank()) "[Mídia/Ficheiro]" else ""
                }
                if (msgBody.isBlank()) continue
                val outgoing = isSelf(msg.person)
                val direction = if (outgoing) MessageDirection.OUTGOING else MessageDirection.INCOMING
                val senderLabel = if (outgoing) {
                    partnerName.ifBlank { title }
                } else {
                    val rawPerson = msg.person?.name?.toString()?.trim().orEmpty()
                    if (convTitle.isNotBlank() && rawPerson.isNotBlank() && !rawPerson.equals(convTitle, ignoreCase = true)) {
                        "$convTitle ($rawPerson)"
                    } else {
                        rawPerson.ifBlank { partnerName.ifBlank { title } }
                    }
                }
                val rawCombined = listOf(senderLabel, msgBody).filter { it.isNotBlank() }.joinToString(": ")
                val msgTs = if (msg.timestamp > 0L) msg.timestamp else sbn.postTime
                val sigHash = ("$pkg|$senderLabel|${direction.name}|$msgTs|$msgBody".hashCode().toLong() and 0xffffffffL)
                    .toString(16)
                entries.add(
                    ExtractedEntry(
                        rawCombined = rawCombined,
                        direction = direction,
                        timestampMs = msgTs,
                        dedupKey = "notif_${msgTs}_$sigHash"
                    )
                )
            }
        }

        if (entries.isEmpty()) {
            val rawCombined = when {
                title.isNotBlank() && fallbackBody.isNotBlank() && !title.equals(fallbackBody, ignoreCase = true) ->
                    "$title: $fallbackBody"
                title.isNotBlank() -> title
                fallbackBody.isNotBlank() -> fallbackBody
                else -> "$safeAppName: Notificação recebida na barra"
            }
            val loweredTitle = title.lowercase(Locale.getDefault())
            val isOutgoingClassic = loweredTitle in SELF_LABELS ||
                rawCombined.startsWith("Enviada:", ignoreCase = true) ||
                rawCombined.startsWith("Enviado:", ignoreCase = true)
            val direction = if (isOutgoingClassic) MessageDirection.OUTGOING else MessageDirection.INCOMING
            val sigHash = ("$pkg|${direction.name}|${sbn.postTime}|$rawCombined".hashCode().toLong() and 0xffffffffL)
                .toString(16)
            entries.add(
                ExtractedEntry(
                    rawCombined = rawCombined,
                    direction = direction,
                    timestampMs = sbn.postTime,
                    dedupKey = "notif_${sbn.postTime}_$sigHash"
                )
            )
        }

        // Ongoing signature is checked & recorded only once a valid pairing is confirmed so
        // notifications posted before pairing are not permanently suppressed afterwards.
        val ongoingKey = if (sbn.isOngoing) notificationKey(sbn, pkg) else null
        val ongoingSig = if (sbn.isOngoing) {
            entries.joinToString("||") { "${it.direction.name}|${it.rawCombined}" }
        } else null

        scope.launch {
            try {
                val prefs = AppPreferences(applicationContext).prefsFlow.first()
                val parentUid = prefs.pairedParentUid ?: return@launch
                val childId = prefs.pairedChildId ?: return@launch

                if (ongoingKey != null && ongoingSig != null) {
                    synchronized(ongoingSignatures) {
                        if (ongoingSignatures[ongoingKey] == ongoingSig) return@launch
                        ongoingSignatures[ongoingKey] = ongoingSig
                    }
                }

                val dao = FamilyGuardDatabase.getInstance(applicationContext).familyGuardDao()

                var enqueuedCount = 0
                for (entry in entries) {
                    if (NotificationDedupStore.contains(applicationContext, parentUid, childId, entry.dedupKey)) {
                        continue
                    }
                    val filtered = SensitiveDataFilter.sanitizeNotification(entry.rawCombined, includePreview = true)
                    val payload = JSONObject().apply {
                        put("childId", childId)
                        put("appName", safeAppName)
                        put("packageName", pkg.take(160))
                        put("category", category.name)
                        put("contentPreview", filtered.safePreview.take(240))
                        put("sensitiveFiltered", filtered.wasFiltered)
                        put("direction", entry.direction.name)
                        put("timestampMs", entry.timestampMs)
                    }

                    dao.enqueueSyncEvent(
                        PendingSyncEntity(
                            dedupKey = entry.dedupKey,
                            eventType = "NOTIFICATION",
                            payloadJson = payload.toString(),
                            targetOwnerUid = parentUid,
                            createdAtMs = System.currentTimeMillis()
                        )
                    )
                    enqueuedCount++
                }
                if (enqueuedCount > 0) {
                    SyncWorker.enqueueImmediate(applicationContext)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Skipped notification queueing: ${e.message}")
            }
        }
    }

    private fun notificationKey(sbn: StatusBarNotification, pkg: String): String {
        return sbn.key?.takeIf { it.isNotBlank() } ?: "$pkg:${sbn.id}:${sbn.tag.orEmpty()}"
    }

    private fun mapCategory(rawCategory: String?): NotificationCategory {
        return when (rawCategory) {
            Notification.CATEGORY_MESSAGE,
            Notification.CATEGORY_EMAIL -> NotificationCategory.MESSAGE
            Notification.CATEGORY_SOCIAL -> NotificationCategory.SOCIAL
            Notification.CATEGORY_ALARM,
            Notification.CATEGORY_ERROR,
            Notification.CATEGORY_REMINDER,
            Notification.CATEGORY_CALL,
            "missed_call" -> NotificationCategory.SAFETY
            Notification.CATEGORY_SYSTEM,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_STATUS,
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_EVENT -> NotificationCategory.SYSTEM
            else -> NotificationCategory.OTHER
        }
    }

    companion object {
        private val SELF_LABELS = setOf("eu", "você", "voce", "you", "me")
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val pm = applicationContext.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
            pm.getApplicationLabel(info).toString().trim()
                .ifBlank { pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() } }
                .ifBlank { "Aplicação" }
                .take(60)
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
                .replaceFirstChar { it.uppercase() }
                .ifBlank { "Aplicação" }
                .take(60)
        }
    }

    override fun onDestroy() {
        callSyncJob?.cancel()
        callLogObserver?.let {
            try {
                contentResolver.unregisterContentObserver(it)
            } catch (_: Exception) {
            }
        }
        callLogObserver = null
        scope.cancel()
        super.onDestroy()
    }
}
