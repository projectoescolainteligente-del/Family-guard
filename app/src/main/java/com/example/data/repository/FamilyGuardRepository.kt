package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.local.CachedAuditEntity
import com.example.data.local.CachedChildEntity
import com.example.data.local.FamilyGuardDatabase
import com.example.data.local.NotificationDedupStore
import com.example.data.local.PendingSyncEntity
import com.example.data.model.ADMIN_EMAIL
import com.example.data.model.AccountStatus
import com.example.data.model.AiInsight
import com.example.data.model.AlertEvent
import com.example.data.model.AlertPreference
import com.example.data.model.AlertSeverity
import com.example.data.model.AlertType
import com.example.data.model.AppCategory
import com.example.data.model.FREE_TRIAL_DURATION_MS
import com.example.data.model.AppUsageRecord
import com.example.data.model.AuditLog
import com.example.data.model.BillingOrder
import com.example.data.model.BillingSubscription
import com.example.data.model.CallLogRecord
import com.example.data.model.ChildProfile
import com.example.data.model.GuardianInvite
import com.example.data.model.GuardianMember
import com.example.data.model.LocationPoint
import com.example.data.model.NotificationCategory
import com.example.data.model.PairingCode
import com.example.data.model.SafeZone
import com.example.data.model.SharedNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.ZoneType
import com.example.security.ChildLockHelper
import com.example.security.SensitiveDataFilter
import com.example.util.CallLogHelper
import com.example.util.DeviceInfoHelper
import com.example.util.LocalCallEntry
import com.example.worker.SyncWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID

