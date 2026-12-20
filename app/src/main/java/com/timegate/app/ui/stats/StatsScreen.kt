package com.timegate.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.timegate.app.data.local.AppPolicyEntity
import com.timegate.app.data.local.DaySummaryEntity
import com.timegate.app.data.local.GateLogEntity
import com.timegate.app.data.local.UsageSessionEntity
import com.timegate.app.data.repo.TimeGateRepository
import com.timegate.app.domain.time.Clock
import com.timegate.app.domain.time.DayKey
import com.timegate.app.ui.components.TgCard
import com.timegate.app.ui.components.TgEmptyState
import com.timegate.app.ui.components.TgListRow
import com.timegate.app.ui.components.TgTabBarMetrics
import com.timegate.app.ui.theme.TimeGateTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * 统计页（R-102）：7 天柱图（今日实色、其余半透明）+ 按应用排行 + 闸门漏斗。
 *
 * 三组数据各 7 个 `day_key`，经 [combine] 合并成一条 Flow，任何一个写入都会触发重组，
 * 因此 S09 计时结束后今日环与统计同步更新。全 0 时柱高取最小值、漏斗比例 0%，不崩。
 *
 * tint 第 4 处「图表 / 数据条」：柱图、排行进度条、漏斗条都走 `tint → tintOn` 渐变。
 */
@Composable
fun StatsScreen(
    repository: TimeGateRepository,
    clock: Clock,
    modifier: Modifier = Modifier,
) {
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    val shapes = TimeGateTheme.shapes

    val keys = StatsMath.lastSevenDayKeys(DayKey.today(clock.zone(), clock.nowMillis()))
    val apps: List<AppPolicyEntity> by repository.observeManagedApps()
        .collectAsState(initial = emptyList())
    val names = apps.associate { it.packageName to it.displayName }

    val summaryFlow: Flow<List<Int>> = remember(keys) {
        combine(
            repository.observeDaySummary(keys[0]),
            repository.observeDaySummary(keys[1]),
            repository.observeDaySummary(keys[2]),
            repository.observeDaySummary(keys[3]),
            repository.observeDaySummary(keys[4]),
            repository.observeDaySummary(keys[5]),
            repository.observeDaySummary(keys[6]),
        ) { values: Array<DaySummaryEntity?> -> values.map { it?.totalMinutes ?: 0 } }
    }
    val usageFlow: Flow<List<UsageSessionEntity>> = remember(keys) {
        combine(
            repository.observeUsageSessions(keys[0]),
            repository.observeUsageSessions(keys[1]),
            repository.observeUsageSessions(keys[2]),
            repository.observeUsageSessions(keys[3]),
            repository.observeUsageSessions(keys[4]),
            repository.observeUsageSessions(keys[5]),
            repository.observeUsageSessions(keys[6]),
        ) { values: Array<List<UsageSessionEntity>> -> values.flatMap { it } }
    }
    val logsFlow: Flow<List<GateLogEntity>> = remember(keys) {
        combine(
            repository.observeGateLogs(keys[0]),
            repository.observeGateLogs(keys[1]),
            repository.observeGateLogs(keys[2]),
            repository.observeGateLogs(keys[3]),
            repository.observeGateLogs(keys[4]),
            repository.observeGateLogs(keys[5]),
            repository.observeGateLogs(keys[6]),
        ) { values: Array<List<GateLogEntity>> -> values.flatMap { it } }
    }

    val summaries: List<Int> by summaryFlow.collectAsState(initial = List(7) { 0 })
    val usage: List<UsageSessionEntity> by usageFlow.collectAsState(
        initial = emptyList<UsageSessionEntity>(),
    )
    val logs: List<GateLogEntity> by logsFlow.collectAsState(
        initial = emptyList<GateLogEntity>(),
    )

    val fractions = StatsMath.barFractions(summaries)
    val ranking = StatsMath.appRanking(usage, names)
    val funnel = StatsMath.gateFunnel(logs)
    val (totalFraction, passedFraction, abandonedFraction) = StatsMath.funnelFractions(funnel)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = TgTabBarMetrics.contentBottomPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text = "统计", color = colors.textPrimary, fontSize = type.displayMedium)
        Text(text = "最近 7 天", color = colors.textPrimary, fontSize = type.bodySmall)

        TgCard {
            Text(text = "每日使用（分钟）", color = colors.textPrimary, fontSize = type.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(150.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                fractions.forEachIndexed { index, fraction ->
                    // 今日实色，其余半透明（R-102）。7 根各占 weight(1f)，不重叠。
                    val brush = if (index == 6) {
                        Brush.verticalGradient(listOf(colors.tint, colors.tintOn))
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                colors.tint.copy(alpha = 0.40f),
                                colors.tintOn.copy(alpha = 0.40f),
                            ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((140.dp * fraction).coerceAtLeast(4.dp))
                            .background(brush, shapes.sm),
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                keys.forEachIndexed { index, key ->
                    Text(
                        text = if (index == 6) "今" else key.substring(5),
                        color = colors.textPrimary,
                        fontSize = type.label,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        SectionLabel("按应用")
        if (ranking.isEmpty()) {
            TgEmptyState(
                title = "还没有使用记录",
                message = "这 7 天还没有产生计时记录。",
            )
        } else {
            TgCard {
                ranking.forEach { row ->
                    TgListRow(
                        title = row.name,
                        trailing = "${row.minutes}m",
                        progress = row.fraction,
                    )
                }
            }
        }

        SectionLabel("闸门漏斗")
        TgCard {
            TgListRow(
                title = "打开受管应用",
                trailing = "${funnel.total} 次",
                progress = totalFraction,
            )
            TgListRow(
                title = "通过闸门",
                trailing = "${funnel.passed} 次",
                progress = passedFraction,
            )
            TgListRow(
                title = "在闸门前离开",
                trailing = "${funnel.abandoned} 次",
                progress = abandonedFraction,
            )
            Text(
                text = "${funnel.ratePercent}%",
                color = colors.textPrimary,
                fontSize = type.numBig,
            )
            Text(
                text = "选择「我先去做」而没打开的比例",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    Text(text = text, color = colors.textPrimary, fontSize = type.bodySmall)
}
