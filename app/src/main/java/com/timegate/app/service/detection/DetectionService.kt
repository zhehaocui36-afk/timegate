package com.timegate.app.service.detection

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.timegate.app.data.repo.RoomTimeGateRepository
import com.timegate.app.domain.time.SystemClock
import com.timegate.app.usage.DetectionSource
import com.timegate.app.usage.ForegroundDetector
import com.timegate.app.usage.ForegroundMonitor
import com.timegate.app.usage.UsageStatsSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/**
 * 前台检测服务（R-30）。
 *
 * - 前台服务：`START_STICKY` + 常驻通知（被系统/用户强停后由系统尝试重启，R-55）。
 * - 2 秒轮询 [UsageStatsSource]，命中受管应用经 [ForegroundMonitor] 产出前台事件（供 S09 订阅）。
 * - 无障碍加速（R-31）：由 [TimeGateAccessibilityService] 事件驱动，同写 [ForegroundMonitor]。
 *
 * 权限状态不在此自判：`PACKAGE_USAGE_STATS` 是否授予由 [UsageStatsSource] 内部 try/catch
 * 兜底（未授予 → queryEvents 抛 SecurityException → 返回 null，R-33），符合「统一读
 * PermissionChecker、不另写判断」的约定（S07 handoff）。
 */
class DetectionService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        DetectionNotifications.ensureChannel(this)
        startForeground(DetectionNotifications.NOTIFICATION_ID, DetectionNotifications.build(this))

        val clock = SystemClock()
        val selfPackage = packageName
        val launcherPackages = resolveLauncherPackages(this)
        val repo = RoomTimeGateRepository(this)

        // 受管应用集合：经仓库观察，供 detector 的 isManaged 谓词读取（不直接碰 DAO，S06 handoff）。
        val managedPackages = AtomicReference<Set<String>>(emptySet())
        serviceScope.launch {
            repo.observeManagedApps().collect { apps ->
                managedPackages.set(apps.map { it.packageName }.toSet())
            }
        }

        val detector = ForegroundDetector(
            clock = clock,
            selfPackage = selfPackage,
            launcherPackages = launcherPackages,
            isManaged = { pkg -> pkg in managedPackages.get() },
        )
        ForegroundMonitor.start(detector)

        // 2 秒轮询（R-30）。
        val source = UsageStatsSource(this, clock)
        pollJob = serviceScope.launch {
            while (isActive) {
                val pkg = source.currentForegroundPackage()
                ForegroundMonitor.report(pkg, DetectionSource.USAGE_STATS)
                delay(POLL_INTERVAL_MILLIS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        pollJob?.cancel()
        serviceScope.cancel()
        ForegroundMonitor.stop()
        super.onDestroy()
    }

    /**
     * 解析系统桌面（launcher）包名集合（R-34）。
     * 注意：Android 11+ 需 `<queries>` 声明 CATEGORY_HOME 才能枚举到，否则返回空集
     * （此时桌面仍会因「未受管」而不触发，属可接受降级；已在 handoff 变更请求中申请）。
     */
    private fun resolveLauncherPackages(context: Context): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return try {
            context.packageManager.queryIntentActivities(intent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        } catch (t: Throwable) {
            emptySet()
        }
    }

    companion object {
        /** 轮询周期：2 秒（R-30）。 */
        const val POLL_INTERVAL_MILLIS = 2_000L
    }
}
