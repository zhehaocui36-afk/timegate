package com.timegate.app.service.detection

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.timegate.app.service.timer.AccessibilityBridge
import com.timegate.app.usage.AccessibilitySource
import com.timegate.app.usage.ForegroundMonitor

/**
 * 无障碍服务（R-24 / R-31，可选加速）。
 *
 * 自我限权（R-24，硬约束）：
 * - 只订阅 `typeWindowStateChanged`（由 res/xml 配置 + onAccessibilityEvent 双重保证）。
 * - 只读 [AccessibilityEvent.getPackageName]，绝不读取屏幕文字或内容描述（R-24 自我限权）。
 * - 配置 `canRetrieveWindowContent="false"`、不申请 interactive windows（见 S04 变更请求）。
 *
 * 包名经 [AccessibilitySource] 汇入 [ForegroundMonitor]，与主源共享去重。
 *
 * 类名固定为 [TimeGateAccessibilityService]，供 S09 / S11 引用（见 docs/handoff/S08.md）。
 */
class TimeGateAccessibilityService : AccessibilityService() {

    private val accessibilitySource by lazy { AccessibilitySource(ForegroundMonitor::report) }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // 只处理窗口切换；其他事件类型一律忽略（R-24）。
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        accessibilitySource.onWindowStateChanged(event.packageName?.toString())
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityBridge.attach(this)
    }

    override fun onDestroy() {
        AccessibilityBridge.detach()
        super.onDestroy()
    }

    override fun onInterrupt() {
        // 无需处理：本服务不读取屏幕内容，被打断无需清理状态。
    }
}
