package com.timegate.app.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import com.timegate.app.domain.time.Clock

/**
 * 使用统计主检测源（R-30）。
 *
 * 以 [UsageStatsManager.queryEvents] 拉取近 [lookbackMillis] 内的事件序列，取「最后一次前台/恢复」与
 * 「最后一次后台/暂停」二者中较新者，得到当前前台包名：
 * - 最近一次是「前台」→ 返回该包名；
 * - 最近一次是「后台」→ 返回 null（已回桌面 / 后台，交给桌面过滤）。
 *
 * 失败降级（R-33）：未授予 `PACKAGE_USAGE_STATS` 或 `queryEvents` 抛异常时，仅记日志并返回 null，
 * 绝不抛出、绝不弹窗、绝不阻断用户。
 */
class UsageStatsSource(
    private val context: Context,
    private val clock: Clock,
    private val lookbackMillis: Long = DEFAULT_LOOKBACK_MILLIS,
) : ForegroundSource {

    @Suppress("DEPRECATION")
    override fun currentForegroundPackage(): String? = try {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val end = clock.nowMillis()
        val begin = end - lookbackMillis
        val events = usm.queryEvents(begin, end)
        val event = UsageEvents.Event()

        // 取「最后一个 ACTIVITY_RESUMED（=MOVE_TO_FOREGROUND，值 1）事件」的包名作为当前前台。
        // 真机实测（Find X8 / Android 17）：app 内部 activity 切换、前台服务通知、systemui 弹窗
        // 都会产生成对的 resume/pause，若用「最后一次 resume 与 pause 谁新」来判断，会把
        // 「最后一条是 pause」误判成 null（检测失败）；「最后一个 resume」才是稳定的当前前台包名。
        var lastForeground: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                lastForeground = event.packageName
            }
        }
        lastForeground
    } catch (t: Throwable) {
        Log.w(TAG, "queryEvents failed, fallback to null (R-33)", t)
        null
    }

    companion object {
        private const val TAG = "UsageStatsSource"

        /** 回看窗口：10 秒，足够覆盖 2 秒轮询周期内的前台切换事件。 */
        const val DEFAULT_LOOKBACK_MILLIS = 10_000L
    }
}
