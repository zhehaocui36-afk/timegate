package com.timegate.app.domain.gate

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * UT：闸门状态机迁移（R-40 / R-44 / R-45）。
 *
 * 覆盖：全链路迁移、每步「直接退出」、非法跳转、再继续回时长、替代三选、时长/意图边界。
 */
class GateReducerTest {

    private fun stateAt(step: GateStep): GateState = when (step) {
        GateStep.IDLE -> GateState.IDLE
        GateStep.DURATION -> GateState(GateStep.DURATION, packageName = "com.a")
        GateStep.INTENT -> GateState(GateStep.INTENT, packageName = "com.a", durationMinutes = 5)
        GateStep.ALTERNATIVE -> GateState(GateStep.ALTERNATIVE, packageName = "com.a", durationMinutes = 5, intentText = "回消息")
        GateStep.IN_USE -> GateState(GateStep.IN_USE, packageName = "com.a", durationMinutes = 5, intentText = "回消息", alternativeText = "倒杯水")
        GateStep.TIMEOUT -> GateState(GateStep.TIMEOUT, packageName = "com.a", durationMinutes = 5, intentText = "回消息", alternativeText = "倒杯水")
    }

    // ---- 开闸 ----

    @Test
    fun `IDLE 开闸进入时长步`() {
        val r = GateReducer.reduce(GateState.IDLE, GateEvent.Open("com.a"))
        assertEquals(GateStep.DURATION, r.state.step)
        assertEquals("com.a", r.state.packageName)
        assertEquals(GateAction.NONE, r.action)
    }

    @Test
    fun `非 IDLE 开闸被忽略`() {
        val busy = stateAt(GateStep.IN_USE)
        val r = GateReducer.reduce(busy, GateEvent.Open("com.b"))
        assertEquals(busy, r.state) // 无变化
    }

    // ---- 时长（R-41）----

    @Test
    fun `选时长进入意图步并夹取边界`() {
        assertEquals(1, GateReducer.reduce(stateAt(GateStep.DURATION), GateEvent.ChooseDuration(0)).state.durationMinutes)
        assertEquals(120, GateReducer.reduce(stateAt(GateStep.DURATION), GateEvent.ChooseDuration(999)).state.durationMinutes)
        assertEquals(15, GateReducer.reduce(stateAt(GateStep.DURATION), GateEvent.ChooseDuration(15)).state.durationMinutes)
        val r = GateReducer.reduce(stateAt(GateStep.DURATION), GateEvent.ChooseDuration(5))
        assertEquals(GateStep.INTENT, r.state.step)
    }

    // ---- 意图（R-42）----

    @Test
    fun `意图不足两字不前进`() {
        assertEquals(GateStep.INTENT, GateReducer.reduce(stateAt(GateStep.INTENT), GateEvent.EnterIntent("回")).state.step)
        assertEquals(GateStep.INTENT, GateReducer.reduce(stateAt(GateStep.INTENT), GateEvent.EnterIntent("  ")).state.step)
    }

    @Test
    fun `意图满两字进入替代步并去空格`() {
        val r = GateReducer.reduce(stateAt(GateStep.INTENT), GateEvent.EnterIntent("  回消息  "))
        assertEquals(GateStep.ALTERNATIVE, r.state.step)
        assertEquals("回消息", r.state.intentText)
    }

    // ---- 替代三选（R-43）----

    @Test
    fun `还是想打开放行进入计时`() {
        val r = GateReducer.reduce(stateAt(GateStep.ALTERNATIVE), GateEvent.ChooseAlternative(GateAlternative.OPEN_ANYWAY, "倒杯水"))
        assertEquals(GateStep.IN_USE, r.state.step)
        assertEquals(GateAction.RECORD_PASSED, r.action)
    }

    @Test
    fun `我先去做记放弃回到空闲`() {
        val r = GateReducer.reduce(stateAt(GateStep.ALTERNATIVE), GateEvent.ChooseAlternative(GateAlternative.DO_SOMETHING_ELSE, "倒杯水"))
        assertEquals(GateStep.IDLE, r.state.step)
        assertEquals(GateAction.RECORD_ABANDONED_ALTERNATIVE, r.action)
    }

    // ---- 每步直接退出（R-44）----

    @Test
    fun `时长步直接退出记放弃`() {
        val r = GateReducer.reduce(stateAt(GateStep.DURATION), GateEvent.Exit)
        assertEquals(GateStep.IDLE, r.state.step)
        assertEquals(GateAction.RECORD_ABANDONED_DURATION, r.action)
    }

    @Test
    fun `意图步直接退出记放弃`() {
        val r = GateReducer.reduce(stateAt(GateStep.INTENT), GateEvent.Exit)
        assertEquals(GateStep.IDLE, r.state.step)
        assertEquals(GateAction.RECORD_ABANDONED_INTENT, r.action)
    }

    @Test
    fun `替代步直接退出记放弃`() {
        val r = GateReducer.reduce(stateAt(GateStep.ALTERNATIVE), GateEvent.Exit)
        assertEquals(GateStep.IDLE, r.state.step)
        assertEquals(GateAction.RECORD_ABANDONED_ALTERNATIVE, r.action)
    }

