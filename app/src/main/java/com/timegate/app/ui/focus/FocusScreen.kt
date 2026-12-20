package com.timegate.app.ui.focus

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.timegate.app.data.local.FocusSessionEntity
import com.timegate.app.domain.time.Clock
import com.timegate.app.ui.components.TgButton
import com.timegate.app.ui.components.TgButtonVariant
import com.timegate.app.ui.components.TgRing
import com.timegate.app.ui.theme.TimeGateTheme
import kotlinx.coroutines.delay

/**
 * 专注页（R-90 25 分钟 / R-91 + R-63 10 分钟短专注）。
 *
 * - 倒计时按 `startedAt` 与 [Clock] 现算（R-52），每 200ms 刷新，息屏回来自动补算；
 * - 到点自动写 `completed=true`；「放弃专注」写 `completed=false`（由 MainShell 落库）；
 * - `speed > 1` 只影响本页显示（Debug 演示加速），不写回时间戳；
 * - 专注期间**不停止**检测服务、不改动 app_policy，因此打开受管应用仍走闸门（R-90）。
 */
@Composable
fun FocusScreen(
    session: FocusSessionEntity,
    clock: Clock,
    speed: Int,
    hapticEnabled: Boolean,
    fromTimeout: Boolean,
    onFinish: (completed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type

    var nowMillis by remember(session.id) { mutableStateOf(clock.nowMillis()) }
    var closed by remember(session.id) { mutableStateOf(false) }
    val remaining = FocusMath.remainingSeconds(session, nowMillis, speed)

    LaunchedEffect(session.id) {
        while (true) {
            nowMillis = clock.nowMillis()
            delay(200L)
        }
    }

    // 到点只触发一次：写库后 MainShell 观察到 endedAt 非空，自动收起本页。
    LaunchedEffect(remaining, closed) {
        if (remaining <= 0L && !closed) {
            closed = true
            if (hapticEnabled) buzz(context)
            onFinish(true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "专注 · ${session.plannedMinutes} 分钟",
            color = colors.textPrimary,
            fontSize = type.titleMedium,
            textAlign = TextAlign.Center,
        )
        if (fromTimeout) {
            Text(
                text = "从「时间到」页转来，先给自己 10 分钟。",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        TgRing(
            progress = FocusMath.progress(session, nowMillis, speed),
            centerText = FocusMath.formatClock(remaining),
            caption = "剩余",
            ringSize = 200.dp,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "这期间受管应用都不该打开。",
            color = colors.textPrimary,
            fontSize = type.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "走神了就回来，不用自责。",
            color = colors.textPrimary,
            fontSize = type.bodyMedium,
            textAlign = TextAlign.Center,
        )
        if (speed > 1) {
            Text(
                text = "演示加速 ${speed}×（仅调试包）",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        TgButton(
            text = "放弃专注",
            onClick = {
                if (!closed) {
                    closed = true
                    onFinish(false)
                }
            },
            variant = TgButtonVariant.Ghost,
        )
    }
}

/** 专注完成时的轻震动；受设置页「震动反馈」开关控制（VIBRATE 已由 S09 声明）。 */
private fun buzz(context: Context) {
    runCatching {
        val vibrator = context.getSystemService(Vibrator::class.java)
        vibrator?.vibrate(
            VibrationEffect.createOneShot(30L, VibrationEffect.DEFAULT_AMPLITUDE),
        )
    }
}
