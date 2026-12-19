package io.github.nagelp.phonetrackviewer.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ShortDurationTest {
    @Test
    fun showsTheTwoLargestUnits() {
        assertEquals("8min", shortDuration(8 * 60L))
        assertEquals("1h 48min", shortDuration(108 * 60L))
        assertEquals("2h", shortDuration(120 * 60L))
        assertEquals("2d 3h", shortDuration((51 * 60 + 20) * 60L))
        assertEquals("1h", shortDuration(59 * 60L + 45)) // rounded up
    }
}