    // ---- 计时 / 到时 ----

    @Test
    fun `归零进入到时`() {
        val r = GateReducer.reduce(stateAt(GateStep.IN_USE), GateEvent.Timeout)
        assertEquals(GateStep.TIMEOUT, r.state.step)
    }

    @Test
    fun `提前结束回到空闲`() {
        val r = GateReducer.reduce(stateAt(GateStep.IN_USE), GateEvent.EarlyFinish)
        assertEquals(GateStep.IDLE, r.state.step)
    }

    // ---- 时间到三出口 ----

    @Test
    fun `再继续回到时长弹窗并清空旧选择`() {
        val r = GateReducer.reduce(stateAt(GateStep.TIMEOUT), GateEvent.ContinueAgain)
        assertEquals(GateStep.DURATION, r.state.step)
        assertEquals(null, r.state.durationMinutes)
        assertEquals(null, r.state.intentText)
        assertEquals("com.a", r.state.packageName) // 保留包名
    }

    @Test
    fun `退出回桌面回到空闲`() {
        assertEquals(GateStep.IDLE, GateReducer.reduce(stateAt(GateStep.TIMEOUT), GateEvent.ExitToHome).state.step)
    }

    @Test
    fun `转去专注回到空闲并触发专注`() {
        val r = GateReducer.reduce(stateAt(GateStep.TIMEOUT), GateEvent.StartFocus)
        assertEquals(GateStep.IDLE, r.state.step)
        assertEquals(GateAction.START_FOCUS, r.action)
    }

    // ---- 非法跳转（R-45）----

    @Test
    fun `不存在时长直达替代的路径`() {
        // 时长步直接 EnterIntent 无效（必须先 ChooseDuration）
        val r = GateReducer.reduce(stateAt(GateStep.DURATION), GateEvent.EnterIntent("回消息"))
        assertEquals(GateStep.DURATION, r.state.step)
    }

    @Test
    fun `空闲步直接退出无效`() {
        assertEquals(GateStep.IDLE, GateReducer.reduce(GateState.IDLE, GateEvent.Exit).state.step)
    }

    @Test
    fun `计时中直接退出无效`() {
        // 「直接退出」只在前三问有效；计时中退出走 EarlyFinish（R-53）
        val busy = stateAt(GateStep.IN_USE)
        assertEquals(busy, GateReducer.reduce(busy, GateEvent.Exit).state)
    }

    // ---- 其余非法迁移：一律原样返回、不产生副作用（R-45）----

    @Test
    fun `非时长步选时长无效`() {
        val busy = stateAt(GateStep.IN_USE)
        assertEquals(busy, GateReducer.reduce(busy, GateEvent.ChooseDuration(15)).state)
    }

    @Test
    fun `非意图步提交意图无效`() {
        val alt = stateAt(GateStep.ALTERNATIVE)
        assertEquals(alt, GateReducer.reduce(alt, GateEvent.EnterIntent("再说一句")).state)
    }

    @Test
    fun `非替代步选替代无效`() {
        val busy = stateAt(GateStep.IN_USE)
        assertEquals(
            busy,
            GateReducer.reduce(busy, GateEvent.ChooseAlternative(GateAlternative.OPEN_ANYWAY, null)).state,
        )
    }

    @Test
    fun `非计时步归零无效`() {
        val duration = stateAt(GateStep.DURATION)
        assertEquals(duration, GateReducer.reduce(duration, GateEvent.Timeout).state)
    }

    @Test
    fun `非计时步提前结束无效`() {
        val timeout = stateAt(GateStep.TIMEOUT)
        assertEquals(timeout, GateReducer.reduce(timeout, GateEvent.EarlyFinish).state)
    }

    @Test
    fun `非到时步的三个出口都无效`() {
        val busy = stateAt(GateStep.IN_USE)
        assertEquals(busy, GateReducer.reduce(busy, GateEvent.ContinueAgain).state)
        assertEquals(busy, GateReducer.reduce(busy, GateEvent.ExitToHome).state)
        assertEquals(busy, GateReducer.reduce(busy, GateEvent.StartFocus).state)
    }

    @Test
    fun `空闲步的时间信号全部无效`() {
        assertEquals(GateStep.IDLE, GateReducer.reduce(GateState.IDLE, GateEvent.Timeout).state.step)
        assertEquals(GateStep.IDLE, GateReducer.reduce(GateState.IDLE, GateEvent.EarlyFinish).state.step)
        assertEquals(GateStep.IDLE, GateReducer.reduce(GateState.IDLE, GateEvent.ContinueAgain).state.step)
        assertEquals(GateStep.IDLE, GateReducer.reduce(GateState.IDLE, GateEvent.ExitToHome).state.step)
        assertEquals(GateStep.IDLE, GateReducer.reduce(GateState.IDLE, GateEvent.StartFocus).state.step)
        assertEquals(GateAction.NONE, GateReducer.reduce(GateState.IDLE, GateEvent.StartFocus).action)
    }
}
