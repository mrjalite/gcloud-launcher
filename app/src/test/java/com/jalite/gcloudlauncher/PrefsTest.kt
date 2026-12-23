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

    @Test
    fun updatedRecentEntriesMovesExistingLaunchToFrontWithoutDuplicates() {
        assertEquals(
            listOf("game-b", "game-a", "game-c"),
            updatedRecentEntries(listOf("game-a", "game-b", "game-c"), "game-b")
        )
    }

    @Test
    fun updatedRecentEntriesKeepsOnlyTheTenMostRecentEntries() {
        val previous = (1..10).map { "game-$it" }

        assertEquals(
            listOf("game-11") + (1..9).map { "game-$it" },
            updatedRecentEntries(previous, "game-11")
        )
    }
}
