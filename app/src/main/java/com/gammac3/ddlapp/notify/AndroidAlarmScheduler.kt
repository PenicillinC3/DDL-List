package com.gammac3.ddlapp.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.gammac3.ddlapp.MainActivity
import com.gammac3.ddlapp.logic.TriggerPoint

/** UI 里可选择的全部提前量（分钟）；到期时刻（0）不计入编辑选择、但计入候选。 */
object CandidateLeads {
    val ALL: List<Long> = listOf(0L, 5L, 15L, 30L, 60L, 180L, 1440L, 4320L, 10080L)
}

class AndroidAlarmScheduler(private val context: Context) : AlarmScheduler {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    override fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    override fun schedule(ddlId: Long, triggers: List<TriggerPoint>) {
        for (trigger in triggers) scheduleOne(ddlId, trigger)
    }

    override fun cancelAll(ddlId: Long, leads: List<Long>) {
        val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        for (lead in (leads + 0L).distinct()) {
            cancel(PendingIntent.getBroadcast(context, 0, alarmIntent(ddlId, lead), flags))
        }
        // Also remove alarms created before the URI-based identity was introduced.
        val legacyIntent = Intent(context, AlarmReceiver::class.java)
        for (lead in (leads + CandidateLeads.ALL).distinct()) {
            cancel(PendingIntent.getBroadcast(context, legacyRequestCode(ddlId, lead), legacyIntent, flags))
        }
    }

    private fun cancel(intent: PendingIntent?) {
        if (intent == null) return
        alarmManager.cancel(intent)
        intent.cancel()
    }

    private fun alarmIntent(ddlId: Long, lead: Long): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            data = Uri.parse("ddl-reminder://${context.packageName}/$ddlId/$lead")
        }

    private fun scheduleOne(ddlId: Long, trigger: TriggerPoint) {
        val intent = alarmIntent(ddlId, trigger.leadMinutes).apply {
            putExtra(AlarmReceiver.EXTRA_ID, ddlId)
            putExtra(AlarmReceiver.EXTRA_LEAD, trigger.leadMinutes)
            putExtra(AlarmReceiver.EXTRA_TRIGGER_AT, trigger.triggerAtMillis)
        }
        val pi = PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (canScheduleExact()) {
            try {
                if (trigger.leadMinutes == 0L) {
                    alarmManager.setAlarmClock(
                        AlarmManager.AlarmClockInfo(trigger.triggerAtMillis, alarmClockShowIntent()),
                        pi,
                    )
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.triggerAtMillis, pi)
                }
                return
            } catch (_: SecurityException) {
                // The exact-alarm grant can change between checking and scheduling.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger.triggerAtMillis, pi)
    }

    /** 「闹钟在排程」图标点击后展示的主界面（PendingIntent 展示面，无特殊要求）。 */
    private fun alarmClockShowIntent(): PendingIntent = PendingIntent.getActivity(
        context, SHOW_REQUEST,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object { const val SHOW_REQUEST = 77_001 }

    private fun legacyRequestCode(ddlId: Long, lead: Long): Int {
        val rank = CandidateLeads.ALL.indexOf(lead)
        return if (rank >= 0) ((ddlId + 1) * 100L + rank + 1).toInt()
               else ((ddlId + 1) * 100L + Math.abs(lead % 98) + 2).toInt()
    }
}
