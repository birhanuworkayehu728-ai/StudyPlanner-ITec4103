package edu.injibara.studyplanner

import android.app.Application
import edu.injibara.studyplanner.data.prefs.SettingsManager
import edu.injibara.studyplanner.util.NotificationHelper

/**
 * Custom Application class that runs once when the app process starts,
 * before any Activity, Service, or BroadcastReceiver is created.
 *
 * Registered in AndroidManifest.xml via `android:name=".StudyPlannerApp"`.
 */
class StudyPlannerApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // 1. Restore the user's saved theme (System / Light / Dark) before the first screen draws
        //    so there is no bright white flash when the app opens in Dark Mode.
        SettingsManager.applySavedTheme(this)

        // 2. Register notification channels once at startup (required on Android 8.0 / API 26+).
        //    Creating them again is safe because Android ignores duplicate channel IDs.
        NotificationHelper.createNotificationChannels(this)
    }
}
