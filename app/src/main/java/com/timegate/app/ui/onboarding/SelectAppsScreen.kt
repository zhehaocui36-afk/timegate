package com.timegate.app.ui.onboarding

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.timegate.app.data.local.AppPolicyEntity
import com.timegate.app.data.repo.TimeGateRepository
import com.timegate.app.ui.components.TgButton
import com.timegate.app.ui.components.TgCard
import com.timegate.app.ui.components.TgEmptyState
import com.timegate.app.ui.theme.TimeGateTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 选受管应用屏（R-13）。
 *
 * - 枚举已安装启动器应用，按「当日使用时长」降序排列；
 * - 默认勾选使用时长最高的 3 个（[InstalledApps.load] 已排序，取前 3）；
 * - 可增删勾选，但总数不得为 0：取消最后一个不生效并提示；
 * - 确认后经 [TimeGateRepository.upsertApp] 写入受管应用，并置位 onboarded。
 */
@Composable
fun SelectAppsScreen(
    repository: TimeGateRepository,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val installed = withContext(Dispatchers.IO) {
            InstalledApps.load(context.applicationContext)
        }
        apps = installed
        selected = installed.take(3).map { it.packageName }.toSet()
        loading = false
    }

    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type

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
                text = "先管住哪几个？",
                color = colors.textPrimary,
                fontSize = type.displayMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "不必贪多。默认勾选最近用得最多的 3 个，总数至少留 1 个。",
                color = colors.textPrimary,
                fontSize = type.bodySmall,
            )
            Spacer(modifier = Modifier.height(16.dp))

            when {
                loading -> {
                    Text(
                        text = "正在读取应用…",
                        color = colors.textPrimary,
                        fontSize = type.bodyMedium,
                    )
                }
                apps.isEmpty() -> {
                    TgEmptyState(
                        title = "没有检测到应用",
                        message = "ColorOS 请在「权限管理 → 闸 → 其他权限 → 应用列表」里允许；Android 11+ 依赖清单的 <queries> 声明。",
                    )
                }
                else -> {
                    TgCard {
                        apps.forEach { app ->
                            AppPickRow(
                                app = app,
                                selected = app.packageName in selected,
                                onClick = {
                                    if (app.packageName in selected) {
                                        if (selected.size <= 1) {
                                            Toast.makeText(
                                                context,
                                                "至少留一个应用",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        } else {
                                            selected = selected - app.packageName
                                        }
                                    } else {
                                        selected = selected + app.packageName
                                    }
                                },
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            TgButton(
                text = "开始使用（已选 ${selected.size}）",
                enabled = selected.isNotEmpty() && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        val byPackage = apps.associateBy { it.packageName }
                        selected.forEach { pkg ->
                            val app = byPackage[pkg] ?: return@forEach
                            repository.upsertApp(
                                AppPolicyEntity(
                                    packageName = app.packageName,
                                    displayName = app.label,
                                    shortLabel = app.shortLabel,
                                    quotaMinutes = InstalledApps.DEFAULT_QUOTA_MINUTES,
                                    managed = true,
                                ),
                            )
                        }
                        OnboardingPreferences.markOnboarded(context)
                        onFinish()
                    }
                },
            )
        }
    }
}

@Composable
private fun AppPickRow(
    app: InstalledApp,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    val shapes = TimeGateTheme.shapes

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(colors.surface3, shapes.sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = app.shortLabel, color = colors.textPrimary, fontSize = type.bodyMedium)
        }
        Spacer(modifier = Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = app.label, color = colors.textPrimary, fontSize = type.bodyLarge)
            app.usageText?.let {
                Text(text = it, color = colors.textPrimary, fontSize = type.caption)
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(if (selected) colors.tint else colors.surface2, shapes.full)
                .border(
                    width = 1.dp,
                    color = if (selected) colors.tint else colors.lineStrong,
                    shape = shapes.full,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Text(text = "✓", color = colors.tintInk, fontSize = type.caption)
            }
        }
    }
}
