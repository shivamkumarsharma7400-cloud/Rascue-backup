package com.rescuebackup.app.backup

import java.util.Locale

data class WhatsAppMessage(
    val date: String,
    val time: String,
    val sender: String,
    val message: String
)

data class WhatsAppChatSummary(
    val chatName: String,
    val rawFileName: String,
    val messageCount: Int,
    val firstDate: String,
    val lastDate: String
)

object WhatsAppChatParser {

    // Android: "21/12/2026, 2:15 pm - Sender: Message" or "12/21/26, 14:15 - System message"
    private val ANDROID_LINE_REGEX = Regex(
        """^(\d{1,2}[/\-.]\d{1,2}[/\-.]\d{2,4}),?\s+(\d{1,2}:\d{2}(?::\d{2})?(?:\s*[apAP]\.?[mM]\.?)?)\s*[-–]\s*(.*)$"""
    )

    // iOS: "[21/12/26, 2:15:30 PM] Sender: Message"
    private val IOS_LINE_REGEX = Regex(
        """^\[(\d{1,2}[/\-.]\d{1,2}[/\-.]\d{2,4}),?\s+(\d{1,2}:\d{2}(?::\d{2})?(?:\s*[apAP]\.?[mM]\.?)?)\]\s*(.*)$"""
    )

    fun isAllowedChatFileName(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return false
        return fileName.trim().lowercase(Locale.US).endsWith(".txt")
    }

    fun cleanChatName(rawFileName: String): String {
        val base = rawFileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .removeSuffix(".txt")
            .removeSuffix(".TXT")
            .replace(Regex("""^WhatsApp Chat with\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
        return BackupPathHelper.sanitizeFileName(base, "WhatsApp_Chat")
    }

    fun parseMessages(rawText: String): List<WhatsAppMessage> {
        val normalized = rawText.removePrefix("\uFEFF")
        val messages = mutableListOf<WhatsAppMessage>()
        val lines = normalized.lineSequence()

        var currentDate = ""
        var currentTime = ""
        var currentSender = ""
        val currentBody = StringBuilder()

        fun flushCurrent() {
            if (currentDate.isNotEmpty() || currentBody.isNotEmpty()) {
                messages.add(
                    WhatsAppMessage(
                        date = currentDate,
                        time = currentTime,
                        sender = currentSender,
                        message = currentBody.toString()
                    )
                )
            }
        }

        for (rawLine in lines) {
            val line = rawLine.trimEnd('\r').replace("\u200E", "").replace("\u200F", "")
            val match = ANDROID_LINE_REGEX.matchEntire(line) ?: IOS_LINE_REGEX.matchEntire(line)
            if (match != null) {
                flushCurrent()
                currentDate = match.groupValues[1].trim()
                currentTime = match.groupValues[2].trim()
                val rest = match.groupValues[3]
                val colonIndex = rest.indexOf(": ")
                if (colonIndex > 0) {
                    currentSender = rest.substring(0, colonIndex).trim()
                    currentBody.clear()
                    currentBody.append(rest.substring(colonIndex + 2))
                } else {
                    currentSender = "SYSTEM"
                    currentBody.clear()
                    currentBody.append(rest.trim())
                }
            } else {
                if (currentBody.isNotEmpty()) {
                    currentBody.append('\n')
                }
                currentBody.append(line)
            }
        }
        flushCurrent()
        return messages
    }

    fun buildChatCsv(messages: List<WhatsAppMessage>): String {
        val sb = StringBuilder()
        // UTF-8 BOM so Excel opens Hindi / Unicode chats properly
        sb.append('\uFEFF')
        sb.append("Date,Time,Sender,Message\r\n")
        for (m in messages) {
            sb.append(BackupPathHelper.escapeCsvField(m.date)).append(',')
            sb.append(BackupPathHelper.escapeCsvField(m.time)).append(',')
            sb.append(BackupPathHelper.escapeCsvField(m.sender)).append(',')
            sb.append(BackupPathHelper.escapeCsvField(m.message)).append("\r\n")
        }
        return sb.toString()
    }

    fun buildChatsIndexText(summaries: List<WhatsAppChatSummary>): String {
        val sb = StringBuilder()
        sb.append("RESCUE BACKUP - WHATSAPP CHATS INDEX (TEXT ONLY)\n")
        sb.append("Total chats exported: ${summaries.size}\n")
        sb.append("========================================\n\n")
        if (summaries.isEmpty()) {
            sb.append("No WhatsApp text chat files were exported.\n")
            return sb.toString()
        }
        for ((index, s) in summaries.withIndex()) {
            sb.append("${index + 1}. ${s.chatName}\n")
            sb.append("   Source:   ${s.rawFileName}\n")
            sb.append("   Messages: ${s.messageCount}\n")
            if (s.firstDate.isNotBlank() || s.lastDate.isNotBlank()) {
                sb.append("   Range:    ${s.firstDate} -> ${s.lastDate}\n")
            }
            sb.append("   Files:    raw/${s.chatName}.txt | parsed/${s.chatName}.csv\n\n")
        }
        return sb.toString()
    }
}
