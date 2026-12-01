package app.ubdialer.system

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

enum class CallKind { INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED, VOICEMAIL, OTHER }

data class CallRecord(
    val id: Long,
    val number: String,
    val kind: CallKind,
    val date: Long,
    val durationSec: Long,
    val cachedName: String?,
    val unread: Boolean
)

/** Reads Android's real call log. Records are never copied or uploaded. */
class CallLogRepository(private val context: Context) {

    private val resolver get() = context.contentResolver

    fun hasReadPermission() = granted(Manifest.permission.READ_CALL_LOG)
    fun hasWritePermission() = granted(Manifest.permission.WRITE_CALL_LOG)

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    fun observe(limit: Int = 500): Flow<List<CallRecord>> = callbackFlow<Unit> {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
        } catch (_: SecurityException) {
            // Refreshes once the permission has been granted.
        }
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate().map { load(limit) }

    suspend fun load(limit: Int): List<CallRecord> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()
        val projection = arrayOf(
            CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE,
            CallLog.Calls.DURATION, CallLog.Calls.CACHED_NAME, CallLog.Calls.IS_READ
        )
        val args = Bundle().apply {
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${CallLog.Calls.DATE} DESC")
        }
        val out = ArrayList<CallRecord>()
        try {
            resolver.query(CallLog.Calls.CONTENT_URI, projection, args, null)?.use { c ->
                while (c.moveToNext()) {
                    out.add(
                        CallRecord(
                            id = c.getLong(0),
                            number = c.getString(1).orEmpty(),
                            kind = kindOf(c.getInt(2)),
                            date = c.getLong(3),
                            durationSec = c.getLong(4),
                            cachedName = c.getString(5)?.takeIf { it.isNotBlank() },
                            unread = c.getInt(6) == 0
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }
        out
    }

    suspend fun delete(id: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID} = ?", arrayOf(id.toString())) > 0
        } catch (_: Exception) {
            false
        }
    }

    suspend fun clearAll(): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.delete(CallLog.Calls.CONTENT_URI, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Marks missed calls as seen. Best effort. */
    suspend fun markMissedRead() = withContext(Dispatchers.IO) {
        try {
            val values = ContentValues().apply {
                put(CallLog.Calls.IS_READ, 1)
                put(CallLog.Calls.NEW, 0)
            }
            resolver.update(
                CallLog.Calls.CONTENT_URI, values,
                "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.IS_READ} = 0",
                arrayOf(CallLog.Calls.MISSED_TYPE.toString())
            )
        } catch (_: Exception) {
            0
        }
    }

    private fun kindOf(type: Int) = when (type) {
        CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> CallKind.INCOMING
        CallLog.Calls.OUTGOING_TYPE -> CallKind.OUTGOING
        CallLog.Calls.MISSED_TYPE -> CallKind.MISSED
        CallLog.Calls.REJECTED_TYPE -> CallKind.REJECTED
        CallLog.Calls.BLOCKED_TYPE -> CallKind.BLOCKED
        CallLog.Calls.VOICEMAIL_TYPE -> CallKind.VOICEMAIL
        else -> CallKind.OTHER
    }
}
