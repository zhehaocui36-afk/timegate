package com.timegate.app.domain.gate

/**
 * 闸门归约器（R-40）。
 *
 * 纯函数：`reduce(state, event) → GateResult(newState, action)`。`action` 描述本次迁移
 * 需要的外部副作用（落库 / 放行 / 转专注），供上层决定如何记录，保证「每步直接退出
 * 记 abandoned、不扣时长」（R-44）、「替代三选」（R-43）等语义在状态机层面可被单测。
 *
 * 非法事件（当前步骤不匹配）一律原样返回、不产生副作用，因此不存在非法跳转（R-40）。
 */
enum class GateAction {
    /** 继续流程，无副作用。 */
    NONE,

    /** 放行进入计时：记 gate_log(PASSED) 并启动计时。 */
    RECORD_PASSED,

    /** 时长步「直接退出」。 */
    RECORD_ABANDONED_DURATION,

    /** 意图步「直接退出」。 */
    RECORD_ABANDONED_INTENT,

    /** 替代步「直接退出」或「我先去做」。 */
    RECORD_ABANDONED_ALTERNATIVE,

    /** 转去 10 分钟短专注。 */
    START_FOCUS,
}

data class GateResult(
    val state: GateState,
    val action: GateAction = GateAction.NONE,
)

object GateReducer {

    /** 自定义时长下限（分钟，R-41）。 */
    const val MIN_DURATION_MINUTES = 1

    /** 自定义时长上限（分钟，R-41）。 */
    const val MAX_DURATION_MINUTES = 120

    /** 意图最短字数（去首尾空格后，R-42）。 */
    const val MIN_INTENT_LENGTH = 2

    /** 预设时长档位（R-41）。 */
    val PRESET_DURATION_MINUTES = listOf(5, 15)

    fun reduce(state: GateState, event: GateEvent): GateResult = when (event) {
        is GateEvent.Open ->
            if (state.step == GateStep.IDLE) {
                GateResult(GateState(GateStep.DURATION, packageName = event.packageName))
            } else {
                GateResult(state)
            }

        is GateEvent.ChooseDuration ->
            if (state.step == GateStep.DURATION) {
                GateResult(
                    state.copy(
                        step = GateStep.INTENT,
                        durationMinutes = event.minutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES),
                    ),
                )
            } else {
                GateResult(state)
            }

        is GateEvent.EnterIntent ->
            if (state.step == GateStep.INTENT) {
                val trimmed = event.text.trim()
                if (trimmed.length < MIN_INTENT_LENGTH) {
                    GateResult(state) // 意图不足 2 字：不前进（R-42）
                } else {
                    GateResult(state.copy(step = GateStep.ALTERNATIVE, intentText = trimmed))
                }
            } else {
                GateResult(state)
            }

        is GateEvent.ChooseAlternative ->
            if (state.step == GateStep.ALTERNATIVE) {
                when (event.choice) {
                    GateAlternative.OPEN_ANYWAY ->
                        GateResult(
                            state.copy(step = GateStep.IN_USE, alternativeText = event.alternativeText),
                            GateAction.RECORD_PASSED,
                        )
                    GateAlternative.DO_SOMETHING_ELSE ->
                        GateResult(GateState.IDLE, GateAction.RECORD_ABANDONED_ALTERNATIVE)
                }
            } else {
                GateResult(state)
            }

        GateEvent.Exit -> when (state.step) {
            GateStep.DURATION -> GateResult(GateState.IDLE, GateAction.RECORD_ABANDONED_DURATION)
            GateStep.INTENT -> GateResult(GateState.IDLE, GateAction.RECORD_ABANDONED_INTENT)
            GateStep.ALTERNATIVE -> GateResult(GateState.IDLE, GateAction.RECORD_ABANDONED_ALTERNATIVE)
            else -> GateResult(state)
        }

        GateEvent.Timeout ->
            if (state.step == GateStep.IN_USE) GateResult(state.copy(step = GateStep.TIMEOUT))
            else GateResult(state)

        GateEvent.EarlyFinish ->
            if (state.step == GateStep.IN_USE) GateResult(GateState.IDLE)
            else GateResult(state)

        GateEvent.ContinueAgain ->
            if (state.step == GateStep.TIMEOUT) {
                GateResult(
                    state.copy(step = GateStep.DURATION, durationMinutes = null, intentText = null, alternativeText = null),
                )
            } else {
                GateResult(state)
            }

        GateEvent.ExitToHome ->
            if (state.step == GateStep.TIMEOUT) GateResult(GateState.IDLE)
            else GateResult(state)

        GateEvent.StartFocus ->
            if (state.step == GateStep.TIMEOUT) GateResult(GateState.IDLE, GateAction.START_FOCUS)
            else GateResult(state)
    }
}
