package com.timegate.app.permission

import android.app.AppOpsManager
import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/**
 * 真实状态回读（Android）。
 *
 * 引导页每次进入 / onResume 都调用 [check]，逐项回读系统真实授权状态，**不做
 * 「点一下算授权」的占位**（R-11）。
 *
 * 两类「正常权限」（`FOREGROUND_SERVICE`、`RECEIVE_BOOT_COMPLETED`）随安装自动授予、
 * 用户不可撤销、也没有系统设置开关，因此恒为 [PermissionState.GRANTED]——这是诚实的
 * 「无需操作」，不是伪造的授权。其余五项读真实系统状态：
 *
 * | 权限 | 回读方式 |
 * |---|---|
 * | PACKAGE_USAGE_STATS | AppOps `OPSTR_GET_USAGE_STATS` |
 * | SYSTEM_ALERT_WINDOW | `Settings.canDrawOverlays` |
 * | POST_NOTIFICATIONS | `NotificationManagerCompat.areNotificationsEnabled` |
 * | REQUEST_IGNORE_BATTERY_OPTIMIZATIONS | `PowerManager.isIgnoringBatteryOptimizations` |
 * | BIND_ACCESSIBILITY_SERVICE | `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` 是否含本包服务 |
 */
object PermissionChecker {

    fun check(context: Context): Map<PermissionId, PermissionState> =
        PermissionId.entries.associateWith { checkOne(context, it) }

    fun checkOne(context: Context, id: PermissionId): PermissionState = when (id) {
        PermissionId.PACKAGE_USAGE_STATS ->
            if (hasUsageStatsAccess(context)) PermissionState.GRANTED else PermissionState.DENIED

        PermissionId.SYSTEM_ALERT_WINDOW ->
            if (Settings.canDrawOverlays(context)) PermissionState.GRANTED else PermissionState.DENIED

        PermissionId.POST_NOTIFICATIONS ->
            if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                PermissionState.GRANTED
            } else {
                PermissionState.DENIED
            }

        // 正常权限：随安装自动授予，不可撤销。
        PermissionId.FOREGROUND_SERVICE -> PermissionState.GRANTED

        PermissionId.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS ->
            if (isIgnoringBatteryOptimizations(context)) {
                PermissionState.GRANTED
            } else {
                PermissionState.DENIED
            }

        // AOSP 层是正常权限（自动授予）；厂商「自启动」开关无标准 API 可回读。
        PermissionId.RECEIVE_BOOT_COMPLETED -> PermissionState.GRANTED

        PermissionId.BIND_ACCESSIBILITY_SERVICE ->
            if (isAccessibilityEnabled(context)) PermissionState.GRANTED else PermissionState.DENIED
    }

    private fun hasUsageStatsAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        // compileSdk 37（Android 15+）上 checkOpNoThrow 为推荐 API（unsafe 版本已弃用）。
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun isAccessibilityEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        // 判断本包名下是否注册了任一无障碍服务（不依赖 S08 具体类名）。
        val prefix = "${context.packageName}/"
        return enabled.split(':').any { it.startsWith(prefix) }
    }
}
