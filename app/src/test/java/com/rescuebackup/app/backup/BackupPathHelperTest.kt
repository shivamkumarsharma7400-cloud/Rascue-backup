package com.rescuebackup.app.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupPathHelperTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, monthOneBased: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(year, monthOneBased - 1, day, hour, minute, 0)
        }.timeInMillis
    }

    @Test
    fun formatBackupFileName_usesExpectedPattern() {
        val ts = utcMillis(2025, 3, 7, 9, 5)
        assertEquals("RescueBackup_2025-03-07_0905.zip", BackupPathHelper.formatBackupFileName(ts, utc))
    }

    @Test
    fun sanitizeFileName_removesIllegalCharsAndTrailingDots() {
        assertEquals("photo_1_2_.jpg", BackupPathHelper.sanitizeFileName("photo:1*2?.jpg"))
        assertEquals("hello", BackupPathHelper.sanitizeFileName("  hello...  "))
        assertEquals("name.jpg", BackupPathHelper.sanitizeFileName("folder/sub\\name.jpg"))
        assertEquals("_CON.jpg", BackupPathHelper.sanitizeFileName("CON.jpg"))
        assertEquals("fallback.jpg", BackupPathHelper.sanitizeFileName("   ", "fallback.jpg"))
        assertEquals("fallback.jpg", BackupPathHelper.sanitizeFileName("..", "fallback.jpg"))
    }

    @Test
    fun buildMediaZipPath_organizesByYearAndMonth() {
        val used = mutableSetOf<String>()
        val jan = utcMillis(2024, 1, 15)
        val feb = utcMillis(2024, 2, 20)

        assertEquals(
            "Photos/2024/01-January/IMG_001.jpg",
            BackupPathHelper.buildMediaZipPath("Photos", "Camera", jan, "IMG_001.jpg", used, "jpg", utc)
        )
        assertEquals(
            "Photos/2024/02-February/IMG_002.jpg",
            BackupPathHelper.buildMediaZipPath("Photos", "Camera", feb, "IMG_002.jpg", used, "jpg", utc)
        )
        assertEquals(
            "Videos/2024/02-February/VID_001.mp4",
            BackupPathHelper.buildMediaZipPath("Videos", "Camera", feb, "VID_001.mp4", used, "mp4", utc)
        )
    }

    @Test
    fun buildMediaZipPath_separatesScreenshotsAndUndated() {
        val used = mutableSetOf<String>()
        val date = utcMillis(2025, 6, 1)

        assertEquals(
            "Photos/Screenshots/Screenshot_1.png",
            BackupPathHelper.buildMediaZipPath("Photos", "Screenshots", date, "Screenshot_1.png", used, "jpg", utc)
        )
        assertEquals(
            "Photos/Undated/old.jpg",
            BackupPathHelper.buildMediaZipPath("Photos", "Camera", null, "old.jpg", used, "jpg", utc)
        )
        assertEquals(
            "Photos/Undated/epoch.jpg",
            BackupPathHelper.buildMediaZipPath("Photos", "Camera", 0L, "epoch.jpg", used, "jpg", utc)
        )
    }

    @Test
    fun buildMediaZipPath_renamesDuplicatesIncrementally() {
        val used = mutableSetOf<String>()
        val date = utcMillis(2024, 8, 10)

        val first = BackupPathHelper.buildMediaZipPath("Photos", "Camera", date, "IMG.jpg", used, "jpg", utc)
        val second = BackupPathHelper.buildMediaZipPath("Photos", "Camera", date, "IMG.jpg", used, "jpg", utc)
        val third = BackupPathHelper.buildMediaZipPath("Photos", "Camera", date, "img.JPG", used, "jpg", utc)

        assertEquals("Photos/2024/08-August/IMG.jpg", first)
        assertEquals("Photos/2024/08-August/IMG_1.jpg", second)
        assertEquals("Photos/2024/08-August/img_2.JPG", third)
    }

    @Test
    fun escapeCsvField_handlesCommasQuotesAndNewlines() {
        assertEquals("Simple", BackupPathHelper.escapeCsvField("Simple"))
        assertEquals("\"Doe, John\"", BackupPathHelper.escapeCsvField("Doe, John"))
        assertEquals("\"Say \"\"Hi\"\"\"", BackupPathHelper.escapeCsvField("Say \"Hi\""))
        assertEquals("\"Line1\nLine2\"", BackupPathHelper.escapeCsvField("Line1\nLine2"))
    }

    @Test
    fun buildContactsCsv_includesUtf8BomAndEscapedValues() {
        val contacts = listOf(
            ContactRecord(
                displayName = "राहुल, शर्मा",
                phones = listOf("+91 98765 43210", "+91 99999 00000"),
                emails = listOf("rahul@example.com"),
                organization = "Acme \"Labs\""
            )
        )
        val csv = BackupPathHelper.buildContactsCsv(contacts)
        assertTrue(csv.startsWith("\uFEFFName,Phone Numbers,Emails,Organization\r\n"))
        assertTrue(csv.contains("\"राहुल, शर्मा\""))
        assertTrue(csv.contains("+91 98765 43210; +91 99999 00000"))
        assertTrue(csv.contains("\"Acme \"\"Labs\"\"\""))
    }

    @Test
    fun buildContactsReadableText_handlesEmptyContacts() {
        val text = BackupPathHelper.buildContactsReadableText(emptyList())
        assertTrue(text.contains("Total contacts: 0"))
        assertTrue(text.contains("No contacts were found"))
    }

    @Test
    fun buildBackupInfoText_includesMetadataAndSkippedFiles() {
        val info = BackupPathHelper.buildBackupInfoText(
            createdAtMillis = utcMillis(2025, 11, 20, 14, 30),
            deviceManufacturer = "Google",
            deviceModel = "Pixel 8",
            androidVersion = "15",
            sdkInt = 35,
            appVersion = "1.0.0",
            contactsCount = 312,
            photosCount = 1204,
            videosCount = 5,
            totalMediaBytes = 2L * 1024L * 1024L * 1024L,
            isEncrypted = true,
            skippedFiles = listOf(SkippedFile("Photos/2024/01-January/bad.jpg", "Read error")),
            timeZone = utc
        )
        assertTrue(info.contains("2025-11-20 14:30:00 UTC"))
        assertTrue(info.contains("Google Pixel 8"))
        assertTrue(info.contains("Android Version:  15 (API 35)"))
        assertTrue(info.contains("Yes (AES-256)"))
        assertTrue(info.contains("Contacts saved:   312"))
        assertTrue(info.contains("Photos saved:     1204"))
        assertTrue(info.contains("Videos saved:     5"))
        assertTrue(info.contains("Skipped files:    1"))
        assertTrue(info.contains("Photos/2024/01-January/bad.jpg (Read error)"))
    }

    @Test
    fun buildBackupInfoText_omitsSkippedSectionWhenEmpty() {
        val info = BackupPathHelper.buildBackupInfoText(
            createdAtMillis = utcMillis(2025, 1, 1),
            deviceManufacturer = "Samsung",
            deviceModel = "S24",
            androidVersion = "14",
            sdkInt = 34,
            appVersion = "1.0.0",
            contactsCount = 0,
            photosCount = 0,
            videosCount = 0,
            totalMediaBytes = 0L,
            isEncrypted = false,
            skippedFiles = emptyList(),
            timeZone = utc
        )
        assertTrue(info.contains("Encrypted (AES):  No"))
        assertTrue(info.contains("Skipped files:    0"))
        assertFalse(info.contains("SKIPPED FILES\n"))
    }

    @Test
    fun formatBytesAndDuration_workAsExpected() {
        assertEquals("0 B", BackupPathHelper.formatBytes(0L))
        assertEquals("1.5 KB", BackupPathHelper.formatBytes(1536L))
        assertEquals("2.0 MB", BackupPathHelper.formatBytes(2L * 1024L * 1024L))
        assertEquals("1.00 GB", BackupPathHelper.formatBytes(1024L * 1024L * 1024L))

        assertEquals("45s", BackupPathHelper.formatDuration(45_000L))
        assertEquals("2m 05s", BackupPathHelper.formatDuration(125_000L))
        assertEquals("1h 02m 03s", BackupPathHelper.formatDuration(3_723_000L))
    }

    @Test
    fun hasValidZipFooter_detectsValidAndTruncatedZip() {
        val validZip = File.createTempFile("valid_test", ".zip")
        val truncatedZip = File.createTempFile("truncated_test", ".zip")
        try {
            ZipOutputStream(FileOutputStream(validZip)).use { zos ->
                zos.putNextEntry(ZipEntry("hello.txt"))
                zos.write("hello world".toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            assertTrue(BackupPathHelper.hasValidZipFooter(validZip))

            // Truncate the last 10 bytes to simulate an incomplete USB write
            val bytes = validZip.readBytes()
            truncatedZip.writeBytes(bytes.copyOf(bytes.size - 10))
            assertFalse(BackupPathHelper.hasValidZipFooter(truncatedZip))

            // Empty file must fail
            truncatedZip.writeBytes(ByteArray(0))
            assertFalse(BackupPathHelper.hasValidZipFooter(truncatedZip))
        } finally {
            validZip.delete()
            truncatedZip.delete()
        }
    }
}
