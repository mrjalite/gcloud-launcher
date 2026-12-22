package com.jalite.gcloudlauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class PrefsTest {
    @Test
    fun normalizeSortIndexClampsValuesBelowSupportedRange() {
        assertEquals(0, normalizeSortIndex(-1))
        assertEquals(0, normalizeSortIndex(Int.MIN_VALUE))
    }

    @Test
    fun normalizeSortIndexClampsValuesAboveSupportedRange() {
        assertEquals(2, normalizeSortIndex(3))
        assertEquals(2, normalizeSortIndex(Int.MAX_VALUE))
    }

    @Test
    fun normalizeSortIndexPreservesSupportedValues() {
        assertEquals(0, normalizeSortIndex(0))
        assertEquals(1, normalizeSortIndex(1))
        assertEquals(2, normalizeSortIndex(2))
    }
}
