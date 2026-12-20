package com.timegate.app.permission

/**
 * 权限标识（S07）。
 *
 * 七项能力 = 5 必需 + 2 可选，与 `docs/REQUIREMENTS.md` R-20 / R-21、`docs/PERMISSIONS.md`
 * 一一对应。每项的 [title] / [purpose] / [howTo] / [consequence] / [colorOsNote] 是
 * 引导页与权限文档的唯一文案来源，避免两处措辞漂移。
 *
 * 真实状态由 [PermissionChecker] 回读，跳转由 [SettingsIntent] 提供，聚合逻辑由
 * [PermissionReducer] 计算。本文件纯 Kotlin、零 `import android.*`，可被单测直接引用。
 */
enum class PermissionId(
    /** 是否必需（true=必需，false=可选）。 */
    val required: Boolean,
    /** 显示名。 */
    val title: String,
    /** 用途：为什么要这项能力。 */
    val purpose: String,
    /** 怎么给：跳转路径。 */
    val howTo: String,
    /** 不给会怎样：缺失的后果。 */
    val consequence: String,
    /** ColorOS 特殊开关 / 厂商注意。 */
    val colorOsNote: String,
) {
    // ---- 必需 5 项（缺一不可，R-20）----

    PACKAGE_USAGE_STATS(
        required = true,
        title = "使用情况访问",
        purpose = "读取各应用的前台使用时长，用于统计并触发闸门。",
        howTo = "设置 → 应用 → 特殊应用权限 → 使用情况访问 → 找到「闸」开启。",
        consequence = "统计全是 0，闸门不会触发，到点也不拦截。",
        colorOsNote = "菜单措辞随版本变，用设置顶部搜索框搜「使用情况」最稳。",
    ),
    SYSTEM_ALERT_WINDOW(
        required = true,
        title = "悬浮窗",
        purpose = "让闸门能盖在受管应用上面；也是后台弹出闸门的前提。",
        howTo = "设置 → 应用 → 特殊应用权限 → 显示在其他应用上层 → 允许「闸」。",
        consequence = "闸门弹不出来，拦截失效。",
        colorOsNote = "搜「悬浮窗」或「显示在其他应用上层」。",
    ),
    POST_NOTIFICATIONS(
        required = true,
        title = "通知",
        purpose = "计时期间的常驻通知，以及「剩 1 分钟」的预警。",
        howTo = "设置 → 通知 → 应用通知管理 → 闸 → 允许通知（Android 13+ 首次会弹授权框）。",
        consequence = "没有常驻通知，收不到预警，前台服务也更容易被系统回收。",
        colorOsNote = "搜「通知」。",
    ),
    FOREGROUND_SERVICE(
        required = true,
        title = "前台服务",
        purpose = "让检测与计时服务在后台持续运行。",
        howTo = "无需操作——这是「正常权限」，随安装自动授予；由 Manifest 声明 FOREGROUND_SERVICE 与 specialUse 类型。",
        consequence = "若 Manifest 漏声明，Android 14+ 启动服务即报错，计时会被系统杀掉。",
        colorOsNote = "无独立开关；配合「电池白名单」与「自启动」才能保证不被杀。",
    ),
    REQUEST_IGNORE_BATTERY_OPTIMIZATIONS(
        required = true,
        title = "电池白名单",
        purpose = "免除省电限制，避免息屏几分钟服务就被杀。",
        howTo = "设置 → 电池 → 应用耗电管理 → 闸 → 允许完全后台行为。",
        consequence = "息屏几分钟后，计时与检测就失效。",
        colorOsNote = "ColorOS 搜「耗电」；另需关闭「睡眠待机优化」或对「闸」单独豁免。",
    ),

    // ---- 可选 2 项（可选增强，R-21）----

    RECEIVE_BOOT_COMPLETED(
        required = false,
        title = "自启动",
        purpose = "重启手机后自动拉起监控，不用手动打开一次。",
        howTo = "厂商系统里的「自启动」开关：设置 → 应用 → 自启动管理 → 闸。",
        consequence = "重启后需要手动打开一次「闸」，监控才恢复。",
        colorOsNote = "搜「自启动」；这是厂商独立开关，无标准 API 可回读，属可选增强。",
    ),
    BIND_ACCESSIBILITY_SERVICE(
        required = false,
        title = "无障碍",
        purpose = "「时间到」后帮你一键回桌面。只读包名，不读屏幕文字。",
        howTo = "设置 → 无障碍 → 已安装的服务 → 闸 → 开启。",
        consequence = "「时间到」点「退出」只能撤掉遮挡，回不了桌面。",
        colorOsNote = "搜「无障碍」；说明页会写明「只读包名，不读屏幕文字」。",
    );

    companion object {
        /** 必需 5 项（按声明顺序）。 */
        val REQUIRED: List<PermissionId> = entries.filter { it.required }

        /** 可选 2 项（按声明顺序）。 */
        val OPTIONAL: List<PermissionId> = entries.filterNot { it.required }
    }
}
