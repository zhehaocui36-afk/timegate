package com.timegate.app.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.timegate.app.data.local.AppPolicyEntity
import com.timegate.app.data.local.UsageSessionEntity
import com.timegate.app.data.repo.TimeGateRepository
import com.timegate.app.domain.time.Clock
import com.timegate.app.domain.time.DayKey
import com.timegate.app.ui.components.TgButton
import com.timegate.app.ui.components.TgButtonSize
import com.timegate.app.ui.components.TgButtonVariant
import com.timegate.app.ui.components.TgEmptyState
import com.timegate.app.ui.components.TgListRow
import com.timegate.app.ui.components.TgSheet
import com.timegate.app.ui.components.TgSlider
import com.timegate.app.ui.onboarding.InstalledApps
import com.timegate.app.ui.components.TgTabBarMetrics
import com.timegate.app.ui.theme.TimeGateTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 受管应用页（R-100 / R-13）：查看、添加、移除、改名、单应用上限。
 *
 * - 全部写操作经 [TimeGateRepository]（`upsertApp` / `deleteApp` / `renameApp`），
 *   Room 持久化，重启保留；页面不碰 DAO；
 * - 候选应用读 S07 的 [InstalledApps]（已安装启动器应用，只读消费）；
 * - 最后一个受管应用不允许移除（R-13）；空列表仍显示 [TgEmptyState]，不崩；
 * - 所有弹窗走 S05 的 [TgSheet]，按钮 / 列表行 / 滑杆走组件库，不新造。
 */
