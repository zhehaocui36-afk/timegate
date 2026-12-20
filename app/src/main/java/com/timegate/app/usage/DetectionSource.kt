package com.timegate.app.usage

/**
 * 前台检测源（R-30 主源 + R-31 可选加速）。
 */
enum class DetectionSource {
    /** 使用统计轮询（主源，2 秒周期，R-30）。 */
    USAGE_STATS,

    /** 无障碍事件（可选加速，仅提前 0–200ms，R-31）。 */
    ACCESSIBILITY,
}
