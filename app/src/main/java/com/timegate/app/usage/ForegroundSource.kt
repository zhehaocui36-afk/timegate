package com.timegate.app.usage

/**
 * 前台检测源抽象（R-30 / R-31）。
 *
 * 主源 [UsageStatsSource] 轮询拉取；无障碍加速源不走轮询（事件驱动，见 [AccessibilitySource]）。
 * 抽象出来便于 [ForegroundDetector] 的轮询循环在单测里用假源替换。
 */
fun interface ForegroundSource {
    /** 一次性读取当前前台包名；拿不到（未授权 / 息屏 / 无近期事件）返回 null。 */
    fun currentForegroundPackage(): String?
}
