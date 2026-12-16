package com.local.cnapt9.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationParserTest {

    @Test
    fun parse_bothNameAndNumber_returnsDirectMatch() {
        val parsed = NotificationParser.parse(
            title = "Dada Das",
            text = "+91 98765 43210",
            subText = "Incoming call"
        )
        assertTrue(parsed is ParsedCallNotification.DirectMatch)
        val direct = parsed as ParsedCallNotification.DirectMatch
        assertEquals("Dada Das", direct.callerName)
        assertEquals("+91 98765 43210", direct.rawNumber)
    }

    @Test
    fun parse_inlineCombinedField_returnsDirectMatch() {
        val parsed = NotificationParser.parse(
            title = "Dada Das · +91 98765-43210",
            text = "Ringing",
            subText = "SIM 1"
        )
        assertTrue(parsed is ParsedCallNotification.DirectMatch)
        val direct = parsed as ParsedCallNotification.DirectMatch
        assertEquals("Dada Das", direct.callerName)
    }

    @Test
    fun parse_nameOnlyWithIncomingSubtitle_returnsNameOnly() {
        val parsed = NotificationParser.parse(
            title = "Dada Das",
            text = "Incoming call",
            subText = "SIM 1"
        )
        assertEquals(ParsedCallNotification.NameOnly("Dada Das"), parsed)
    }

    @Test
    fun parse_genericStatusAndTimer_returnsNull() {
        val parsed = NotificationParser.parse(
            title = "Ongoing call",
            text = "00:42",
            subText = "Wi-Fi calling"
        )
        assertNull(parsed)
    }
}
