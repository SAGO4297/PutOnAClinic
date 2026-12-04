package com.putonaclinic.app.data

import android.content.Context
import android.provider.ContactsContract
import com.putonaclinic.app.domain.PhoneNumbers

data class PhoneContact(val name: String, val phone: String)

/** Reads the doctor's phone contacts (needs READ_CONTACTS) and de-duplicates them by normalised number. */
class ContactsImporter(private val context: Context) {

    fun readContacts(defaultCountryCode: String): List<PhoneContact> {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        val result = LinkedHashMap<String, PhoneContact>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY + " COLLATE NOCASE ASC",
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(projection[0])
            val numberIdx = cursor.getColumnIndex(projection[1])
            while (cursor.moveToNext()) {
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                val raw = if (numberIdx >= 0) cursor.getString(numberIdx).orEmpty() else ""
                val phone = PhoneNumbers.normalize(raw, defaultCountryCode) ?: continue
                if (!result.containsKey(phone)) {
                    result[phone] = PhoneContact(name.ifBlank { phone }, phone)
                }
            }
        }
        return result.values.toList()
    }
}
