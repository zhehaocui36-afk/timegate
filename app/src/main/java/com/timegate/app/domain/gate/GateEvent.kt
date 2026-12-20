package com.timegate.app.domain.gate

/**
 * 替代步的两个主动作（R-43）。
 *
 * 「直接退出」是每一步都有的横切动作，单独建模为 [GateEvent.Exit]，不在本枚举内。
 */
enum class GateAlternative {
    /** 我先去做：记 abandoned，不扣时长。 */
    DO_SOMETHING_ELSE,

    /** 还是想打开：放行进入计时。 */
    OPEN_ANYWAY,
}

/**
 * 闸门事件（用户动作 / 系统信号）。
 */
sealed interface GateEvent {
    /** 前台检测命中受管应用，开闸（仅 IDLE 生效）。 */
    data class Open(val packageName: String) : GateEvent

    /** 第 1 问：选定时长（分钟）。 */
    data class ChooseDuration(val minutes: Int) : GateEvent

    /** 第 2 问：提交意图文本。 */
    data class EnterIntent(val text: String) : GateEvent

    /** 第 3 问：选择替代动作（附挑选的替代小事文本）。 */
    data class ChooseAlternative(val choice: GateAlternative, val alternativeText: String?) : GateEvent

    /** 每步「直接退出」：回到 IDLE 并记 abandoned。 */
    object Exit : GateEvent

    /** 计时归零：IN_USE → TIMEOUT。 */
    object Timeout : GateEvent

    /** 倒计时页「提前结束」：IN_USE → IDLE。 */
    object EarlyFinish : GateEvent

    /** 时间到页「再继续」：TIMEOUT → DURATION，重新选时长。 */
    object ContinueAgain : GateEvent

    /** 时间到页「退出」：TIMEOUT → IDLE。 */
    object ExitToHome : GateEvent

    /** 时间到页「转去专注」：TIMEOUT → IDLE，进入 10 分钟短专注。 */
    object StartFocus : GateEvent
}
