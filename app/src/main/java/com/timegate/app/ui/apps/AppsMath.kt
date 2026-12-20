package com.timegate.app.ui.apps

import com.timegate.app.data.local.AppPolicyEntity
import com.timegate.app.data.local.UsageSessionEntity

/**
 * 受管应用页的纯计算（S10，R-100 / R-13）。
 *
 * 增删改名一律经 `TimeGateRepository`（`upsertApp` / `deleteApp` / `renameApp`），
 * 本对象只负责校验与构造，保证重启后由 Room 持久化。
 */
object AppsMath {

    /** demo 改名上限 8 个字。 */
    const val MAX_NAME_LENGTH = 8
    const val MIN_QUOTA_MINUTES = 1
    const val MAX_QUOTA_MINUTES = 120
    const val DEFAULT_QUOTA_MINUTES = 60

    /** 空白输入不改名字；超长截断，与 demo `prompt()` 行为一致。 */
    fun normalizeName(input: String, fallback: String): String {
        val trimmed = input.trim()
        return if (trimmed.isEmpty()) fallback else trimmed.take(MAX_NAME_LENGTH)
    }

    fun shortLabel(name: String): String = name.trim().take(1).ifBlank { "?" }

    /** 单应用当日已用分钟（只计已计入的会话）。 */
    fun usageMinutes(sessions: List<UsageSessionEntity>, packageName: String): Int =
        sessions.filter { it.packageName == packageName }.sumOf { it.actualMinutes ?: 0 }

    /** 上限进度；quota <= 0 时返回 0，避免除零。 */
    fun progress(usedMinutes: Int, quotaMinutes: Int): Float =
        if (quotaMinutes <= 0) 0f
        else (usedMinutes.coerceAtLeast(0).toFloat() / quotaMinutes.toFloat()).coerceIn(0f, 1f)

    /**
     * R-13 / R-100：受管应用至少保留 1 个，最后一个不允许移除。
     * 空列表仍由页面显示 `TgEmptyState`（首次进入 / 清空数据 / 异常数据不崩）。
     */
    fun canRemove(currentCount: Int): Boolean = currentCount > 1

    /** 新建受管应用记录；上限钳制在 1–120 分钟。 */
    fun newApp(packageName: String, label: String, quotaMinutes: Int = DEFAULT_QUOTA_MINUTES): AppPolicyEntity {
        val clean = normalizeName(label, packageName)
        return AppPolicyEntity(
            packageName = packageName,
            displayName = clean,
            shortLabel = shortLabel(clean),
            quotaMinutes = quotaMinutes.coerceIn(MIN_QUOTA_MINUTES, MAX_QUOTA_MINUTES),
            managed = true,
        )
    }

    fun renamed(app: AppPolicyEntity, newName: String): AppPolicyEntity =
        app.copy(displayName = normalizeName(newName, app.displayName))

    fun withQuota(app: AppPolicyEntity, quotaMinutes: Int): AppPolicyEntity =
        app.copy(quotaMinutes = quotaMinutes.coerceIn(MIN_QUOTA_MINUTES, MAX_QUOTA_MINUTES))
}
