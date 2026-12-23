package com.example.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat

data class ContactItem(
    val id: String,
    val name: String,
    val phoneNumber: String,
    val email: String? = null
)

class ContactsHelper(private val context: Context) {

    private val tag = "ContactsHelper"

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun searchContacts(query: String, limit: Int = 10): List<ContactItem> {
        if (!hasContactsPermission()) {
            Log.w(tag, "READ_CONTACTS permission not granted")
            return emptyList()
        }

        val contactsList = mutableListOf<ContactItem>()
        val seenIds = mutableSetOf<String>()

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        val selection = if (query.isNotBlank()) {
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} LIKE ? OR ${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
        } else null

        val selectionArgs = if (query.isNotBlank()) {
            arrayOf("%$query%", "%$query%")
        } else null

        val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"

        try {
            val cursor = context.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )

            cursor?.use {
                val idIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (it.moveToNext() && contactsList.size < limit) {
                    val id = if (idIndex >= 0) it.getString(idIndex) else ""
                    val name = if (nameIndex >= 0) it.getString(nameIndex) ?: "Unknown" else "Unknown"
                    val number = if (numberIndex >= 0) it.getString(numberIndex) ?: "" else ""

                    if (id.isNotBlank() && !seenIds.contains(id + number)) {
                        seenIds.add(id + number)
                        contactsList.add(
                            ContactItem(
                                id = id,
                                name = name,
                                phoneNumber = number
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(tag, "Error searching contacts: ${e.message}")
        }

        return contactsList
    }

    fun hasCallPhonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openDialer(phoneNumber: String): Boolean {
        return try {
            val sanitized = phoneNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
            val intent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$sanitized")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(tag, "Error opening dialer: ${e.message}")
            false
        }
    }

    fun placeCall(phoneNumber: String): Pair<Boolean, String> {
        val sanitized = phoneNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (sanitized.isBlank()) return Pair(false, "Invalid phone number")
        return if (hasCallPhonePermission()) {
            try {
                val callIntent = Intent(Intent.ACTION_CALL).apply {
                    data = Uri.parse("tel:$sanitized")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(callIntent)
                Pair(true, "Placed direct call to $sanitized")
            } catch (e: SecurityException) {
                Log.w(tag, "CALL_PHONE denied at runtime, falling back to dialer: ${e.message}")
                val dialed = openDialer(sanitized)
                Pair(dialed, if (dialed) "Opened dialer for $sanitized (grant Phone permission for instant calling)" else "Failed to dial $sanitized")
            } catch (e: Exception) {
                Log.e(tag, "Direct call failed, falling back to dialer: ${e.message}")
                val dialed = openDialer(sanitized)
                Pair(dialed, if (dialed) "Opened dialer for $sanitized" else "Failed to call $sanitized")
            }
        } else {
            val dialed = openDialer(sanitized)
            Pair(dialed, if (dialed) "Opened dialer for $sanitized (grant Phone permission for auto-calling)" else "Failed to open dialer")
        }
    }
}
