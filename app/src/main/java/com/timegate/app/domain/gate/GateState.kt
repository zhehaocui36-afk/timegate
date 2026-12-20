package com.timegate.app.domain.gate

/**
 * 闸门状态机（R-40 / R-45）。
 *
 * 状态顺序固定、不可换序不可跳过：`IDLE → DURATION → INTENT → ALTERNATIVE → IN_USE → TIMEOUT`。
 * 每一步都提供「直接退出」回到 [GateStep.IDLE] 并记 abandoned（R-44）。
 *
 * 本包纯 Kotlin、零 `import android.*`，可被 JVM 单元测试直接运行。
 */
enum class GateStep {
    /** 空闲：无闸门进行中。 */
    IDLE,

    /** 第 1 问：选时长（5 / 15 / 自定义 1–120）。 */
    DURATION,

    /** 第 2 问：写意图（≥ 2 字）。 */
    INTENT,

    /** 第 3 问：替代动作（我先去做 / 还是想打开）。 */
    ALTERNATIVE,

    /** 放行进入计时。 */
    IN_USE,

    /** 承诺时长归零（「时间到」）。 */
    TIMEOUT,
}

/**
 * 闸门当前状态与已收集的数据。
 *
 * 字段随步骤逐步填充：`packageName` 在开闸时确定，`durationMinutes` 在第 1 问确定，
 * `intentText` 在第 2 问确定，`alternativeText` 在第 3 问确定。回到 IDLE 时字段清空。
 */
data class GateState(
    val step: GateStep,
    /** 受管应用包名（开闸即确定）。 */
    val packageName: String? = null,
    /** 所选时长（分钟），1–120。 */
    val durationMinutes: Int? = null,
    /** 意图文本（已去首尾空格，≥ 2 字）。 */
    val intentText: String? = null,
    /** 替代动作文本（用户挑的一件小事）。 */
    val alternativeText: String? = null,
) {
    companion object {
        val IDLE = GateState(GateStep.IDLE)
    }
}
