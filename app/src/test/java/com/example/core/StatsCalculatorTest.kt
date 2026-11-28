/**
 * Tests JUnit pour StatsCalculator : agrégations par période, streak, comparaison hebdomadaire et export.
 */
package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class StatsCalculatorTest {

    private val zone = ZoneOffset.UTC

    private fun epoch(date: LocalDate, hour: Int): Long =
        date.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `calculate aggregates today focus, streak and 7-day trend`() {
        val today = LocalDate.of(2026, 11, 27)
        val sessions = listOf(
            SessionRecord(1, epoch(today, 9), epoch(today, 9) + 1500_000L, 1500, TimerPhase.WORK, null, "Code", "dev", "OK"),
            SessionRecord(2, epoch(today, 10), epoch(today, 10) + 300_000L, 300, TimerPhase.SHORT_BREAK, null, null, null, null),
            SessionRecord(3, epoch(today.minusDays(1), 14), epoch(today.minusDays(1), 14) + 1800_000L, 1800, TimerPhase.WORK, null, null, null, null),
            SessionRecord(4, epoch(today.minusDays(2), 16), epoch(today.minusDays(2), 16) + 1200_000L, 1200, TimerPhase.FREE_TIMER, null, null, null, null),
            // Semaine précédente (lundi précédent = 16 nov 2026)
            SessionRecord(5, epoch(today.minusWeeks(1), 11), epoch(today.minusWeeks(1), 11) + 1500_000L, 1500, TimerPhase.WORK, null, null, null, null)
        )

        val summary = StatsCalculator.calculate(
            sessions = sessions,
            period = StatsPeriod.TODAY,
            displayedMonth = YearMonth.from(today),
            today = today,
            zoneId = zone
        )

        assertEquals(25, summary.totalFocusMinutes)
        assertEquals(1, summary.sessionCount)
        assertEquals(3, summary.currentStreakDays)
        assertEquals(7, summary.last7DaysTrend.size)
        assertEquals(25, summary.last7DaysTrend.last().focusMinutes)
        // Semaine courante: 25 + 30 + 20 = 75 min vs semaine préc: 25 min => +200%
        assertEquals(200, summary.weekOverWeekDeltaPercent)
        // Distribution horaire sur le mois (24 tranches)
        assertEquals(24, summary.monthlyHourlyDistribution.size)
        assertEquals(25, summary.monthlyHourlyDistribution[9].focusMinutes)
    }

    @Test
    fun `exportToCsv and exportToMarkdown format records cleanly`() {
        val today = LocalDate.of(2026, 11, 27)
        val sessions = listOf(
            SessionRecord(1, epoch(today, 9), epoch(today, 9) + 1500_000L, 1500, TimerPhase.WORK, 1L, "Lecture \"Obsidian\"", "notes", "Bonne séance")
        )

        val csv = StatsCalculator.exportToCsv(sessions, zone)
        assertTrue(csv.contains("\"Lecture \"\"Obsidian\"\"\""))
        assertTrue(csv.contains("WORK"))

        val md = StatsCalculator.exportToMarkdown(sessions, zone)
        assertTrue(md.contains("# Journal FocusTomato"))
        assertTrue(md.contains("#notes"))
        assertTrue(md.contains("Bonne séance"))
    }
}
