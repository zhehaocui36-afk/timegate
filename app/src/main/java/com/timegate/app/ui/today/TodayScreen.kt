package com.timegate.app.ui.today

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.timegate.app.data.local.AppPolicyEntity
import com.timegate.app.data.local.DaySummaryEntity
import com.timegate.app.data.local.UsageSessionEntity
import com.timegate.app.data.repo.TimeGateRepository
import com.timegate.app.domain.time.Clock
import com.timegate.app.domain.time.DayKey
import com.timegate.app.ui.components.TgButton
import com.timegate.app.ui.components.TgButtonSize
import com.timegate.app.ui.components.TgButtonVariant
import com.timegate.app.ui.components.TgCard
import com.timegate.app.ui.components.TgEmptyState
import com.timegate.app.ui.components.TgRing
import com.timegate.app.ui.components.TgRingSegment
import com.timegate.app.ui.components.TgTabBarMetrics
import com.timegate.app.ui.theme.TimeGateTheme
import java.time.Instant

/**
 * 今日页（R-101）：构成环 + 图例 + 比昨天 + 最想先放下 + 专注入口。
 *
 * 数据只经 [TimeGateRepository] 的四个 Flow，页面重组即刷新，
 * 因此 S09 计时结束写 `day_summary` / `usage_session` 后，今日环与统计页同步更新。
 * 时间一律经 [Clock] + [DayKey]（04:00 换日），不直接取系统墙钟。
 */
@Composable
fun TodayScreen(
    repository: TimeGateRepository,
    clock: Clock,
    canStartFocus: Boolean,
    onStartFocus: () -> Unit,
    onPickApp: () -> Unit,
    onOpenApp: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    val shapes = TimeGateTheme.shapes

    val now = clock.nowMillis()
    val zone = clock.zone()
    val dayKey = DayKey.today(zone, now)
    // 昨天 = 当前时刻往回 24 小时所属的记账日（与 demo 一致，且仍走 DayKey 的 04:00 口径）。
    val yesterdayKey = DayKey.of(now - 86_400_000L, zone)

    val apps: List<AppPolicyEntity> by repository.observeManagedApps()
        .collectAsState(initial = emptyList())
    val sessions: List<UsageSessionEntity> by repository.observeUsageSessions(dayKey)
        .collectAsState(initial = emptyList())
    val summary: DaySummaryEntity? by repository.observeDaySummary(dayKey)
        .collectAsState(initial = null)
    val yesterday: DaySummaryEntity? by repository.observeDaySummary(yesterdayKey)
        .collectAsState(initial = null)

    val usage = TodayMath.usageByApp(sessions)
    val total = TodayMath.totalMinutes(summary, usage)
    val segments = TodayMath.segments(apps, usage, total)
    val delta = TodayMath.deltaText(total, yesterday?.totalMinutes, yesterday != null)
    val top = TodayMath.topApp(apps, usage)
    val hour = Instant.ofEpochMilli(now).atZone(zone).hour

    // tint 第 3 处「环形分段」：只用主题 tint 家族，不硬编码任何色值。
    val segmentCount = segments.size.coerceAtLeast(1)
    val segmentColors = segments.mapIndexed { index, _ ->
        val alpha = 0.55f + 0.45f * (index.toFloat() / segmentCount.toFloat())
        colors.tintOn.copy(alpha = alpha.coerceIn(0.55f, 1f))
    }
    val ringSegments = segments.mapIndexed { index, segment ->
        TgRingSegment(segment.fraction, segmentColors[index])
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = TgTabBarMetrics.contentBottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text = TodayMath.greeting(hour), color = colors.textPrimary, fontSize = type.displayLarge)
        Text(text = dayKey, color = colors.textPrimary, fontSize = type.bodySmall)
        Spacer(modifier = Modifier.height(8.dp))

        TgRing(
            progress = 0f,
            centerText = "${total}m",
            caption = "今日已用",
            segments = ringSegments,
            ringSize = 190.dp,
        )

        // T-07：主 CTA 上移到构成环正下方，窄屏首屏即可见（不再压在页面最末）。
        TgButton(
            text = "开始 25 分钟专注",
            onClick = onStartFocus,
            enabled = canStartFocus,
        )
        if (!canStartFocus) {
            Text(
                text = "已有专注在进行中",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
            )
        }

        if (total <= 0 || segments.isEmpty()) {
            TgEmptyState(
                title = "今天还没有记录",
                message = "点一个受管应用，就会开始记下你花的时间。",
                action = {
                    TgButton(
                        text = "挑一个应用",
                        onClick = onPickApp,
                        size = TgButtonSize.Small,
                        variant = TgButtonVariant.Ghost,
                    )
                },
            )
        } else {
            Spacer(modifier = Modifier.height(6.dp))
            segments.forEachIndexed { index, segment ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(segmentColors[index], shapes.xs),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = segment.name,
                        color = colors.textPrimary,
                        fontSize = type.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${segment.minutes} 分钟",
                        color = colors.textPrimary,
                        fontSize = type.bodySmall,
                    )
                }
            }
            Text(text = delta, color = colors.textPrimary, fontSize = type.bodyMedium)
        }

        TgCard {
            Text(text = "今天最想先放下", color = colors.textPrimary, fontSize = type.bodySmall)
            Text(
                text = top?.name ?: "还没有受管应用",
                color = colors.textPrimary,
                fontSize = type.titleMedium,
            )
            Text(
                text = top?.let { "今日 ${it.usedMinutes} 分钟 · 上限 ${it.quotaMinutes}" }
                    ?: "去「应用」里加一个",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
            )
            if (top != null) {
                TgButton(
                    text = "现在打开",
                    onClick = { onOpenApp(top.packageName) },
                    variant = TgButtonVariant.Glass,
                    size = TgButtonSize.Small,
                )
            }
        }

        TgButton(
            text = "挑一个应用，试试闸门",
            onClick = onPickApp,
            variant = TgButtonVariant.Ghost,
        )
    }
}
