package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "family_guard_prefs")

data class LocalPrefsState(
    val selectedRole: String = "PARENT",
    val darkThemeEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = true,
    val pairedParentUid: String? = null,
    val pairedChildId: String? = null,
    val pairedChildName: String? = null,
    val lastActiveChildId: String? = null,
    val allowAiAnalysis: Boolean = false,
    val cachedChildUnlockHash: String? = null,
    val lastSyncedCallTimestampMs: Long = 0L,
    val lastNotifiedAlertMs: Long = 0L,
    val autoLocationSyncEnabled: Boolean = true,
    val pendingBillingIdempotencyKey: String? = null,
    val pendingBillingProvider: String? = null,
    val pendingBillingPhone: String? = null,
    val pendingBillingPlanId: String? = null,
    val pendingBillingOrderId: String? = null,
    val pendingBillingCreatedAtMs: Long = 0L,
    val readThreadWatermarks: Map<String, Long> = emptyMap(),
    val mutedNotificationApps: Set<String> = emptySet()
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val SELECTED_ROLE = stringPreferencesKey("selected_role")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val PAIRED_PARENT_UID = stringPreferencesKey("paired_parent_uid")
        val PAIRED_CHILD_ID = stringPreferencesKey("paired_child_id")
        val PAIRED_CHILD_NAME = stringPreferencesKey("paired_child_name")
        val LAST_ACTIVE_CHILD_ID = stringPreferencesKey("last_active_child_id")
        val ALLOW_AI_ANALYSIS = booleanPreferencesKey("allow_ai_analysis")
        val CACHED_CHILD_UNLOCK_HASH = stringPreferencesKey("cached_child_unlock_hash")
        val LAST_SYNCED_CALL_TS = longPreferencesKey("last_synced_call_ts")
        val LAST_NOTIFIED_ALERT_MS = longPreferencesKey("last_notified_alert_ms")
        val AUTO_LOCATION_SYNC = booleanPreferencesKey("auto_location_sync")
        val PENDING_BILLING_IDEMPOTENCY_KEY = stringPreferencesKey("pending_billing_idempotency_key")
        val PENDING_BILLING_PROVIDER = stringPreferencesKey("pending_billing_provider")
        val PENDING_BILLING_PHONE = stringPreferencesKey("pending_billing_phone")
        val PENDING_BILLING_PLAN_ID = stringPreferencesKey("pending_billing_plan_id")
        val PENDING_BILLING_ORDER_ID = stringPreferencesKey("pending_billing_order_id")
        val PENDING_BILLING_CREATED_AT_MS = longPreferencesKey("pending_billing_created_at_ms")
        val READ_THREAD_WATERMARKS_JSON = stringPreferencesKey("read_thread_watermarks_json")
        val MUTED_NOTIFICATION_APPS_JSON = stringPreferencesKey("muted_notification_apps_json")
    }

    val prefsFlow: Flow<LocalPrefsState> = context.dataStore.data.map { prefs ->
        LocalPrefsState(
            selectedRole = prefs[Keys.SELECTED_ROLE] ?: "PARENT",
            darkThemeEnabled = prefs[Keys.DARK_THEME] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: true,
            pairedParentUid = prefs[Keys.PAIRED_PARENT_UID],
            pairedChildId = prefs[Keys.PAIRED_CHILD_ID],
            pairedChildName = prefs[Keys.PAIRED_CHILD_NAME],
            lastActiveChildId = prefs[Keys.LAST_ACTIVE_CHILD_ID],
            allowAiAnalysis = prefs[Keys.ALLOW_AI_ANALYSIS] ?: false,
            cachedChildUnlockHash = prefs[Keys.CACHED_CHILD_UNLOCK_HASH],
            lastSyncedCallTimestampMs = prefs[Keys.LAST_SYNCED_CALL_TS] ?: 0L,
            lastNotifiedAlertMs = prefs[Keys.LAST_NOTIFIED_ALERT_MS] ?: 0L,
            autoLocationSyncEnabled = prefs[Keys.AUTO_LOCATION_SYNC] ?: true,
            pendingBillingIdempotencyKey = prefs[Keys.PENDING_BILLING_IDEMPOTENCY_KEY],
            pendingBillingProvider = prefs[Keys.PENDING_BILLING_PROVIDER],
            pendingBillingPhone = prefs[Keys.PENDING_BILLING_PHONE],
            pendingBillingPlanId = prefs[Keys.PENDING_BILLING_PLAN_ID],
            pendingBillingOrderId = prefs[Keys.PENDING_BILLING_ORDER_ID],
            pendingBillingCreatedAtMs = prefs[Keys.PENDING_BILLING_CREATED_AT_MS] ?: 0L,
            readThreadWatermarks = parseWatermarksJson(prefs[Keys.READ_THREAD_WATERMARKS_JSON]),
            mutedNotificationApps = parseMutedAppsJson(prefs[Keys.MUTED_NOTIFICATION_APPS_JSON])
        )
    }

    suspend fun setSelectedRole(role: String) {
        context.dataStore.edit { it[Keys.SELECTED_ROLE] = role }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setLastActiveChildId(childId: String?) {
        context.dataStore.edit {
            if (childId.isNullOrBlank()) it.remove(Keys.LAST_ACTIVE_CHILD_ID)
            else it[Keys.LAST_ACTIVE_CHILD_ID] = childId
        }
    }

    suspend fun setPairedLink(parentUid: String, childId: String, childName: String) {
        context.dataStore.edit {
            it[Keys.PAIRED_PARENT_UID] = parentUid
            it[Keys.PAIRED_CHILD_ID] = childId
            it[Keys.PAIRED_CHILD_NAME] = childName
        }
    }

    suspend fun setCachedChildUnlockHash(hash: String?) {
        context.dataStore.edit {
            if (hash.isNullOrBlank()) it.remove(Keys.CACHED_CHILD_UNLOCK_HASH)
            else it[Keys.CACHED_CHILD_UNLOCK_HASH] = hash
        }
    }

    suspend fun setLastSyncedCallTimestampMs(timestampMs: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNCED_CALL_TS] = timestampMs }
    }

    suspend fun setLastNotifiedAlertMs(timestampMs: Long) {
        context.dataStore.edit { it[Keys.LAST_NOTIFIED_ALERT_MS] = timestampMs }
    }

    suspend fun setAutoLocationSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_LOCATION_SYNC] = enabled }
    }

    suspend fun clearPairedLink() {
        context.dataStore.edit {
            it.remove(Keys.PAIRED_PARENT_UID)
            it.remove(Keys.PAIRED_CHILD_ID)
            it.remove(Keys.PAIRED_CHILD_NAME)
            it.remove(Keys.CACHED_CHILD_UNLOCK_HASH)
            it.remove(Keys.LAST_SYNCED_CALL_TS)
        }
    }

    suspend fun setAllowAiAnalysis(allowed: Boolean) {
        context.dataStore.edit { it[Keys.ALLOW_AI_ANALYSIS] = allowed }
    }

    /**
     * Persists and reuses the same UUID idempotency key for a pending billing attempt
     * (prevents duplicate charges across retries, rotations, or process restarts).
     */
    suspend fun getOrCreateBillingIdempotencyKey(
        provider: String,
        phoneDigits: String,
        planId: String = "individual_200mzn_30d"
    ): String {
        var resolvedKey = ""
        context.dataStore.edit { prefs ->
            val existingKey = prefs[Keys.PENDING_BILLING_IDEMPOTENCY_KEY]
            val existingProvider = prefs[Keys.PENDING_BILLING_PROVIDER]
            val existingPhone = prefs[Keys.PENDING_BILLING_PHONE]
            val existingPlan = prefs[Keys.PENDING_BILLING_PLAN_ID]
            val hasPendingOrder = !prefs[Keys.PENDING_BILLING_ORDER_ID].isNullOrBlank()
            if (!existingKey.isNullOrBlank() &&
                (hasPendingOrder || (existingProvider == provider && existingPhone == phoneDigits && existingPlan == planId))
            ) {
                resolvedKey = existingKey
            } else {
                val fresh = UUID.randomUUID().toString()
                prefs[Keys.PENDING_BILLING_IDEMPOTENCY_KEY] = fresh
                prefs[Keys.PENDING_BILLING_PROVIDER] = provider
                prefs[Keys.PENDING_BILLING_PHONE] = phoneDigits
                prefs[Keys.PENDING_BILLING_PLAN_ID] = planId
                prefs.remove(Keys.PENDING_BILLING_ORDER_ID)
                prefs[Keys.PENDING_BILLING_CREATED_AT_MS] = System.currentTimeMillis()
                resolvedKey = fresh
            }
        }
        return resolvedKey
    }

    suspend fun setPendingBillingOrderId(orderId: String) {
        context.dataStore.edit {
            it[Keys.PENDING_BILLING_ORDER_ID] = orderId
        }
    }

    suspend fun clearPendingBillingAttempt() {
        context.dataStore.edit {
            it.remove(Keys.PENDING_BILLING_IDEMPOTENCY_KEY)
            it.remove(Keys.PENDING_BILLING_PROVIDER)
            it.remove(Keys.PENDING_BILLING_PHONE)
            it.remove(Keys.PENDING_BILLING_PLAN_ID)
            it.remove(Keys.PENDING_BILLING_ORDER_ID)
            it.remove(Keys.PENDING_BILLING_CREATED_AT_MS)
        }
    }

    suspend fun markThreadsRead(updates: Map<String, Long>) {
        if (updates.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parseWatermarksJson(prefs[Keys.READ_THREAD_WATERMARKS_JSON]).toMutableMap()
            var changed = false
            for ((key, ts) in updates) {
                if (key.isBlank() || ts <= 0L) continue
                val existing = current[key] ?: 0L
                if (ts > existing) {
                    current[key] = ts
                    changed = true
                }
            }
            if (!changed) return@edit
            val bounded = if (current.size > MAX_READ_WATERMARKS) {
                current.entries
                    .sortedByDescending { it.value }
                    .take(MAX_READ_WATERMARKS)
                    .associate { it.key to it.value }
            } else {
                current
            }
            val json = JSONObject()
            for ((k, v) in bounded) json.put(k, v)
            prefs[Keys.READ_THREAD_WATERMARKS_JSON] = json.toString()
        }
    }

    suspend fun setMutedNotificationApp(appName: String, muted: Boolean) {
        val normalized = appName.trim().lowercase()
        if (normalized.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = parseMutedAppsJson(prefs[Keys.MUTED_NOTIFICATION_APPS_JSON]).toMutableSet()
            val changed = if (muted) current.add(normalized) else current.remove(normalized)
            if (!changed) return@edit
            val arr = JSONArray()
            current.sorted().forEach { arr.put(it) }
            prefs[Keys.MUTED_NOTIFICATION_APPS_JSON] = arr.toString()
        }
    }

    suspend fun setMutedNotificationApps(mutedApps: Set<String>) {
        val normalized = mutedApps.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSortedSet()
        context.dataStore.edit { prefs ->
            val arr = JSONArray()
            normalized.forEach { arr.put(it) }
            prefs[Keys.MUTED_NOTIFICATION_APPS_JSON] = arr.toString()
        }
    }

    private fun parseMutedAppsJson(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return try {
            val arr = JSONArray(raw)
            val result = linkedSetOf<String>()
            for (i in 0 until arr.length()) {
                val value = arr.optString(i).trim().lowercase()
                if (value.isNotBlank()) result.add(value)
            }
            result
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun parseWatermarksJson(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val result = HashMap<String, Long>(obj.length())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optLong(key, 0L)
                if (key.isNotBlank() && value > 0L) {
                    result[key] = value
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    companion object {
        private const val MAX_READ_WATERMARKS = 500
    }
}
