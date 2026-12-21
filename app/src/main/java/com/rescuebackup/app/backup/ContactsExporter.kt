package com.rescuebackup.app.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import java.io.OutputStream

object ContactsExporter {

    private const val BUFFER_SIZE = 32 * 1024

    fun countContacts(context: Context): Int {
        return try {
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID),
                null,
                null,
                null
            )?.use { it.count } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Streams all contacts' vCard representations directly into [outputStream]
     * using [ContactsContract.Contacts.CONTENT_VCARD_URI] + lookup keys, so photos,
     * multiple numbers, emails, and groups are preserved as far as the system allows.
     */
    fun exportVCardStream(
        context: Context,
        outputStream: OutputStream,
        isCancelled: () -> Boolean,
        onContactProcessed: (done: Int, total: Int) -> Unit,
        onBytesWritten: (Long) -> Unit,
        onSkipped: (SkippedFile) -> Unit
    ): Int {
        val resolver: ContentResolver = context.contentResolver
        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
        )

        val lookupEntries = mutableListOf<Pair<String, String>>()
        try {
            resolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val lookupCol = cursor.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)
                val nameCol = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                while (cursor.moveToNext()) {
                    if (isCancelled()) return 0
                    val key = if (lookupCol >= 0) cursor.getString(lookupCol) else null
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                    if (!key.isNullOrBlank()) {
                        lookupEntries.add(key to name)
                    }
                }
            }
        } catch (e: Exception) {
            onSkipped(SkippedFile("Contacts/contacts.vcf", "Query failed: ${e.message ?: "error"}"))
            return 0
        }

        val total = lookupEntries.size
        if (total == 0) {
            onContactProcessed(0, 0)
            return 0
        }

        val buffer = ByteArray(BUFFER_SIZE)
        var savedCount = 0

        for ((index, entry) in lookupEntries.withIndex()) {
            if (isCancelled()) return savedCount
            val (lookupKey, displayName) = entry
            val vcardUri = Uri.withAppendedPath(
                ContactsContract.Contacts.CONTENT_VCARD_URI,
                Uri.encode(lookupKey)
            )
            try {
                resolver.openAssetFileDescriptor(vcardUri, "r")?.use { afd ->
                    afd.createInputStream().use { input ->
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            if (isCancelled()) return savedCount
                            outputStream.write(buffer, 0, read)
                            onBytesWritten(read.toLong())
                        }
                        outputStream.write('\n'.code)
                        onBytesWritten(1L)
                        savedCount++
                    }
                } ?: onSkipped(
                    SkippedFile(
                        "Contacts/${displayName.ifBlank { lookupKey }}",
                        "Could not open vCard stream"
                    )
                )
            } catch (e: Exception) {
                onSkipped(
                    SkippedFile(
                        "Contacts/${displayName.ifBlank { lookupKey }}",
                        e.message ?: "Unreadable contact"
                    )
                )
            }
            onContactProcessed(index + 1, total)
        }

        return savedCount
    }

    /**
     * Queries structured contact data (name, phones, emails, organization) from
     * [ContactsContract] for generating contacts.csv and contacts_readable.txt.
     */
    fun loadContactRecords(context: Context): List<ContactRecord> {
        val resolver = context.contentResolver
        val idToName = LinkedHashMap<Long, String>()
        val idToPhones = HashMap<Long, LinkedHashSet<String>>()
        val idToEmails = HashMap<Long, LinkedHashSet<String>>()
        val idToOrg = HashMap<Long, String>()

        // 1. All contacts (so contacts with only a name are also included)
        try {
            resolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
                ),
                null,
                null,
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val nameCol = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                    idToName[id] = name
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }

        if (idToName.isEmpty()) return emptyList()

        // 2. Phone numbers
        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val number = if (numCol >= 0) cursor.getString(numCol)?.trim() else null
                    if (!number.isNullOrEmpty() && idToName.containsKey(id)) {
                        idToPhones.getOrPut(id) { LinkedHashSet() }.add(number)
                    }
                }
            }
        } catch (_: Exception) {
            // Keep going with what we have
        }

        // 3. Emails
        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Email.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Email.ADDRESS
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
                val addrCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val email = if (addrCol >= 0) cursor.getString(addrCol)?.trim() else null
                    if (!email.isNullOrEmpty() && idToName.containsKey(id)) {
                        idToEmails.getOrPut(id) { LinkedHashSet() }.add(email)
                    }
                }
            }
        } catch (_: Exception) {
            // Keep going
        }

        // 4. Organization
        try {
            resolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Organization.COMPANY,
                    ContactsContract.CommonDataKinds.Organization.TITLE
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val compCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Organization.COMPANY)
                val titleCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Organization.TITLE)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    if (!idToName.containsKey(id) || idToOrg.containsKey(id)) continue
                    val company = if (compCol >= 0) cursor.getString(compCol)?.trim().orEmpty() else ""
                    val title = if (titleCol >= 0) cursor.getString(titleCol)?.trim().orEmpty() else ""
                    val org = listOf(company, title).filter { it.isNotEmpty() }.joinToString(" - ")
                    if (org.isNotEmpty()) {
                        idToOrg[id] = org
                    }
                }
            }
        } catch (_: Exception) {
            // Keep going
        }

        return idToName.entries.map { (id, name) ->
            ContactRecord(
                displayName = name,
                phones = idToPhones[id]?.toList().orEmpty(),
                emails = idToEmails[id]?.toList().orEmpty(),
                organization = idToOrg[id].orEmpty()
            )
        }
    }
}
