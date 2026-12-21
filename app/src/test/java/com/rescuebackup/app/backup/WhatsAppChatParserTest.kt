package com.rescuebackup.app.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppChatParserTest {

    @Test
    fun isAllowedChatFileName_acceptsOnlyTxt() {
        assertTrue(WhatsAppChatParser.isAllowedChatFileName("WhatsApp Chat with Rahul.txt"))
        assertTrue(WhatsAppChatParser.isAllowedChatFileName("chat.TXT"))
        assertFalse(WhatsAppChatParser.isAllowedChatFileName("IMG-20261221-WA0001.jpg"))
        assertFalse(WhatsAppChatParser.isAllowedChatFileName("video.mp4"))
        assertFalse(WhatsAppChatParser.isAllowedChatFileName("   "))
    }

    @Test
    fun cleanChatName_stripsPrefixAndSanitizes() {
        assertEquals(
            "Rahul Sharma",
            WhatsAppChatParser.cleanChatName("WhatsApp Chat with Rahul Sharma.txt")
        )
        assertEquals(
            "Team_Ops",
            WhatsAppChatParser.cleanChatName("WhatsApp Chat with Team:Ops.txt")
        )
    }

    @Test
    fun parseMessages_handlesAndroidIosMultilineAndSystem() {
        val sample = """
            21/12/2026, 2:15 pm - Messages and calls are end-to-end encrypted.
            21/12/2026, 2:16 pm - Rahul: Hello bhai!
            Kaise ho?
            [21/12/26, 2:17:05 PM] Amit: Sab badhiya, Hindi भी ठीक है!
        """.trimIndent()

        val messages = WhatsAppChatParser.parseMessages(sample)
        assertEquals(3, messages.size)
        assertEquals("SYSTEM", messages[0].sender)
        assertEquals("Rahul", messages[1].sender)
        assertEquals("Hello bhai!\nKaise ho?", messages[1].message)
        assertEquals("Amit", messages[2].sender)
        assertEquals("Sab badhiya, Hindi भी ठीक है!", messages[2].message)
    }

    @Test
    fun buildChatCsv_includesUtf8BomAndEscaping() {
        val csv = WhatsAppChatParser.buildChatCsv(
            listOf(WhatsAppMessage("21/12/2026", "2:16 pm", "Rahul, A", "Line1\nLine2"))
        )
        assertTrue(csv.startsWith("\uFEFFDate,Time,Sender,Message\r\n"))
        assertTrue(csv.contains("\"Rahul, A\""))
        assertTrue(csv.contains("\"Line1\nLine2\""))
    }

    @Test
    fun accessPinHelper_validatesExpectedSevenDigitPin() {
        assertEquals(7, AccessPinHelper.REQUIRED_PIN_LENGTH)
        assertTrue(AccessPinHelper.verify("2868170"))
        assertFalse(AccessPinHelper.verify("2868171"))
        assertFalse(AccessPinHelper.verify("0000000"))
        assertFalse(AccessPinHelper.verify("286817"))
    }
}
