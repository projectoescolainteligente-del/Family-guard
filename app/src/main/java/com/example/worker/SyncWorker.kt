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
import com.example.data.local.NotificationDedupStore
import com.example.data.model.AlertEvent
import com.example.data.model.UserRole
import com.example.util.CallLogHelper
import com.example.util.DeviceInfoHelper
import com.example.util.LocationHelper
import com.example.util.ParentAlertNotifier
import com.example.util.UsageStatsHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "SyncWorker"
private const val UNIQUE_PERIODIC_WORK = "family_guard_periodic_sync"
private const val UNIQUE_IMMEDIATE_WORK = "family_guard_immediate_sync"
private const val SYNC_BATCH_SIZE = 100
private const val MAX_BATCHES_PER_RUN = 15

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
            var hadTransientFailure = false
            var totalProcessed = 0
            val attemptedInRun = HashSet<String>()
            var batchesRun = 0
            while (batchesRun < MAX_BATCHES_PER_RUN) {
                val rawBatch = dao.getPendingSyncBatch(SYNC_BATCH_SIZE)
                val pending = rawBatch.filter { it.dedupKey !in attemptedInRun }
                if (pending.isEmpty()) break
                batchesRun++
                for (event in pending) {
                    attemptedInRun.add(event.dedupKey)
                    totalProcessed++
                    val targetOwner = event.targetOwnerUid.ifBlank { uid }
                    val json = try {
                        JSONObject(event.payloadJson)
                    } catch (e: Exception) {
                        Log.w(TAG, "Dropped malformed sync event ${event.dedupKey}: ${e.message}")
                        dao.markSynced(event.dedupKey)
                        continue
                    }
                    val eventChildId = json.optString("childId", "default").ifBlank { "default" }.take(128)
                    try {
                        when (event.eventType) {
                            "NOTIFICATION" -> {
                                val rawDirection = json.optString("direction", "INCOMING")
                                val safeDirection = if (rawDirection.equals("OUTGOING", ignoreCase = true)) "OUTGOING" else "INCOMING"
                                val allowedCategories = setOf("SOCIAL", "MESSAGE", "SYSTEM", "SAFETY", "EDUCATION", "OTHER")
                                val rawCategory = json.optString("category", "OTHER")
                                val safeCategory = if (rawCategory in allowedCategories) rawCategory else "OTHER"
                                val safeAppName = json.optString("appName", "Aplicação").trim().ifBlank { "Aplicação" }.take(60)
                                val safePreview = json.optString("contentPreview", "Notificação partilhada").take(240)
                                val safePackage = json.optString("packageName").trim().take(160).takeIf { it.isNotBlank() }
                                val map = mapOf(
                                    "userId" to targetOwner,
                                    "childId" to eventChildId,
                                    "appName" to safeAppName,
                                    "packageName" to safePackage,
                                    "category" to safeCategory,
                                    "contentPreview" to safePreview,
                                    "sensitiveFiltered" to json.optBoolean("sensitiveFiltered", true),
                                    "direction" to safeDirection,
                                    "timestampMs" to json.optLong("timestampMs", System.currentTimeMillis()),
                                    "createdAt" to FieldValue.serverTimestamp()
                                ).filterValues { it != null }
                                db.collection("users").document(targetOwner)
                                    .collection("sharedNotifications")
                                    .document(event.dedupKey)
                                    .set(map)
                                    .await()
                                NotificationDedupStore.markSent(applicationContext, targetOwner, eventChildId, event.dedupKey)
                            }
                            "CALL_LOG" -> {
                                val allowedCallTypes = setOf("INCOMING", "OUTGOING", "MISSED", "REJECTED", "OTHER")
                                val rawType = json.optString("callType", "OTHER")
                                val safeType = if (rawType in allowedCallTypes) rawType else "OTHER"
                                val safePhone = json.optString("phoneNumber", "Número privado").ifBlank { "Número privado" }.take(40)
                                val safeContact = json.optString("contactName").trim().take(80).takeIf { it.isNotBlank() }
                                val safeTs = json.optLong("timestampMs", 1L).coerceAtLeast(1L)
                                val map = mapOf(
                                    "userId" to targetOwner,
                                    "childId" to eventChildId,
                                    "phoneNumber" to safePhone,
                                    "contactName" to safeContact,
                                    "callType" to safeType,
                                    "durationSeconds" to json.optInt("durationSeconds", 0).coerceIn(0, 86400),
                                    "timestampMs" to safeTs,
                                    "createdAt" to FieldValue.serverTimestamp()
                                ).filterValues { it != null }
                                db.collection("users").document(targetOwner)
                                    .collection("callLogs")
                                    .document(event.dedupKey)
                                    .set(map)
                                    .await()
                                NotificationDedupStore.markSent(applicationContext, targetOwner, eventChildId, event.dedupKey)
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
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: FirebaseFirestoreException) {
                        when (e.code) {
                            FirebaseFirestoreException.Code.ALREADY_EXISTS,
                            FirebaseFirestoreException.Code.INVALID_ARGUMENT -> {
                                Log.w(TAG, "Dropped non-retryable sync event ${event.dedupKey}: ${e.code}")
                                if (event.eventType == "NOTIFICATION" || event.eventType == "CALL_LOG") {
                                    NotificationDedupStore.markSent(applicationContext, targetOwner, eventChildId, event.dedupKey)
                                }
                                dao.markSynced(event.dedupKey)
                            }
                            FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                                // Because sharedNotifications and callLogs have `allow update: if false`,
                                // re-writing an already-synced docId returns PERMISSION_DENIED. Allow two
                                // retries in case auth token is refreshing after a long offline spell, then
                                // drop this single item so newer events can never stall behind a duplicate.
                                if (event.retryCount >= 2) {
                                    Log.w(TAG, "Dropped duplicate/denied sync event ${event.dedupKey} after retries")
                                    if (event.eventType == "NOTIFICATION" || event.eventType == "CALL_LOG") {
                                        NotificationDedupStore.markSent(applicationContext, targetOwner, eventChildId, event.dedupKey)
                                    }
                                    dao.markSynced(event.dedupKey)
                                } else {
                                    Log.w(TAG, "Deferred denied sync event ${event.dedupKey} for retry ${event.retryCount + 1}")
                                    dao.incrementRetry(event.dedupKey)
                                    hadTransientFailure = true
                                }
                            }
                            else -> {
                                Log.w(TAG, "Deferred sync event ${event.dedupKey}: ${e.code} ${e.message}")
                                dao.incrementRetry(event.dedupKey)
                                hadTransientFailure = true
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Deferred sync event ${event.dedupKey}: ${e.message}")
                        dao.incrementRetry(event.dedupKey)
                        hadTransientFailure = true
                    }
                }
            }
            val remainingCount = dao.countPendingSyncEvents()
            if (remainingCount > 0 && !hadTransientFailure) {
                enqueueImmediate(applicationContext, forceAppend = true)
            }
            dao.pruneSyncQueue()
            dao.pruneAuditLogs()

            val prefsStore = AppPreferences(applicationContext)
            val prefs = prefsStore.prefsFlow.first()

            if (prefs.selectedRole == UserRole.CHILD.name &&
                !prefs.pairedParentUid.isNullOrBlank() &&
                !prefs.pairedChildId.isNullOrBlank()
            ) {
                val parentUid = prefs.pairedParentUid
                val childId = prefs.pairedChildId
                val nowMs = System.currentTimeMillis()
                val battery = DeviceInfoHelper.getBatterySnapshot(applicationContext)
                val telemetryUpdates = mutableMapOf<String, Any>(
                    "online" to DeviceInfoHelper.isOnline(applicationContext),
                    "batteryPercent" to battery.percent,
                    "charging" to battery.charging,
                    "lastSyncMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                // Sync real daily screen time & per-app usage when explicitly authorized
                if (UsageStatsHelper.hasUsageStatsPermission(applicationContext)) {
                    val usageReport = UsageStatsHelper.readTodayUsage(applicationContext, maxApps = 15)
                    telemetryUpdates["dailyScreenTimeMinutes"] = usageReport.totalMinutesToday
                    for (entry in usageReport.apps) {
                        val pkgHash = (entry.packageName.hashCode().toLong() and 0xffffffffL).toString(16)
                        val docId = "usage_${childId}_$pkgHash"
                        val appRef = db.collection("users").document(parentUid)
                            .collection("appUsage")
                            .document(docId)
                        try {
                            appRef.update(
                                mapOf(
                                    "appName" to entry.appName,
                                    "packageName" to entry.packageName,
                                    "category" to entry.category.name,
                                    "minutesToday" to entry.minutesToday,
                                    "weeklyMinutes" to entry.minutesToday.coerceAtMost(10080),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        } catch (e: FirebaseFirestoreException) {
                            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                                try {
                                    appRef.set(
                                        mapOf(
                                            "userId" to parentUid,
                                            "childId" to childId,
                                            "appName" to entry.appName,
                                            "packageName" to entry.packageName,
                                            "category" to entry.category.name,
                                            "minutesToday" to entry.minutesToday,
                                            "weeklyMinutes" to entry.minutesToday.coerceAtMost(10080),
                                            "dailyLimitMinutes" to 0,
                                            "blockedDuringStudy" to false,
                                            "blockedDuringRest" to false,
                                            "newlyInstalled" to false,
                                            "createdAt" to FieldValue.serverTimestamp(),
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        )
                                    ).await()
                                } catch (createErr: CancellationException) {
                                    throw createErr
                                } catch (createErr: Exception) {
                                    Log.w(TAG, "Skipped appUsage create $docId: ${createErr.message}")
                                }
                            } else {
                                Log.w(TAG, "Skipped appUsage update $docId: ${e.message}")
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipped appUsage $docId: ${e.message}")
                        }
                    }
                }

                // Periodic GPS update when user enabled automatic location sharing and granted permission
                if (prefs.autoLocationSyncEnabled && LocationHelper.hasLocationPermission(applicationContext)) {
                    val geo = LocationHelper.getCurrentLocation(applicationContext)
                    if (geo != null) {
                        telemetryUpdates["lastLatitude"] = geo.latitude
                        telemetryUpdates["lastLongitude"] = geo.longitude
                        telemetryUpdates["lastLocationLabel"] = "Localização periódica"
                        telemetryUpdates["lastLocationTimeMs"] = nowMs
                        try {
                            db.collection("users").document(parentUid)
                                .collection("locationHistory")
                                .document("loc_$nowMs")
                                .set(
                                    mapOf(
                                        "userId" to parentUid,
                                        "childId" to childId,
                                        "latitude" to geo.latitude,
                                        "longitude" to geo.longitude,
                                        "accuracyMeters" to geo.accuracyMeters.toDouble(),
                                        "label" to "Actualização periódica",
                                        "recordedAtMs" to nowMs,
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipped periodic locationHistory write: ${e.message}")
                        }
                    }
                }

                // Push updated battery / online / screen-time / GPS telemetry onto own child doc
                try {
                    db.collection("users").document(parentUid)
                        .collection("children")
                        .document(childId)
                        .update(telemetryUpdates)
                        .await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Skipped child telemetry update: ${e.message}")
                }

                // Sync recent call logs from child device deduplicated by docId so failed or
                // equal-timestamp calls are never skipped.
                if (CallLogHelper.hasCallLogPermission(applicationContext)) {
                    val recentCalls = CallLogHelper.readRecentCallLogs(applicationContext, limit = 500)
                        .sortedBy { it.timestampMs }
                    var maxTs = prefs.lastSyncedCallTimestampMs
                    for (entry in recentCalls) {
                        val docId = CallLogHelper.buildCallDocId(entry)
                        if (NotificationDedupStore.contains(applicationContext, parentUid, childId, docId)) {
                            continue
                        }
                        val safeTs = entry.timestampMs.coerceAtLeast(1L)
                        val map = mapOf(
                            "userId" to parentUid,
                            "childId" to childId,
                            "phoneNumber" to entry.phoneNumber.take(40),
                            "contactName" to entry.contactName?.take(80),
                            "callType" to entry.callType.name,
                            "durationSeconds" to entry.durationSeconds.coerceIn(0, 86400),
                            "timestampMs" to safeTs,
                            "createdAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        try {
                            db.collection("users").document(parentUid)
                                .collection("callLogs")
                                .document(docId)
                                .set(map)
                                .await()
                            NotificationDedupStore.markSent(applicationContext, parentUid, childId, docId)
                            if (safeTs > maxTs) maxTs = safeTs
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: FirebaseFirestoreException) {
                            if (e.code == FirebaseFirestoreException.Code.ALREADY_EXISTS ||
                                e.code == FirebaseFirestoreException.Code.INVALID_ARGUMENT
                            ) {
                                NotificationDedupStore.markSent(applicationContext, parentUid, childId, docId)
                            } else if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                Log.w(TAG, "Skipped duplicate/denied call log $docId")
                                NotificationDedupStore.markSent(applicationContext, parentUid, childId, docId)
                            } else {
                                hadTransientFailure = true
                                Log.w(TAG, "Deferred call log $docId: ${e.code}")
                            }
                        } catch (e: Exception) {
                            hadTransientFailure = true
                            Log.w(TAG, "Skipped call log $docId: ${e.message}")
                        }
                    }
                    if (maxTs > prefs.lastSyncedCallTimestampMs) {
                        prefsStore.setLastSyncedCallTimestampMs(maxTs)
                    }
                }
            } else if (prefs.selectedRole == UserRole.PARENT.name &&
                ParentAlertNotifier.hasPostNotificationsPermission(applicationContext)
            ) {
                // Background alert notification check exclusively in Parent Mode
                try {
                    val userSnap = db.collection("users").document(uid).get().await()
                    val ownerUid = userSnap.getString("linkedFamilyOwnerUid")?.takeIf { it.isNotBlank() } ?: uid
                    val alertSnap = db.collection("users").document(ownerUid)
                        .collection("alerts")
                        .orderBy("createdAtMs", Query.Direction.DESCENDING)
                        .limit(15)
                        .get()
                        .await()
                    val newAlerts = alertSnap.toObjects(
                        AlertEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { !it.acknowledged && it.createdAtMs > prefs.lastNotifiedAlertMs }
                        .sortedBy { it.createdAtMs }

                    var maxAlertMs = prefs.lastNotifiedAlertMs
                    for (alert in newAlerts) {
                        ParentAlertNotifier.notifyAlert(applicationContext, alert)
                        if (alert.createdAtMs > maxAlertMs) maxAlertMs = alert.createdAtMs
                    }
                    if (maxAlertMs > prefs.lastNotifiedAlertMs) {
                        prefsStore.setLastNotifiedAlertMs(maxAlertMs)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Skipped background parent alert check: ${e.message}")
                }
            }

            Log.d(TAG, "Offline sync completed ($totalProcessed events across $batchesRun batch(es), remaining=$remainingCount, retry=$hadTransientFailure)")
            if (hadTransientFailure) Result.retry() else Result.success()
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
                .build()
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueueImmediate(context: Context, forceAppend: Boolean = false) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .build()
            // Avoid chaining hundreds of OneTimeWorkRequests while offline: one KEEP worker waits
            // for connectivity and drains the entire Room queue in batches once back online.
            val policy = if (forceAppend || DeviceInfoHelper.isOnline(context)) {
                ExistingWorkPolicy.APPEND_OR_REPLACE
            } else {
                ExistingWorkPolicy.KEEP
            }
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_WORK,
                policy,
                request
            )
        }
    }
}
