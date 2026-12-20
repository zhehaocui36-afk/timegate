package com.timegate.app.ui.timeout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.timegate.app.ui.components.TgButton
import com.timegate.app.ui.components.TgButtonSize
import com.timegate.app.ui.components.TgButtonVariant
import com.timegate.app.ui.theme.TimeGateTheme

/**
 * 时间到页（R-60 / R-61 / R-62 / R-63）。
 *
 * 三个出口：退出（回桌面 / 只撤遮挡）、再继续（回时长弹窗）、转去专注 10 分钟。
 */
@Composable
fun TimeoutScreen(
    packageName: String,
    durationMinutes: Int,
    intentText: String?,
    alternativeText: String?,
    onExit: () -> Unit,
    onContinueAgain: () -> Unit,
    onStartFocus: () -> Unit,
) {
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    val shapes = TimeGateTheme.shapes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Text(text = "时间到", color = colors.textPrimary, fontSize = type.titleLarge)
        Text(
            text = "「$packageName」的 $durationMinutes 分钟用完了。",
            color = colors.textPrimary,
            fontSize = type.displayMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface, shapes.md)
                .padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = "你打开它的理由", color = colors.textPrimary, fontSize = type.caption)
            Text(text = intentText ?: "", color = colors.textPrimary, fontSize = type.bodyLarge)
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = "你本可以先去做", color = colors.textPrimary, fontSize = type.caption)
            Text(text = alternativeText ?: "", color = colors.textPrimary, fontSize = type.bodyLarge)
        }
        Spacer(modifier = Modifier.weight(1f))
        TgButton(text = "退出", onClick = onExit)
        TgButton(text = "再继续使用一会儿", onClick = onContinueAgain, variant = TgButtonVariant.Ghost)
        TgButton(
            text = "转去专注 10 分钟",
            onClick = onStartFocus,
            variant = TgButtonVariant.Ghost,
            size = TgButtonSize.Compact,
        )
    }
}
