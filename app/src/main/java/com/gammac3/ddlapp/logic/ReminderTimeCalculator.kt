package com.gammac3.ddlapp.logic

data class TriggerPoint(val leadMinutes: Long, val triggerAtMillis: Long)

object ReminderTimeCalculator {
    /** 返回仍需排期的触发点：所有提前量 + 到期时刻本身（lead=0），过滤已过去时刻，去重并升序。 */
    fun futureTriggers(deadlineMillis: Long, leadsMinutes: List<Long>, nowMillis: Long): List<TriggerPoint> =
        (leadsMinutes + 0L).distinct()
            .mapNotNull { lead -> triggerAt(deadlineMillis, lead)?.let { TriggerPoint(lead, it) } }
            .filter { it.triggerAtMillis > nowMillis }
            .sortedBy { it.triggerAtMillis }

    fun triggerAt(deadlineMillis: Long, lead: Long): Long? {
        if (lead < 0L) return null
        return try {
            Math.subtractExact(deadlineMillis, Math.multiplyExact(lead, 60_000L))
        } catch (_: ArithmeticException) {
            null
        }
    }
}
