package com.timegate.app.service.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.timegate.app.service.detection.DetectionService

/**
 * 重启后自动恢复前台检测服务（R-50 / R-120 ③）。
 *
 * S11 CR-1 落地（项目负责人授权，2026-12-07）：S11 真机自检③「重启手机 → 常驻通知」
 * 因缺少 BOOT_COMPLETED 接收器而不通过。本类补齐「重启恢复」闭环：
 * 1. [GateController.ensureStarted] 恢复闸门编排（订阅前台事件），否则检测命中无人触发闸门；
 * 2. `startForegroundService(DetectionService)` 恢复检测轮询与常驻通知。
 *
 * 依赖方向（ARCHITECTURE §3.2）：本类位于 `service/timer`，可依赖 `service/detection`
 * （编排器 → 检测器，单向，无反向依赖）。onboarded 标志直接读 SharedPreferences，
 * **不 import `ui/onboarding/OnboardingPreferences`**（避免 service → ui 反向依赖）；
 * key 与 `OnboardingPreferences` 保持一致（`timegate_prefs` / `onboarded`），勿改名。
 *
 * - 未引导完成（onboarded=false）：直接返回，不拉起服务（无受管应用，无需监控）。
 * - 失败降级（R-33）：`runCatching` 兜底；未授权 PACKAGE_USAGE_STATS 时
 *   [DetectionService] 内部自会降级为 null 轮询，不崩、不阻断。
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ONBOARDED, false)) return

        GateController.ensureStarted(context)
        runCatching {
            context.startForegroundService(Intent(context, DetectionService::class.java))
        }
    }

    private companion object {
        const val PREFS_NAME = "timegate_prefs"
        const val KEY_ONBOARDED = "onboarded"
    }
}
