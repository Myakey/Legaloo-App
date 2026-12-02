package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.ui.screens.formatSeconds
import org.ambatujudge.legaloo.ui.screens.hintSpotIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class SpotHintTest {
    @Test fun noHintBeforeTenIdleSeconds() {
        assertEquals(-1, hintSpotIndex(3, emptyList(), elapsed = 9, lastProgressAt = 0))
        assertEquals(-1, hintSpotIndex(3, listOf(0), elapsed = 25, lastProgressAt = 16)) // found one at 0:16
    }

    @Test fun hintsFirstSpotNotFoundYet() {
        assertEquals(0, hintSpotIndex(3, emptyList(), elapsed = 10, lastProgressAt = 0))
        assertEquals(2, hintSpotIndex(3, listOf(0, 1), elapsed = 30, lastProgressAt = 20))
    }

    @Test fun noHintWhenAllFoundOrDisabled() {
        assertEquals(-1, hintSpotIndex(3, listOf(0, 1, 2), elapsed = 60, lastProgressAt = 0))
        assertEquals(-1, hintSpotIndex(3, emptyList(), elapsed = 60, lastProgressAt = 0, afterSeconds = 0))
    }

    @Test fun formatsStopwatch() {
        assertEquals("0:09", formatSeconds(9))
        assertEquals("1:05", formatSeconds(65))
    }
}
