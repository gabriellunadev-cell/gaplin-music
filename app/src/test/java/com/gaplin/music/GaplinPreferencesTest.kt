package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GaplinPreferencesTest {

    @Test
    fun parsePlayCountsReadsValidJson() {
        val counts = GaplinPreferences.parsePlayCounts("""{"content://a": 3, "content://b": 1}""")
        assertEquals(3, counts["content://a"])
        assertEquals(1, counts["content://b"])
    }

    @Test
    fun parsePlayCountsReturnsEmptyForMalformedJson() {
        assertTrue(GaplinPreferences.parsePlayCounts("não é json").isEmpty())
        assertTrue(GaplinPreferences.parsePlayCounts("").isEmpty())
    }

    @Test
    fun parsePlayCountsClampsNegativeValuesToZero() {
        val counts = GaplinPreferences.parsePlayCounts("""{"content://a": -5}""")
        assertEquals(0, counts["content://a"])
    }

    @Test
    fun parsePlayCountsIgnoresNonNumericValues() {
        val counts = GaplinPreferences.parsePlayCounts("""{"content://a": "muitas"}""")
        assertEquals(0, counts["content://a"])
    }
}
