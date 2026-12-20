package com.timegate.app.ui.onboarding

import android.annotation.SuppressLint
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.time.LocalDate
import java.time.ZoneId

/**
 * 已安装应用枚举 + 使用时长排序（S07 选应用页数据源）。
 *
 * 数据来源：
 * 1. 已安装的「启动器应用」用 `PackageManager.queryIntentActivities(MAIN/LAUNCHER)` 枚举；
 *    Android 11+ 需要 Manifest 的 `<queries>` 声明（R-23，属 S04，见 handoff 变更请求），
 *    否则返回空列表（ColorOS 另有「应用列表」独立开关，见 HANDOFF G.6）。
 * 2. 使用时长用 `UsageStatsManager.queryUsageStats(INTERVAL_DAILY)` 读「当日」前台时长，
 *    仅用于选应用页的默认勾选排序；正式的前台检测统计由 S08 的 usage 包负责。
 *
 * 本文件属 S07 的 ui/onboarding 包，不新造 usage 包，避免越界。
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val shortLabel: String,
    val usageMillis: Long,
) {
    /** 当日使用时长文案；不足 1 分钟返回 null（列表里不显示）。 */
    val usageText: String?
        get() {
            val minutes = usageMillis / 60_000L
            return if (minutes <= 0) null else "${minutes} 分钟"
        }
}

object InstalledApps {

    /** 新建受管应用时的默认单应用上限（分钟）。 */
    const val DEFAULT_QUOTA_MINUTES = 60

    fun load(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val usage = loadUsageMillis(context)

        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = runCatching { pm.queryIntentActivities(launcher, 0) }
            .getOrDefault(emptyList())

        return resolveInfos
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val appInfo = info.activityInfo.applicationInfo
                val label = appInfo?.let {
                    runCatching { pm.getApplicationLabel(it).toString() }.getOrDefault(pkg)
                } ?: pkg
                val clean = label.ifBlank { pkg }
                InstalledApp(
                    packageName = pkg,
                    label = clean,
                    shortLabel = clean.take(1).ifBlank { "?" },
                    usageMillis = usage[pkg] ?: 0L,
                )
            }
            .distinctBy { it.packageName }
            .sortedWith(
                compareByDescending<InstalledApp> { it.usageMillis }
                    .thenBy { it.label },
            )
    }

    @SuppressLint("MissingPermission")
    private fun loadUsageMillis(context: Context): Map<String, Long> {
        // PACKAGE_USAGE_STATS 是 appop 权限（非普通运行时权限）：真实授权由
        // PermissionChecker 的 AppOps 检查把关，未授予时本函数安全返回空 Map。
        // 权限声明与 <queries> 属 S04 的 Manifest（见 docs/handoff/S07.md 变更请求）。
        val usm = runCatching {
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        }.getOrNull() ?: return emptyMap()

        val end = System.currentTimeMillis()
        val start = LocalDate.now()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val stats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
        }.getOrDefault(emptyList())

        return stats.associate { it.packageName to it.totalTimeInForeground }
    }
}
