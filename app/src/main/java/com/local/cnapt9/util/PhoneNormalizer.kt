package com.local.cnapt9.util

object PhoneNormalizer {

    /**
     * Normalizes phone numbers for consistent deduplication and merging across
     * CallLog, Contacts, CallScreeningService, and NotificationListenerService.
     *
     * Strips all non-digits. For Indian +91 / 0 / 091 / 0091 prefixes, matches on
     * the trailing 10 digits. For shorter service codes or non-Indian international
     * numbers, returns the stripped digits.
     */
    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        val digits = digitsOnly(trimmed)
        if (digits.isEmpty()) return ""

        return when {
            digits.length == 10 -> digits
            digits.length == 11 && digits.startsWith("0") -> digits.substring(1)
            digits.length == 12 && digits.startsWith("91") -> digits.substring(2)
            digits.length == 13 && digits.startsWith("091") -> digits.substring(3)
            digits.length == 14 && digits.startsWith("0091") -> digits.substring(4)
            trimmed.startsWith("+91") && digits.length >= 12 -> digits.takeLast(10)
            digits.length > 10 && (digits.startsWith("0") || digits.startsWith("91")) -> digits.takeLast(10)
            else -> digits
        }
    }

    /**
     * Extracts ASCII digits 0-9 only.
     */
    fun digitsOnly(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return buildString(raw.length) {
            for (ch in raw) {
                if (ch in '0'..'9') append(ch)
            }
        }
    }

    /**
     * Builds WhatsApp click-to-chat URL: https://wa.me/91<10digits> for Indian numbers.
     */
    fun whatsAppUrl(rawOrNormalized: String): String {
        val norm = normalize(rawOrNormalized)
        return if (norm.length == 10) {
            "https://wa.me/91$norm"
        } else {
            val digits = digitsOnly(rawOrNormalized)
            "https://wa.me/$digits"
        }
    }

    /**
     * Validates that a candidate caller name is genuinely a name and not blank,
     * literal "null", generic placeholder, or just the phone number.
     */
    fun isValidCallerName(candidate: String?, rawNumber: String?): Boolean {
        val trimmed = candidate?.trim() ?: return false
        if (trimmed.isEmpty()) return false
        if (trimmed.equals("null", ignoreCase = true)) return false

        val lower = trimmed.lowercase()
        if (lower in GENERIC_UNKNOWN_NAMES) return false

        // Must have at least one alphabetic character so raw/formatted numbers are rejected
        if (trimmed.none { it.isLetter() }) return false

        val rawTrimmed = rawNumber?.trim()
        if (rawTrimmed != null && trimmed.equals(rawTrimmed, ignoreCase = true)) return false

        val candNorm = normalize(trimmed)
        val rawNorm = normalize(rawNumber)
        if (candNorm.isNotEmpty() && rawNorm.isNotEmpty() && candNorm == rawNorm) {
            val letterCount = trimmed.count { it.isLetter() }
            if (letterCount <= 3) return false
        }
        return true
    }

    /**
     * Masks phone numbers by replacing all digits except the last 4 with '*'.
     */
    fun maskNumber(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val totalDigits = trimmed.count { it in '0'..'9' }
        if (totalDigits <= 4) return "*".repeat(trimmed.length)
        var seenDigits = 0
        return buildString(trimmed.length) {
            for (ch in trimmed) {
                if (ch in '0'..'9') {
                    seenDigits++
                    if (totalDigits - seenDigits < 4) append(ch) else append('*')
                } else {
                    append(ch)
                }
            }
        }
    }

    /**
     * Replaces sensitive caller names in diagnostics reports with a length/character-type summary.
     */
    fun maskNameSummary(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "<empty>"
        val wordCount = trimmed.split(Regex("\\s+")).count { it.isNotEmpty() }
        val types = buildList {
            if (trimmed.any { it.isLetter() }) add("L")
            if (trimmed.any { it.isDigit() }) add("D")
            if (trimmed.any { it.isWhitespace() }) add("S")
            if (trimmed.any { !it.isLetterOrDigit() && !it.isWhitespace() }) add("P")
        }.joinToString("+")
        return "<Name: len=${trimmed.length}, words=$wordCount, $types>"
    }

    private val GENERIC_UNKNOWN_NAMES = setOf(
        "unknown",
        "unknown caller",
        "private",
        "private number",
        "restricted",
        "anonymous",
        "unavailable",
        "no caller id",
        "payphone",
        "withheld"
    )
}
