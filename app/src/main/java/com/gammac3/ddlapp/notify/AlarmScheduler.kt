package com.gammac3.ddlapp.notify

import com.gammac3.ddlapp.logic.TriggerPoint

interface AlarmScheduler {
    /** 排入未来触发点。调用方负责先取消旧触发点。 */
    fun schedule(ddlId: Long, triggers: List<TriggerPoint>)

    /** 撤销到期提醒和已保存的提前提醒，包括从备份导入的提前量。 */
    fun cancelAll(ddlId: Long, leads: List<Long>)

    /** 当前是否可排精确闹钟（Android 12+ 需要用户授权）；UI 横幅据此提示。 */
    fun canScheduleExact(): Boolean
}
