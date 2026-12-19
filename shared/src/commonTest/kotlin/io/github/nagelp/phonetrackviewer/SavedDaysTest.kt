package io.github.nagelp.phonetrackviewer

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SavedDaysTest {
    private fun december(day: Int) = LocalDate(2026, 12, day)

    @Test
    fun daysThatEndedTodayMoveAlong() {
        val today = SavedDays(december(19), december(19), endedToday = true)
        assertEquals(today, today.asOf(december(19)))
        assertEquals(SavedDays(december(20), december(20), endedToday = true), today.asOf(december(20)))

        val week = SavedDays(december(13), december(19), endedToday = true)
        assertEquals(SavedDays(december(15), december(21), endedToday = true), week.asOf(december(21)))
    }

    @Test
    fun otherDaysStay() {
        val past = SavedDays(december(1), december(6), endedToday = false)
        assertEquals(past, past.asOf(december(20)))
    }
}
