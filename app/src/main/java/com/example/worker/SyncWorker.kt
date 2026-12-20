package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.local.AppPreferences
import com.example.data.local.FamilyGuardDatabase
import com.example.data.model.UserRole
import com.example.util.CallLogHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "SyncWorker"
private const val UNIQUE_PERIODIC_WORK = "family_guard_periodic_sync"
private const val UNIQUE_IMMEDIATE_WORK = "family_guard_immediate_sync"

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.success()
        val db = FirebaseFirestore.getInstance(
            applicationContext.getString(R.string.firestore_database_id)
        )
        val dao = FamilyGuardDatabase.getInstance(applicationContext).familyGuardDao()

        return try {
            val pending = dao.getPendingSyncEvents()
            for (event in pending) {
                val targetOwner = event.targetOwnerUid.ifBlank { uid }
                val json = JSONObject(event.payloadJson)
                when (event.eventType) {
                    "NOTIFICATION" -> {
                        val map = mapOf(
                            "userId" to targetOwner,
                            "childId" to json.optString("childId", "default"),
                            "appName" to json.optString("appName", "Aplicação"),
                            "packageName" to json.optString("packageName").takeIf { it.isNotBlank() },
                            "category" to json.optString("category", "OTHER"),
                            "contentPreview" to json.optString("contentPreview", "Notificação partilhada"),
                            "sensitiveFiltered" to json.optBoolean("sensitiveFiltered", true),
                            "timestampMs" to json.optLong("timestampMs", System.currentTimeMillis()),
                            "createdAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        db.collection("users").document(targetOwner)
                            .collection("sharedNotifications")
                            .document(event.dedupKey)
                            .set(map)
                            .await()
                    }
                    "ALERT" -> {
                        val map = mutableMapOf<String, Any?>(
                            "userId" to targetOwner,
                            "childId" to json.optString("childId", "default"),
                            "childName" to json.optString("childName", "Dispositivo"),
                            "alertType" to json.optString("alertType", "SOS"),
                            "severity" to json.optString("severity", "CRITICAL"),
                            "title" to json.optString("title", "Alerta Family Guard"),
                            "message" to json.optString("message", "Alerta sincronizado offline."),
                            "acknowledged" to false,
                            "createdAtMs" to json.optLong("createdAtMs", System.currentTimeMillis()),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        if (json.has("batteryPercent")) map["batteryPercent"] = json.optInt("batteryPercent")
                        if (json.has("latitude")) map["latitude"] = json.optDouble("latitude")
                        if (json.has("longitude")) map["longitude"] = json.optDouble("longitude")
                        db.collection("users").document(targetOwner)
                            .collection("alerts")
                            .document(event.dedupKey)
                            .set(map.filterValues { it != null })
                            .await()
                    }
                }
                dao.markSynced(event.dedupKey)
            }
            dao.pruneSyncQueue()
            dao.pruneAuditLogs()

            // Sync new call logs from child device when explicitly authorized
            val prefsStore = AppPreferences(applicationContext)
            val prefs = prefsStore.prefsFlow.first()
            if (prefs.selectedRole == UserRole.CHILD.name &&
                !prefs.pairedParentUid.isNullOrBlank() &&
                !prefs.pairedChildId.isNullOrBlank() &&
                CallLogHelper.hasCallLogPermission(applicationContext)
            ) {
                val newCalls = CallLogHelper.readRecentCallLogs(applicationContext, limit = 50)
                    .filter { it.timestampMs > prefs.lastSyncedCallTimestampMs }
                    .sortedBy { it.timestampMs }
                var maxTs = prefs.lastSyncedCallTimestampMs
                for (entry in newCalls) {
                    val safeTs = entry.timestampMs.coerceAtLeast(1L)
                    val phoneHash = (entry.phoneNumber.hashCode().toLong() and 0xffffffffL).toString(16)
                    val docId = "call_${safeTs}_$phoneHash"
                    val map = mapOf(
                        "userId" to prefs.pairedParentUid,
                        "childId" to prefs.pairedChildId,
                        "phoneNumber" to entry.phoneNumber.take(40),
                        "contactName" to entry.contactName?.take(80),
                        "callType" to entry.callType.name,
                        "durationSeconds" to entry.durationSeconds.coerceIn(0, 86400),
                        "timestampMs" to safeTs,
                        "createdAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    try {
                        db.collection("users").document(prefs.pairedParentUid)
                            .collection("callLogs")
                            .document(docId)
                            .set(map)
                            .await()
                        if (safeTs > maxTs) maxTs = safeTs
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipped call log $docId: ${e.message}")
                    }
                }
                if (maxTs > prefs.lastSyncedCallTimestampMs) {
                    prefsStore.setLastSyncedCallTimestampMs(maxTs)
                }
            }

            Log.d(TAG, "Offline sync completed (${pending.size} events)")
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "SyncWorker deferred retry: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueImmediate(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_WORK,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
