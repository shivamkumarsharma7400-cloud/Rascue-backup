package com.rescuebackup.app.backup

import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object BackupPathHelper {

    private val MONTH_NAMES = arrayOf(
        "01-January",
        "02-February",
        "03-March",
        "04-April",
        "05-May",
        "06-June",
        "07-July",
        "08-August",
        "09-September",
        "10-October",
        "11-November",
        "12-December"
    )

    // Illegal characters in Windows paths & ZIP entry names (plus control chars)
    private val ILLEGAL_CHARS_REGEX = Regex("[<>:\"/\\\\|?*\\x00-\\x1F]")

    private val RESERVED_WINDOWS_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    // Minimum plausible media date (Jan 1, 1990 UTC) to avoid epoch-0 or bogus dates
    private const val MIN_VALID_DATE_MILLIS = 631_152_000_000L

    fun formatBackupFileName(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).apply {
            this.timeZone = timeZone
        }
        return "RescueBackup_${formatter.format(Date(epochMillis))}.zip"
    }

    fun sanitizeFileName(rawName: String?, fallbackName: String = "file"): String {
        val trimmed = rawName?.trim().orEmpty()
        if (trimmed.isEmpty()) return fallbackName

        // Strip any directory prefix that might appear in weird MediaStore rows
        val baseOnly = trimmed.substringAfterLast('/').substringAfterLast('\\')
        var cleaned = ILLEGAL_CHARS_REGEX.replace(baseOnly, "_")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Windows does not allow trailing dots or spaces
        cleaned = cleaned.trimEnd('.', ' ')
        if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") {
            return fallbackName
        }

        // Guard against Windows reserved device names (e.g., CON.jpg, NUL)
        val dotIndex = cleaned.lastIndexOf('.')
        val stem = if (dotIndex > 0) cleaned.substring(0, dotIndex) else cleaned
        val ext = if (dotIndex > 0) cleaned.substring(dotIndex) else ""
        if (stem.uppercase(Locale.US) in RESERVED_WINDOWS_NAMES) {
            cleaned = "_$stem$ext"
        }

        return cleaned
    }

    fun buildMediaZipPath(
        rootFolder: String,
        bucketName: String?,
        dateTakenMillis: Long?,
        originalName: String?,
        usedPaths: MutableSet<String>,
        fallbackExtension: String = "",
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val safeRoot = rootFolder.trim('/')
        val subfolder = resolveMediaSubfolder(bucketName, dateTakenMillis, timeZone)
        val fallback = if (fallbackExtension.isNotBlank()) "file.$fallbackExtension" else "file"
        val sanitized = sanitizeFileName(originalName, fallback)

        val candidate = "$safeRoot/$subfolder/$sanitized"
        if (usedPaths.add(candidate.lowercase(Locale.US))) {
            return candidate
        }

        val dotIndex = sanitized.lastIndexOf('.')
        val stem = if (dotIndex > 0) sanitized.substring(0, dotIndex) else sanitized
        val ext = if (dotIndex > 0) sanitized.substring(dotIndex) else ""

        var counter = 1
        while (true) {
            val next = "$safeRoot/$subfolder/${stem}_$counter$ext"
            if (usedPaths.add(next.lowercase(Locale.US))) {
                return next
            }
            counter++
        }
    }

    fun resolveMediaSubfolder(
        bucketName: String?,
        dateTakenMillis: Long?,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (!bucketName.isNullOrBlank() &&
            bucketName.trim().equals("Screenshots", ignoreCase = true)
        ) {
            return "Screenshots"
        }

        if (dateTakenMillis == null || dateTakenMillis < MIN_VALID_DATE_MILLIS) {
            return "Undated"
        }

        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = dateTakenMillis
        }
        val year = calendar.get(Calendar.YEAR)
        val monthIndex = calendar.get(Calendar.MONTH).coerceIn(0, 11)
        return "$year/${MONTH_NAMES[monthIndex]}"
    }

    fun escapeCsvField(value: String): String {
        val needsQuoting = value.contains(',') ||
            value.contains('"') ||
            value.contains('\n') ||
            value.contains('\r')
        return if (needsQuoting) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    fun buildContactsCsv(contacts: List<ContactRecord>): String {
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel opens Hindi / Unicode names cleanly
        sb.append('\uFEFF')
        sb.append("Name,Phone Numbers,Emails,Organization\r\n")
        for (c in contacts) {
            val name = escapeCsvField(c.displayName)
            val phones = escapeCsvField(c.phones.joinToString("; "))
            val emails = escapeCsvField(c.emails.joinToString("; "))
            val org = escapeCsvField(c.organization)
            sb.append("$name,$phones,$emails,$org\r\n")
        }
        return sb.toString()
    }

    fun buildContactsReadableText(contacts: List<ContactRecord>): String {
        val sb = StringBuilder()
        sb.append("RESCUE BACKUP - CONTACTS LIST\n")
        sb.append("Total contacts: ${contacts.size}\n")
        sb.append("========================================\n\n")
        if (contacts.isEmpty()) {
            sb.append("No contacts were found on this device.\n")
            return sb.toString()
        }
        for (c in contacts) {
            val name = c.displayName.ifBlank { "(No Name)" }
            sb.append(name).append('\n')
            if (c.phones.isNotEmpty()) {
                sb.append("  Phone: ").append(c.phones.joinToString(", ")).append('\n')
            }
            if (c.emails.isNotEmpty()) {
                sb.append("  Email: ").append(c.emails.joinToString(", ")).append('\n')
            }
            if (c.organization.isNotBlank()) {
                sb.append("  Org:   ").append(c.organization).append('\n')
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    fun buildBackupInfoText(
        createdAtMillis: Long,
        deviceManufacturer: String,
        deviceModel: String,
        androidVersion: String,
        sdkInt: Int,
        appVersion: String,
        contactsCount: Int,
        photosCount: Int,
        videosCount: Int,
        totalMediaBytes: Long,
        isEncrypted: Boolean,
        skippedFiles: List<SkippedFile>,
        timeZone: TimeZone = TimeZone.getDefault(),
        whatsappChatsCount: Int = 0,
        backupModeLabel: String = "ZIP"
    ): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).apply {
            this.timeZone = timeZone
        }
        val sb = StringBuilder()
        sb.append("RESCUE BACKUP - SUMMARY\n")
        sb.append("========================================\n")
        sb.append("Created:          ${formatter.format(Date(createdAtMillis))}\n")
        sb.append("Mode:             $backupModeLabel\n")
        sb.append("Device:           $deviceManufacturer $deviceModel\n")
        sb.append("Android Version:  $androidVersion (API $sdkInt)\n")
        sb.append("App Version:      $appVersion\n")
        sb.append("Encrypted (AES):  ${if (isEncrypted) "Yes (AES-256)" else "No"}\n")
        sb.append("----------------------------------------\n")
        sb.append("Contacts saved:   $contactsCount\n")
        sb.append("WhatsApp chats:   $whatsappChatsCount\n")
        sb.append("Photos saved:     $photosCount\n")
        sb.append("Videos saved:     $videosCount\n")
        sb.append("Total media size: ${formatBytes(totalMediaBytes)}\n")
        sb.append("Skipped files:    ${skippedFiles.size}\n")
        if (skippedFiles.isNotEmpty()) {
            sb.append("\nSKIPPED FILES\n")
            sb.append("----------------------------------------\n")
            for (item in skippedFiles) {
                sb.append("- ${item.relativePath} (${item.reason})\n")
            }
        }
        return sb.toString()
    }

    fun buildRestoreReadmeText(): String {
        return """
            RESCUE BACKUP - HOW TO RESTORE (ENGLISH)
            ========================================
            1. Keep a copy of this ZIP file on a laptop, computer, or USB pendrive.
            2. Extract (unzip) this file:
               - Windows: Right-click the ZIP file -> Extract All.
               - Mac: Double-click the ZIP file.
               - Android: Open in your Files app and tap Extract.
               - If password protected (AES-256): use 7-Zip or WinRAR on a computer.
            3. Restore Contacts:
               - Copy Contacts/contacts.vcf to your new phone and open it.
               - Choose Contacts / Import to restore all saved numbers and emails.
               - Contacts/contacts.csv opens in Excel (UTF-8 with BOM for Hindi/Unicode).
               - Contacts/contacts_readable.txt is a plain list you can read anywhere.
            4. Restore Photos & Videos:
               - Copy the Photos/ folder (and Videos/ if present) into your phone's
                 Pictures or DCIM folder. Your gallery app will detect them automatically.
            5. Check backup_info.txt for backup date, device details, counts, and any skipped files.

            ========================================
            RESCUE BACKUP - डेटा वापस कैसे लाएँ (हिंदी)
            ========================================
            1. इस ZIP फ़ाइल की एक कॉपी लैपटॉप, कंप्यूटर या USB पेनड्राइव में सुरक्षित रखें।
            2. ZIP फ़ाइल को Extract (अनज़िप) करें:
               - Windows: ZIP पर राइट-क्लिक करें -> Extract All.
               - Mac: फ़ाइल पर डबल-क्लिक करें।
               - Android: Files ऐप में खोलें और Extract दबाएँ।
               - अगर पासवर्ड लगा है (AES-256), तो कंप्यूटर पर 7-Zip या WinRAR का उपयोग करें।
            3. संपर्क (Contacts) वापस लाएँ:
               - Contacts/contacts.vcf को नए फ़ोन पर कॉपी करके खोलें।
               - Contacts / Import चुनें ताकि सभी नंबर और ईमेल वापस आ जाएँ।
               - Contacts/contacts.csv को Excel में खोला जा सकता है।
               - Contacts/contacts_readable.txt किसी भी फ़ोन या कंप्यूटर पर पढ़ी जा सकती है।
            4. फ़ोटो और वीडियो वापस लाएँ:
               - Photos/ फ़ोल्डर (और अगर Videos/ हो तो वह भी) नए फ़ोन के Pictures या DCIM
                 फ़ोल्डर में कॉपी करें। गैलरी ऐप उन्हें अपने आप दिखा देगा।
            5. तारीख, फ़ोन की जानकारी, कुल संख्या और छोड़ी गई फ़ाइलों की सूची के लिए backup_info.txt देखें।
        """.trimIndent() + "\n"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(millis: Long): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> String.format(Locale.US, "%dh %02dm %02ds", hours, minutes, seconds)
            minutes > 0L -> String.format(Locale.US, "%dm %02ds", minutes, seconds)
            else -> String.format(Locale.US, "%ds", seconds)
        }
    }

    /**
     * Checks the tail of [file] for a valid ZIP End of Central Directory (EOCD) record
     * (`PK\x05\x06`) with proper bounds. Prevents reporting a truncated/corrupted ZIP as complete.
     */
    fun hasValidZipFooter(file: File): Boolean {
        if (!file.exists() || !file.isFile) return false
        val length = file.length()
        if (length < 22L) return false

        val tailSize = minOf(length, 65_557L).toInt()
        val tail = ByteArray(tailSize)
        return try {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(length - tailSize)
                raf.readFully(tail)
            }
            for (i in (tailSize - 22) downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4B.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    val commentLen = (tail[i + 20].toInt() and 0xFF) or
                        ((tail[i + 21].toInt() and 0xFF) shl 8)
                    if (i + 22 + commentLen == tailSize) {
                        return true
                    }
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }
}
