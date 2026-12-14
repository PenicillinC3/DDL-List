package com.gammac3.ddlapp.ui

import com.gammac3.ddlapp.data.DdlBackup
import com.gammac3.ddlapp.data.DdlDao
import com.gammac3.ddlapp.data.DdlEntity
import com.gammac3.ddlapp.data.DdlCompletion
import com.gammac3.ddlapp.data.DdlRepository
import com.gammac3.ddlapp.logic.TriggerPoint
import com.gammac3.ddlapp.notify.AlarmScheduler
import com.gammac3.ddlapp.ui.list.DdlDraft
import com.gammac3.ddlapp.ui.list.DdlFilter
import com.gammac3.ddlapp.ui.list.DdlListViewModel
import com.gammac3.ddlapp.ui.list.accepts
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DdlListViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val now = 200_000_000_000L

    private class FakeDdlDao : DdlDao {
        private val store = LinkedHashMap<Long, DdlEntity>()
        private val flow = MutableStateFlow<List<DdlEntity>>(emptyList())
        private val completionFlow = MutableStateFlow<List<DdlCompletion>>(emptyList())
        private fun refresh() { flow.value = store.values.toList() }
        override fun observeAll(): Flow<List<DdlEntity>> = flow
        override suspend fun insert(entity: DdlEntity): Long {
            val id = if (entity.id != 0L) entity.id else (store.keys.maxOrNull() ?: 0L) + 1
            store[id] = entity.copy(id = id); refresh(); return id
        }
        override suspend fun update(entity: DdlEntity): Int {
            if (!store.containsKey(entity.id)) return 0
            store[entity.id] = entity; refresh(); return 1
        }
        override suspend fun deleteById(id: Long) { store.remove(id); refresh() }
        override suspend fun byId(id: Long): DdlEntity? = store[id]
        override suspend fun allActive(): List<DdlEntity> = store.values.filter { !it.isDone }
        override suspend fun all(): List<DdlEntity> = store.values.toList()
        override fun observeCompletionEvents(): Flow<List<DdlCompletion>> = completionFlow
        override suspend fun updateDone(id: Long, done: Boolean): Int {
            val entity = store[id] ?: return 0
            store[id] = entity.copy(isDone = done)
            refresh()
            return 1
        }
        override suspend fun saveCompletion(completion: DdlCompletion) {
            completionFlow.value = completionFlow.value.filterNot { it.ddlId == completion.ddlId } + completion
        }
        override suspend fun deleteCompletion(ddlId: Long) {
            completionFlow.value = completionFlow.value.filterNot { it.ddlId == ddlId }
        }
    }

    private class FakeScheduler : AlarmScheduler {
        val scheduled = ConcurrentHashMap<Long, List<TriggerPoint>>()
        override fun schedule(ddlId: Long, triggers: List<TriggerPoint>) { scheduled[ddlId] = triggers }
        override fun cancelAll(ddlId: Long, leads: List<Long>) { scheduled.remove(ddlId) }
        override fun canScheduleExact(): Boolean = true
    }

    private lateinit var vm: DdlListViewModel
    private lateinit var dao: FakeDdlDao
    private lateinit var scheduler: FakeScheduler

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
        dao = FakeDdlDao()
        scheduler = FakeScheduler()
        vm = DdlListViewModel(DdlRepository(dao, scheduler) { now })
    }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `save 后列表出现新条目`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("交报告", "周报", now + 3_600_000L, listOf(5L)), null)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, vm.uiState.value.rows.size)
        assertEquals("交报告", vm.uiState.value.rows.first().title)
    }

    @Test
    fun `delete 移除并立起墓碑槽`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("A", "", now + 3_600_000L, emptyList()), null)
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        vm.delete(row)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(0, vm.uiState.value.rows.size)
        assertEquals(1, vm.uiState.value.tombstones.size)
        assertEquals(row.id, vm.uiState.value.tombstones.first().entity.id)
    }

    @Test
    fun `墓碑点撤销后消失且条目回列`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("A", "", now + 3_600_000L, emptyList()), null)
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        vm.delete(row)
        dispatcher.scheduler.advanceUntilIdle()
        vm.undoTombstone(row.id)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, vm.uiState.value.rows.size)
        assertEquals(0, vm.uiState.value.tombstones.size)
    }

    @Test
    fun `墓碑窗口走完即清场`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("A", "", now + 3_600_000L, emptyList()), null)
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        vm.delete(row)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, vm.uiState.value.tombstones.size)
        vm.gcTombstones(vm.uiState.value.tombstones.first().expiresAtMillis + 1)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(0, vm.uiState.value.tombstones.size)
    }

    @Test
    fun `全量行不随档位裁剪，筛选只标记档位`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("活跃", "", now + 3_600_000L, emptyList()), null)
        vm.save(DdlDraft("已完", "", now + 3_600_000L, emptyList()), null)
        dispatcher.scheduler.advanceUntilIdle()
        val doneRow = vm.uiState.value.rows.first { it.title == "已完" }
        vm.toggleDone(doneRow)
        dispatcher.scheduler.advanceUntilIdle()
        // 切到任意档位，rows 始终是全部两行——两页动画要各自取自己那一档
        for (f in DdlFilter.entries) {
            vm.setFilter(f)
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(f, vm.uiState.value.filter)
            assertEquals(2, vm.uiState.value.rows.size)
        }
        val rows = vm.uiState.value.rows
        assertEquals(setOf("活跃"), rows.filter { DdlFilter.ACTIVE.accepts(it) }.map { it.title }.toSet())
        assertEquals(setOf("已完"), rows.filter { DdlFilter.DONE.accepts(it) }.map { it.title }.toSet())
        assertEquals(2, rows.count { DdlFilter.ALL.accepts(it) })
    }

    @Test
    fun `连续切换筛选最终停在最后一个页签`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.setFilter(DdlFilter.ALL)
        vm.setFilter(DdlFilter.ACTIVE)
        vm.setFilter(DdlFilter.DONE)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(DdlFilter.DONE, vm.uiState.value.filter)
    }

    @Test
    fun `编辑已完成条目保持完成状态`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        val deadline = now + 3_600_000L
        vm.save(DdlDraft("A", "", deadline, emptyList()), null)
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        vm.toggleDone(row)
        dispatcher.scheduler.advanceUntilIdle()
        vm.save(DdlDraft("A2", "", deadline, emptyList()), row.id)
        dispatcher.scheduler.advanceUntilIdle()
        vm.setFilter(DdlFilter.DONE)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, vm.uiState.value.rows.count { DdlFilter.DONE.accepts(it) })
        assertEquals("A2", vm.uiState.value.rows.first().title)
        assertEquals(0, vm.uiState.value.rows.count { DdlFilter.ACTIVE.accepts(it) })
    }

    @Test
    fun `撤销删除还原原始 createdAt`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("A", "", now + 3_600_000L, emptyList()), null)
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        val before = dao.byId(row.id)!!
        vm.delete(row)
        dispatcher.scheduler.advanceUntilIdle()
        vm.undoTombstone(row.id)
        dispatcher.scheduler.advanceUntilIdle()
        val after = dao.byId(row.id)!!
        assertEquals(before.createdAt, after.createdAt)
        assertEquals(before.isDone, after.isDone)
    }

    @Test
    fun `导出生成的备份文本可回读`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("甲", "注", now + 3_600_000L, listOf(5L)), null)
        dispatcher.scheduler.advanceUntilIdle()
        val restored = DdlBackup.fromJson(vm.exportJson())
        assertEquals(1, restored.size)
        assertEquals("甲", restored.first().title)
        assertEquals("注", restored.first().note)
    }

    @Test
    fun `追加导入按软去重跳过同题同限`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("概率论", "", now + 3_600_000L, listOf()), null)
        dispatcher.scheduler.advanceUntilIdle()
        val json = DdlBackup.toJson(
            listOf(
                DdlEntity(0, "概率论", "", now + 3_600_000L, emptyList(), false, now),
                DdlEntity(0, "高数", "", now + 86_400_000L, emptyList(), false, now),
            ),
            now,
        )
        val r = vm.importJson(json, replace = false)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, r.affected)
        assertEquals(1, r.skipped)
        assertEquals(2, vm.uiState.value.rows.size)
    }

    @Test
    fun `覆盖导入清空原库写入备份条目`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("旧", "", now + 3_600_000L, listOf()), null)
        dispatcher.scheduler.advanceUntilIdle()
        val json = DdlBackup.toJson(
            listOf(
                DdlEntity(0, "新1", "", now + 10_000_000L, emptyList(), false, now),
                DdlEntity(0, "新2", "", now + 20_000_000L, emptyList(), true, now),
            ),
            now,
        )
        vm.importJson(json, replace = true)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(setOf("新1", "新2"), vm.uiState.value.rows.map { it.title }.toSet())
    }

    @Test
    fun `导入坏文件原样抛出且库不动`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        vm.save(DdlDraft("留守", "", now + 3_600_000L, listOf()), null)
        dispatcher.scheduler.advanceUntilIdle()
        val thrown = runCatching { vm.importJson("not a json", false) }.exceptionOrNull()
        assertEquals("invalid-json", thrown?.message)
        assertEquals(1, vm.uiState.value.rows.size)
    }

    // ---------- 逾期一键顺延（v1.15.0）----------

    @Test
    fun `postpone 改截止脱离逾期并重拍提醒`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        dao.insert(DdlEntity(0, "概率论", "", now - 13 * 3_600_000L, listOf(30L), false, now))
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        val target = now + 86_400_000L

        vm.postpone(row.id, target)
        dispatcher.scheduler.advanceUntilIdle()

        val after = vm.uiState.value.rows.first()
        assertEquals(target, after.deadlineMillis)
        // 组归属：顺延后不再是已过期（固定时区判定，不依赖新组落哪）
        val group = com.gammac3.ddlapp.logic.DdlGrouper
            .groupOf(after, now, java.time.ZoneId.of("UTC"))
        org.junit.Assert.assertNotEquals(com.gammac3.ddlapp.model.DdlGroup.OVERDUE, group)
        // 闹钟重排：提前量 30 分钟 → 「-30min」＋「到期时刻」两枚未来触发点
        assertEquals(2, scheduler.scheduled[row.id]!!.size)
    }

    @Test
    fun `postpone 可撤销回写原截止`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        dao.insert(DdlEntity(0, "概率论", "", now - 3_600_000L, emptyList(), false, now))
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        val target = now + 86_400_000L

        vm.postpone(row.id, target)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, vm.postponements.value.size)

        vm.undoPostpone(row.id)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(now - 3_600_000L, vm.uiState.value.rows.first().deadlineMillis)
        assertEquals(0, vm.postponements.value.size)
    }

    @Test
    fun `顺延撤销窗口走完撤销失效`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        dao.insert(DdlEntity(0, "概率论", "", now - 3_600_000L, emptyList(), false, now))
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        val target = now + 86_400_000L

        vm.postpone(row.id, target)
        dispatcher.scheduler.advanceUntilIdle()
        val expiresAt = vm.postponements.value.values.first().expiresAtMillis

        vm.gcPostponements(expiresAt + 1)
        dispatcher.scheduler.advanceUntilIdle()
        vm.undoPostpone(row.id)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(target, vm.uiState.value.rows.first().deadlineMillis) // 仍停在顺延值
        assertEquals(0, vm.postponements.value.size)                       // 槽已被清走
    }

    @Test
    fun `postpone 对已完成条目不生效`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        dao.insert(DdlEntity(0, "已完", "", now - 3_600_000L, emptyList(), true, now))
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        val old = row.deadlineMillis

        vm.postpone(row.id, now + 86_400_000L)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(old, vm.uiState.value.rows.first().deadlineMillis)
        org.junit.Assert.assertTrue(vm.postponements.value.isEmpty())
    }

    @Test
    fun `postpone 发出撤销事件含旧值新值`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect { } }
        dao.insert(DdlEntity(0, "概率论", "", now - 3_600_000L, emptyList(), false, now))
        dispatcher.scheduler.advanceUntilIdle()
        val row = vm.uiState.value.rows.first()
        val target = now + 86_400_000L

        val events = mutableListOf<com.gammac3.ddlapp.ui.list.Postponement>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.postponeEvents.collect { events.add(it) }
        }

        vm.postpone(row.id, target)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, events.size)
        assertEquals(now - 3_600_000L, events.first().oldDeadlineMillis)
        assertEquals(target, events.first().newDeadlineMillis)
    }
}
