package com.local.cnapt9.search

import java.text.Normalizer

/**
 * High-speed offline T9 + QWERTY search engine with space-insensitive matching,
 * word-boundary/initial matching, phone substring matching, and exact highlight indices.
 */
object T9Matcher {

    enum class MatchTier(val rank: Int) {
        EXACT_PREFIX_NAME(500),
        SPACE_COLLAPSED_NAME(400),
        WORD_BOUNDARY_OR_INITIAL(300),
        SUBSTRING_NAME(200),
        PHONE_NUMBER(100)
    }

    data class MatchResult(
        val tier: MatchTier,
        val subScore: Int,
        val nameHighlightIndices: List<Int>,
        val numberHighlightIndices: List<Int>
    ) : Comparable<MatchResult> {
        override fun compareTo(other: MatchResult): Int {
            val tierCmp = this.tier.rank.compareTo(other.tier.rank)
            if (tierCmp != 0) return tierCmp
            return this.subScore.compareTo(other.subScore)
        }
    }

    private data class WordToken(
        val key: String,
        val origIndices: IntArray
    )

    private data class TokenizedName(
        val collapsedKey: String,
        val collapsedOrigIndices: IntArray,
        val words: List<WordToken>,
        val initialsKey: String,
        val initialsOrigIndices: IntArray
    )

    /**
     * Maps a single character to its standard T9 digit ('2'..'9', or '0'..'9' for digits),
     * or null for whitespace/punctuation.
     */
    fun charToT9Digit(ch: Char): Char? {
        if (ch in '0'..'9') return ch
        val upper = foldAccent(ch).uppercaseChar()
        return when (upper) {
            'A', 'B', 'C' -> '2'
            'D', 'E', 'F' -> '3'
            'G', 'H', 'I' -> '4'
            'J', 'K', 'L' -> '5'
            'M', 'N', 'O' -> '6'
            'P', 'Q', 'R', 'S' -> '7'
            'T', 'U', 'V' -> '8'
            'W', 'X', 'Y', 'Z' -> '9'
            else -> null
        }
    }

    /**
     * Converts an arbitrary string to its collapsed T9 digits (ignoring spaces/punctuation).
     */
    fun toT9Digits(text: String): String = buildString(text.length) {
        for (ch in text) {
            charToT9Digit(ch)?.let { append(it) }
        }
    }

    fun matchT9(
        name: String?,
        displayNumber: String,
        normalizedNumber: String,
        rawQuery: String
    ): MatchResult? {
        val query = rawQuery.filter { it in '0'..'9' }
        if (query.isEmpty()) {
            // Check raw symbols like '*' or '#' against displayNumber
            val trimmed = rawQuery.trim()
            if (trimmed.isEmpty()) return null
            return matchRawNumberText(displayNumber, trimmed)
        }

        val nameMatch = if (!name.isNullOrBlank()) {
            val tokenized = tokenize(name, useT9 = true)
            matchTokenizedName(tokenized, query)
        } else {
            null
        }

        // Also check if phone number matches; combine highlight if both or pick higher tier
        val numberMatch = matchPhoneDigits(displayNumber, normalizedNumber, query)

        return when {
            nameMatch != null && numberMatch != null -> {
                if (nameMatch >= numberMatch) {
                    nameMatch.copy(numberHighlightIndices = numberMatch.numberHighlightIndices)
                } else {
                    numberMatch
                }
            }
            nameMatch != null -> nameMatch
            else -> numberMatch
        }
    }

    fun matchQwerty(
        name: String?,
        displayNumber: String,
        normalizedNumber: String,
        rawQuery: String
    ): MatchResult? {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return null

        val collapsedQuery = buildString(trimmed.length) {
            for (ch in trimmed) {
                if (ch.isLetterOrDigit()) {
                    append(foldAccent(ch).lowercaseChar())
                }
            }
        }

        val nameMatch = if (!name.isNullOrBlank() && collapsedQuery.isNotEmpty()) {
            val tokenized = tokenize(name, useT9 = false)
            matchTokenizedName(tokenized, collapsedQuery)
        } else {
            null
        }

        val digitQuery = trimmed.filter { it in '0'..'9' }
        val numberMatch = if (digitQuery.isNotEmpty() && trimmed.none { it.isLetter() }) {
            matchPhoneDigits(displayNumber, normalizedNumber, digitQuery)
        } else {
            matchRawNumberText(displayNumber, trimmed)
        }

        return when {
            nameMatch != null && numberMatch != null -> {
                if (nameMatch >= numberMatch) {
                    nameMatch.copy(numberHighlightIndices = numberMatch.numberHighlightIndices)
                } else {
                    numberMatch
                }
            }
            nameMatch != null -> nameMatch
            else -> numberMatch
        }
    }

