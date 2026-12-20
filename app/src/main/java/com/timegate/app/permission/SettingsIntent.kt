package com.timegate.app.permission

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * 每项权限跳转对应系统设置页的 Intent（S07）。
 *
 * 返回 `null` 表示该项无需跳转（`FOREGROUND_SERVICE` 是正常权限，无可撤销开关）；
 * 其余六项都跳到系统页，引导页 `startActivity` 后等 onResume 回读真实状态（R-11）。
 *
 * `RECEIVE_BOOT_COMPLETED` 的「自启动」在 AOSP 层无可切换页，其开关位于厂商系统，
 * 统一跳「应用信息」页作为入口（ColorOS 的自启动 / 耗电 / 速冻都在这里）。
 */
object SettingsIntent {

    fun forPermission(context: Context, id: PermissionId): Intent? = when (id) {
        PermissionId.PACKAGE_USAGE_STATS ->
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

        PermissionId.SYSTEM_ALERT_WINDOW ->
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )

        PermissionId.POST_NOTIFICATIONS ->
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

        PermissionId.FOREGROUND_SERVICE -> null

        PermissionId.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS ->
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

        PermissionId.RECEIVE_BOOT_COMPLETED ->
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            )

        PermissionId.BIND_ACCESSIBILITY_SERVICE ->
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    }
}
