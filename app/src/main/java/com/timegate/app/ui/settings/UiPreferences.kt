package com.timegate.app.ui.settings

import android.content.Context
import androidx.core.content.edit
import com.timegate.app.ui.onboarding.OnboardingPreferences

/**
 * UI 偏好（S10，R-103）。
 *
 * 主题 / 玻璃通透度 / 震动反馈 / 演示时间加速都是简单 KV，**不在 Room 五表**
 * （`docs/DATA.md` §7）。与 S07 的 `OnboardingPreferences` 共用同一个
 * SharedPreferences 文件（[OnboardingPreferences.PREFS_NAME]），但 key 不同，
 * 因此 `OnboardingPreferences.reset(context)` 只删 `onboarded`，不会误删这里的值。
 *
 * 「清空全部数据」需同时调用 [reset] 与 `OnboardingPreferences.reset(context)`，
 * 让应用回到首次启动状态（R-82）。
 */
enum class ThemeMode { System, Light, Dark }

object UiPreferences {

    const val KEY_THEME = "ui_theme"
    const val KEY_GLASS = "ui_glass"
    const val KEY_HAPTIC = "ui_haptic"
    const val KEY_SPEED = "ui_speed"

    const val DEFAULT_GLASS = 60
    const val DEFAULT_HAPTIC = true
    const val DEFAULT_SPEED = 1

    /** 演示时间加速档位（1× 正常，仅 Debug 包可见，R-103）。 */
    val SPEED_OPTIONS: List<Int> = listOf(1, 10, 60)

    private fun prefs(context: Context) =
        context.getSharedPreferences(OnboardingPreferences.PREFS_NAME, Context.MODE_PRIVATE)

    fun theme(context: Context): ThemeMode =
        when (prefs(context).getString(KEY_THEME, ThemeMode.System.name)) {
            ThemeMode.Light.name -> ThemeMode.Light
            ThemeMode.Dark.name -> ThemeMode.Dark
            else -> ThemeMode.System
        }

    fun setTheme(context: Context, mode: ThemeMode) {
        prefs(context).edit { putString(KEY_THEME, mode.name) }
    }

    fun glass(context: Context): Int =
        prefs(context).getInt(KEY_GLASS, DEFAULT_GLASS).coerceIn(0, 100)

    fun setGlass(context: Context, value: Int) {
        prefs(context).edit { putInt(KEY_GLASS, value.coerceIn(0, 100)) }
    }

    fun isHaptic(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HAPTIC, DEFAULT_HAPTIC)

    fun setHaptic(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_HAPTIC, enabled) }
    }

    fun speed(context: Context): Int {
        val value = prefs(context).getInt(KEY_SPEED, DEFAULT_SPEED)
        return if (value in SPEED_OPTIONS) value else DEFAULT_SPEED
    }

    fun setSpeed(context: Context, value: Int) {
        prefs(context).edit {
            putInt(KEY_SPEED, if (value in SPEED_OPTIONS) value else DEFAULT_SPEED)
        }
    }

    /** 只删本文件的 key；`onboarded` 由 S07 的 `OnboardingPreferences.reset` 负责。 */
    fun reset(context: Context) {
        prefs(context).edit {
            remove(KEY_THEME)
            remove(KEY_GLASS)
            remove(KEY_HAPTIC)
            remove(KEY_SPEED)
        }
    }

    /**
     * 玻璃通透度 → 半透明面 alpha（S05 静态基线的动态覆盖，见 `DESIGN.md` §3.5 / §8）。
     *
     * 值越大越通透（alpha 越低）；0 = 接近实色磨砂，100 = 最通透。
     * 返回 `glassTop` / `glassBottom` 两个 alpha，页面层用
     * `CompositionLocalProvider(LocalTimeGateColors provides colors.copy(...))` 覆盖，
     * **不修改 S05 的主题文件**。
     */
    fun glassAlphas(value: Int): Pair<Float, Float> {
        val v = value.coerceIn(0, 100) / 100f
        val top = (0.95f - 0.55f * v).coerceIn(0.25f, 0.98f)
        val bottom = (0.98f - 0.20f * v).coerceIn(0.45f, 0.98f)
        return top to bottom
    }
}
