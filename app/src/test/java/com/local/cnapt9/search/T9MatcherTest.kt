package com.local.cnapt9.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class T9MatcherTest {

    @Test
    fun spaceInsensitive_3232327_matchesDadaDas_acrossSpaceWithExactHighlights() {
        val result = T9Matcher.matchT9(
            name = "Dada Das",
            displayNumber = "+91 98765 43210",
            normalizedNumber = "9876543210",
            rawQuery = "3232327"
        )
        assertNotNull("Expected 3232327 to match Dada Das", result)
        assertEquals(listOf(0, 1, 2, 3, 5, 6, 7), result!!.nameHighlightIndices)
    }

    @Test
    fun wordBoundaryPrefix_327_matchesDasInsideDadaDas() {
        val result = T9Matcher.matchT9(
            name = "Dada Das",
            displayNumber = "+91 98765 43210",
            normalizedNumber = "9876543210",
            rawQuery = "327"
        )
        assertNotNull("Expected 327 to match Das inside Dada Das", result)
        assertEquals(T9Matcher.MatchTier.WORD_BOUNDARY_OR_INITIAL, result!!.tier)
        assertEquals(listOf(5, 6, 7), result.nameHighlightIndices)
    }

    @Test
    fun initials_33_matchesDadaDas() {
        val result = T9Matcher.matchT9(
            name = "Dada Das",
            displayNumber = "+91 98765 43210",
            normalizedNumber = "9876543210",
            rawQuery = "33"
        )
        assertNotNull("Expected 33 to match initials of Dada Das", result)
        assertEquals(T9Matcher.MatchTier.WORD_BOUNDARY_OR_INITIAL, result!!.tier)
        assertEquals(listOf(0, 5), result.nameHighlightIndices)
    }

    @Test
    fun rankingOrder_prefixBeatsSpaceCollapsedBeatsWordBoundaryBeatsPhone() {
        val prefixMatch = T9Matcher.matchT9("Dada Motors", "9999900001", "9999900001", "3232")!!
        val spaceCollapsed = T9Matcher.matchT9("Da Da", "9999900002", "9999900002", "3232")!!
        val wordBoundary = T9Matcher.matchT9("Ramesh Dada", "9999900003", "9999900003", "3232")!!
        val phoneMatch = T9Matcher.matchT9("Zed", "+91 98323 21000", "9832321000", "3232")!!

        assertTrue(prefixMatch > spaceCollapsed)
        assertTrue(spaceCollapsed > wordBoundary)
        assertTrue(wordBoundary > phoneMatch)
    }

    @Test
    fun phoneNumberSubstringMatch_returnsDigitIndices() {
        val result = T9Matcher.matchT9(
            name = null,
            displayNumber = "+91 98765-43210",
            normalizedNumber = "9876543210",
            rawQuery = "9876"
        )
        assertNotNull(result)
        assertEquals(T9Matcher.MatchTier.PHONE_NUMBER, result!!.tier)
        assertEquals(listOf(4, 5, 6, 7), result.numberHighlightIndices)
    }

    @Test
    fun qwertySearch_supportsSpaceCollapsedWordBoundaryAndInitials() {
        val fullCollapsed = T9Matcher.matchQwerty("Dada Das", "9876543210", "9876543210", "dadadas")
        assertNotNull(fullCollapsed)
        assertEquals(listOf(0, 1, 2, 3, 5, 6, 7), fullCollapsed!!.nameHighlightIndices)

        val wordMatch = T9Matcher.matchQwerty("Dada Das", "9876543210", "9876543210", "das")
        assertNotNull(wordMatch)
        assertEquals(listOf(5, 6, 7), wordMatch!!.nameHighlightIndices)

        val initialsMatch = T9Matcher.matchQwerty("Dada Das", "9876543210", "9876543210", "dd")
        assertNotNull(initialsMatch)
        assertEquals(listOf(0, 5), initialsMatch!!.nameHighlightIndices)
    }

    @Test
    fun emptyOrUnmatchedQuery_returnsNull() {
        assertNull(T9Matcher.matchT9("Dada Das", "9876543210", "9876543210", ""))
        assertNull(T9Matcher.matchT9("Dada Das", "9876543210", "9876543210", "9999"))
    }
}
