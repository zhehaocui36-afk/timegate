package com.timegate.app.permission

/**
 * 单项权限的真实状态（纯 Kotlin）。
 *
 * 只有「已授予 / 未授予」两态，没有「点一下算授权」的占位态；[PermissionChecker]
 * 逐项回读系统真实状态后落到这里，再交给 [PermissionReducer] 聚合。
 */
enum class PermissionState {
    GRANTED,
    DENIED,
}
