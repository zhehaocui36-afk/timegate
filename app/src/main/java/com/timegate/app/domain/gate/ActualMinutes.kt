package com.timegate.app.domain.gate

/**
 * 提前结束的计费分钟（R-53）。
 *
 * 规则：按实际已用分钟**向上取整**，且**最少 1 分钟**。
 * - 使用 30 秒提前结束 → 1 分钟；
 * - 使用 3 分 10 秒提前结束 → 4 分钟；
 * - 瞬时结束（0 秒）→ 仍记 1 分钟。
 *
 * 本类纯 Kotlin、零 `import android.*`。
 */
object ActualMinutes {

    const val MILLIS_PER_MINUTE = 60_000L

    /**
     * @param elapsedMillis 实际已经过的毫秒数。
     * @return 计入的分钟数，恒 ≥ 1。
     */
    fun of(elapsedMillis: Long): Int {
        if (elapsedMillis <= 0L) return 1
        val minutes = (elapsedMillis + MILLIS_PER_MINUTE - 1L) / MILLIS_PER_MINUTE
        return minutes.coerceAtLeast(1L).toInt()
    }
}
