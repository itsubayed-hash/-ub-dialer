package app.ubdialer.system

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.content.ContextCompat
import app.ubdialer.core.NumberUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ContactNumber(val number: String, val normalized: String?)

data class ContactItem(
    val contactId: Long,
    val lookupKey: String,
    val name: String,
    val photoUri: String?,
    val starred: Boolean,
    val numbers: List<ContactNumber>
) {
    val initial: Char
        get() = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: '#'
}

/** Reads and edits the phone's own contacts. Nothing is copied into UB Dialer's database. */
class ContactsRepository(private val context: Context) {

    private val resolver get() = context.contentResolver

    fun hasReadPermission(): Boolean = granted(Manifest.permission.READ_CONTACTS)
    fun hasWritePermission(): Boolean = granted(Manifest.permission.WRITE_CONTACTS)

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    fun observe(): Flow<List<ContactItem>> = callbackFlow<Unit> {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
        } catch (_: SecurityException) {
            // Without permission there is nothing to watch yet; the screen refreshes after it is granted.
        }
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate().map { loadAll() }

    suspend fun loadAll(): List<ContactItem> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()
        val projection = arrayOf(
            Phone.CONTACT_ID, Phone.LOOKUP_KEY, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER,
            Phone.NORMALIZED_NUMBER, Phone.PHOTO_THUMBNAIL_URI, Phone.STARRED
        )
        val names = LinkedHashMap<Long, ContactItem>()
        val numbers = HashMap<Long, MutableList<ContactNumber>>()
        try {
            resolver.query(
                Phone.CONTENT_URI, projection, null, null,
                "${Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val number = c.getString(3) ?: continue
                    val normalized = c.getString(4)
                    if (!names.containsKey(id)) {
                        names[id] = ContactItem(
                            contactId = id,
                            lookupKey = c.getString(1) ?: "",
                            name = c.getString(2)?.takeIf { it.isNotBlank() } ?: number,
                            photoUri = c.getString(5),
                            starred = c.getInt(6) == 1,
                            numbers = emptyList()
                        )
                    }
                    val list = numbers.getOrPut(id) { mutableListOf() }
                    val key = NumberUtils.clean(normalized ?: number)
                    if (list.none { NumberUtils.clean(it.normalized ?: it.number) == key }) {
                        list.add(ContactNumber(number, normalized))
                    }
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }
        names.values.map { it.copy(numbers = numbers[it.contactId].orEmpty()) }
    }

    /** Name the phone's own contacts have for [number], or null. */
    fun lookupName(number: String): String? {
        if (!hasReadPermission()) return null
        val dial = NumberUtils.cleanDialString(number)
        if (dial.isEmpty()) return null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(dial))
        return try {
            resolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun setStarred(contactId: Long, starred: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            val values = ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0) }
            val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
            resolver.update(uri, values, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    suspend fun delete(lookupKey: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, lookupKey)
            resolver.delete(uri, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        fun addIntent(number: String?, name: String? = null): Intent =
            Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).apply {
                number?.let { putExtra(ContactsContract.Intents.Insert.PHONE, it) }
                name?.let { putExtra(ContactsContract.Intents.Insert.NAME, it) }
            }

        fun editIntent(contactId: Long, lookupKey: String): Intent =
            Intent(Intent.ACTION_EDIT).apply {
                setDataAndType(
                    ContactsContract.Contacts.getLookupUri(contactId, lookupKey),
                    ContactsContract.Contacts.CONTENT_ITEM_TYPE
                )
                putExtra("finishActivityOnSaveCompleted", true)
            }

        fun smsIntent(number: String): Intent =
            Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
    }
}
