package com.timegate.app.service.timer

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.util.Log
import com.timegate.app.data.repo.RoomTimeGateRepository
import com.timegate.app.domain.gate.ActualMinutes
import com.timegate.app.domain.gate.GateAction
import com.timegate.app.domain.gate.GateEvent
import com.timegate.app.domain.gate.GateState
import com.timegate.app.domain.gate.GateStep
import com.timegate.app.domain.time.SystemClock
import com.timegate.app.usage.ForegroundMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 闸门流程编排器（进程级单例，S09 的「检测 → 闸门 → 计时」粘合层）。
 *
 * - 订阅 [ForegroundMonitor.events]（S08 的接口，StateFlow<ForegroundEvent?>），
 *   命中受管应用且空闲时 [dispatch] 开闸，拉起透明 GateActivity；
 * - 持有 [GateFlow]（状态机 + 落库），所有事件经 [dispatch] 串行化（[Mutex]），
 *   状态机是会话级去重的唯一权威（`Open` 仅在 IDLE 生效）；
 * - 放行后启动 [TimerService] 计时；到时 / 提前结束由 [onTimerElapsed] / [onEarlyFinish] 收口。
 *
 * 依赖方向：service 可依赖 domain、data、usage；**不得 import ui**——拉起 Gate/Timeout
 * Activity 一律用 `setClassName` 字符串显式启动（见 [GATE_ACTIVITY] / [TIMEOUT_ACTIVITY]）。
 */
object GateController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val clock = SystemClock()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var started = false

    /** 闸门流程核心（状态 + 落库）；由 [ensureStarted] 初始化。 */
    @Volatile
    lateinit var flow: GateFlow
        private set

    /** 是否已初始化（[flow] 可安全访问）。 */
    val isReady: Boolean
        get() = started

    private const val GATE_ACTIVITY = "com.timegate.app.ui.gate.GateActivity"
    private const val TIMEOUT_ACTIVITY = "com.timegate.app.ui.timeout.TimeoutActivity"

    /** 启动并订阅前台事件。幂等；进程生命周期内只需调用一次（由应用入口 / 导航壳负责）。 */
    fun ensureStarted(context: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
            val app = context.applicationContext
            appContext = app
            flow = GateFlow(RoomTimeGateRepository(app), clock)
            scope.launch {
                ForegroundMonitor.events.filterNotNull().collect { event ->
                    dispatch(GateEvent.Open(event.packageName))
                }
            }
        }
    }

    /** 串行处理一个闸门事件：推进状态机、执行落库、触发必要的组件切换。 */
    fun dispatch(event: GateEvent) {
        val ctx = appContext ?: return
        scope.launch {
            mutex.withLock {
                val action = flow.handle(event)
                when (action) {
                    GateAction.RECORD_PASSED -> {
                        val s = flow.state.value
                        val pkg = s.packageName ?: return@withLock
                        val dur = s.durationMinutes ?: return@withLock
                        val intentText = s.intentText ?: return@withLock
                        startTimer(ctx, pkg, dur, intentText, s.alternativeText)
                    }

                    GateAction.NONE -> {
                        // Open / ContinueAgain 会进入 DURATION：拉起透明闸门。
                        if (flow.state.value.step == GateStep.DURATION) {
                            launchGateActivity(ctx, flow.state.value.packageName)
                        }
                    }

                    else -> Unit // abandoned / focus：由 Activity 观察 state 自行收尾
                }
            }
        }
    }

    /** 计时归零（由 TimerService 或倒计时页触发，幂等）：记满额、进 TIMEOUT、拉起时间到页。 */
    fun onTimerElapsed() {
        val ctx = appContext ?: return
        scope.launch {
            mutex.withLock {
                val s = flow.state.value
                if (s.step != GateStep.IN_USE) return@withLock
                val planned = s.durationMinutes ?: return@withLock
                flow.finishSession(planned)
                flow.handle(GateEvent.Timeout)
                launchTimeoutActivity(ctx, s)
            }
        }
    }

    /** 倒计时页「提前结束」：按实际分钟向上取整最少 1 分钟计入，回 IDLE，停计时服务。 */
    fun onEarlyFinish() {
        val ctx = appContext ?: return
        scope.launch {
            mutex.withLock {
                val s = flow.state.value
                if (s.step != GateStep.IN_USE) return@withLock
                val session = flow.activeSession.value
                val elapsed = if (session != null) clock.nowMillis() - session.startedAt else 0L
                flow.finishSession(ActualMinutes.of(elapsed))
                flow.handle(GateEvent.EarlyFinish)
                ctx.stopService(Intent(ctx, TimerService::class.java))
            }
        }
    }

    private fun startTimer(
        context: Context,
        packageName: String,
        plannedMinutes: Int,
        intentText: String,
        alternativeText: String?,
    ) {
        val startedAt = flow.activeSession.value?.startedAt ?: clock.nowMillis()
        val intent = Intent(context, TimerService::class.java)
            .setAction(TimerService.ACTION_START)
            .putExtra(TimerService.EXTRA_PACKAGE, packageName)
            .putExtra(TimerService.EXTRA_PLANNED_MINUTES, plannedMinutes)
            .putExtra(TimerService.EXTRA_STARTED_AT, startedAt)
        try {
            context.startForegroundService(intent)
        } catch (t: Throwable) {
            Log.w(TAG, "start TimerService failed", t)
        }
    }

    private fun launchGateActivity(context: Context, packageName: String?) {
        if (packageName == null) return
        try {
            val intent = Intent()
                .setClassName(context, GATE_ACTIVITY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(TimerService.EXTRA_PACKAGE, packageName)
            context.startActivity(intent)
        } catch (t: Throwable) {
            // 后台启动 Activity 被拦截（Android 10+ / ColorOS）：降级，下次前台再弹（R-33 不阻塞用户）。
            Log.w(TAG, "launch GateActivity blocked", t)
        }
    }

    private fun launchTimeoutActivity(context: Context, state: GateState) {
        val pkg = state.packageName ?: return
        try {
            val intent = Intent()
                .setClassName(context, TIMEOUT_ACTIVITY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(TimerService.EXTRA_PACKAGE, pkg)
                .putExtra(TimerService.EXTRA_PLANNED_MINUTES, state.durationMinutes ?: 0)
                .putExtra(TimerService.EXTRA_INTENT_TEXT, state.intentText)
                .putExtra(TimerService.EXTRA_ALTERNATIVE_TEXT, state.alternativeText)
            context.startActivity(intent)
        } catch (t: Throwable) {
            // 失败降级为高优通知（R-60）。
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.notify(TimerNotifications.TIMEOUT_NOTIFICATION_ID, TimerNotifications.buildTimeout(context))
            Log.w(TAG, "launch TimeoutActivity blocked, fallback to notification", t)
        }
    }

    private const val TAG = "GateController"
}
