package com.timegate.app.service.timer

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.timegate.app.domain.time.RemainingTime
import com.timegate.app.domain.time.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 计时前台服务（R-50 / R-51 / R-53 / R-54 / R-55 / R-56）。
 *
 * - `START_STICKY`：被系统强停后自起；重启时若进程内仍有进行中的会话，恢复常驻通知与计时；
 * - 只存时间戳（`startedAt`），剩余时长每次经 [RemainingTime] 现算（R-52 / R-54）；
 * - 剩 1 分钟预警一次（常驻通知标题 + 震动，R-51）；
 * - 归零 → 通知 [GateController.onTimerElapsed] 记满额并拉起时间到页，随后自行停止；
 * - `foregroundServiceType="specialUse"` + subtype 由 S04 在 Manifest 落地（见 handoff/S09.md）。
 */
class TimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clock = SystemClock()
    private var tickJob: Job? = null

    private var packageName: String? = null
    private var plannedMinutes: Int = 0
    private var startedAt: Long = 0L
    private var warned = false

    override fun onCreate() {
        super.onCreate()
        TimerNotifications.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                packageName = intent.getStringExtra(EXTRA_PACKAGE)
                plannedMinutes = intent.getIntExtra(EXTRA_PLANNED_MINUTES, 0)
                startedAt = intent.getLongExtra(EXTRA_STARTED_AT, 0L)
                if (startedAt <= 0L) startedAt = clock.nowMillis()
                warned = false
                startForeground(NOTIFICATION_ID, currentNotification())
                startTicking()
            }

            else -> {
                // 强停自起（intent 为 null）：从进程内会话恢复（START_STICKY 不杀进程）。
                recoverOrStop()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        tickJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startTicking() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive) {
                val plannedSeconds = plannedMinutes * 60L
                val remaining = RemainingTime.remainingSeconds(plannedSeconds, startedAt, clock.nowMillis())

                if (remaining <= 0L) {
                    onTimeoutReached()
                    return@launch
                }

                if (remaining <= WARN_SECONDS && !warned) {
                    warned = true
                    vibrate()
                }
                updateNotification(remaining)
                delay(TICK_MILLIS)
            }
        }
    }

    private suspend fun onTimeoutReached() {
        // 记满额 + 进 TIMEOUT + 拉起时间到页（幂等，由 GateController 收口）。
        GateController.onTimerElapsed()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun currentNotification(): android.app.Notification =
        TimerNotifications.buildCountdown(this, plannedMinutes * 60L, warned)

    private fun updateNotification(remaining: Long) {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, TimerNotifications.buildCountdown(this, remaining, warned))
    }

    private fun recoverOrStop() {
        // 进程存活时的会话恢复；进程被杀需 S11 的启动链路重建。
        if (!GateController.isReady) {
            stopSelf()
            return
        }
        val session = GateController.flow.activeSession.value
        if (session != null && session.endedAt == null && session.plannedMinutes > 0) {
            packageName = session.packageName
            plannedMinutes = session.plannedMinutes
            startedAt = session.startedAt
            warned = false
            startForeground(NOTIFICATION_ID, currentNotification())
            startTicking()
        } else {
            stopSelf()
        }
    }

    private fun vibrate() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            vibrator.vibrate(VibrationEffect.createOneShot(200L, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Throwable) {
            // 缺 VIBRATE 权限或厂商限制时静默降级，不影响计时。
        }
    }

    companion object {
        const val ACTION_START = "com.timegate.app.service.timer.action.START"

        const val EXTRA_PACKAGE = "packageName"
        const val EXTRA_PLANNED_MINUTES = "durationMinutes"
        const val EXTRA_STARTED_AT = "startedAt"
        const val EXTRA_INTENT_TEXT = "intentText"
        const val EXTRA_ALTERNATIVE_TEXT = "alternativeText"

        const val NOTIFICATION_ID = TimerNotifications.NOTIFICATION_ID

        /** 预警阈值：剩 60 秒（R-51）。 */
        const val WARN_SECONDS = 60L

        /** 计时滴答周期。 */
        const val TICK_MILLIS = 1_000L
    }
}
