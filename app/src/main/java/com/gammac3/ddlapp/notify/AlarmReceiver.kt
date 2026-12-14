package com.gammac3.ddlapp.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.gammac3.ddlapp.DdlApplication
import com.gammac3.ddlapp.widget.DdlWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        if (id < 0L) return
        val lead = intent.getLongExtra(EXTRA_LEAD, 0L)
        val scheduledAt = if (intent.hasExtra(EXTRA_TRIGGER_AT)) {
            intent.getLongExtra(EXTRA_TRIGGER_AT, 0L)
        } else {
            null // Alarms from earlier versions only carried the ID and lead.
        }
        val app = context.applicationContext as DdlApplication
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val title = app.container.repository.reminderTitle(id, lead, scheduledAt) ?: return@launch
                app.container.notifications.show(id, title, lead)
                DdlWidgets.refresh(app)
            } catch (e: Exception) {
                Log.e("AlarmReceiver", "读取待办提醒失败", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "ddl_id"
        const val EXTRA_LEAD = "ddl_lead"
        const val EXTRA_TRIGGER_AT = "ddl_trigger_at"
    }
}
