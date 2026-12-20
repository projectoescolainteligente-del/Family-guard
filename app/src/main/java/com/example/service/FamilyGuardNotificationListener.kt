package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.local.AppPreferences
import com.example.data.local.FamilyGuardDatabase
import com.example.data.local.PendingSyncEntity
import com.example.data.model.NotificationCategory
import com.example.security.SensitiveDataFilter
import com.example.worker.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

private const val TAG = "FGNotificationListener"

/**
 * Transparent, opt-in NotificationListenerService.
 * Captures message text previews from all messaging and social apps when explicitly authorized,
 * including any app using Android's CATEGORY_MESSAGE classification, while always keeping
 * SensitiveDataFilter active to strip passwords, OTP/2FA codes, and banking details.
 */
class FamilyGuardNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val supportedApps = mapOf(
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

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null || sbn.isOngoing) return
        val pkg = sbn.packageName ?: return
        if (pkg == applicationContext.packageName) return

        val notification = sbn.notification ?: return
        val isMessageCategory = notification.category == Notification.CATEGORY_MESSAGE ||
            notification.category == Notification.CATEGORY_SOCIAL ||
            notification.category == Notification.CATEGORY_EMAIL

        val appInfo = supportedApps[pkg] ?: if (isMessageCategory) {
            resolveAppLabel(pkg) to NotificationCategory.MESSAGE
        } else {
            return
        }

        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val body = bigText.ifBlank { text }

        // Ignore summary/group headers with no message text when a better notification already exists
        if (title.isBlank() && body.isBlank()) return

        val rawCombined = listOf(title, body).filter { it.isNotBlank() }.joinToString(": ")
        val filtered = SensitiveDataFilter.sanitizeNotification(rawCombined, includePreview = true)

        scope.launch {
            try {
                val prefs = AppPreferences(applicationContext).prefsFlow.first()
                val parentUid = prefs.pairedParentUid ?: return@launch
                val childId = prefs.pairedChildId ?: return@launch

                val dedupKey = "notif_${sbn.postTime}_${UUID.randomUUID().toString().take(8)}"
                val payload = JSONObject().apply {
                    put("childId", childId)
                    put("appName", appInfo.first.take(60))
                    put("packageName", pkg.take(160))
                    put("category", appInfo.second.name)
                    put("contentPreview", filtered.safePreview.take(240))
                    put("sensitiveFiltered", filtered.wasFiltered)
                    put("timestampMs", sbn.postTime)
                }

                val dao = FamilyGuardDatabase.getInstance(applicationContext).familyGuardDao()
                dao.enqueueSyncEvent(
                    PendingSyncEntity(
                        dedupKey = dedupKey,
                        eventType = "NOTIFICATION",
                        payloadJson = payload.toString(),
                        targetOwnerUid = parentUid,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                SyncWorker.enqueueImmediate(applicationContext)
            } catch (e: Exception) {
                Log.w(TAG, "Skipped notification queueing: ${e.message}")
            }
        }
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val pm = applicationContext.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString().ifBlank { pkg.substringAfterLast('.') }
        } catch (_: Exception) {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
