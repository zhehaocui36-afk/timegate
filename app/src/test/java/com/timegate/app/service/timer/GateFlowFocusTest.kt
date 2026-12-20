package com.timegate.app.service.timer

import com.timegate.app.data.local.GateOutcome
import com.timegate.app.data.repo.FakeTimeGateRepository
import com.timegate.app.domain.gate.GateAction
import com.timegate.app.domain.gate.GateAlternative
import com.timegate.app.domain.gate.GateEvent
import com.timegate.app.domain.time.Clock
import com.timegate.app.domain.time.DayKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * UT 补充：闸门流程的专注分支与落库边界（R-63 / R-44 / R-52 / R-53）。
 *
 * [GateFlowTest] 已覆盖「三问 → 放行 / 放弃」，本类补齐：
 * - 到时页「转去专注」→ 插入 10 分钟 `focus_session`，不产生 usage_session；
 * - 意图步「直接退出」→ gate_log 保留已填时长与意图；
 * - 到时页「退出」→ 不新增任何落库；
 * - `finishSession` 的空会话 / 重复调用边界。
 */
class GateFlowFocusTest {

    private class FakeClock(var now: Long) : Clock {
        override fun nowMillis(): Long = now
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
    }

    private val repo = FakeTimeGateRepository()
    private val clock = FakeClock(1_760_000_000_000L)
    private val flow = GateFlow(repo, clock)

    private fun dayKey(): String = DayKey.of(clock.now, clock.zone())

    private suspend fun walkToAlternative(duration: Int = 5, intent: String = "回消息") {
        flow.handle(GateEvent.Open("com.a"))
        flow.handle(GateEvent.ChooseDuration(duration))
        flow.handle(GateEvent.EnterIntent(intent))
    }

    @Test
    fun `到时页转去专注插入十分钟会话且不产生使用会话`() = runBlocking {
        walkToAlternative()
        flow.handle(GateEvent.ChooseAlternative(GateAlternative.OPEN_ANYWAY, "倒杯水"))
        flow.handle(GateEvent.Timeout)

        val action = flow.handle(GateEvent.StartFocus)

        assertEquals(GateAction.START_FOCUS, action)
        val focus = repo.observeFocusSessions().first()
        assertEquals(1, focus.size)
        assertEquals(GateFlow.FOCUS_MINUTES, focus.first().plannedMinutes)
        assertEquals(10, focus.first().plannedMinutes)
        assertFalse(focus.first().completed)
        assertNull(focus.first().endedAt)
        assertEquals(dayKey(), focus.first().dayKey)
        assertNotNull("专注不应清掉当前使用会话", flow.activeSession.value)
    }

    @Test
    fun `意图步直接退出保留已选时长`() = runBlocking {
        flow.handle(GateEvent.Open("com.a"))
        flow.handle(GateEvent.ChooseDuration(15))

        val action = flow.handle(GateEvent.Exit)

        assertEquals(GateAction.RECORD_ABANDONED_INTENT, action)
        val log = repo.getGateLogs(dayKey()).single()
        assertEquals(GateOutcome.ABANDONED_INTENT, log.outcome)
        assertEquals(15, log.durationMinutes)
        assertNull("意图步还没提交文本", log.intent)
        assertNull(log.alternative)
        assertTrue(repo.getUsageSessions(dayKey()).isEmpty())
        assertTrue(repo.observeFocusSessions().first().isEmpty())
    }

    @Test
    fun `替代步直接退出保留意图与时长`() = runBlocking {
        walkToAlternative(duration = 15, intent = " 回消息 ")

        val action = flow.handle(GateEvent.Exit)

        assertEquals(GateAction.RECORD_ABANDONED_ALTERNATIVE, action)
        val log = repo.getGateLogs(dayKey()).single()
        assertEquals(15, log.durationMinutes)
        assertEquals("回消息", log.intent)
        assertNull(log.alternative)
        assertTrue("abandoned 不写 usage_session", repo.getUsageSessions(dayKey()).isEmpty())
    }

    @Test
    fun `到时页退出不新增任何落库`() = runBlocking {
        walkToAlternative()
        flow.handle(GateEvent.ChooseAlternative(GateAlternative.OPEN_ANYWAY, null))
        flow.handle(GateEvent.Timeout)
        val logsBefore = repo.getGateLogs(dayKey()).size
        val sessionsBefore = repo.getUsageSessions(dayKey()).size

        val action = flow.handle(GateEvent.ExitToHome)

        assertEquals(GateAction.NONE, action)
        assertEquals(logsBefore, repo.getGateLogs(dayKey()).size)
        assertEquals(sessionsBefore, repo.getUsageSessions(dayKey()).size)
    }

    @Test
    fun `再继续回到时长步且已结束会话不重复计入`() = runBlocking {
        walkToAlternative()
        flow.handle(GateEvent.ChooseAlternative(GateAlternative.OPEN_ANYWAY, null))
        flow.handle(GateEvent.Timeout)
        flow.finishSession(5)

        flow.handle(GateEvent.ContinueAgain)
        flow.finishSession(9) // 已无活动会话，应静默

        assertEquals("重复结束不得累加", 5, repo.getDaySummary(dayKey())?.totalMinutes)
        assertEquals(1, repo.getUsageSessions(dayKey()).size)
    }

    @Test
    fun `结束会话写入实际分钟并只累加一次`() = runBlocking {
        walkToAlternative()
        flow.handle(GateEvent.ChooseAlternative(GateAlternative.OPEN_ANYWAY, null))

        clock.now += 3 * 60_000L
        flow.finishSession(3)
        flow.finishSession(3)

        val session = repo.getUsageSessions(dayKey()).single()
        assertEquals(3, session.actualMinutes)
        assertEquals(clock.now, session.endedAt)
        assertEquals(3, repo.getDaySummary(dayKey())?.totalMinutes)
    }
}
