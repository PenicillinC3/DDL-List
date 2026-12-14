package com.gammac3.ddlapp.data

import com.gammac3.ddlapp.logic.ReminderTimeCalculator
import com.gammac3.ddlapp.notify.AlarmScheduler
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class DdlRepository(
    private val dao: DdlDao,
    private val scheduler: AlarmScheduler,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val writeLock = Mutex()

    /** 数据变更后回调（桌面小组件等外部观察者刷新用）；默认 null，不影响既有构造签名。 */
    var onChanged: (() -> Unit)? = null

    fun observeAll(): Flow<List<DdlEntity>> = dao.observeAll()

    fun observeCompletionEvents(): Flow<List<DdlCompletion>> = dao.observeCompletionEvents()

    suspend fun upsert(entity: DdlEntity): Long = write {
        val previous = if (entity.id == 0L) null else dao.byId(entity.id)
        val id = if (entity.id == 0L) dao.insert(entity) else {
            // Room @Update 对已删除的行影响 0 行；撤销删除时须以原 id 重新插入。
            if (dao.update(entity) == 0) dao.insert(entity) else entity.id
        }
        scheduleReminders(entity.copy(id = id), previous?.leadsMinutes.orEmpty())
        onChanged?.invoke()
        id
    }

    /** 返回被删实体（供撤销还原），不存在则 null。 */
    suspend fun delete(id: Long): DdlEntity? = write {
        val entity = dao.byId(id) ?: return@write null
        dao.deleteById(id)
        scheduler.cancelAll(id, entity.leadsMinutes)
        onChanged?.invoke()
        entity
    }

    suspend fun setDone(id: Long, done: Boolean): Unit = write {
        val entity = dao.byId(id) ?: return@write
        if (!dao.setCompletion(id, done, clock(), entity.title)) return@write
        scheduleReminders(entity.copy(isDone = done))
        onChanged?.invoke()
    }

    private fun scheduleReminders(entity: DdlEntity, previousLeads: List<Long> = emptyList()) {
        scheduler.cancelAll(entity.id, (entity.leadsMinutes + previousLeads).distinct())
        if (entity.isDone || entity.muted) return
        val triggers = ReminderTimeCalculator.futureTriggers(entity.deadlineEpochMillis, entity.leadsMinutes, clock())
        if (triggers.isNotEmpty()) scheduler.schedule(entity.id, triggers)
    }

    suspend fun rescheduleAll(): Unit = write {
        dao.allActive().forEach { scheduleReminders(it) }
    }

    /** 忽略已排队但在送达前已删除、完成、静音或改期的提醒。 */
    suspend fun reminderTitle(id: Long, lead: Long, scheduledAt: Long?): String? {
        val entity = dao.byId(id) ?: return null
        if (entity.isDone || entity.muted || (lead != 0L && lead !in entity.leadsMinutes)) return null
        val currentTrigger = ReminderTimeCalculator.triggerAt(entity.deadlineEpochMillis, lead) ?: return null
        if (scheduledAt != null && scheduledAt != currentTrigger) return null
        return entity.title.takeIf(String::isNotBlank)
    }

    /** 全量条目（含已完成/静音）打包为备份 JSON v1。 */
    suspend fun exportJson(): String = DdlBackup.toJson(dao.all(), clock())

    /**
     * 备份导入：先整体校验（fromJson 抛 IllegalArgumentException → 上层提示，库不动），
     * 在 Room 事务中落库，提交后再更新系统闹钟。
     */
    suspend fun importBackup(text: String, replace: Boolean): DdlBackup.ImportResult {
        val parsed = DdlBackup.fromJson(text)
        return write {
            val result = if (replace) {
                val replacement = dao.replaceFromBackup(parsed)
                replacement.removed.forEach { scheduler.cancelAll(it.id, it.leadsMinutes) }
                replacement.result
            } else {
                dao.appendFromBackup(parsed)
            }
            if (result.affected > 0) dao.allActive().forEach { scheduleReminders(it) }
            onChanged?.invoke()
            result
        }
    }

    private suspend fun <T> write(block: suspend () -> T): T = writeLock.withLock {
        currentCoroutineContext().ensureActive()
        // Once writing starts, keep the database and alarm changes together even if the UI leaves.
        withContext(NonCancellable) { block() }
    }
}
