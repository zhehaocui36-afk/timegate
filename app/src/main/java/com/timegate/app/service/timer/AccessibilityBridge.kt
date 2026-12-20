package com.timegate.app.service.timer

import android.accessibilityservice.AccessibilityService

/**
 * 「退出回桌面」的桥（R-61 / R-111）。
 *
 * `performGlobalAction(GLOBAL_ACTION_HOME)` 只能由无障碍服务实例调用，而无障碍服务
 * （`service/detection/TimeGateAccessibilityService`）归 S08，S09 不直接改。
 * 本桥由 S09 持有：无障碍服务在 `onServiceConnected` 时 [attach]、销毁时 [detach]；
 * 到时页「退出」读 [com.timegate.app.permission.PermissionChecker] 判断 GRANTED 后调 [goHome]。
 * 若桥里没有实例（S08 尚未接入或无障碍未开），[goHome] 返回 false，上层只撤遮挡、不假装成功。
 */
object AccessibilityBridge {

    @Volatile
    private var service: AccessibilityService? = null

    /** 由无障碍服务（S08）在 onServiceConnected 调用。 */
    fun attach(service: AccessibilityService) {
        this.service = service
    }

    /** 由无障碍服务（S08）在 onDestroy / onUnbind 调用。 */
    fun detach() {
        service = null
    }

    /** 仅通过 performGlobalAction(GLOBAL_ACTION_HOME) 回桌面。成功返回 true。 */
    fun goHome(): Boolean =
        service?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) == true
}
