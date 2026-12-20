package com.timegate.app.usage

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 前台检测的进程级共享状态（R-30 输出，供 S09 订阅）。
 *
 * - [events]：`StateFlow<ForegroundEvent?>`，null 表示「当前无受管应用前台命中」。
 *   两路检测源（使用统计 / 无障碍）都经 [report] 汇入，命中受管应用才置为非 null，
 *   由 S09 收集 `.filterNotNull()` 后触发闸门。
 * - 生命周期：由检测服务（service/detection）在启动时 [start]、销毁时 [stop]；
 *   无障碍服务进程内随时可 [report]，detector 未启动时静默忽略。
 *
 * 为什么要单例：无障碍服务与检测服务是两个独立组件，S09 又要在进程内随时订阅，
 * 需要一个不依赖组件生命周期的稳定入口。
 */
object ForegroundMonitor {

    private val _events = MutableStateFlow<ForegroundEvent?>(null)

    /** 命中受管应用的最新前台事件；无命中时为 null。 */
    val events: StateFlow<ForegroundEvent?> = _events.asStateFlow()

    @Volatile
    private var detector: ForegroundDetector? = null

    /** 检测服务启动时调用；重复调用即替换（幂等）。 */
    fun start(newDetector: ForegroundDetector) {
        detector = newDetector
    }

    /** 两源统一入口：喂入一次前台观测，命中则更新 [events]。 */
    fun report(packageName: String?, source: DetectionSource) {
        val d = detector ?: return
        val event = d.onForeground(packageName, source)
        if (event != null) {
            _events.value = event
            Log.i(TAG, "foreground hit: ${event.packageName} via $source")
        }
    }

    /** 检测服务销毁时调用；清空状态与事件。 */
    fun stop() {
        detector = null
        _events.value = null
    }

    private const val TAG = "ForegroundMonitor"
}
