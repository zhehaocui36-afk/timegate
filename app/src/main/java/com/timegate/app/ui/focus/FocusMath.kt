package com.timegate.app.ui.focus

import com.timegate.app.data.local.FocusSessionEntity
import com.timegate.app.domain.time.RemainingTime
import java.util.Locale

/**
 * 专注会话的纯计算（S10，R-90 / R-91 / R-63）。
 *
 * 关键交接（S09 `handoff/S09.md`「给 S10」第 2 条）：
 * `TimeoutActivity.onStartFocus` 已派发 `GateEvent.StartFocus`，`GateFlow` 已插入
 * 一条 10 分钟 `focus_session`（`plannedMinutes=10`、`completed=false`、`startedAt=now`）。
 * S10 **只经 `observeFocusSessions()` 续接，绝不重复插入**。
 *
 * 25 分钟专注（今日页入口）由 S10 自行 `insertFocusSession`，完成后
 * `updateFocusSession(copy(endedAt=now, completed=true))`；放弃 = `completed=false`。
 * 倒计时按时间戳现算（`RemainingTime.elapsedSeconds`），不存剩余秒（R-52）。
 */
object FocusMath {

    const val STANDARD_MINUTES = 25
    const val SHORT_MINUTES = 10

    /** 到点后仍允许触发「完成」写库的宽限（毫秒），避免边界上刚好错过。 */
    const val GRACE_MILLIS = 60_000L

    /**
     * 从全部会话里挑「仍在进行」的最新一条：未完成、未写 endedAt、未过期。
     *
     * - 10 分钟短专注与 25 分钟专注通用；
     * - 已结束（endedAt 非空）或历史残留（超过计划时长 + 宽限）不再自动弹出，
     *   避免每次冷启动都被几天前的悬空会话劫持。
     */
    fun resumableSession(
        sessions: List<FocusSessionEntity>,
        nowMillis: Long,
    ): FocusSessionEntity? =
        sessions.asSequence()
            .filter { !it.completed && it.endedAt == null }
            .filter { nowMillis >= it.startedAt }
            .filter { (nowMillis - it.startedAt) <= it.plannedMinutes * 60_000L + GRACE_MILLIS }
            .sortedWith(
                compareByDescending<FocusSessionEntity> { it.startedAt }
                    .thenByDescending { it.id },
            )
            .firstOrNull()

    /**
     * 剩余秒数（向下取整到秒，误差 < 1 秒，不为负）。
     * `speed > 1` 为 Debug 演示加速，只作用于专注页显示，不写回时间戳。
     */
    fun remainingSeconds(
        session: FocusSessionEntity,
        nowMillis: Long,
        speed: Int = 1,
    ): Long {
        val scale = speed.coerceAtLeast(1).toLong()
        val planned = session.plannedMinutes.coerceAtLeast(0) * 60L
        val elapsed = RemainingTime.elapsedSeconds(session.startedAt, nowMillis)
        return (planned - elapsed * scale).coerceAtLeast(0L)
    }

    /** 环的剩余比例（0–1）。 */
    fun progress(session: FocusSessionEntity, nowMillis: Long, speed: Int = 1): Float {
        val planned = (session.plannedMinutes.coerceAtLeast(1) * 60L).toFloat()
        return (remainingSeconds(session, nowMillis, speed) / planned).coerceIn(0f, 1f)
    }

    /** 新建一条进行中的专注会话（调用方负责 `insertFocusSession`）。 */
    fun start(dayKey: String, nowMillis: Long, minutes: Int): FocusSessionEntity =
        FocusSessionEntity(
            dayKey = dayKey,
            startedAt = nowMillis,
            endedAt = null,
            plannedMinutes = minutes,
            completed = false,
        )

    /** 完成 / 放弃的收口 copy（调用方负责 `updateFocusSession`）。 */
    fun finish(session: FocusSessionEntity, nowMillis: Long, completed: Boolean): FocusSessionEntity =
        session.copy(endedAt = nowMillis, completed = completed)

    /** mm:ss（Locale.ROOT，避免非数字分隔符）。 */
    fun formatClock(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        return String.format(Locale.ROOT, "%02d:%02d", safe / 60L, safe % 60L)
    }
}
