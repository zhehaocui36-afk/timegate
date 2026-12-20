package com.timegate.app.usage

import com.timegate.app.domain.time.Clock

/**
 * 前台检测去重与过滤（R-32 / R-33 / R-34）。
 *
 * 纯 Kotlin、零 `import android.*`：时刻经 [Clock] 注入、受管判断经 [isManaged] 谓词注入、
 * 自身与桌面经 [selfPackage] / [launcherPackages] 注入，因此可在 JVM 单测里用假时钟 + 假源直接验证。
 *
 * 规则：
 * - R-34 忽略自身与系统桌面：包名为自身或任一桌面（launcher）时不产生事件，但记作一次「切换」，
 *   使后续回到受管应用时能重新触发。
 * - R-32 去重：同一受管应用连续前台事件，在 [dedupWindowMillis] 去重窗口内只触发一次；
 *   切到其他应用（或桌面 / 自身）再切回，立即重新触发（无视窗口剩余）。
 * - R-33 失败不阻塞：传入 null / 空串（检测失败或息屏拿不到包名）时不产生事件、不抛异常、不去重置去重状态。
 *
 * 线程模型：非线程安全；由 [ForegroundMonitor] 串行调用（两源都经它汇入），避免并发改状态。
 */
class ForegroundDetector(
    private val clock: Clock,
    private val selfPackage: String,
    private val launcherPackages: Set<String>,
    private val isManaged: (String) -> Boolean,
    private val dedupWindowMillis: Long = DEFAULT_DEDUP_WINDOW_MILLIS,
) {

    /** 上一次观测到的原始前台包名（含自身 / 桌面 / 未受管），用于判断「是否切走过」。 */
    private var lastRawPackage: String? = null

    /** 上一次真正触发事件的受管应用包名。 */
    private var lastEmittedPackage: String? = null

    /** 上一次触发事件的时刻。 */
    private var lastEmittedAtMillis: Long? = null

    /**
     * 喂入一次前台观测（包名可能为 null）。
     *
     * @return 命中受管应用且通过去重时返回事件，否则返回 null。
     */
    fun onForeground(packageName: String?, source: DetectionSource): ForegroundEvent? {
        val now = clock.nowMillis()
        val pkg = packageName?.trim().orEmpty().ifEmpty { null }

        // R-33：拿不到包名（息屏 / 检测失败）→ 不触发、不崩溃、不去重重置。
        if (pkg == null) return null

        // R-34：忽略自身与系统桌面。
        if (pkg == selfPackage || pkg in launcherPackages) {
            lastRawPackage = pkg
            return null
        }

        // 记录「切换」：上一次原始前台包名与当前不同（含 null → pkg），视为切走又回来。
        val switchedAway = lastRawPackage != pkg
        lastRawPackage = pkg

        // 未受管应用：不触发，但已计入 lastRawPackage，作为下一次的「切换」依据。
        if (!isManaged(pkg)) return null

        // R-32：同一受管应用在去重窗口内只触发一次；切走再回来 / 超窗则重新触发。
        val shouldEmit = lastEmittedPackage != pkg ||
            switchedAway ||
            lastEmittedAtMillis == null ||
            now - (lastEmittedAtMillis ?: 0L) >= dedupWindowMillis

        if (!shouldEmit) return null

        lastEmittedPackage = pkg
        lastEmittedAtMillis = now
        return ForegroundEvent(packageName = pkg, timestampMillis = now, source = source)
    }

    /** 清空内部状态（服务重启后可调用，使下一次观测视为全新）。 */
    fun reset() {
        lastRawPackage = null
        lastEmittedPackage = null
        lastEmittedAtMillis = null
    }

    companion object {
        /** 默认去重窗口：60 秒（R-32）。 */
        const val DEFAULT_DEDUP_WINDOW_MILLIS = 60_000L
    }
}
