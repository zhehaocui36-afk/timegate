package com.timegate.app.ui.settings

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.timegate.app.ui.components.TgButton
import com.timegate.app.ui.components.TgButtonSize
import com.timegate.app.ui.components.TgButtonVariant
import com.timegate.app.ui.components.TgCard
import com.timegate.app.ui.components.TgChip
import com.timegate.app.ui.components.TgSheet
import com.timegate.app.ui.components.TgSlider
import com.timegate.app.ui.components.TgSwitch
import com.timegate.app.ui.components.TgTabBarMetrics
import com.timegate.app.ui.theme.TimeGateTheme

/**
 * 「我的」/ 设置页（R-103 / R-82 / R-83）。
 *
 * - 主题（系统 / 浅色 / 深色）、玻璃通透度、震动反馈；
 * - 时间加速**仅在 Debug 包可见**：[debugBuild] 由 `TimeGateNav.isDebugBuild` 提供，
 *   Release 包该值为 false，整个「演示」分区不渲染，无入口、无加速逻辑被显示；
 * - 清空数据：二次确认 → `clearAll()` + `OnboardingPreferences.reset` + [UiPreferences.reset]
 *   → 回引导页（由 MainShell / TimeGateRoot 收口）。
 *
 * 页面只消费 S05 的 10 个组件，不新造按钮 / 开关 / 卡片。
 */
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    glass: Int,
    haptic: Boolean,
    speed: Int,
    debugBuild: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
    onGlassChange: (Int) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onSpeedChange: (Int) -> Unit,
    onClearData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    var confirmClear by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = TgTabBarMetrics.contentBottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = "我的", color = colors.textPrimary, fontSize = type.displayMedium)
            Text(
                text = "数据只存在这台设备上",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
            )

            Spacer(modifier = Modifier.height(6.dp))
            SectionLabel("外观")
            TgCard {
                Text(text = "主题", color = colors.textPrimary, fontSize = type.bodyMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TgChip(text = "系统", selected = themeMode == ThemeMode.System, onClick = { onThemeChange(ThemeMode.System) })
                    TgChip(text = "浅色", selected = themeMode == ThemeMode.Light, onClick = { onThemeChange(ThemeMode.Light) })
                    TgChip(text = "深色", selected = themeMode == ThemeMode.Dark, onClick = { onThemeChange(ThemeMode.Dark) })
                }
                Text(text = "玻璃通透度  $glass", color = colors.textPrimary, fontSize = type.bodyMedium)
                TgSlider(
                    value = glass.toFloat(),
                    onValueChange = { onGlassChange(it.toInt()) },
                    // T-08 / CR-6：从调用侧补读屏文本；TgSlider 尚无 contentDescription 形参（S05 的 T-09）。
                    modifier = Modifier.semantics { contentDescription = "玻璃通透度" },
                )
                Text(
                    text = "调低更接近实色磨砂，调高更通透。",
                    color = colors.textPrimary,
                    fontSize = type.bodySmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "震动反馈",
                        color = colors.textPrimary,
                        fontSize = type.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TgSwitch(
                        checked = haptic,
                        onCheckedChange = onHapticChange,
                        // T-08 / CR-6：TalkBack 读「震动反馈，已开启/已关闭」而不是只念「开关」。
                        // 组件尚无 contentDescription 形参，故用 S10 侧 modifier.semantics 兜住（与 T-09 同批）。
                        modifier = Modifier.semantics { contentDescription = "震动反馈" },
                    )
                }
            }

            // 时间加速：BuildConfig.DEBUG 等价判定，Release 无入口（R-103）。
            if (debugBuild) {
                SectionLabel("演示")
                TgCard {
                    Text(text = "时间加速", color = colors.textPrimary, fontSize = type.bodyMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        UiPreferences.SPEED_OPTIONS.forEach { option ->
                            TgChip(
                                text = "${option}×",
                                selected = speed == option,
                                onClick = { onSpeedChange(option) },
                            )
                        }
                    }
                    Text(
                        text = "只加快专注页的演示倒计时；闸门计时不受影响。仅调试包可见。",
                        color = colors.textPrimary,
                        fontSize = type.bodySmall,
                    )
                }
            }

            SectionLabel("数据")
            TgCard {
                Text(text = "清空全部数据", color = colors.textPrimary, fontSize = type.bodyMedium)
                Text(
                    text = "删除本机全部记录并回到首次引导页；不做软删除、不做云备份。",
                    color = colors.textPrimary,
                    fontSize = type.bodySmall,
                )
                TgButton(
                    text = "清空",
                    onClick = { confirmClear = true },
                    variant = TgButtonVariant.Danger,
                    size = TgButtonSize.Small,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "闸 · TimeGate · 第一版",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
            )
        }

        TgSheet(
            visible = confirmClear,
            onDismiss = { confirmClear = false },
            title = "清空全部数据？",
            kicker = "不可撤销",
        ) {
            Text(
                text = "历史使用、闸门日志、专注记录与外观设置都会被清除，应用回到首次引导页。",
                color = colors.textPrimary,
                fontSize = type.bodyMedium,
            )
            Spacer(modifier = Modifier.height(12.dp))
            TgButton(
                text = "确认清空",
                onClick = {
                    confirmClear = false
                    onClearData()
                },
                variant = TgButtonVariant.Danger,
            )
            TgButton(
                text = "取消",
                onClick = { confirmClear = false },
                variant = TgButtonVariant.Ghost,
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