    private fun matchTokenizedName(tokenized: TokenizedName, query: String): MatchResult? {
        if (tokenized.collapsedKey.isEmpty() || query.isEmpty()) return null

        val words = tokenized.words
        if (words.isEmpty()) return null

        // Tier 1: Exact / Prefix Name Match from start of word 0 (no space crossed)
        val firstWord = words[0]
        if (firstWord.key.startsWith(query)) {
            val isFullExact = tokenized.collapsedKey == query
            val isFirstWordExact = firstWord.key == query
            val subScore = when {
                isFullExact -> 90
                isFirstWordExact -> 70
                else -> 50
            }
            return MatchResult(
                tier = MatchTier.EXACT_PREFIX_NAME,
                subScore = subScore,
                nameHighlightIndices = firstWord.origIndices.take(query.length),
                numberHighlightIndices = emptyList()
            )
        }

        // Tier 2: Space-collapsed prefix match from start of name (e.g. "3232327" on "Dada Das")
        if (tokenized.collapsedKey.startsWith(query)) {
            val isFullExact = tokenized.collapsedKey == query
            val subScore = if (isFullExact) 95 else 60
            return MatchResult(
                tier = MatchTier.SPACE_COLLAPSED_NAME,
                subScore = subScore,
                nameHighlightIndices = tokenized.collapsedOrigIndices.take(query.length),
                numberHighlightIndices = emptyList()
            )
        }

        // Tier 3a: Word-boundary prefix match on any subsequent word (e.g. "327" -> "Das" in "Dada Das")
        for (i in 1 until words.size) {
            val word = words[i]
            if (word.key.startsWith(query)) {
                val isExactWord = word.key == query
                return MatchResult(
                    tier = MatchTier.WORD_BOUNDARY_OR_INITIAL,
                    subScore = (if (isExactWord) 80 else 65) - i.coerceAtMost(20),
                    nameHighlightIndices = word.origIndices.take(query.length),
                    numberHighlightIndices = emptyList()
                )
            }
        }

        // Check space-collapsed match starting at a word boundary and spanning across subsequent word(s)
        var offset = 0
        for (i in 1 until words.size) {
            offset += words[i - 1].key.length
            if (tokenized.collapsedKey.startsWith(query, startIndex = offset)) {
                val indices = tokenized.collapsedOrigIndices
                    .slice(offset until (offset + query.length))
                return MatchResult(
                    tier = MatchTier.SPACE_COLLAPSED_NAME,
                    subScore = 40 - i.coerceAtMost(20),
                    nameHighlightIndices = indices,
                    numberHighlightIndices = emptyList()
                )
            }
        }

        // Tier 3b: Initials match (e.g. "33" -> "Dada Das" -> [0, 5])
        if (query.length >= 2 && tokenized.initialsKey.length >= query.length) {
            val initIdx = tokenized.initialsKey.indexOf(query)
            if (initIdx >= 0) {
                val indices = tokenized.initialsOrigIndices
                    .slice(initIdx until (initIdx + query.length))
                val subScore = if (initIdx == 0) 55 else 35
                return MatchResult(
                    tier = MatchTier.WORD_BOUNDARY_OR_INITIAL,
                    subScore = subScore,
                    nameHighlightIndices = indices,
                    numberHighlightIndices = emptyList()
                )
            }
        }

        // Tier 4: General space-collapsed / mid-word substring match (when query >= 2 chars)
        if (query.length >= 2) {
            val subIdx = tokenized.collapsedKey.indexOf(query)
            if (subIdx >= 0) {
                val indices = tokenized.collapsedOrigIndices
                    .slice(subIdx until (subIdx + query.length))
                return MatchResult(
                    tier = MatchTier.SUBSTRING_NAME,
                    subScore = (50 - subIdx).coerceAtLeast(1),
                    nameHighlightIndices = indices,
                    numberHighlightIndices = emptyList()
                )
            }
        }

        return null
    }

