package com.timegate.app.usage

/**
 * 无障碍加速源（R-31，可选）。
 *
 * 无障碍服务只订阅 `typeWindowStateChanged`、只读 `event.packageName`（R-24），
 * 拿到包名后交给本类透传给去重逻辑，与主源写同一份去重状态。
 *
 * 关闭无障碍时检测照常工作（主源兜底）；开启时仅把首次命中提前 0–200ms，不成为必需项。
 * R-31 的 0–200ms 为真机实测量（第二步回填），此处只保证链路与去重正确。
 *
 * 本类纯 Kotlin、零 `import android.*`，可被 JVM 单测直接验证。
 *
 * @param report 包名汇入入口（生产指向 ForegroundMonitor.report，单测可注入假回调）。
 */
class AccessibilitySource(
    private val report: (String?, DetectionSource) -> Unit,
) {
    /** 由无障碍服务在 onAccessibilityEvent 调用（仅窗口切换事件、仅包名，不读屏）。 */
    fun onWindowStateChanged(packageName: String?) {
        val pkg = packageName?.trim().orEmpty().ifEmpty { null } ?: return
        report(pkg, DetectionSource.ACCESSIBILITY)
    }
}
