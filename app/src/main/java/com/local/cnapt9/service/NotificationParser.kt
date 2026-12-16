package com.local.cnapt9.service

import com.local.cnapt9.util.PhoneNormalizer

sealed interface ParsedCallNotification {
    data class DirectMatch(
        val callerName: String,
        val rawNumber: String
    ) : ParsedCallNotification

    data class NameOnly(
        val callerName: String
    ) : ParsedCallNotification
}

object NotificationParser {

    private val PHONE_REGEX = Regex("""(?<!\d)(?:\+?\d[\d\s\-()]{6,16}\d)(?!\d)""")
    private val TIMER_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")
    private val MISSED_COUNT_REGEX = Regex("""^\d+\s+missed\s+calls?$""", RegexOption.IGNORE_CASE)
    private val SIM_REGEX = Regex("""^sim\s*[12]$""", RegexOption.IGNORE_CASE)

    private val STATUS_PHRASES = setOf(
        "incoming call",
        "incoming voice call",
        "incoming video call",
        "outgoing call",
        "ongoing call",
        "ongoing voice call",
        "missed call",
        "missed calls",
        "call ended",
        "calling",
        "dialing",
        "dialling",
        "ringing",
        "on hold",
        "call on hold",
        "holding",
        "speaker",
        "bluetooth",
        "muted",
        "mute",
        "phone",
        "dialer",
        "wi-fi calling",
        "wifi calling",
        "wi-fi call",
        "wifi call",
        "volte",
        "hd",
        "hd voice",
        "vilte",
        "spam",
        "suspected spam",
        "potential spam",
        "spam risk",
        "emergency",
        "emergency call",
        "voicemail",
        "new voicemail",
        "conference call"
    )

    fun parse(title: String?, text: String?, subText: String?): ParsedCallNotification? {
        val fields = listOfNotNull(
            title?.trim()?.takeIf { it.isNotEmpty() },
            text?.trim()?.takeIf { it.isNotEmpty() },
            subText?.trim()?.takeIf { it.isNotEmpty() }
        )
        if (fields.isEmpty()) return null

        var foundNumber: String? = null
        val nameCandidates = ArrayList<String>()

        for (field in fields) {
            val phoneMatch = PHONE_REGEX.findAll(field)
                .map { it.value.trim() }
                .firstOrNull { candidate ->
                    val digits = PhoneNormalizer.digitsOnly(candidate)
                    digits.length in 7..15
                }

            if (phoneMatch != null) {
                if (foundNumber == null) {
                    foundNumber = phoneMatch
                }
                // Check if the same field also carries a caller name alongside the number
                val remainder = field.replace(phoneMatch, " ")
                    .trim(' ', '-', '·', '•', '|', ':', '(', ')', ',', '/')
                if (isUsefulNameCandidate(remainder, phoneMatch)) {
                    nameCandidates.add(remainder)
                }
            } else {
                if (isUsefulNameCandidate(field, foundNumber)) {
                    nameCandidates.add(field)
                }
            }
        }

        val bestName = nameCandidates.firstOrNull() ?: return null
        return if (foundNumber != null && PhoneNormalizer.isValidCallerName(bestName, foundNumber)) {
            ParsedCallNotification.DirectMatch(callerName = bestName, rawNumber = foundNumber)
        } else if (foundNumber == null) {
            ParsedCallNotification.NameOnly(callerName = bestName)
        } else {
            null
        }
    }

    private fun isUsefulNameCandidate(raw: String, numberContext: String?): Boolean {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return false
        if (TIMER_REGEX.matches(cleaned)) return false
        if (MISSED_COUNT_REGEX.matches(cleaned)) return false
        if (SIM_REGEX.matches(cleaned)) return false

        val lower = cleaned.lowercase()
        if (lower in STATUS_PHRASES) return false
        if (lower.startsWith("incoming ") && lower.endsWith(" call")) return false
        if (lower.startsWith("ongoing ") && lower.endsWith(" call")) return false
        if (lower.startsWith("missed ") && lower.endsWith(" call")) return false
        if (lower.startsWith("tap to return to call")) return false

        return PhoneNormalizer.isValidCallerName(cleaned, numberContext)
    }
}
