package com.local.cnapt9.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNormalizerTest {

    @Test
    fun indianPrefixes_normalizeToSame10DigitKey() {
        val expected = "9876543210"
        assertEquals(expected, PhoneNormalizer.normalize("+91 98765-43210"))
        assertEquals(expected, PhoneNormalizer.normalize("09876543210"))
        assertEquals(expected, PhoneNormalizer.normalize("919876543210"))
        assertEquals(expected, PhoneNormalizer.normalize("0091 98765 43210"))
        assertEquals(expected, PhoneNormalizer.normalize("9876543210"))
    }

    @Test
    fun whatsAppUrl_formatsIndian10DigitNumberWith91() {
        assertEquals("https://wa.me/919876543210", PhoneNormalizer.whatsAppUrl("+91 98765-43210"))
        assertEquals("https://wa.me/919876543210", PhoneNormalizer.whatsAppUrl("09876543210"))
    }

    @Test
    fun isValidCallerName_rejectsNumbersBlankAndNull_acceptsRealNames() {
        assertFalse(PhoneNormalizer.isValidCallerName("+91 98765-43210", "9876543210"))
        assertFalse(PhoneNormalizer.isValidCallerName("09876543210", "9876543210"))
        assertFalse(PhoneNormalizer.isValidCallerName("null", "9876543210"))
        assertFalse(PhoneNormalizer.isValidCallerName("Unknown", "9876543210"))
        assertFalse(PhoneNormalizer.isValidCallerName("   ", "9876543210"))

        assertTrue(PhoneNormalizer.isValidCallerName("Dada Das", "9876543210"))
        assertTrue(PhoneNormalizer.isValidCallerName("123 Cab Service", "9876543210"))
    }

    @Test
    fun maskNumber_preservesLast4DigitsOnly() {
        assertEquals("+** *****-*3210", PhoneNormalizer.maskNumber("+91 98765-43210"))
        assertEquals("******3210", PhoneNormalizer.maskNumber("9876543210"))
    }
}
