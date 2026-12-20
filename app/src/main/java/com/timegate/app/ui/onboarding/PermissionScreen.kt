package com.timegate.app.ui.onboarding

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.timegate.app.permission.PermissionChecker
import com.timegate.app.permission.PermissionId
import com.timegate.app.permission.PermissionReducer
import com.timegate.app.permission.PermissionState
import com.timegate.app.permission.SettingsIntent
import com.timegate.app.ui.components.TgButton
import com.timegate.app.ui.components.TgButtonSize
import com.timegate.app.ui.components.TgButtonVariant
import com.timegate.app.ui.components.TgCard
import com.timegate.app.ui.theme.TimeGateTheme

/**
 * 权限引导屏（R-10 / R-11 / R-12）。
 *
 * - 逐项显示 7 项能力（5 必需 + 2 可选），每项有「用途」与真实状态；
 * - 未开启的项提供「去开启」，跳对应系统设置页（[SettingsIntent]）；
 * - onResume 回读真实状态并刷新（[PermissionChecker.check]，R-11）；
 * - 必需项缺失 → 「继续」禁用；可选项缺失 → 允许继续，且该行显示「不给会怎样」（R-12）。
 *
 * 状态聚合走纯函数 [PermissionReducer]，可被单测覆盖。
 */
@Composable
fun PermissionScreen(onContinue: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = remember(context) { context.findLifecycleOwner() }

    var status by remember { mutableStateOf(PermissionChecker.check(context)) }

    // onResume 回读真实状态（从系统设置页返回后刷新，不缓存「点一下算授权」）。
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = PermissionChecker.check(context)
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    val uiState = PermissionReducer.reduce(status)
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    val grantedRequired = PermissionId.REQUIRED.count { status[it] == PermissionState.GRANTED }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "需要这些能力",
                color = colors.textPrimary,
                fontSize = type.displayMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "必需 ${grantedRequired}/${PermissionId.REQUIRED.size} 已开启。缺任何一项必需，闸门都拦不住。逐项跳到系统设置页开启，回来会回读真实状态；找不到开关就用设置顶部搜索框搜关键词。",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
            )
            Spacer(modifier = Modifier.height(16.dp))
            TgCard {
                PermissionId.entries.forEach { id ->
                    PermissionRow(
                        id = id,
                        state = status[id] ?: PermissionState.DENIED,
                        showConsequence = !id.required &&
                            status[id] != PermissionState.GRANTED,
                        onOpen = {
                            val intent = SettingsIntent.forPermission(context, id)
                            if (intent != null) {
                                runCatching { context.startActivity(intent) }
                            }
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            TgButton(
                text = "继续",
                enabled = uiState.canContinue,
                onClick = onContinue,
            )
        }
    }
}

@Composable
private fun PermissionRow(
    id: PermissionId,
    state: PermissionState,
    showConsequence: Boolean,
    onOpen: () -> Unit,
) {
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type

    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = id.title, color = colors.textPrimary, fontSize = type.bodyLarge)
                Text(text = id.purpose, color = colors.textPrimary, fontSize = type.caption)
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (state == PermissionState.GRANTED) {
                Text(text = "已开启", color = colors.textPrimary, fontSize = type.bodySmall)
            } else {
                TgButton(
                    text = "去开启",
                    onClick = onOpen,
                    variant = TgButtonVariant.Ghost,
                    size = TgButtonSize.Small,
                )
            }
        }
        if (showConsequence) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "不给会怎样：${id.consequence}",
                color = colors.textPrimary,
                fontSize = type.caption,
            )
        }
    }
}

/**
 * 从 Compose 的 [Context] 向上解包找到 [LifecycleOwner]（通常是承载本界面的 Activity）。
 *
 * Compose 1.12 已把 `LocalLifecycleOwner` 移到 `lifecycle-runtime-compose`（本工程仅
 * runtime 可见、非编译可见），故此处不解包无需额外依赖。
 */
private fun Context.findLifecycleOwner(): LifecycleOwner? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is LifecycleOwner) return current
        current = current.baseContext
    }
    return current as? LifecycleOwner
}