@Composable
fun AppsScreen(
    repository: TimeGateRepository,
    clock: Clock,
    onOpenApp: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    val shapes = TimeGateTheme.shapes

    val dayKey = DayKey.today(clock.zone(), clock.nowMillis())
    val apps: List<AppPolicyEntity> by repository.observeManagedApps()
        .collectAsState(initial = emptyList())
    val sessions: List<UsageSessionEntity> by repository.observeUsageSessions(dayKey)
        .collectAsState(initial = emptyList())

    var selectedPackage by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var renamePackage by remember { mutableStateOf<String?>(null) }
    var quotaPackage by remember { mutableStateOf<String?>(null) }
    var nameInput by remember { mutableStateOf("") }
    var quotaInput by remember { mutableStateOf(AppsMath.DEFAULT_QUOTA_MINUTES.toFloat()) }
    var notice by remember { mutableStateOf<String?>(null) }

    val selectedApp = apps.firstOrNull { it.packageName == selectedPackage }
    val renameApp = apps.firstOrNull { it.packageName == renamePackage }
    val quotaApp = apps.firstOrNull { it.packageName == quotaPackage }
    val installed = remember(context) { InstalledApps.load(context) }
    val addable = installed.filter { item -> apps.none { it.packageName == item.packageName } }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2_500L)
            notice = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = TgTabBarMetrics.contentBottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = "受管应用", color = colors.textPrimary, fontSize = type.displayMedium)
            Text(
                text = "${apps.size} 个 · 点一行查看与管理",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
            )
            TgButton(
                text = "添加应用",
                onClick = { adding = true },
                variant = TgButtonVariant.Glass,
                size = TgButtonSize.Small,
            )

            if (apps.isEmpty()) {
                TgEmptyState(
                    title = "还没有受管应用",
                    message = "点「添加应用」，先管住最耗时的那个。",
                    action = {
                        TgButton(
                            text = "去添加",
                            onClick = { adding = true },
                            size = TgButtonSize.Small,
                        )
                    },
                )
            } else {
                apps.forEach { app ->
                    val used = AppsMath.usageMinutes(sessions, app.packageName)
                    TgListRow(
                        title = app.displayName,
                        subtitle = "今日 $used 分钟 · 上限 ${app.quotaMinutes}",
                        trailing = "$used / ${app.quotaMinutes}",
                        progress = AppsMath.progress(used, app.quotaMinutes),
                        leadingText = app.shortLabel,
                        onClick = { selectedPackage = app.packageName },
                    )
                }
            }
            if (notice != null) {
                Text(text = notice.orEmpty(), color = colors.textPrimary, fontSize = type.bodySmall)
            }
        }

        // ---- 详情 ----
        TgSheet(
            visible = selectedApp != null,
            onDismiss = { selectedPackage = null },
            title = selectedApp?.displayName.orEmpty(),
            kicker = selectedApp?.packageName,
        ) {
            val app = selectedApp
            if (app != null) {
                val used = AppsMath.usageMinutes(sessions, app.packageName)
                Text(
                    text = "今日 $used 分钟 · 单应用上限 ${app.quotaMinutes} 分钟",
                    color = colors.textPrimary,
                    fontSize = type.bodyMedium,
                )
                Spacer(modifier = Modifier.height(10.dp))
                TgButton(
                    text = "现在打开（试试闸门）",
                    onClick = {
                        selectedPackage = null
                        onOpenApp(app.packageName)
                    },
                    variant = TgButtonVariant.Glass,
                )
                TgButton(
                    text = "改名",
                    onClick = {
                        nameInput = app.displayName
                        renamePackage = app.packageName
                        selectedPackage = null
                    },
                    variant = TgButtonVariant.Ghost,
                )
                TgButton(
                    text = "调整单应用上限",
                    onClick = {
                        quotaInput = app.quotaMinutes.toFloat()
                        quotaPackage = app.packageName
                        selectedPackage = null
                    },
                    variant = TgButtonVariant.Ghost,
                )
                TgButton(
                    text = "移除",
                    onClick = {
                        if (AppsMath.canRemove(apps.size)) {
                            scope.launch { repository.deleteApp(app.packageName) }
                        } else {
                            notice = "至少保留一个受管应用"
                        }
                        selectedPackage = null
                    },
                    variant = TgButtonVariant.Danger,
                )
            }
        }

        // ---- 改名 ----
        TgSheet(
            visible = renameApp != null,
            onDismiss = { renamePackage = null },
            title = "改个名字",
            kicker = "最多 ${AppsMath.MAX_NAME_LENGTH} 个字",
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface2, shapes.md)
                    .padding(12.dp),
            ) {
                BasicTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = type.bodyLarge),
                    cursorBrush = SolidColor(colors.tintOn),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (nameInput.isEmpty()) {
                            Text(
                                text = "给这个应用起个名字",
                                color = colors.textTertiary,
                                fontSize = type.bodyMedium,
                            )
                        }
                        inner()
                    },
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            TgButton(
                text = "保存",
                onClick = {
                    val target = renameApp
                    if (target != null) {
                        scope.launch {
                            repository.renameApp(
                                target.packageName,
                                AppsMath.normalizeName(nameInput, target.displayName),
                            )
                        }
                    }
                    renamePackage = null
                },
            )
            TgButton(
                text = "取消",
                onClick = { renamePackage = null },
                variant = TgButtonVariant.Ghost,
            )
        }

        // ---- 单应用上限 ----
        TgSheet(
            visible = quotaApp != null,
            onDismiss = { quotaPackage = null },
            title = "单应用上限",
            kicker = "${quotaInput.toInt()} 分钟",
        ) {
            TgSlider(
                value = quotaInput,
                onValueChange = { quotaInput = it },
                valueRange = AppsMath.MIN_QUOTA_MINUTES.toFloat()..AppsMath.MAX_QUOTA_MINUTES.toFloat(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            TgButton(
                text = "保存",
                onClick = {
                    val target = quotaApp
                    if (target != null) {
                        scope.launch {
                            repository.upsertApp(AppsMath.withQuota(target, quotaInput.toInt()))
                        }
                    }
                    quotaPackage = null
                },
            )
            TgButton(
                text = "取消",
                onClick = { quotaPackage = null },
                variant = TgButtonVariant.Ghost,
            )
        }

        // ---- 添加 ----
        TgSheet(
            visible = adding,
            onDismiss = { adding = false },
            title = "添加受管应用",
            kicker = "选择一个已安装的应用",
        ) {
            if (addable.isEmpty()) {
                TgEmptyState(
                    title = "没有可添加的应用",
                    message = "已安装的启动器应用都已加入，或系统暂不提供应用列表。",
                )
            } else {
                addable.take(20).forEach { item ->
                    TgListRow(
                        title = item.label,
                        subtitle = item.packageName,
                        leadingText = item.shortLabel,
                        onClick = {
                            scope.launch {
                                repository.upsertApp(
                                    AppsMath.newApp(item.packageName, item.label),
                                )
                            }
                            adding = false
                        },
                    )
                }
            }
            TgButton(text = "关闭", onClick = { adding = false }, variant = TgButtonVariant.Ghost)
        }
    }
}
