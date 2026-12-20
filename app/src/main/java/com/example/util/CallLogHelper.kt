package com.example.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import com.example.data.model.CallLogType

data class LocalCallEntry(
    val phoneNumber: String,
    val contactName: String?,
    val callType: CallLogType,
    val durationSeconds: Int,
    val timestampMs: Long
)

object CallLogHelper {

    fun hasCallLogPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED

    fun buildCallDocId(entry: LocalCallEntry): String {
        val safeTs = entry.timestampMs.coerceAtLeast(1L)
        val phoneHash = (entry.phoneNumber.hashCode().toLong() and 0xffffffffL).toString(16)
        return "call_${safeTs}_$phoneHash"
    }

    fun readRecentCallLogs(context: Context, limit: Int = 150): List<LocalCallEntry> {
        if (!hasCallLogPermission(context)) return emptyList()
        val results = mutableListOf<LocalCallEntry>()
        val projection = arrayOf(
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DURATION,
            CallLog.Calls.DATE
        )
        return try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val numberIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val durationIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)

                while (cursor.moveToNext() && results.size < limit) {
                    val number = if (numberIdx >= 0) cursor.getString(numberIdx).orEmpty().trim() else ""
                    val contactName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotBlank() } else null
                    val rawType = if (typeIdx >= 0) cursor.getInt(typeIdx) else 0
                    val duration = if (durationIdx >= 0) cursor.getInt(durationIdx).coerceIn(0, 86400) else 0
                    val dateMs = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L

                    val mappedType = when (rawType) {
                        CallLog.Calls.INCOMING_TYPE -> CallLogType.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallLogType.OUTGOING
                        CallLog.Calls.MISSED_TYPE -> CallLogType.MISSED
                        CallLog.Calls.REJECTED_TYPE -> CallLogType.REJECTED
                        else -> CallLogType.OTHER
                    }

                    results.add(
                        LocalCallEntry(
                            phoneNumber = number.ifBlank { "Número privado" }.take(40),
                            contactName = contactName?.take(80),
                            callType = mappedType,
                            durationSeconds = duration,
                            timestampMs = dateMs
                        )
                    )
                }
            }
            results
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun formatCallDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val secs = safe % 60
        return when {
            hours > 0 -> "${hours}h ${minutes.toString().padStart(2, '0')}m"
            minutes > 0 -> "${minutes}m ${secs.toString().padStart(2, '0')}s"
            else -> "${secs}s"
        }
    }
}
