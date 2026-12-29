package com.example.data.local

import android.content.Context
import org.json.JSONArray

/**
 * Bounded, persisted cache of notification dedupKeys already written to Firestore (or confirmed
 * permanently rejected). Prevents NotificationListener backfill and MessagingStyle takeLast(50)
 * updates from re-enqueuing existing Firestore document IDs where `allow update: if false`
 * would return PERMISSION_DENIED and stall the offline sync queue.
 */
object NotificationDedupStore {

    private const val PREFS_NAME = "family_guard_notif_dedup"
    private const val KEY_SENT_LIST = "sent_keys_json"
    private const val MAX_KEYS = 4000

    private val lock = Any()
    private var loaded = false
    private val cache = LinkedHashSet<String>()

    private fun composeKey(parentUid: String, childId: String, dedupKey: String): String =
        "$parentUid|$childId|$dedupKey"

    private fun ensureLoadedLocked(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SENT_LIST, null)
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i)
                    if (value.isNotBlank()) cache.add(value)
                }
            } catch (_: Exception) {
                cache.clear()
            }
        }
        loaded = true
    }

    private fun persistLocked(context: Context) {
        while (cache.size > MAX_KEYS) {
            val iterator = cache.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            } else {
                break
            }
        }
        val arr = JSONArray()
        for (item in cache) arr.put(item)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SENT_LIST, arr.toString())
            .apply()
    }

    fun contains(context: Context, parentUid: String, childId: String, dedupKey: String): Boolean {
        val fullKey = composeKey(parentUid, childId, dedupKey)
        synchronized(lock) {
            ensureLoadedLocked(context)
            return cache.contains(fullKey)
        }
    }

    fun markSent(context: Context, parentUid: String, childId: String, dedupKey: String) {
        val fullKey = composeKey(parentUid, childId, dedupKey)
        synchronized(lock) {
            ensureLoadedLocked(context)
            if (cache.contains(fullKey)) return
            cache.add(fullKey)
            persistLocked(context)
        }
    }
}
