package com.gammac3.ddlapp

import android.app.Application
import android.content.Context
import com.gammac3.ddlapp.data.DdlDatabase
import com.gammac3.ddlapp.data.DdlRepository
import com.gammac3.ddlapp.notify.AlarmScheduler
import com.gammac3.ddlapp.notify.AndroidAlarmScheduler
import com.gammac3.ddlapp.notify.NotificationHelper

class AppContainer(context: Context) {
    val database: DdlDatabase = DdlDatabase.build(context)
    val scheduler: AlarmScheduler = AndroidAlarmScheduler(context)
    val repository: DdlRepository = DdlRepository(database.dao(), scheduler)
    val notifications: NotificationHelper = NotificationHelper(context)
}

class DdlApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        com.gammac3.ddlapp.ui.theme.AppPrefs.init(this)
        container.notifications.ensureChannel()
        // 字体流的首个值触发冷启动刷新，后续变更也主动推送给桌面。
        container.repository.onChanged = { com.gammac3.ddlapp.widget.DdlWidgets.refresh(this) }
        com.gammac3.ddlapp.widget.DdlWidgets.observeFontMode(this)
        // 首帧前把两档组合字面准备好：汉字子集有 1.4MB，别让第一次排版在 UI 线程读盘
        Thread {
            com.gammac3.ddlapp.ui.theme.ScriptTypeface.get(this, semibold = false)
            com.gammac3.ddlapp.ui.theme.ScriptTypeface.get(this, semibold = true)
            com.gammac3.ddlapp.ui.theme.ScriptTypeface.get(this, faceWeight = 500)
            com.gammac3.ddlapp.ui.theme.ScriptTypeface.getMono(this, 400)
            com.gammac3.ddlapp.ui.theme.ScriptTypeface.getMono(this, 700)
        }.apply { isDaemon = true }.start()
    }
}
