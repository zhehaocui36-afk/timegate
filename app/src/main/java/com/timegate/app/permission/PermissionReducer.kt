package com.timegate.app.permission

/**
 * 权限状态归约器（S07，纯 Kotlin，可单测）。
 *
 * 输入是「每项权限的真实状态」，输出是引导页需要的 UI 状态：
 * - [PermissionUiState.canContinue]：5 项必需全绿才为 true（R-12）。
 * - [PermissionUiState.requiredMissing]：缺失的必需项（用于禁用「继续」并逐项提示）。
 * - [PermissionUiState.optionalDenied]：缺失的可选项（允许继续，但该行显示后果说明，R-12）。
 *
 * 归约器是纯函数：同一输入永远得到同一输出。因此「从系统设置返回后 onResume 回读
 * 真实状态」只需要重新调用 [reduce] 一次，即可得到刷新后的正确结果——不存在隐藏缓存。
 */
data class PermissionUiState(
    val canContinue: Boolean,
    val requiredMissing: List<PermissionId>,
    val optionalDenied: List<PermissionId>,
)

object PermissionReducer {

    /**
     * 聚合单次回读结果。
     *
     * @param status 每项权限的真实状态；缺失的键按「未授予」保守处理。
     */
    fun reduce(status: Map<PermissionId, PermissionState>): PermissionUiState {
        val requiredMissing = PermissionId.REQUIRED.filter {
            status[it] != PermissionState.GRANTED
        }
        val optionalDenied = PermissionId.OPTIONAL.filter {
            status[it] != PermissionState.GRANTED
        }
        return PermissionUiState(
            canContinue = requiredMissing.isEmpty(),
            requiredMissing = requiredMissing,
            optionalDenied = optionalDenied,
        )
    }
}