class FamilyGuardRepository(
    private val context: Context,
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        context.applicationContext,
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth
    private val localDb by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        FamilyGuardDatabase.getInstance(context)
    }
    private val dao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        localDb.familyGuardDao()
    }
    private val secureRandom = SecureRandom()

    @Volatile
    private var sharedFamilyOwnerUid: String? = null

    fun setActiveFamilyOwnerUid(ownerUid: String?) {
        sharedFamilyOwnerUid = ownerUid?.takeIf { it.isNotBlank() }
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Inicie sessão com Google antes de aceder aos dados.")

    private fun requireFamilyOwnerId(): String {
        val uid = requireUserId()
        return sharedFamilyOwnerUid ?: uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> safeSnapshotFlow(
        path: String,
        uid: String,
        source: Flow<T>,
        operation: OperationType = OperationType.LIST,
        logPermissionDenied: Boolean = true
    ): Flow<T> = source.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val isExpectedDenied = !logPermissionDenied &&
            firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        val toLog = firestoreError ?: (error as? Exception)
        if (!isExpectedDenied && toLog != null && auth.currentUser != null) {
            handleFirestoreError(toLog, operation, path)
        }
        throw error
    }

    // ---- Observations ----

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users/$uid",
                uid = uid,
                operation = OperationType.GET,
                source = userDoc(uid).snapshots().map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            )
        )
    }

    // ---- Billing (Strictly Read-Only on Client; written exclusively by backend Worker) ----

    fun observeBillingSubscription(uid: String): Flow<BillingSubscription?> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(null)
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "billingSubscriptions/$uid",
                uid = uid,
                operation = OperationType.GET,
                source = db.collection("billingSubscriptions").document(uid)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(
                                BillingSubscription::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        } else {
                            null
                        }
                    }
            ).catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(null)
            }
        )
    }

    fun observeBillingOrders(uid: String): Flow<List<BillingOrder>> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "billingOrders",
                uid = uid,
                operation = OperationType.LIST,
                source = db.collection("billingOrders")
                    .whereEqualTo("userId", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            BillingOrder::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { order ->
                            order.paidAtMs ?: order.createdAt?.toDate()?.time ?: 0L
                        }
                    }
            ).catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
        )
    }

    fun observeChildren(uid: String): Flow<List<ChildProfile>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/children"
        emitAll(
            safeSnapshotFlow(
                path = path,
                uid = uid,
                source = userDoc(uid).collection("children")
                    .snapshots()
                    .map { snap ->
                        val items = snap.toObjects(
                            ChildProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedBy { it.name.lowercase() }
                        try {
                            dao.upsertChildren(
                                items.map {
                                    CachedChildEntity(
                                        id = it.id,
                                        name = it.name,
                                        deviceModel = it.deviceModel,
                                        online = it.online,
                                        batteryPercent = it.batteryPercent,
                                        charging = it.charging,
                                        dailyScreenTimeMinutes = it.dailyScreenTimeMinutes,
                                        dailyLimitMinutes = it.dailyLimitMinutes,
                                        lastSyncMs = it.lastSyncMs,
                                        lastLocationLabel = it.lastLocationLabel
                                    )
                                }
                            )
                        } catch (_: Exception) {
                        }
                        items
                    }
            )
        )
    }

    fun observeLinkedChildProfile(parentUid: String, childId: String): Flow<ChildProfile?> = flow {
        if (parentUid.isBlank() || childId.isBlank() || auth.currentUser == null) {
            emit(null)
            return@flow
        }
        val docRef = userDoc(parentUid).collection("children").document(childId)
        emitAll(
            docRef.snapshots().map { snap ->
                if (snap.exists()) {
                    snap.toObject(ChildProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }.retryWhen { error, attempt ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED &&
                    attempt < 15 && auth.currentUser != null
                ) {
                    delay(4000L)
                    true
                } else {
                    false
                }
            }.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(null)
            }
        )
    }

    fun observeCachedChildren(): Flow<List<CachedChildEntity>> = dao.observeChildren()

    fun observePendingSyncCount(): Flow<Int> = dao.observePendingCount()

    fun observeNotifications(uid: String, limit: Long = 500L): Flow<List<SharedNotification>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/sharedNotifications"
        emitAll(
            safeSnapshotFlow(
                path = path,
                uid = uid,
                logPermissionDenied = false,
                source = userDoc(uid).collection("sharedNotifications")
                    .orderBy("timestampMs", Query.Direction.DESCENDING)
                    .limit(limit.coerceIn(50L, 5000L))
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            SharedNotification::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeCallLogs(uid: String, limit: Long = 250L): Flow<List<CallLogRecord>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/callLogs"
        emitAll(
            safeSnapshotFlow(
                path = path,
                uid = uid,
                source = userDoc(uid).collection("callLogs")
                    .orderBy("timestampMs", Query.Direction.DESCENDING)
                    .limit(limit.coerceIn(50L, 3000L))
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            CallLogRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeSafeZones(uid: String): Flow<List<SafeZone>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users/$uid/safeZones",
                uid = uid,
                source = userDoc(uid).collection("safeZones")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            SafeZone::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeLocationHistory(uid: String): Flow<List<LocationPoint>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users/$uid/locationHistory",
                uid = uid,
                source = userDoc(uid).collection("locationHistory")
                    .orderBy("recordedAtMs", Query.Direction.DESCENDING)
                    .limit(40)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            LocationPoint::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeAppUsage(uid: String): Flow<List<AppUsageRecord>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users/$uid/appUsage",
                uid = uid,
                source = userDoc(uid).collection("appUsage")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            AppUsageRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.minutesToday }
                    }
            )
        )
    }

    fun observeAlerts(uid: String): Flow<List<AlertEvent>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users/$uid/alerts",
                uid = uid,
                source = userDoc(uid).collection("alerts")
                    .orderBy("createdAtMs", Query.Direction.DESCENDING)
                    .limit(60)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            AlertEvent::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeAlertPreferences(uid: String): Flow<List<AlertPreference>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users/$uid/alertSettings",
                uid = uid,
                source = userDoc(uid).collection("alertSettings")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            AlertPreference::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeAuditLogs(uid: String): Flow<List<AuditLog>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users/$uid/auditLogs",
                uid = uid,
                source = userDoc(uid).collection("auditLogs")
                    .orderBy("timestampMs", Query.Direction.DESCENDING)
                    .limit(50)
                    .snapshots()
                    .map { snap ->
                        val items = snap.toObjects(
                            AuditLog::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        try {
                            dao.insertAuditLogs(
                                items.map {
                                    CachedAuditEntity(
                                        id = it.id,
                                        actorName = it.actorName,
                                        action = it.action,
                                        details = it.details,
                                        timestampMs = it.timestampMs
                                    )
                                }
                            )
                            dao.pruneAuditLogs()
                        } catch (_: Exception) {
                        }
                        items
                    }
            )
        )
    }

    fun observeAiInsights(uid: String): Flow<List<AiInsight>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users/$uid/aiInsights",
                uid = uid,
                source = userDoc(uid).collection("aiInsights")
                    .orderBy("generatedAtMs", Query.Direction.DESCENDING)
                    .limit(20)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            AiInsight::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeGuardians(uid: String): Flow<List<GuardianMember>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users/$uid/guardians",
                uid = uid,
                source = userDoc(uid).collection("guardians")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            GuardianMember::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeOwnerPairingCodes(uid: String): Flow<List<PairingCode>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "pairingCodes",
                uid = uid,
                source = db.collection("pairingCodes")
                    .whereEqualTo("ownerId", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            PairingCode::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.expiresAtMs }
                    }
            )
        )
    }

    fun observeOwnerGuardianInvites(uid: String): Flow<List<GuardianInvite>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "guardianInvites",
                uid = uid,
                source = db.collection("guardianInvites")
                    .whereEqualTo("ownerId", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            GuardianInvite::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.expiresAtMs }
                    }
            )
        )
    }

    // ---- Admin Panel Observations & Mutations ----

    fun observeAllUsers(adminUid: String): Flow<List<UserProfile>> = flow {
        if (adminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            safeSnapshotFlow(
                path = "users",
                uid = adminUid,
                source = db.collection("users")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedWith(
                            compareBy<UserProfile> {
                                when (it.accountStatus) {
                                    AccountStatus.TRIAL.name -> if (it.isTrialExpired()) 0 else 1
                                    AccountStatus.SUSPENDED.name -> 2
                                    else -> 3
                                }
                            }.thenBy { it.displayName.lowercase() }
                        )
                    }
            )
        )
    }

    suspend fun adminUpdateAccountStatus(targetUserId: String, newStatus: AccountStatus): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            val updates = mapOf(
                "accountStatus" to newStatus.name,
                "activatedByAdmin" to (newStatus == AccountStatus.ACTIVE),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userDoc(targetUserId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminResetTrial(targetUserId: String, days: Int = 5): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            val nowMs = System.currentTimeMillis()
            val endMs = nowMs + days.coerceIn(1, 365) * 24L * 60L * 60L * 1000L
            userDoc(targetUserId).update(
                mapOf(
                    "accountStatus" to AccountStatus.TRIAL.name,
                    "activatedByAdmin" to false,
                    "trialStartedAtMs" to nowMs,
                    "trialEndsAtMs" to endMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Profile Mutations ----

    suspend fun ensureUserProfile(
        role: UserRole,
        displayName: String,
        photoUrl: String?,
        email: String? = null
    ): Result<Boolean> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val existing = ref.get().await()
            val safeName = displayName.trim().ifBlank { "Utilizador Family Guard" }.take(80)
            val safeEmail = email?.trim()?.takeIf { it.contains("@") }?.take(160)
            val isAdminUser = safeEmail.equals(ADMIN_EMAIL, ignoreCase = true)
            val deviceHash = DeviceInfoHelper.getTrialDeviceHash(context)
            val deviceTrialRef = db.collection("deviceTrials").document(deviceHash)
            val nowMs = System.currentTimeMillis()
            var deviceTrialReused = false

            if (!existing.exists()) {
                if (isAdminUser) {
                    val payload = mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "email" to safeEmail,
                        "role" to role.name,
                        "biometricEnabled" to false,
                        "photoUrl" to photoUrl?.take(500),
                        "accountStatus" to AccountStatus.TRIAL.name,
                        "trialStartedAtMs" to nowMs,
                        "trialEndsAtMs" to (nowMs + FREE_TRIAL_DURATION_MS),
                        "trialDeviceHash" to deviceHash,
                        "activatedByAdmin" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    ref.set(payload).await()
                } else {
                    val existingDeviceTrial = deviceTrialRef.get().await()
                    if (existingDeviceTrial.exists()) {
                        val claimedStart = existingDeviceTrial.getLong("trialStartedAtMs") ?: nowMs
                        val claimedEnd = existingDeviceTrial.getLong("trialEndsAtMs") ?: claimedStart
                        val firstUserId = existingDeviceTrial.getString("firstUserId")
                        val payload = mapOf(
                            "userId" to uid,
                            "displayName" to safeName,
                            "email" to safeEmail,
                            "role" to role.name,
                            "biometricEnabled" to false,
                            "photoUrl" to photoUrl?.take(500),
                            "accountStatus" to AccountStatus.TRIAL.name,
                            "trialStartedAtMs" to claimedStart,
                            "trialEndsAtMs" to claimedEnd,
                            "trialDeviceHash" to deviceHash,
                            "activatedByAdmin" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        ref.set(payload).await()
                        deviceTrialReused = firstUserId != uid
                    } else {
                        val trialEndMs = nowMs + FREE_TRIAL_DURATION_MS
                        val deviceTrialPayload = mapOf(
                            "deviceHash" to deviceHash,
                            "firstUserId" to uid,
                            "trialStartedAtMs" to nowMs,
                            "trialEndsAtMs" to trialEndMs,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        val userPayload = mapOf(
                            "userId" to uid,
                            "displayName" to safeName,
                            "email" to safeEmail,
                            "role" to role.name,
                            "biometricEnabled" to false,
                            "photoUrl" to photoUrl?.take(500),
                            "accountStatus" to AccountStatus.TRIAL.name,
                            "trialStartedAtMs" to nowMs,
                            "trialEndsAtMs" to trialEndMs,
                            "trialDeviceHash" to deviceHash,
                            "activatedByAdmin" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        try {
                            val batch = db.batch()
                            batch.set(deviceTrialRef, deviceTrialPayload)
                            batch.set(ref, userPayload)
                            batch.commit().await()
                        } catch (batchErr: FirebaseFirestoreException) {
                            // Race guard: if another account claimed this device concurrently, inherit its window.
                            val raceSnap = deviceTrialRef.get().await()
                            if (raceSnap.exists()) {
                                val claimedStart = raceSnap.getLong("trialStartedAtMs") ?: nowMs
                                val claimedEnd = raceSnap.getLong("trialEndsAtMs") ?: claimedStart
                                val inheritPayload = mapOf(
                                    "userId" to uid,
                                    "displayName" to safeName,
                                    "email" to safeEmail,
                                    "role" to role.name,
                                    "biometricEnabled" to false,
                                    "photoUrl" to photoUrl?.take(500),
                                    "accountStatus" to AccountStatus.TRIAL.name,
                                    "trialStartedAtMs" to claimedStart,
                                    "trialEndsAtMs" to claimedEnd,
                                    "trialDeviceHash" to deviceHash,
                                    "activatedByAdmin" to false,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                ).filterValues { it != null }
                                ref.set(inheritPayload).await()
                                deviceTrialReused = raceSnap.getString("firstUserId") != uid
                            } else {
                                throw batchErr
                            }
                        }
                    }
                }
            } else if (!existing.contains("accountStatus")) {
                // One-time migration for legacy profiles created before trial tracking
                val update = mapOf(
                    "role" to role.name,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to photoUrl?.take(500),
                    "accountStatus" to AccountStatus.TRIAL.name,
                    "trialStartedAtMs" to nowMs,
                    "trialEndsAtMs" to (nowMs + FREE_TRIAL_DURATION_MS),
                    "activatedByAdmin" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.update(update).await()
            } else {
                val update = mapOf(
                    "role" to role.name,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to photoUrl?.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.update(update).await()

                if (!isAdminUser) {
                    val existingStart = existing.getLong("trialStartedAtMs")
                    val existingEnd = existing.getLong("trialEndsAtMs")
                    if (existingStart != null && existingEnd != null) {
                        try {
                            val dtSnap = deviceTrialRef.get().await()
                            if (!dtSnap.exists()) {
                                deviceTrialRef.set(
                                    mapOf(
                                        "deviceHash" to deviceHash,
                                        "firstUserId" to uid,
                                        "trialStartedAtMs" to existingStart,
                                        "trialEndsAtMs" to existingEnd,
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            } else {
                                val firstUserId = dtSnap.getString("firstUserId")
                                val dtStart = dtSnap.getLong("trialStartedAtMs")
                                val dtEnd = dtSnap.getLong("trialEndsAtMs")
                                deviceTrialReused = firstUserId != null &&
                                    firstUserId != uid &&
                                    dtStart == existingStart &&
                                    dtEnd == existingEnd
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("FamilyGuardRepo", "Skipped deviceTrial backfill: ${e.message}")
                        }
                    }
                }
            }
            Result.success(deviceTrialReused)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBiometricPreference(enabled: Boolean): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "biometricEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Child Management ----

    suspend fun addChild(
        name: String,
        age: Int?,
        deviceModel: String,
        dailyLimitMinutes: Int,
        studySchedule: String,
        bedtimeSchedule: String,
        parentUnlockHash: String? = null
    ): Result<String> {
        var path = "users/children"
        return try {
            val uid = requireFamilyOwnerId()
            val safeName = name.trim().take(60)
            require(safeName.isNotBlank()) { "Indique o nome do filho." }
            val safeHash = parentUnlockHash?.takeIf { it.isNotBlank() }
            if (safeHash != null) {
                require(safeHash.length <= 160) { "Senha inválida." }
            }
            val battery = DeviceInfoHelper.getBatterySnapshot(context)
            val safeModel = deviceModel.trim().ifBlank { DeviceInfoHelper.getDeviceModel() }.take(80)
            val safeLimit = if (dailyLimitMinutes <= 0) 0 else dailyLimitMinutes.coerceIn(15, 1440)
            val ref = userDoc(uid).collection("children").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "name" to safeName,
                "age" to age?.coerceIn(1, 25),
                "deviceModel" to safeModel,
                "online" to DeviceInfoHelper.isOnline(context),
                "batteryPercent" to battery.percent,
                "charging" to battery.charging,
                "lastSyncMs" to System.currentTimeMillis(),
                "dailyScreenTimeMinutes" to 0,
                "dailyLimitMinutes" to safeLimit,
                "studySchedule" to studySchedule.trim().ifBlank { "15:00 - 18:00" }.take(60),
                "bedtimeSchedule" to bedtimeSchedule.trim().ifBlank { "21:30 - 07:00" }.take(60),
                "sharingNotifications" to true,
                "sharingLocation" to true,
                "sharingAppUsage" to true,
                "parentUnlockHash" to safeHash,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            logAuditEvent("ADD_CHILD", "Adicionou o perfil de $safeName", ref.id)
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateChildRules(
        childId: String,
        name: String,
        dailyLimitMinutes: Int,
        studySchedule: String,
        bedtimeSchedule: String,
        sharingNotifications: Boolean,
        sharingLocation: Boolean,
        sharingAppUsage: Boolean
    ): Result<Unit> {
        var path = "users/children/$childId"
        return try {
            val uid = requireFamilyOwnerId()
            val ref = userDoc(uid).collection("children").document(childId)
            path = ref.path
            val safeName = name.trim().take(60)
            require(safeName.isNotBlank()) { "Nome inválido." }
            ref.update(
                mapOf(
                    "name" to safeName,
                    "dailyLimitMinutes" to if (dailyLimitMinutes <= 0) 0 else dailyLimitMinutes.coerceIn(15, 1440),
                    "studySchedule" to studySchedule.trim().take(60),
                    "bedtimeSchedule" to bedtimeSchedule.trim().take(60),
                    "sharingNotifications" to sharingNotifications,
                    "sharingLocation" to sharingLocation,
                    "sharingAppUsage" to sharingAppUsage,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent("UPDATE_RULES", "Actualizou limites e permissões de $safeName", childId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateChildUnlockPassword(
        childId: String,
        childName: String,
        rawPassword: String
    ): Result<String> {
        var path = "users/children/$childId"
        return try {
            val uid = requireFamilyOwnerId()
            require(ChildLockHelper.isValidPassword(rawPassword)) {
                "A senha deve ter entre 4 e 24 caracteres."
            }
            val passwordHash = ChildLockHelper.hashPassword(rawPassword)
            val ref = userDoc(uid).collection("children").document(childId)
            path = ref.path
            ref.update(
                mapOf(
                    "parentUnlockHash" to passwordHash,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent("SET_CHILD_PASSWORD", "Definiu/alterou a senha de desbloqueio de $childName", childId)
            Result.success(passwordHash)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChild(
        childId: String,
        childName: String,
        linkedDeviceUid: String? = null
    ): Result<Unit> {
        var path = "users/children/$childId"
        return try {
            val uid = requireUserId()
            // 1. Delete matching pairing codes (filter client-side to avoid composite index requirement)
            try {
                val codesSnap = db.collection("pairingCodes")
                    .whereEqualTo("ownerId", uid)
                    .get()
                    .await()
                for (doc in codesSnap.documents) {
                    if (doc.getString("childId") == childId) {
                        doc.reference.delete().await()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("FamilyGuardRepo", "Pairing code cleanup skipped: ${e.message}")
            }

            // 2. Revoke linked device authorization immediately if paired
            if (!linkedDeviceUid.isNullOrBlank()) {
                try {
                    userDoc(uid).collection("linkedDevices").document(linkedDeviceUid).delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("FamilyGuardRepo", "Linked device cleanup skipped: ${e.message}")
                }
            }

            // 3. Delete child-scoped records (best-effort per collection)
            val childScopedCollections = listOf(
                "safeZones", "appUsage", "locationHistory",
                "sharedNotifications", "callLogs", "alerts", "aiInsights"
            )
            for (col in childScopedCollections) {
                try {
                    val snap = userDoc(uid).collection(col)
                        .whereEqualTo("childId", childId)
                        .get()
                        .await()
                    for (doc in snap.documents) {
                        doc.reference.delete().await()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("FamilyGuardRepo", "Cleanup of $col skipped: ${e.message}")
                }
            }

            // 4. Delete the child profile document itself
            val ref = userDoc(uid).collection("children").document(childId)
            path = ref.path
            ref.delete().await()

            // 5. Remove from local offline cache
            try {
                dao.deleteChildById(childId)
            } catch (_: Exception) {
            }

            logAuditEvent("REMOVE_CHILD", "Eliminou a conta/perfil de $childName e desvinculou os dados associados", childId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncChildDeviceStatus(
        childId: String,
        latitude: Double? = null,
        longitude: Double? = null,
        locationLabel: String? = null
    ): Result<Unit> {
        var path = "users/children/$childId"
        return try {
            val uid = requireFamilyOwnerId()
            val battery = DeviceInfoHelper.getBatterySnapshot(context)
            val online = DeviceInfoHelper.isOnline(context)
            val nowMs = System.currentTimeMillis()
            val ref = userDoc(uid).collection("children").document(childId)
            path = ref.path
            val updates = mutableMapOf<String, Any?>(
                "deviceModel" to DeviceInfoHelper.getDeviceModel().take(80),
                "online" to online,
                "batteryPercent" to battery.percent,
                "charging" to battery.charging,
                "lastSyncMs" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (latitude != null && longitude != null) {
                updates["lastLatitude"] = latitude
                updates["lastLongitude"] = longitude
                updates["lastLocationLabel"] = (locationLabel ?: "Localização GPS actualizada").take(120)
                updates["lastLocationTimeMs"] = nowMs
            }
            ref.update(updates.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Pairing Codes & Linked Devices ----

    private fun generateCode6(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { alphabet[secureRandom.nextInt(alphabet.length)] }.joinToString("")
    }

    suspend fun generatePairingCode(childId: String, childName: String, familyLabel: String): Result<PairingCode> {
        var path = "pairingCodes"
        return try {
            val uid = requireFamilyOwnerId()
            val code = generateCode6()
            val expiresAtMs = System.currentTimeMillis() + 15 * 60_000L // 15 minutes
            val ref = db.collection("pairingCodes").document(code)
            path = ref.path
            val payload = mapOf(
                "ownerId" to uid,
                "childId" to childId,
                "childName" to childName.trim().take(60),
                "familyLabel" to familyLabel.trim().ifBlank { "Família Guard" }.take(80),
                "expiresAtMs" to expiresAtMs,
                "used" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            logAuditEvent("CREATE_PAIRING", "Gerou código temporário para $childName", childId)
            Result.success(
                PairingCode(
                    id = code,
                    ownerId = uid,
                    childId = childId,
                    childName = childName,
                    familyLabel = familyLabel,
                    expiresAtMs = expiresAtMs,
                    used = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimPairingCode(rawCode: String): Result<PairingCode> {
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length != 6) {
            return Result.failure(IllegalArgumentException("Introduza um código válido de 6 caracteres."))
        }
        val path = "pairingCodes/$code"
        return try {
            val uid = requireUserId()
            val ref = db.collection("pairingCodes").document(code)
            val snap = ref.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Código de emparelhamento não encontrado."))
            }
            val pairing = snap.toObject(PairingCode::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Dados do código inválidos."))
            if (pairing.used) {
                return Result.failure(IllegalStateException("Este código já foi utilizado."))
            }
            if (pairing.expiresAtMs < System.currentTimeMillis()) {
                return Result.failure(IllegalStateException("Este código expirou. Peça um novo ao encarregado."))
            }
            ref.update(
                mapOf(
                    "used" to true,
                    "claimedByUid" to uid,
                    "childDeviceModel" to DeviceInfoHelper.getDeviceModel().take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // If same account (parent testing both modes on one device), also authorize linkedDevice doc
            if (pairing.ownerId == uid) {
                approveLinkedDevice(uid, pairing.childId, pairing.childName, pairing.id)
            }
            Result.success(pairing.copy(used = true, claimedByUid = uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveLinkedDevice(
        deviceUid: String,
        childId: String,
        childName: String,
        code: String
    ): Result<Unit> {
        var path = "users/linkedDevices/$deviceUid"
        return try {
            val uid = requireFamilyOwnerId()
            val ref = userDoc(uid).collection("linkedDevices").document(deviceUid)
            path = ref.path
            ref.set(
                mapOf(
                    "ownerId" to uid,
                    "deviceUid" to deviceUid,
                    "childId" to childId,
                    "childName" to childName.take(60),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            userDoc(uid).collection("children").document(childId).update(
                mapOf(
                    "linkedDeviceUid" to deviceUid,
                    "online" to true,
                    "lastSyncMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent("PAIR_DEVICE", "Vinculou dispositivo autorizado para $childName (código $code)", childId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeLinkedDevice(childId: String, deviceUid: String, childName: String): Result<Unit> {
        var path = "users/linkedDevices/$deviceUid"
        return try {
            val uid = requireUserId()
            userDoc(uid).collection("linkedDevices").document(deviceUid).delete().await()
            userDoc(uid).collection("children").document(childId).update(
                mapOf(
                    "linkedDeviceUid" to null,
                    "online" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent("REVOKE_DEVICE", "Removeu vínculo do dispositivo de $childName", childId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Notifications ----

    suspend fun recordSharedNotification(
        childId: String,
        appName: String,
        category: NotificationCategory,
        rawText: String,
        allowPreview: Boolean,
        targetOwnerUid: String? = null,
        direction: com.example.data.model.MessageDirection = com.example.data.model.MessageDirection.INCOMING
    ): Result<Unit> {
        val sanitized = SensitiveDataFilter.sanitizeNotification(rawText, includePreview = allowPreview)
        val nowMs = System.currentTimeMillis()
        val dedupId = "notif_${nowMs}_${UUID.randomUUID().toString().take(6)}"
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sessão necessária."))
        val ownerUid = targetOwnerUid?.takeIf { it.isNotBlank() } ?: sharedFamilyOwnerUid ?: uid
        val path = "users/$ownerUid/sharedNotifications/$dedupId"

        if (!DeviceInfoHelper.isOnline(context)) {
            val payload = JSONObject().apply {
                put("childId", childId)
                put("appName", appName)
                put("category", category.name)
                put("contentPreview", sanitized.safePreview)
                put("sensitiveFiltered", sanitized.wasFiltered)
                put("direction", direction.name)
                put("timestampMs", nowMs)
            }
            dao.enqueueSyncEvent(
                PendingSyncEntity(dedupId, "NOTIFICATION", payload.toString(), ownerUid, nowMs)
            )
            SyncWorker.enqueueImmediate(context)
            return Result.success(Unit)
        }

        return try {
            userDoc(ownerUid).collection("sharedNotifications").document(dedupId).set(
                mapOf(
                    "userId" to ownerUid,
                    "childId" to childId,
                    "appName" to appName.trim().take(60),
                    "category" to category.name,
                    "contentPreview" to sanitized.safePreview.take(240),
                    "sensitiveFiltered" to sanitized.wasFiltered,
                    "direction" to direction.name,
                    "timestampMs" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            val isPermanent = e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.INVALID_ARGUMENT
            if (!isPermanent) {
                val payload = JSONObject().apply {
                    put("childId", childId)
                    put("appName", appName)
                    put("category", category.name)
                    put("contentPreview", sanitized.safePreview)
                    put("sensitiveFiltered", sanitized.wasFiltered)
                    put("direction", direction.name)
                    put("timestampMs", nowMs)
                }
                dao.enqueueSyncEvent(
                    PendingSyncEntity(dedupId, "NOTIFICATION", payload.toString(), ownerUid, nowMs)
                )
                SyncWorker.enqueueImmediate(context)
                Result.success(Unit)
            } else {
                handleFirestoreError(e, OperationType.CREATE, path)
                Result.failure(e)
            }
        } catch (e: Exception) {
            val payload = JSONObject().apply {
                put("childId", childId)
                put("appName", appName)
                put("category", category.name)
                put("contentPreview", sanitized.safePreview)
                put("sensitiveFiltered", sanitized.wasFiltered)
                put("direction", direction.name)
                put("timestampMs", nowMs)
            }
            dao.enqueueSyncEvent(
                PendingSyncEntity(dedupId, "NOTIFICATION", payload.toString(), ownerUid, nowMs)
            )
            SyncWorker.enqueueImmediate(context)
            Result.success(Unit)
        }
    }

    // ---- Call Logs ----

    suspend fun recordCallLogs(
        childId: String,
        entries: List<LocalCallEntry>,
        targetOwnerUid: String? = null
    ): Result<Pair<Int, Long>> {
        if (entries.isEmpty()) return Result.success(0 to 0L)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sessão necessária."))
        val ownerUid = targetOwnerUid?.takeIf { it.isNotBlank() } ?: sharedFamilyOwnerUid ?: uid
        var uploaded = 0
        var maxTimestamp = 0L
        var lastPath = "users/$ownerUid/callLogs"
        var lastError: Exception? = null
        return try {
            for (entry in entries.sortedBy { it.timestampMs }) {
                val docId = CallLogHelper.buildCallDocId(entry)
                if (NotificationDedupStore.contains(context, ownerUid, childId, docId)) {
                    continue
                }
                val safeTs = entry.timestampMs.coerceAtLeast(1L)
                val ref = userDoc(ownerUid).collection("callLogs").document(docId)
                lastPath = ref.path
                val payload = mapOf(
                    "userId" to ownerUid,
                    "childId" to childId,
                    "phoneNumber" to entry.phoneNumber.take(40),
                    "contactName" to entry.contactName?.take(80),
                    "callType" to entry.callType.name,
                    "durationSeconds" to entry.durationSeconds.coerceIn(0, 86400),
                    "timestampMs" to safeTs,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                try {
                    ref.set(payload).await()
                    NotificationDedupStore.markSent(context, ownerUid, childId, docId)
                    uploaded++
                    if (safeTs > maxTimestamp) maxTimestamp = safeTs
                } catch (e: CancellationException) {
                    throw e
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.ALREADY_EXISTS ||
                        e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                    ) {
                        // Existing call log doc cannot be updated (`allow update: if false`).
                        NotificationDedupStore.markSent(context, ownerUid, childId, docId)
                    } else {
                        lastError = e
                        Log.w("FamilyGuardRepo", "Call log write skipped $docId: ${e.code}")
                    }
                } catch (e: Exception) {
                    lastError = e
                    Log.w("FamilyGuardRepo", "Call log write skipped $docId: ${e.message}")
                }
            }
            if (uploaded == 0 && lastError != null) {
                handleFirestoreError(lastError, OperationType.CREATE, lastPath)
                Result.failure(lastError)
            } else {
                Result.success(uploaded to maxTimestamp)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, lastPath)
            Result.failure(e)
        }
    }

    // ---- Safe Zones & Location ----

    suspend fun addSafeZone(
        childId: String,
        name: String,
        zoneType: ZoneType,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        alertOnEnter: Boolean,
        alertOnExit: Boolean
    ): Result<Unit> {
        var path = "users/safeZones"
        return try {
            val uid = requireFamilyOwnerId()
            val ref = userDoc(uid).collection("safeZones").document()
            path = ref.path
            val safeName = name.trim().take(60)
            require(safeName.isNotBlank()) { "Indique o nome da zona segura." }
            ref.set(
                mapOf(
                    "userId" to uid,
                    "childId" to childId,
                    "name" to safeName,
                    "zoneType" to zoneType.name,
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "radiusMeters" to radiusMeters.coerceIn(50, 10000),
                    "alertOnEnter" to alertOnEnter,
                    "alertOnExit" to alertOnExit,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent("CREATE_ZONE", "Criou zona segura \"$safeName\"", childId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSafeZone(zoneId: String, zoneName: String): Result<Unit> {
        var path = "users/safeZones/$zoneId"
        return try {
            val uid = requireFamilyOwnerId()
            val ref = userDoc(uid).collection("safeZones").document(zoneId)
            path = ref.path
            ref.delete().await()
            logAuditEvent("DELETE_ZONE", "Removeu zona segura \"$zoneName\"", null)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordLocationPoint(
        childId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double?,
        label: String,
        zoneEvent: String? = null,
        targetOwnerUid: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sessão necessária."))
        val ownerUid = targetOwnerUid?.takeIf { it.isNotBlank() } ?: sharedFamilyOwnerUid ?: uid
        val nowMs = System.currentTimeMillis()
        var path = "users/$ownerUid/locationHistory"
        return try {
            val ref = userDoc(ownerUid).collection("locationHistory").document()
            path = ref.path
            val payload = mapOf(
                "userId" to ownerUid,
                "childId" to childId,
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "accuracyMeters" to accuracyMeters,
                "label" to label.take(120),
                "zoneEvent" to zoneEvent?.take(60),
                "recordedAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            if (ownerUid == (sharedFamilyOwnerUid ?: uid)) {
                syncChildDeviceStatus(childId, latitude, longitude, label)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- App Usage ----

    suspend fun upsertAppUsageRule(
        appId: String?,
        childId: String,
        appName: String,
        category: AppCategory,
        minutesToday: Int,
        weeklyMinutes: Int,
        dailyLimitMinutes: Int,
        blockedDuringStudy: Boolean,
        blockedDuringRest: Boolean,
        newlyInstalled: Boolean = false
    ): Result<Unit> {
        var path = "users/appUsage"
        return try {
            val uid = requireFamilyOwnerId()
            val ref = if (appId.isNullOrBlank()) {
                userDoc(uid).collection("appUsage").document()
            } else {
                userDoc(uid).collection("appUsage").document(appId)
            }
            path = ref.path
            val safeName = appName.trim().take(80)
            require(safeName.isNotBlank()) { "Indique o nome da aplicação." }
            if (appId.isNullOrBlank()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "childId" to childId,
                        "appName" to safeName,
                        "category" to category.name,
                        "minutesToday" to minutesToday.coerceIn(0, 1440),
                        "weeklyMinutes" to weeklyMinutes.coerceIn(0, 10080),
                        "dailyLimitMinutes" to dailyLimitMinutes.coerceIn(0, 1440),
                        "blockedDuringStudy" to blockedDuringStudy,
                        "blockedDuringRest" to blockedDuringRest,
                        "newlyInstalled" to newlyInstalled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "appName" to safeName,
                        "category" to category.name,
                        "minutesToday" to minutesToday.coerceIn(0, 1440),
                        "weeklyMinutes" to weeklyMinutes.coerceIn(0, 10080),
                        "dailyLimitMinutes" to dailyLimitMinutes.coerceIn(0, 1440),
                        "blockedDuringStudy" to blockedDuringStudy,
                        "blockedDuringRest" to blockedDuringRest,
                        "newlyInstalled" to newlyInstalled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val limitAuditLabel = if (dailyLimitMinutes <= 0) "sem limite" else "${dailyLimitMinutes.coerceIn(1, 1440)} min/dia"
            logAuditEvent("UPDATE_APP_RULE", "Definiu regra para $safeName ($limitAuditLabel)", childId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // ---- Alerts & SOS ----

    suspend fun triggerSosAlert(
        childId: String,
        childName: String,
        latitude: Double?,
        longitude: Double?,
        targetOwnerUid: String? = null
    ): Result<Unit> {
        val battery = DeviceInfoHelper.getBatterySnapshot(context)
        return createAlert(
            childId = childId,
            childName = childName,
            alertType = AlertType.SOS,
            severity = AlertSeverity.CRITICAL,
            title = "EMERGÊNCIA SOS — $childName",
            message = "Pedido de emergência activado no Modo Filho. Bateria: ${battery.percent}%.",
            latitude = latitude,
            longitude = longitude,
            batteryPercent = battery.percent,
            targetOwnerUid = targetOwnerUid
        )
    }

    suspend fun createAlert(
        childId: String,
        childName: String,
        alertType: AlertType,
        severity: AlertSeverity,
        title: String,
        message: String,
        latitude: Double? = null,
        longitude: Double? = null,
        batteryPercent: Int? = null,
        targetOwnerUid: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sessão necessária."))
        val ownerUid = targetOwnerUid?.takeIf { it.isNotBlank() } ?: sharedFamilyOwnerUid ?: uid
        val nowMs = System.currentTimeMillis()
        val dedupId = "alert_${nowMs}_${UUID.randomUUID().toString().take(6)}"
        val path = "users/$ownerUid/alerts/$dedupId"

        if (!DeviceInfoHelper.isOnline(context)) {
            val payload = JSONObject().apply {
                put("childId", childId)
                put("childName", childName)
                put("alertType", alertType.name)
                put("severity", severity.name)
                put("title", title.take(120))
                put("message", message.take(500))
                put("createdAtMs", nowMs)
                if (batteryPercent != null) put("batteryPercent", batteryPercent)
                if (latitude != null) put("latitude", latitude)
                if (longitude != null) put("longitude", longitude)
            }
            dao.enqueueSyncEvent(PendingSyncEntity(dedupId, "ALERT", payload.toString(), ownerUid, nowMs))
            SyncWorker.enqueueImmediate(context)
            return Result.success(Unit)
        }

        return try {
            val data = mapOf(
                "userId" to ownerUid,
                "childId" to childId,
                "childName" to childName.take(60),
                "alertType" to alertType.name,
                "severity" to severity.name,
                "title" to title.take(120),
                "message" to message.take(500),
                "latitude" to latitude?.coerceIn(-90.0, 90.0),
                "longitude" to longitude?.coerceIn(-180.0, 180.0),
                "batteryPercent" to batteryPercent?.coerceIn(0, 100),
                "acknowledged" to false,
                "createdAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            userDoc(ownerUid).collection("alerts").document(dedupId).set(data).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeAlert(alertId: String): Result<Unit> {
        var path = "users/alerts/$alertId"
        return try {
            val uid = requireFamilyOwnerId()
            val ref = userDoc(uid).collection("alerts").document(alertId)
            path = ref.path
            ref.update(mapOf("acknowledged" to true)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAlertPreference(
        alertType: AlertType,
        enabled: Boolean,
        thresholdValue: Int
    ): Result<Unit> {
        var path = "users/alertSettings/${alertType.name}"
        return try {
            val uid = requireFamilyOwnerId()
            val ref = userDoc(uid).collection("alertSettings").document(alertType.name)
            path = ref.path
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "enabled" to enabled,
                        "thresholdValue" to thresholdValue.coerceIn(0, 1440),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "alertType" to alertType.name,
                        "enabled" to enabled,
                        "thresholdValue" to thresholdValue.coerceIn(0, 1440),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // ---- Guardians ----

    suspend fun addGuardian(displayName: String, email: String, roleLabel: String): Result<Unit> {
        var path = "users/guardians"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().take(80)
            val safeEmail = email.trim().take(160)
            require(safeName.isNotBlank() && safeEmail.contains("@")) {
                "Indique um nome e e-mail válido."
            }
            val ref = userDoc(uid).collection("guardians").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "roleLabel" to roleLabel.trim().ifBlank { "Encarregado" }.take(60),
                    "permissionsSummary" to "Contacto registado (gere um convite para dar acesso real)",
                    "status" to "REGISTERED",
                    "addedAtMs" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent("ADD_GUARDIAN", "Registou encarregado: $safeName", null)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun generateGuardianInvite(
        roleLabel: String,
        familyLabel: String,
        invitedEmail: String? = null
    ): Result<GuardianInvite> {
        var path = "guardianInvites"
        return try {
            val uid = requireUserId()
            val code = generateCode6()
            val expiresAtMs = System.currentTimeMillis() + 24 * 60 * 60_000L // 24 hours
            val safeFamily = familyLabel.trim().ifBlank { "Família Guard" }.take(80)
            val safeRole = roleLabel.trim().ifBlank { "Encarregado" }.take(60)
            val safeEmail = invitedEmail?.trim()?.takeIf { it.contains("@") }?.take(160)
            val ref = db.collection("guardianInvites").document(code)
            path = ref.path
            val payload = mapOf(
                "ownerId" to uid,
                "familyLabel" to safeFamily,
                "roleLabel" to safeRole,
                "invitedEmail" to safeEmail,
                "expiresAtMs" to expiresAtMs,
                "used" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            logAuditEvent("CREATE_GUARDIAN_INVITE", "Gerou convite de co-encarregado ($safeRole)", null)
            Result.success(
                GuardianInvite(
                    id = code,
                    ownerId = uid,
                    familyLabel = safeFamily,
                    roleLabel = safeRole,
                    invitedEmail = safeEmail,
                    expiresAtMs = expiresAtMs,
                    used = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeGuardianInvite(code: String): Result<Unit> {
        val path = "guardianInvites/$code"
        return try {
            requireUserId()
            db.collection("guardianInvites").document(code).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun claimAndJoinFamily(rawCode: String): Result<GuardianInvite> {
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length != 6) {
            return Result.failure(IllegalArgumentException("Introduza um código de convite válido de 6 caracteres."))
        }
        var path = "guardianInvites/$code"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Inicie sessão com Google primeiro.")
            val uid = user.uid
            val myName = user.displayName?.trim()?.takeIf { it.isNotBlank() } ?: "Encarregado"
            val myEmail = user.email?.trim()?.takeIf { it.contains("@") } ?: "$uid@google.local"

            val inviteRef = db.collection("guardianInvites").document(code)
            val snap = inviteRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Convite não encontrado. Verifique o código."))
            }
            val invite = snap.toObject(
                GuardianInvite::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Não foi possível ler o convite."))

            if (invite.ownerId == uid) {
                return Result.failure(IllegalArgumentException("Este convite foi criado pela sua própria conta."))
            }
            if (invite.used) {
                return Result.failure(IllegalStateException("Este convite já foi utilizado."))
            }
            if (invite.expiresAtMs < System.currentTimeMillis()) {
                return Result.failure(IllegalStateException("Este convite expirou. Peça um novo ao proprietário da família."))
            }

            // 1. Claim the single-use invite
            inviteRef.update(
                mapOf(
                    "used" to true,
                    "claimedByUid" to uid,
                    "claimedByName" to myName.take(80),
                    "claimedByEmail" to myEmail.take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 2. Activate own guardian membership under owner's family
            val memberRef = userDoc(invite.ownerId).collection("guardians").document(uid)
            path = memberRef.path
            memberRef.set(
                mapOf(
                    "userId" to invite.ownerId,
                    "displayName" to myName.take(80),
                    "email" to myEmail.take(160),
                    "roleLabel" to invite.roleLabel.ifBlank { "Encarregado" }.take(60),
                    "permissionsSummary" to "Acesso partilhado: alertas, localização, regras e relatórios",
                    "guardianUid" to uid,
                    "inviteCode" to code,
                    "status" to "ACTIVE",
                    "addedAtMs" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 3. Persist link on own user profile so the app automatically opens the shared family
            path = "users/$uid"
            userDoc(uid).update(
                mapOf(
                    "linkedFamilyOwnerUid" to invite.ownerId,
                    "linkedFamilyLabel" to invite.familyLabel.take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            sharedFamilyOwnerUid = invite.ownerId
            logAuditEvent("JOIN_GUARDIAN", "Aderiu à família como ${invite.roleLabel} ($myName)", null)

            Result.success(invite.copy(id = code, used = true, claimedByUid = uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveSharedFamily(ownerUid: String): Result<Unit> {
        var path = "users/$ownerUid/guardians"
        return try {
            val uid = requireUserId()
            // Remove own membership if still present (ignore permission/missing if already revoked)
            try {
                userDoc(ownerUid).collection("guardians").document(uid).delete().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Already revoked by owner
            }
            path = "users/$uid"
            userDoc(uid).update(
                mapOf(
                    "linkedFamilyOwnerUid" to null,
                    "linkedFamilyLabel" to null,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sharedFamilyOwnerUid = null
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeGuardian(guardianId: String, name: String): Result<Unit> {
        var path = "users/guardians/$guardianId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("guardians").document(guardianId)
            path = ref.path
            ref.delete().await()
            logAuditEvent("REMOVE_GUARDIAN", "Removeu encarregado e revogou acesso: $name", null)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- AI Insight Persistence ----

    suspend fun saveAiInsight(
        childId: String,
        reportType: String,
        summary: String,
        riskLevel: String,
        cyberbullyingNote: String?,
        recommendations: List<String>
    ): Result<Unit> {
        var path = "users/aiInsights"
        return try {
            val uid = requireFamilyOwnerId()
            val ref = userDoc(uid).collection("aiInsights").document()
            path = ref.path
            val data = mapOf(
                "userId" to uid,
                "childId" to childId,
                "reportType" to reportType,
                "summary" to summary.take(2000),
                "riskLevel" to riskLevel.take(16),
                "cyberbullyingNote" to cyberbullyingNote?.take(600),
                "recommendations" to recommendations.take(10),
                "generatedAtMs" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(data).await()
            logAuditEvent("AI_REPORT", "Gerou relatório do assistente parental ($reportType)", childId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- Transparent Audit Log ----

    suspend fun logAuditEvent(action: String, details: String, targetChildId: String?) {
        try {
            val user = auth.currentUser ?: return
            val actorUid = user.uid
            val ownerUid = sharedFamilyOwnerUid ?: actorUid
            val actorName = user.displayName?.takeIf { it.isNotBlank() } ?: "Encarregado"
            val ref = userDoc(ownerUid).collection("auditLogs").document()
            val payload = mapOf(
                "userId" to ownerUid,
                "actorUid" to actorUid,
                "actorName" to actorName.take(80),
                "action" to action.take(80),
                "details" to details.take(400),
                "targetChildId" to targetChildId,
                "timestampMs" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FamilyGuardRepo", "Audit log write skipped: ${e.message}")
        }
    }

    // ---- Account & Data Deletion ----

    sealed interface AccountDeletionOutcome {
        data object Completed : AccountDeletionOutcome
        data object DataDeletedReauthRequired : AccountDeletionOutcome
    }

    suspend fun deleteAllFamilyData(): Result<AccountDeletionOutcome> {
        return try {
            val currentUser = auth.currentUser
                ?: return Result.failure(IllegalStateException("Inicie sessão novamente antes de eliminar a conta."))
            val uid = currentUser.uid
            val subCollections = listOf(
                "children", "linkedDevices", "sharedNotifications", "callLogs", "safeZones",
                "locationHistory", "appUsage", "alerts", "alertSettings",
                "auditLogs", "aiInsights", "guardians"
            )
            // If this account is linked as a co-guardian, attempt to detach cleanly first.
            val profileSnap = try {
                userDoc(uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val linkedOwnerUid = profileSnap?.getString("linkedFamilyOwnerUid")
            if (!linkedOwnerUid.isNullOrBlank()) {
                try {
                    userDoc(linkedOwnerUid).collection("guardians").document(uid).delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("FamilyGuardRepo", "Co-guardian detach skipped: ${e.message}")
                }
            }
            // Note: deviceTrials/{deviceHash} and billingOrders are intentionally preserved
            // for 5-day trial anti-abuse protection and payment audit compliance.
            for (col in subCollections) {
                try {
                    val snap = userDoc(uid).collection(col).get().await()
                    for (doc in snap.documents) {
                        try {
                            doc.reference.delete().await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: FirebaseFirestoreException) {
                            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                Log.w("FamilyGuardRepo", "Skip restricted delete on $col/${doc.id}")
                            } else {
                                throw e
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        Log.w("FamilyGuardRepo", "Skip restricted collection $col during account deletion")
                    } else {
                        throw e
                    }
                }
            }
            userDoc(uid).delete().await()
            dao.clearChildren()
            dao.clearAuditLogs()

            return try {
                currentUser.delete().await()
                Result.success(AccountDeletionOutcome.Completed)
            } catch (e: CancellationException) {
                throw e
            } catch (_: FirebaseAuthRecentLoginRequiredException) {
                Result.success(AccountDeletionOutcome.DataDeletedReauthRequired)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }
}
