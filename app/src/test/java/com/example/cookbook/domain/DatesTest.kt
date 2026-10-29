package com.example.cookbook.domain

import com.example.cookbook.domain.util.Dates
import com.example.cookbook.work.MealReminderWorker
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

class DatesTest {
    @Test
    fun weekStartsOnMonday() {
        assertEquals(LocalDate.of(2026, 10, 26), Dates.weekStart(LocalDate.of(2026, 10, 29)))
        assertEquals(LocalDate.of(2026, 10, 26), Dates.weekStart(LocalDate.of(2026, 10, 26)))
        assertEquals(LocalDate.of(2026, 10, 26), Dates.weekStart(LocalDate.of(2026, 11, 1)))
        assertEquals(7, Dates.weekDays(LocalDate.of(2026, 10, 26)).size)
    }

    @Test
    fun reminderDelayIsTodayOrTomorrow() {
        val now = LocalDateTime.of(2026, 10, 29, 8, 30)
        assertEquals(Duration.ofMinutes(30), MealReminderWorker.initialDelay(now, 9, 0))
        assertEquals(Duration.ofHours(23).plusMinutes(30), MealReminderWorker.initialDelay(now, 8, 0))
        assertEquals(Duration.ofDays(1), MealReminderWorker.initialDelay(now, 8, 30))
    }
}
