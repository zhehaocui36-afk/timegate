package com.timegate.app.service.timer

import com.timegate.app.data.local.DaySummaryEntity
import com.timegate.app.data.local.FocusSessionEntity
import com.timegate.app.data.local.GateLogEntity
import com.timegate.app.data.local.GateOutcome
import com.timegate.app.data.local.UsageSessionEntity
import com.timegate.app.data.repo.TimeGateRepository
import com.timegate.app.domain.gate.GateAction
import com.timegate.app.domain.gate.GateEvent
import com.timegate.app.domain.gate.GateState
import com.timegate.app.domain.gate.GateReducer
import com.timegate.app.domain.gate.GateStep
import com.timegate.app.domain.time.Clock
import com.timegate.app.domain.time.DayKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 闸门流程核心：状态机 + 落库（R-40 / R-43 / R-44 / R-52 / R-53）。
 *
 * 面向 [TimeGateRepository] 与 [Clock]，可在 JVM 单测中用
 * [com.timegate.app.data.repo.FakeTimeGateRepository] + Fake 时钟直接验证
 * 「直接退出 / 我先去做 → 只写 gate_log、不写 usage_session」。
 *
 * 口径：
 * - 放行（PASSED）→ 写 gate_log(PASSED) + usage_session(只写 startedAt，不存剩余秒，R-52)；
 * - abandoned → 只写 gate_log(abandoned)，**不写 usage_session**（不扣时长，R-43/R-44）；
 * - [finishSession] → 写 endedAt + actualMinutes，并累加到 day_summary。
 */
class GateFlow(
    private val repo: TimeGateRepository,
    private val clock: Clock,
) {
    private val _state = MutableStateFlow(GateState.IDLE)
    val state: StateFlow<GateState> = _state.asStateFlow()

    private val _activeSession = MutableStateFlow<UsageSessionEntity?>(null)
    val activeSession: StateFlow<UsageSessionEntity?> = _activeSession.asStateFlow()

    /** 开闸时刻（epoch millis），用于 gate_log 的 openedAt。 */
    private var openedAtMillis = 0L

    /**
     * 处理一个事件：推进状态机并执行对应落库。返回本次迁移的 [GateAction]。
     * 非线程安全；由调用方（GateController）串行化。
     */
    suspend fun handle(event: GateEvent): GateAction {
        val before = _state.value
        val result = GateReducer.reduce(before, event)
        _state.value = result.state

        when (result.action) {
            GateAction.RECORD_PASSED -> {
                val pkg = result.state.packageName ?: return result.action
                val duration = result.state.durationMinutes ?: return result.action
                val intentText = result.state.intentText ?: return result.action
                val now = clock.nowMillis()
                repo.insertGateLog(
                    GateLogEntity(
                        packageName = pkg,
                        dayKey = DayKey.of(now, clock.zone()),
                        openedAt = openedAtMillis,
                        closedAt = now,
                        durationMinutes = duration,
                        intent = intentText,
                        alternative = result.state.alternativeText,
                        outcome = GateOutcome.PASSED,
                    ),
                )
                _activeSession.value = startSession(pkg, duration)
            }

            GateAction.RECORD_ABANDONED_DURATION,
            GateAction.RECORD_ABANDONED_INTENT,
            GateAction.RECORD_ABANDONED_ALTERNATIVE -> {
                val pkg = before.packageName ?: return result.action
                val outcome = result.action.toAbandonedOutcome() ?: return result.action
                val now = clock.nowMillis()
                repo.insertGateLog(
                    GateLogEntity(
                        packageName = pkg,
                        dayKey = DayKey.of(now, clock.zone()),
                        openedAt = openedAtMillis,
                        closedAt = now,
                        durationMinutes = before.durationMinutes,
                        intent = before.intentText,
                        alternative = before.alternativeText,
                        outcome = outcome,
                    ),
                )
                // 注意：abandoned 不写 usage_session —— 不扣时长。
            }

            GateAction.START_FOCUS -> {
                val now = clock.nowMillis()
                repo.insertFocusSession(
                    FocusSessionEntity(
                        dayKey = DayKey.of(now, clock.zone()),
                        startedAt = now,
                        endedAt = null,
                        plannedMinutes = FOCUS_MINUTES,
                        completed = false,
                    ),
                )
            }

            GateAction.NONE -> Unit
        }

        if (event is GateEvent.Open && result.state.step == GateStep.DURATION) {
            openedAtMillis = clock.nowMillis()
        }
        return result.action
    }

    /**
     * 结束当前会话：写 endedAt + actualMinutes，累加 day_summary（到时记满额、提前结束记实际）。
     */
    suspend fun finishSession(actualMinutes: Int) {
        val session = _activeSession.value ?: return
        val now = clock.nowMillis()
        repo.updateUsageSession(session.copy(endedAt = now, actualMinutes = actualMinutes))
        val dayKey = session.dayKey
        val prev = repo.getDaySummary(dayKey)?.totalMinutes ?: 0
        repo.upsertDaySummary(DaySummaryEntity(dayKey, prev + actualMinutes))
        _activeSession.value = null
    }

    private suspend fun startSession(packageName: String, plannedMinutes: Int): UsageSessionEntity {
        val now = clock.nowMillis()
        val session = UsageSessionEntity(
            packageName = packageName,
            dayKey = DayKey.of(now, clock.zone()),
            startedAt = now,
            leftAt = null,
            endedAt = null,
            plannedMinutes = plannedMinutes,
            actualMinutes = null,
        )
        val id = repo.insertUsageSession(session)
        return session.copy(id = id)
    }

    private fun GateAction.toAbandonedOutcome(): GateOutcome? = when (this) {
        GateAction.RECORD_ABANDONED_DURATION -> GateOutcome.ABANDONED_DURATION
        GateAction.RECORD_ABANDONED_INTENT -> GateOutcome.ABANDONED_INTENT
        GateAction.RECORD_ABANDONED_ALTERNATIVE -> GateOutcome.ABANDONED_ALTERNATIVE
        else -> null
    }

    companion object {
        /** 到时页「转去专注」的短专注时长（分钟，R-63）。 */
        const val FOCUS_MINUTES = 10
    }
}
