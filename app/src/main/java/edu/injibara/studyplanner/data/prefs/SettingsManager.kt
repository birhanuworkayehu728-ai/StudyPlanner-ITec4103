package edu.injibara.studyplanner.data.prefs

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/**
 * Persists lightweight user preferences (Dark Mode and adjustable Text Size)
 * using Android SharedPreferences so settings survive app restarts.
 */
object SettingsManager {
    private const val PREFS_NAME = "study_planner_settings"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_FONT_SCALE = "font_scale"

    // Supported theme options
    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    // Font scale multipliers applied via Configuration.fontScale in BaseActivity
    const val SCALE_SMALL = 0.85f
    const val SCALE_NORMAL = 1.0f
    const val SCALE_LARGE = 1.15f
    const val SCALE_XLARGE = 1.30f

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThemeMode(context: Context): Int =
        prefs(context).getInt(KEY_THEME_MODE, THEME_SYSTEM)

    /** Saves the selected theme and immediately notifies AppCompat to switch colors. */
    fun setThemeMode(context: Context, mode: Int) {
        prefs(context).edit().putInt(KEY_THEME_MODE, mode).apply()
        applyThemeMode(mode)
    }

    /** Called in StudyPlannerApp.onCreate() so the saved theme applies from the first frame. */
    fun applySavedTheme(context: Context) {
        applyThemeMode(getThemeMode(context))
    }

    private fun applyThemeMode(mode: Int) {
        val delegateMode = when (mode) {
            THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(delegateMode)
    }

    fun getFontScale(context: Context): Float =
        prefs(context).getFloat(KEY_FONT_SCALE, SCALE_NORMAL)

    fun setFontScale(context: Context, scale: Float) {
        prefs(context).edit().putFloat(KEY_FONT_SCALE, scale).apply()
    }
}
