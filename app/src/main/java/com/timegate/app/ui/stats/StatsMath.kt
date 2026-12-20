package com.timegate.app.ui.stats

import com.timegate.app.data.local.GateLogEntity
import com.timegate.app.data.local.GateOutcome
import com.timegate.app.data.local.UsageSessionEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 按应用排行的一行。 */
data class RankRow(
    val packageName: String,
    val name: String,
    val minutes: Int,
    val fraction: Float,
)

/** 闸门漏斗：total / passed / abandoned 三段 + 「我先去做」比例。 */
data class GateFunnel(
    val total: Int,
    val passed: Int,
    val abandoned: Int,
    val ratePercent: Int,
)

/**
 * 统计页的纯计算（S10，R-102）。
 *
 * 口径：
 * - 7 天 = 今日 + 前 6 天，按 `day_key` 的本地日期递减（不用 UTC 截断，R-71）。
 * - 柱图高度按 7 天最大值归一化；全 0 时每根保留最小可见高度，不崩。
 * - 按应用排行取 7 天 `usage_session.actual_minutes` 之和；已移除应用显示包名。
 * - 闸门漏斗读 `gate_log.outcome`：PASSED 记 passed，三类 ABANDONED_* 记 abandoned。
 */
object StatsMath {

    private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd")
    private val ABANDONED_OUTCOMES = setOf(
        GateOutcome.ABANDONED_DURATION,
        GateOutcome.ABANDONED_INTENT,
        GateOutcome.ABANDONED_ALTERNATIVE,
    )

    /** 从旧到新返回 7 个 day_key（最后一项 = 今日）。跨月 / 跨年由 LocalDate 处理。 */
    fun lastSevenDayKeys(todayKey: String): List<String> {
        val today = runCatching { LocalDate.parse(todayKey, DAY_FORMAT) }
            .getOrElse { return List(7) { todayKey } }
        return (6 downTo 0).map { offset -> today.minusDays(offset.toLong()).format(DAY_FORMAT) }
    }

    /** 7 根柱子的高度比例；最大值 >= 1，全 0 返回 0.02f 的最小可见高度。 */
    fun barFractions(values: List<Int>): List<Float> {
        val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
        return values.map { value ->
            (value.coerceAtLeast(0).toFloat() / max.toFloat()).coerceIn(0.02f, 1f)
        }
    }

    /** 7 天按应用聚合排行；names 为当前受管应用的显示名映射，缺失时回退包名。 */
    fun appRanking(
        sessions: List<UsageSessionEntity>,
        names: Map<String, String>,
    ): List<RankRow> {
        val usage = LinkedHashMap<String, Int>()
        sessions.forEach { session ->
            val minutes = session.actualMinutes ?: 0
            if (minutes > 0) {
                usage[session.packageName] = (usage[session.packageName] ?: 0) + minutes
            }
        }
        if (usage.isEmpty()) return emptyList()
        val max = (usage.values.maxOrNull() ?: 1).coerceAtLeast(1)
        return usage.entries
            .sortedWith(
                compareByDescending<MutableMap.MutableEntry<String, Int>> { it.value }
                    .thenBy { it.key },
            )
            .map { entry ->
                RankRow(
                    packageName = entry.key,
                    name = names[entry.key] ?: entry.key,
                    minutes = entry.value,
                    fraction = entry.value.toFloat() / max.toFloat(),
                )
            }
    }

    /** 闸门漏斗：total = 全部日志数，passed / abandoned 由 GateOutcome 区分。 */
    fun gateFunnel(logs: List<GateLogEntity>): GateFunnel {
        val total = logs.size
        val passed = logs.count { it.outcome == GateOutcome.PASSED }
        val abandoned = logs.count { it.outcome in ABANDONED_OUTCOMES }
        val rate = if (total == 0) 0 else (abandoned * 100 + total / 2) / total
        return GateFunnel(total, passed, abandoned, rate.coerceIn(0, 100))
    }

    /** 三段漏斗条的宽度比例：打开 / 通过 / 离开。total = 0 时全 0，不除零。 */
    fun funnelFractions(funnel: GateFunnel): Triple<Float, Float, Float> {
        if (funnel.total <= 0) return Triple(0f, 0f, 0f)
        val denominator = funnel.total.toFloat()
        return Triple(
            1f,
            funnel.passed / denominator,
            funnel.abandoned / denominator,
        )
    }
}
