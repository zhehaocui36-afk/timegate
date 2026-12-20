package com.timegate.app.usage

/**
 * 前台检测命中事件（R-30 / R-31）。
 *
 * 只有当【受管应用】进入前台、且通过 [ForegroundDetector] 去重后才会产生一条本事件；
 * 自身 / 系统桌面 / 未受管应用一律不产生。S09 订阅 [ForegroundMonitor.events] 消费本事件。
 *
 * @property packageName     受管应用包名。
 * @property timestampMillis 命中时刻（经 domain/time 的 [com.timegate.app.domain.time.Clock] 取得，可注入）。
 * @property source          首次命中来自哪个检测源（主源使用统计 / 可选无障碍加速）。
 */
data class ForegroundEvent(
    val packageName: String,
    val timestampMillis: Long,
    val source: DetectionSource,
)
