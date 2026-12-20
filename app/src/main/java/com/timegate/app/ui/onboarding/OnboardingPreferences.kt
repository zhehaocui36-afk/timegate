package com.timegate.app.ui.onboarding

import android.content.Context
import androidx.core.content.edit

/**
 * 引导相关的 UI 偏好（SharedPreferences，不在 Room 五表，见 `docs/DATA.md` §7）。
 *
 * - [isOnboarded] / [markOnboarded]：S07 引导完成后置位；S10 接导航时据此决定
 *   展示引导还是首页四 Tab。
 * - [reset]：S10「清空数据」时调用，回到首次引导页。
 *
 * SharedPreferences 文件名与 key 写死，供 S10 / S12 复用，勿改名。
 */
object OnboardingPreferences {

    const val PREFS_NAME = "timegate_prefs"
    const val KEY_ONBOARDED = "onboarded"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isOnboarded(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONBOARDED, false)

    fun markOnboarded(context: Context) {
        prefs(context).edit { putBoolean(KEY_ONBOARDED, true) }
    }

    fun reset(context: Context) {
        prefs(context).edit { remove(KEY_ONBOARDED) }
    }
}
