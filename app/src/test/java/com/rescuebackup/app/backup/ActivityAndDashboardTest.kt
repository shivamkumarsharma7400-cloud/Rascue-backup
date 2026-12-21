package com.rescuebackup.app.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ActivityAndDashboardTest {

    @Test
    fun offlineDashboardGenerator_escapesScriptBreakingCharsAndIncludesSections() {
        val report = ActivityReportBundle(
            generatedAtMillis = 1_700_000_000_000L,
            usageAccessGranted = true,
            deviceSpecs = mapOf("Model" to "Pixel 8", "RAM Total" to "8.00 GB"),
            screenTime7Days = listOf(AppUsageEntry("YouTube", "com.google.android.youtube", 3_600_000L)),
            screenTime30Days = emptyList(),
            dataUsage = DataUsageReport(30, true, 1024L, 512L, 2048L, 256L, "OK"),
            installedApps = listOf(InstalledAppEntry("Rescue", "com.rescuebackup.app", "1.0.0", false, 0L)),
            unavailableNotes = listOf("IMEI restricted")
        )
        val js = OfflineDashboardGenerator.buildDashboardDataJs(
            createdAtMillis = 1_700_000_000_000L,
            backupModeLabel = "ZIP",
            deviceLabel = "Google Pixel 8",
            androidVersion = "15 (API 35)",
            contacts = listOf(ContactRecord("Rahul", listOf("+919999900000"), emptyList(), "Acme")),
            media = listOf(DashboardMediaRef("Photos/2025/01-January/a.jpg", "a.jpg", "Photos/2025/01-January", 1234L, false)),
            chats = listOf(DashboardChatPayload("Amit", 1, listOf(WhatsAppMessage("21/12/26", "10:00", "Amit", "</script>hi")))),
            activityReport = report,
            skippedFiles = emptyList(),
            timeZone = TimeZone.getTimeZone("UTC")
        )
        assertTrue(js.startsWith("window.RESCUE_DATA = {"))
        assertFalse(js.contains("</script>")) // Must escape '<' to \u003C
        assertTrue(js.contains("\\u003C/script>"))
        assertTrue(js.contains("com.google.android.youtube"))
        assertTrue(js.contains("Photos/2025/01-January/a.jpg"))

        val html = OfflineDashboardGenerator.buildDashboardHtml()
        assertTrue(html.contains("dashboard_data.js"))
        assertTrue(html.contains("openViewer"))
        assertTrue(html.contains("id=\"lock\""))
        assertFalse(html.contains("__JSD__"))
        assertFalse(html.contains("https://")) // 100% offline, no external CDNs!
    }

    @Test
    fun activityReportFormatters_produceExpectedOutput() {
        val csv = ActivityReportCollector.formatInstalledAppsCsv(
            listOf(InstalledAppEntry("My, App", "com.example.app", "2.1", false, 0L)),
            TimeZone.getTimeZone("UTC")
        )
        assertTrue(csv.startsWith("\uFEFFApp Name,Package Name,Version,Type,Installed Date\r\n"))
        assertTrue(csv.contains("\"My, App\""))
        assertTrue(csv.contains(",User,"))

        val duText = ActivityReportCollector.formatDataUsageText(
            DataUsageReport(30, true, 1024L * 1024L, 512L * 1024L, 2L * 1024L * 1024L, 0L, "OK")
        )
        assertTrue(duText.contains("Wi-Fi Total:"))
        assertTrue(duText.contains("Mobile Total:"))
    }
}