    private fun matchPhoneDigits(
        displayNumber: String,
        normalizedNumber: String,
        digitQuery: String
    ): MatchResult? {
        if (digitQuery.isEmpty()) return null

        // Map each digit in displayNumber to its original character index
        val displayDigits = StringBuilder(displayNumber.length)
        val origIndices = ArrayList<Int>(displayNumber.length)
        for (i in displayNumber.indices) {
            val ch = displayNumber[i]
            if (ch in '0'..'9') {
                displayDigits.append(ch)
                origIndices.add(i)
            }
        }

        val displayStr = displayDigits.toString()
        val matchIdx = displayStr.indexOf(digitQuery)
        if (matchIdx >= 0) {
            val highlights = origIndices.subList(matchIdx, matchIdx + digitQuery.length).toList()
            val subScore = when {
                normalizedNumber == digitQuery -> 90
                normalizedNumber.startsWith(digitQuery) -> 70
                matchIdx == 0 -> 50
                else -> (30 - matchIdx).coerceAtLeast(1)
            }
            return MatchResult(
                tier = MatchTier.PHONE_NUMBER,
                subScore = subScore,
                nameHighlightIndices = emptyList(),
                numberHighlightIndices = highlights
            )
        }

        // Fallback: match against normalizedNumber (e.g. if displayNumber omitted or varied)
        val normIdx = normalizedNumber.indexOf(digitQuery)
        if (normIdx >= 0) {
            return MatchResult(
                tier = MatchTier.PHONE_NUMBER,
                subScore = if (normalizedNumber.startsWith(digitQuery)) 60 else 20,
                nameHighlightIndices = emptyList(),
                numberHighlightIndices = emptyList()
            )
        }

        return null
    }

    private fun matchRawNumberText(displayNumber: String, query: String): MatchResult? {
        val idx = displayNumber.indexOf(query, ignoreCase = true)
        if (idx < 0) return null
        val highlights = (idx until (idx + query.length)).toList()
        return MatchResult(
            tier = MatchTier.PHONE_NUMBER,
            subScore = if (idx == 0) 60 else 25,
            nameHighlightIndices = emptyList(),
            numberHighlightIndices = highlights
        )
    }

    private fun tokenize(name: String, useT9: Boolean): TokenizedName {
        val collapsedKey = StringBuilder(name.length)
        val collapsedOrig = ArrayList<Int>(name.length)
        val words = ArrayList<WordToken>()
        val initialsKey = StringBuilder()
        val initialsOrig = ArrayList<Int>()

        var currentWordKey = StringBuilder()
        var currentWordOrig = ArrayList<Int>()

        fun flushWord() {
            if (currentWordKey.isNotEmpty()) {
                val keyStr = currentWordKey.toString()
                val idxArr = currentWordOrig.toIntArray()
                words.add(WordToken(keyStr, idxArr))
                initialsKey.append(keyStr[0])
                initialsOrig.add(idxArr[0])
                currentWordKey = StringBuilder()
                currentWordOrig = ArrayList()
            }
        }

        for (i in name.indices) {
            val ch = name[i]
            val mapped = if (useT9) {
                charToT9Digit(ch)
            } else {
                if (ch.isLetterOrDigit()) foldAccent(ch).lowercaseChar() else null
            }

            if (mapped != null) {
                collapsedKey.append(mapped)
                collapsedOrig.add(i)
                currentWordKey.append(mapped)
                currentWordOrig.add(i)
            } else {
                flushWord()
            }
        }
        flushWord()

        return TokenizedName(
            collapsedKey = collapsedKey.toString(),
            collapsedOrigIndices = collapsedOrig.toIntArray(),
            words = words,
            initialsKey = initialsKey.toString(),
            initialsOrigIndices = initialsOrig.toIntArray()
        )
    }

    private fun foldAccent(ch: Char): Char {
        if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9') return ch
        val normalized = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)
        for (c in normalized) {
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9') return c
        }
        return ch
    }
}
