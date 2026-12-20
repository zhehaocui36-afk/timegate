package com.timegate.app.ui.gate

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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.timegate.app.domain.gate.GateAlternative
import com.timegate.app.domain.time.RemainingTime
import com.timegate.app.domain.time.SystemClock
import com.timegate.app.service.timer.GateController
import com.timegate.app.ui.components.TgButton
import com.timegate.app.ui.components.TgButtonSize
import com.timegate.app.ui.components.TgButtonVariant
import com.timegate.app.ui.components.TgChip
import com.timegate.app.ui.components.TgSheet
import com.timegate.app.ui.components.TgSlider
import com.timegate.app.ui.theme.TimeGateTheme
import kotlinx.coroutines.delay

/** 意图快捷标签（demo TAGS）。 */
private val INTENT_TAGS = listOf("回消息" to "回两条消息", "查资料" to "查一个东西就走", "放松一下" to "刷一会儿就睡")

/** 替代动作候选（demo ALTS）。 */
private val ALTERNATIVES = listOf("倒杯水", "站起来走两步", "给家里回个电话", "把桌上收拾一下", "写三行今天的笔记", "看一眼窗外")

/**
 * 第 1 问：时长（R-41）。5 / 15 / 自定义 1–120。
 */
@Composable
fun DurationQuestion(
    packageName: String,
    onContinue: (Int) -> Unit,
    onExit: () -> Unit,
) {
    var custom by remember { mutableStateOf(false) }
    var customMinutes by remember { mutableStateOf(30) }
    val colors = TimeGateTheme.colors

    TgSheet(
        visible = true,
        onDismiss = { /* 三问不可跳过（R-45） */ },
        title = "这次用多久？",
        kicker = "$packageName · 第 1 步 / 3",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TgChip(text = "5 分钟", selected = !custom, onClick = { custom = false })
            TgChip(text = "15 分钟", selected = !custom, onClick = { custom = false })
            TgChip(text = "自定义", selected = custom, onClick = { custom = true })
        }
        if (custom) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "自定义时长  $customMinutes 分钟（1–120）",
                color = colors.textPrimary,
                fontSize = TimeGateTheme.type.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
            TgSlider(
                value = customMinutes.toFloat(),
                onValueChange = { customMinutes = it.toInt() },
                valueRange = 1f..120f,
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        TgButton(text = "继续", onClick = { onContinue(if (custom) customMinutes else 5) })
        TgButton(text = "直接退出", onClick = onExit, variant = TgButtonVariant.Ghost)
    }
}

/**
 * 第 2 问：意图（R-42）。去首尾空格后 ≥ 2 字才可继续。
 */
@Composable
fun IntentQuestion(
    onContinue: (String) -> Unit,
    onExit: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val trimmed = text.trim()
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    val shapes = TimeGateTheme.shapes

    TgSheet(
        visible = true,
        onDismiss = { },
        title = "你打开它想做什么？",
        kicker = "第 2 步 / 3",
    ) {
        Text(
            text = "写一句，哪怕只是「看看有没有人找我」。",
            color = colors.textPrimary,
            fontSize = type.bodySmall,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            INTENT_TAGS.forEach { (label, sample) ->
                TgChip(text = label, selected = false, onClick = { text = sample })
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface2, shapes.md)
                .padding(12.dp),
        ) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                textStyle = TextStyle(color = colors.textPrimary, fontSize = type.bodyLarge),
                cursorBrush = SolidColor(colors.tintOn),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (text.isEmpty()) {
                        Text(
                            text = "比如：回两条消息就退出",
                            color = colors.textTertiary,
                            fontSize = type.bodyMedium,
                        )
                    }
                    inner()
                },
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        TgButton(text = "继续", onClick = { onContinue(trimmed) }, enabled = trimmed.length >= 2)
        TgButton(text = "直接退出", onClick = onExit, variant = TgButtonVariant.Ghost)
    }
}

/**
 * 第 3 问：替代动作（R-43）。我先去做 / 还是想打开 / 直接退出。
 */
@Composable
fun AlternativeQuestion(
    onChoose: (GateAlternative, String?) -> Unit,
    onExit: () -> Unit,
) {
    var selectedAlt by remember { mutableStateOf(ALTERNATIVES.first()) }
    val colors = TimeGateTheme.colors

    TgSheet(
        visible = true,
        onDismiss = { },
        title = "放下它，你能先去做什么？",
        kicker = "第 3 步 / 3",
    ) {
        Text(
            text = "挑一件 30 秒能做完的小事。",
            color = colors.textPrimary,
            fontSize = TimeGateTheme.type.bodySmall,
            modifier = Modifier.fillMaxWidth(),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ALTERNATIVES.forEach { alt ->
                TgChip(text = alt, selected = selectedAlt == alt, onClick = { selectedAlt = alt })
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        TgButton(
            text = "还是想打开",
            onClick = { onChoose(GateAlternative.OPEN_ANYWAY, selectedAlt) },
        )
        TgButton(
            text = "我先去做",
            onClick = { onChoose(GateAlternative.DO_SOMETHING_ELSE, selectedAlt) },
            variant = TgButtonVariant.Glass,
        )
        TgButton(text = "直接退出", onClick = onExit, variant = TgButtonVariant.Ghost)
    }
}

/**
 * 倒计时页（放行后的全屏计时，R-50 / R-51 / R-54）。
 *
 * 剩余时间每次按时间戳现算（R-52）；归零时通知 [GateController.onTimerElapsed]
 * 拉起时间到页（与 TimerService 双保险、幂等）。
 */
@Composable
fun CountdownScreen(
    packageName: String?,
    durationMinutes: Int?,
    intentText: String?,
    startedAt: Long?,
    onEarlyFinish: () -> Unit,
) {
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    val clock = remember { SystemClock() }
    var now by remember { mutableStateOf(clock.nowMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = clock.nowMillis()
            delay(1000)
        }
    }

    val plannedSeconds = (durationMinutes ?: 0) * 60L
    val remaining = RemainingTime.remainingSeconds(plannedSeconds, startedAt ?: now, now)
    val warning = remaining in 1..60

    LaunchedEffect(remaining) {
        if (remaining <= 0L) {
            GateController.onTimerElapsed()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = packageName ?: "", color = colors.textPrimary, fontSize = type.titleMedium)
        Spacer(modifier = Modifier.weight(1f))
        Text(text = "正在使用", color = colors.textPrimary, fontSize = type.bodyLarge)
        Text(
            text = formatRemaining(remaining),
            color = colors.textPrimary,
            fontSize = type.numHero,
        )
        Text(text = "承诺 ${durationMinutes ?: 0} 分钟", color = colors.textPrimary, fontSize = type.bodyMedium)
        if (intentText != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "你写的是「$intentText」", color = colors.textPrimary, fontSize = type.bodyMedium)
        }
        Text(
            text = "还剩 1 分钟",
            color = if (warning) colors.warn else colors.textTertiary,
            fontSize = type.bodyMedium,
        )
        Spacer(modifier = Modifier.weight(1f))
        TgButton(text = "提前结束", onClick = onEarlyFinish, variant = TgButtonVariant.Ghost, size = TgButtonSize.Small)
    }
}

private fun formatRemaining(totalSeconds: Long): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
