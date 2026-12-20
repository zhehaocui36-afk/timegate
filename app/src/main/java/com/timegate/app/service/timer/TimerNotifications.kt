package com.timegate.app.service.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

/**
 * 计时前台服务的通知（R-50 常驻倒计时 + R-51 预警 + R-60 到时高优降级）。
 *
 * minSdk 26，`NotificationChannel` 恒可用。通知文案以代码内字符串落地（res/ 归 S04）。
 */
object TimerNotifications {

    const val CHANNEL_ID = "timegate_timer"
    const val NOTIFICATION_ID = 2001
    const val TIMEOUT_CHANNEL_ID = "timegate_timeout"
    const val TIMEOUT_NOTIFICATION_ID = 2002

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val timer = NotificationChannel(
            CHANNEL_ID,
            "计时",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "受管应用使用计时期间的常驻倒计时"
            setShowBadge(false)
        }
        val timeout = NotificationChannel(
            TIMEOUT_CHANNEL_ID,
            "到时提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "承诺时长归零时的高优提醒"
            setShowBadge(true)
        }
        manager.createNotificationChannel(timer)
        manager.createNotificationChannel(timeout)
    }

    /** 常驻倒计时通知（R-50）：实时显示剩余时间；进入最后 1 分钟时切换标题（R-51）。 */
    fun buildCountdown(context: Context, remainingSeconds: Long, warning: Boolean): Notification {
        val remaining = remainingSeconds.coerceAtLeast(0L)
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(context.applicationInfo.icon)
            .setContentTitle(if (warning) "还剩 1 分钟" else "闸 · 计时中")
            .setContentText("剩余 ${formatRemaining(remaining)}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    /** 到时高优通知：后台启动 TimeoutActivity 被系统拦截时的降级（R-60）。 */
    fun buildTimeout(context: Context): Notification =
        Notification.Builder(context, TIMEOUT_CHANNEL_ID)
            .setSmallIcon(context.applicationInfo.icon)
            .setContentTitle("时间到")
            .setContentText("承诺时长已用完")
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .build()

    /** `MM:SS` 格式化。 */
    fun formatRemaining(totalSeconds: Long): String {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        return "%02d:%02d".format(m, s)
    }
}
