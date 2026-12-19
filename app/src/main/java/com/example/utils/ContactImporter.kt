package com.example.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/** A contact read from the device address book (name + normalized phone). */
data class DeviceContact(
    val name: String,
    val phone: String,
    val phoneKey: String
)

/**
 * Local-only address book importer. Reads the device contacts with
 * [ContactsContract.CommonDataKinds.Phone], normalizes Iraqi numbers to E.164
 * and removes duplicates; nothing is sent anywhere.
 */
object ContactImporter {

    /** Normalizes raw (name, phone) pairs: trims, normalizes phone, dedupes by phone key. */
    fun normalizeContacts(raw: List<Pair<String, String>>): List<DeviceContact> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<DeviceContact>()
        for ((rawName, rawPhone) in raw) {
            val name = rawName.trim()
            val phone = rawPhone.trim()
            if (name.isEmpty() || phone.isEmpty()) continue
            val stored = PhoneUtils.toStoredPhone(phone)
            val key = PhoneUtils.toE164(phone)
            if (key.isEmpty() || stored.isEmpty()) continue
            if (!seen.add(key)) continue
            result.add(DeviceContact(name = name, phone = stored, phoneKey = key))
        }
        return result.sortedBy { it.name.lowercase() }
    }

    /** Removes contacts whose phone already exists in the app (by digits key). */
    fun filterNewContacts(
        contacts: List<DeviceContact>,
        existingPhones: Set<String>
    ): List<DeviceContact> {
        val existingKeys = existingPhones
            .map { PhoneUtils.toE164(it) }
            .filter { it.isNotEmpty() }
            .toSet()
        return contacts.filter { it.phoneKey !in existingKeys }
    }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    /** Reads all phone contacts from the address book. Empty list when denied/empty. */
    fun readContacts(context: Context): List<DeviceContact> {
        if (!hasPermission(context)) return emptyList()
        val raw = mutableListOf<Pair<String, String>>()
        return try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val number = cursor.getString(numberIdx) ?: continue
                    raw.add(name to number)
                }
            }
            normalizeContacts(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }
}
