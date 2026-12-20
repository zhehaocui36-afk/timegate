package com.timegate.app.service.detection

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

/**
 * 检测服务的常驻通知（R-50 同款常驻通知思路，检测服务专用）。
 *
 * minSdk 26，`NotificationChannel` / 双参 `Notification.Builder` 恒可用，无需版本分支。
 * 通知文案暂以代码内字符串落地（res/ 归 S04，S08 不改 strings.xml）；后续可由 S10/S04 抽到 strings.xml。
 */
object DetectionNotifications {

    const val CHANNEL_ID = "timegate_detection"
    const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "前台检测",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "检测受管应用前台状态，用于触发闸门"
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun build(context: Context): Notification =
        Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(context.applicationInfo.icon)
            .setContentTitle("闸 · 检测中")
            .setContentText("正在识别你打开的受管应用")
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
}
