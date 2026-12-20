package com.timegate.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * IT-01 · Room 五表 DAO（R-80 / R-82）。
 *
 * 判据（docs/TEST-PLAN.md §3.2）：五表 CRUD 全绿；清空后重建可写。
 *
 * 用 [Room.inMemoryDatabaseBuilder] 跑 CRUD，避免污染设备上的真实 `timegate.db`；
 * 「清空 = 删库重建」单独用真实文件库验证（会清空*测试设备*上的 `timegate.db`，与 R-82 语义一致）。
 */
@RunWith(AndroidJUnit4::class)
class RoomDaoInstrumentedTest {

    private lateinit var context: Context
    private lateinit var db: TimeGateDatabase

    private val day = "2026-12-08"

    private fun app(pkg: String, managed: Boolean) = AppPolicyEntity(
        packageName = pkg,
        displayName = pkg.substringAfterLast('.'),
        shortLabel = pkg.take(1),
        quotaMinutes = 30,
        managed = managed,
    )

    private fun session(pkg: String) = UsageSessionEntity(
        packageName = pkg,
        dayKey = day,
        startedAt = 1_000L,
        leftAt = null,
        endedAt = null,
        plannedMinutes = 5,
        actualMinutes = null,
    )

    private fun gateLog(outcome: GateOutcome, pkg: String = "com.a") = GateLogEntity(
        packageName = pkg,
        dayKey = day,
        openedAt = 1_000L,
        closedAt = 2_000L,
        durationMinutes = 5,
        intent = "回消息",
        alternative = "倒杯水",
        outcome = outcome,
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TimeGateDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ---- 1. app_policy ----

    @Test
    fun appPolicy_增删改名与受管筛选() = runBlocking {
        val dao = db.appPolicyDao()
        dao.upsert(app("com.a", managed = true))
        dao.upsert(app("com.b", managed = false))
        dao.upsert(app("com.b", managed = false)) // REPLACE 覆盖，不报主键冲突

        assertEquals(listOf("com.a"), dao.getManagedApps().map { it.packageName })
        assertEquals(listOf("com.a"), dao.observeManagedApps().first().map { it.packageName })

        dao.rename("com.a", "改成名字")
        assertEquals("改成名字", dao.getApp("com.a")?.displayName)

        dao.setManaged("com.a", false)
        assertTrue(dao.getManagedApps().isEmpty())

        dao.delete(app("com.a", managed = false))
        assertNull(dao.getApp("com.a"))
        assertNotNull("未受管行仍应保留", dao.getApp("com.b"))
    }

    // ---- 2. usage_session ----

    @Test
    fun usageSession_插入读回与结束更新() = runBlocking {
        val dao = db.usageSessionDao()
        val id = dao.insert(session("com.a"))
        assertTrue("自增主键应 > 0", id > 0)

        val rows = dao.getForDay(day)
        assertEquals(1, rows.size)
        assertEquals(1, dao.observeForDay(day).first().size)
        assertNull(rows.first().endedAt)
        assertNull(rows.first().actualMinutes)

        dao.update(rows.first().copy(endedAt = 9_999L, actualMinutes = 4))
        val updated = dao.getForDay(day).first()
        assertEquals(9_999L, updated.endedAt)
        assertEquals(4, updated.actualMinutes)

        assertTrue("按 day_key 隔离", dao.getForDay("2026-12-09").isEmpty())
    }

    // ---- 3. gate_log ----

    @Test
    fun gateLog_插入计数与放弃筛选() = runBlocking {
        val dao = db.gateLogDao()
        dao.insert(gateLog(GateOutcome.PASSED))
        dao.insert(gateLog(GateOutcome.ABANDONED_DURATION, pkg = "com.b"))
        dao.insert(gateLog(GateOutcome.ABANDONED_INTENT, pkg = "com.c"))
        dao.insert(gateLog(GateOutcome.ABANDONED_ALTERNATIVE, pkg = "com.d"))

        assertEquals(4, dao.countForDay(day))
        assertEquals("三种 abandoned 都应计入", 3, dao.countAbandonedForDay(day))
        assertEquals(4, dao.getForDay(day).size)
        assertEquals(4, dao.observeForDay(day).first().size)
        assertEquals(0, dao.countForDay("2026-12-09"))
    }

    // ---- 4. focus_session ----

    @Test
    fun focusSession_插入与完成更新() = runBlocking {
        val dao = db.focusSessionDao()
        val id = dao.insert(
            FocusSessionEntity(dayKey = day, startedAt = 1_000L, endedAt = null, plannedMinutes = 25, completed = false),
        )
        assertTrue(id > 0)

        val rows = dao.getAll()
        assertEquals(1, rows.size)
        assertEquals(25, rows.first().plannedMinutes)
        assertFalse(rows.first().completed)

        dao.update(rows.first().copy(endedAt = 2_000L, completed = true))
        val updated = dao.observeAll().first().first()
        assertEquals(2_000L, updated.endedAt)
        assertTrue(updated.completed)
    }

    // ---- 5. day_summary ----

    @Test
    fun daySummary_覆盖写与最近N天() = runBlocking {
        val dao = db.daySummaryDao()
        dao.upsert(DaySummaryEntity(day, 10))
        dao.upsert(DaySummaryEntity(day, 12)) // REPLACE 覆盖
        assertEquals(12, dao.get(day)?.totalMinutes)
        assertEquals(12, dao.observe(day).first()?.totalMinutes)

        dao.upsert(DaySummaryEntity("2026-12-07", 5))
        dao.upsert(DaySummaryEntity("2026-12-06", 3))
        assertEquals(
            listOf("2026-12-08", "2026-12-07", "2026-12-06"),
            dao.getRecent(7).map { it.dayKey },
        )
        assertEquals(1, dao.getRecent(1).size)

        assertNull(dao.get("2026-01-01"))
    }

    // ---- 6. 清空 = 删库重建（R-82）----

    @Test
    fun 清空后重建可写() = runBlocking {
        // 用真实文件库（固定 DATABASE_NAME）验证 destroy 语义；会清掉测试设备上的历史数据。
        val real = TimeGateDatabase.getInstance(context)
        real.daySummaryDao().upsert(DaySummaryEntity("2026-12-08", 99))
        assertEquals(99, real.daySummaryDao().get("2026-12-08")?.totalMinutes)

        TimeGateDatabase.destroy(context)

        val rebuilt = TimeGateDatabase.getInstance(context)
        assertNull("删库重建后旧数据应消失", rebuilt.daySummaryDao().get("2026-12-08"))
        rebuilt.daySummaryDao().upsert(DaySummaryEntity("2026-12-09", 7))
        assertEquals(7, rebuilt.daySummaryDao().get("2026-12-09")?.totalMinutes)
    }
}
