package com.gammac3.ddlapp.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class DdlStatisticsSummary(
    val weekCount: Int,
    val monthCount: Int,
    val yearCount: Int,
    val allCount: Int,
    /** 本年逐日完成数（含 0，供年度热力图）。 */
    val days: Map<LocalDate, Int>,
    /** 有记录的全部日期（不限年份，供累计视图）。 */
    val allDays: Map<LocalDate, Int>,
)

object DdlStatistics {
    /**
     * 热力格分层阈值（绝对）：1–2 浅、3–5 中浅、6–9 中深、10+ 最深。
     * 用绝对档位而非「占当年最高值的百分比」，是为了让颜色含义跨时间稳定——
     * 否则某天做了 20 条会把整年其余日子压成浅色，或某天只有 1 条时全部显示最深。
     */
    private val HEAT_THRESHOLDS = intArrayOf(1, 3, 6, 10)

    /** 0 = 无记录，1–4 依次加深。 */
    fun heatLevel(count: Int): Int {
        if (count <= 0) return 0
        return HEAT_THRESHOLDS.count { count >= it }
    }

    fun calculate(
        completionTimes: List<Long>,
        today: LocalDate,
        zone: ZoneId,
    ): DdlStatisticsSummary {
        val yearStart = today.withDayOfYear(1)
        val days = (0 until today.lengthOfYear()).associate { offset ->
            yearStart.plusDays(offset.toLong()) to 0
        }.toMutableMap()
        val allDays = mutableMapOf<LocalDate, Int>()
        var weekCount = 0
        var monthCount = 0
        var yearCount = 0
        // 一周以周日为起点（与统计页「本周」柱状图一致）。
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

        completionTimes.forEach { completedAt ->
            val date = java.time.Instant.ofEpochMilli(completedAt).atZone(zone).toLocalDate()
            if (date.isAfter(today)) return@forEach
            allDays[date] = (allDays[date] ?: 0) + 1
            if (!date.isBefore(weekStart)) weekCount++
            if (date.year == today.year && date.month == today.month) monthCount++
            if (date.year == today.year) {
                yearCount++
                days[date] = days.getValue(date) + 1
            }
        }
        return DdlStatisticsSummary(
            weekCount = weekCount,
            monthCount = monthCount,
            yearCount = yearCount,
            allCount = allDays.values.sum(),
            days = days,
            allDays = allDays,
        )
    }
}
