package com.timegate.app.ui.today

import com.timegate.app.data.local.AppPolicyEntity
import com.timegate.app.data.local.DaySummaryEntity
import com.timegate.app.data.local.UsageSessionEntity

/** 构成环的一段（R-101）。fraction 为该段占圆心总量的比例，全部段之和恒为 1。 */
data class TodaySegment(
    val name: String,
    val minutes: Int,
    val fraction: Float,
)

/** 「今天最想先放下」的卡片数据。 */
data class TodayTop(
    val packageName: String,
    val name: String,
    val usedMinutes: Int,
    val quotaMinutes: Int,
)

/**
 * 今日页的纯计算（S10，R-101）。
 *
 * 只依赖 S06 的 Entity，零 Android / Compose 依赖，可在 JVM 单测里直接验证
 * 「空数据 / 全 0 / 只有 1 个应用不崩」与「环中心总数 = 各段之和」。
 *
 * 数据口径：
 * - 各应用分钟数取 `usage_session.actual_minutes`（未结束的会话 actualMinutes 为空 → 记 0）。
 * - 环中心总数优先按 `usage_session` 求和；无会话时才退回 `day_summary.total_minutes`。
 *   S09 的 `GateFlow.finishSession` 同时写会话与汇总，两者一致；这里按会话求和，
 *   保证「中心总数 = 分段之和」这一验收条件恒成立（`docs/REQUIREMENTS.md` R-101）。
 * - 已移除受管应用的历史会话仍计入「其他」，不丢分钟数（`docs/DATA.md` §4.1）。
 */
object TodayMath {

    /** 按包名聚合当日已计入分钟。 */
    fun usageByApp(sessions: List<UsageSessionEntity>): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        sessions.forEach { session ->
            val minutes = session.actualMinutes ?: 0
            if (minutes > 0) {
                result[session.packageName] = (result[session.packageName] ?: 0) + minutes
            }
        }
        return result
    }

    /** 环中心总数（分钟）。 */
    fun totalMinutes(summary: DaySummaryEntity?, usage: Map<String, Int>): Int {
        val fromSessions = usage.values.sum()
        return if (fromSessions > 0) fromSessions else (summary?.totalMinutes ?: 0)
    }

    /** 按应用分段；total <= 0 时返回空列表（环全灰 + 空状态文案）。 */
    fun segments(
        apps: List<AppPolicyEntity>,
        usage: Map<String, Int>,
        total: Int,
    ): List<TodaySegment> {
        if (total <= 0) return emptyList()
        val result = ArrayList<TodaySegment>()
        var assigned = 0
        apps.filter { it.managed }.forEach { app ->
            val minutes = usage[app.packageName] ?: 0
            if (minutes > 0) {
                result += TodaySegment(app.displayName, minutes, minutes.toFloat() / total.toFloat())
                assigned += minutes
            }
        }
        // 已移除应用 / 无 displayName 的历史会话归入「其他」，保证各段之和 = total。
        val others = total - assigned
        if (others > 0) {
            result += TodaySegment("其他", others, others.toFloat() / total.toFloat())
        }
        return result
    }

    /**
     * 「比昨天」文案，与 demo `renderToday()` 一致：
     * 今天 0 → 「今天还没有记录」；昨天无数据 → 「今天刚开始记」；
     * 其余 → 「比昨天少/多 N 分钟」。
     */
    fun deltaText(today: Int, yesterdayTotal: Int?, hasYesterday: Boolean): String {
        if (today <= 0) return "今天还没有记录"
        val before = yesterdayTotal ?: 0
        if (!hasYesterday || before <= 0) return "今天刚开始记"
        val diff = before - today
        return if (diff >= 0) "比昨天少 $diff 分钟" else "比昨天多 ${-diff} 分钟"
    }

    /** 使用最多的受管应用；无受管应用返回 null（页面显示「还没有受管应用」）。 */
    fun topApp(apps: List<AppPolicyEntity>, usage: Map<String, Int>): TodayTop? =
        apps.filter { it.managed }
            .map {
                TodayTop(
                    packageName = it.packageName,
                    name = it.displayName,
                    usedMinutes = usage[it.packageName] ?: 0,
                    quotaMinutes = it.quotaMinutes,
                )
            }
            .maxWithOrNull(
                compareBy<TodayTop> { it.usedMinutes }.thenByDescending { it.name },
            )

    /** 本地问候语（小时由 Clock 给出的时间戳换算，页面不直接取系统时间）。 */
    fun greeting(hour: Int): String = when (hour) {
        in 5..10 -> "早上好"
        in 11..13 -> "中午好"
        in 14..17 -> "下午好"
        else -> "晚上好"
    }
}
