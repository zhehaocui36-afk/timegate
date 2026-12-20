package com.timegate.app.service.timer

import com.timegate.app.data.local.GateOutcome
import com.timegate.app.data.repo.FakeTimeGateRepository
import com.timegate.app.domain.gate.GateAction
import com.timegate.app.domain.gate.GateAlternative
import com.timegate.app.domain.gate.GateEvent
import com.timegate.app.domain.time.Clock
import com.timegate.app.domain.time.DayKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * UT：闸门落库核心（R-43 / R-44）。
 *
 * 用 [FakeTimeGateRepository] + Fake 时钟验证：
 * - 「直接退出 / 我先去做」→ 只写 gate_log(abandoned)、**不写 usage_session**；
 * - 「还是想打开」→ gate_log(PASSED) + usage_session 开始；
 * - finishSession → 写 endedAt + actualMinutes + 累加 day_summary。
 */
class GateFlowTest {

    private class FakeClock(var now: Long) : Clock {
        override fun nowMillis(): Long = now
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
    }

    private val repo = FakeTimeGateRepository()
    private val clock = FakeClock(1_000_000L)
    private val flow = GateFlow(repo, clock)

    private fun dayKey(): String = DayKey.of(clock.now, clock.zone())

    @Test
    fun `时长步直接退出只写放弃日志不产生使用会话`() = runBlocking {
        flow.handle(GateEvent.Open("com.a"))
        val action = flow.handle(GateEvent.Exit)

        assertEquals(GateAction.RECORD_ABANDONED_DURATION, action)
        assertEquals(1, repo.getGateLogs(dayKey()).size)
        assertEquals(GateOutcome.ABANDONED_DURATION, repo.getGateLogs(dayKey()).first().outcome)
        assertTrue("abandoned 不应产生 usage_session", repo.getUsageSessions(dayKey()).isEmpty())
    }

    @Test
    fun `我先去做只写放弃日志不产生使用会话`() = runBlocking {
        flow.handle(GateEvent.Open("com.a"))
        flow.handle(GateEvent.ChooseDuration(5))
        flow.handle(GateEvent.EnterIntent("回消息"))
        val action = flow.handle(GateEvent.ChooseAlternative(GateAlternative.DO_SOMETHING_ELSE, "倒杯水"))

        assertEquals(GateAction.RECORD_ABANDONED_ALTERNATIVE, action)
        assertEquals(GateOutcome.ABANDONED_ALTERNATIVE, repo.getGateLogs(dayKey()).first().outcome)
        assertTrue("我先去做不应产生 usage_session", repo.getUsageSessions(dayKey()).isEmpty())
    }

    @Test
    fun `还是想打开记放行并开始使用会话`() = runBlocking {
        flow.handle(GateEvent.Open("com.a"))
        flow.handle(GateEvent.ChooseDuration(15))
        flow.handle(GateEvent.EnterIntent("回消息"))
        val action = flow.handle(GateEvent.ChooseAlternative(GateAlternative.OPEN_ANYWAY, "倒杯水"))

        assertEquals(GateAction.RECORD_PASSED, action)
        assertEquals(GateOutcome.PASSED, repo.getGateLogs(dayKey()).first().outcome)

        val sessions = repo.getUsageSessions(dayKey())
        assertEquals(1, sessions.size)
        assertEquals(15, sessions.first().plannedMinutes)
        assertNotNull(sessions.first().startedAt)
    }

    @Test
    fun `结束会话写入实际分钟并累加每日汇总`() = runBlocking {
        flow.handle(GateEvent.Open("com.a"))
        flow.handle(GateEvent.ChooseDuration(5))
        flow.handle(GateEvent.EnterIntent("回消息"))
        flow.handle(GateEvent.ChooseAlternative(GateAlternative.OPEN_ANYWAY, "倒杯水"))

        flow.finishSession(4)

        val session = repo.getUsageSessions(dayKey()).first()
        assertNotNull(session.endedAt)
        assertEquals(4, session.actualMinutes)
        assertEquals(4, repo.getDaySummary(dayKey())?.totalMinutes)
    }
}
