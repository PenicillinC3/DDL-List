package com.gammac3.ddlapp.logic

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DdlStatisticsTest {
    private val zone = ZoneId.of("America/Los_Angeles")

    @Test
    fun `counts completion events by local week month and year`() {
        val today = LocalDate.of(2026, 11, 26)
        val events = listOf(
            today.atTime(0, 15).atZone(zone).toInstant().toEpochMilli(),
            today.minusDays(2).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            today.minusDays(7).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            today.minusMonths(1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            today.minusYears(1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
        )

        val stats = DdlStatistics.calculate(events, today, zone)

        assertEquals(2, stats.weekCount)
        assertEquals(3, stats.monthCount)
        assertEquals(4, stats.yearCount)
        assertEquals(1, stats.days.getValue(today))
        assertEquals(1, stats.days.getValue(today.minusDays(2)))
        assertEquals(0, stats.days.getValue(today.minusDays(1)))
    }

    @Test
    fun `includes the complete current calendar year in heatmap`() {
        val today = LocalDate.of(2024, 2, 29)

        val stats = DdlStatistics.calculate(emptyList(), today, zone)

        assertEquals(366, stats.days.size)
        assertEquals(0, stats.yearCount)
        assertEquals(0, stats.weekCount)
        assertEquals(0, stats.monthCount)
    }

    @Test
    fun `accumulates all-time totals across years`() {
        val today = LocalDate.of(2026, 12, 2)
        val events = listOf(
            today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
            today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli(),
            today.minusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
            today.minusYears(2).atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
        )

        val stats = DdlStatistics.calculate(events, today, zone)

        assertEquals(4, stats.allCount)
        assertEquals(2, stats.allDays.getValue(today))
        assertEquals(3, stats.yearCount)
    }

    @Test
    fun `heat levels use fixed thresholds regardless of the year maximum`() {
        // 绝对阈值：0 / 1–2 / 3–5 / 6–9 / 10+
        assertEquals(0, DdlStatistics.heatLevel(0))
        assertEquals(1, DdlStatistics.heatLevel(1))
        assertEquals(1, DdlStatistics.heatLevel(2))
        assertEquals(2, DdlStatistics.heatLevel(3))
        assertEquals(2, DdlStatistics.heatLevel(5))
        assertEquals(3, DdlStatistics.heatLevel(6))
        assertEquals(3, DdlStatistics.heatLevel(9))
        assertEquals(4, DdlStatistics.heatLevel(10))
        assertEquals(4, DdlStatistics.heatLevel(500))
    }
}
