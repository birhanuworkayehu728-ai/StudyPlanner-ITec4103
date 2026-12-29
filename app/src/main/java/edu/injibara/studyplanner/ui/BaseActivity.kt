package edu.injibara.studyplanner.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.data.prefs.SettingsManager
import edu.injibara.studyplanner.ui.course.CoursesActivity
import edu.injibara.studyplanner.ui.main.MainActivity
import edu.injibara.studyplanner.ui.progress.ProgressActivity
import edu.injibara.studyplanner.ui.settings.SettingsActivity
import edu.injibara.studyplanner.ui.timer.FocusTimerActivity

/**
 * Shared base Activity inherited by all 6 screens.
 *
 * Responsibilities:
 * 1. Applies the user's saved adjustable text size (`Configuration.fontScale`) to every screen.
 * 2. Enables edge-to-edge layout and pads content safely away from status/navigation bars.
 * 3. Configures the shared bottom navigation bar with explicit intents.
 * 4. Provides [sharePlainText] using an implicit `ACTION_SEND` intent with safe error handling.
 */
abstract class BaseActivity : AppCompatActivity() {

    private var appliedFontScale: Float = SettingsManager.SCALE_NORMAL

    /**
     * Runs before `onCreate()` so Android inflates all `sp` text sizes using the
     * user's saved font scale (Small / Normal / Large / XL).
     */
    override fun attachBaseContext(newBase: Context) {
        val scale = SettingsManager.getFontScale(newBase)
        appliedFontScale = scale
        val config = Configuration(newBase.resources.configuration)
        config.fontScale = scale
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
    }

    override fun onResume() {
        super.onResume()
        // If the user changed text size in Settings and pressed Back, recreate this screen
        // so the updated font scale is reflected right away.
        if (SettingsManager.getFontScale(this) != appliedFontScale) {
            recreate()
        }
    }

    /** Prevents screen content from overlapping the system status bar or gesture bar. */
    protected fun applySystemBarInsets(rootView: View, bottomNav: View? = null) {
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            if (bottomNav != null) {
                v.setPadding(bars.left, bars.top, bars.right, 0)
                bottomNav.setPadding(0, 0, 0, bars.bottom)
            } else {
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            }
            insets
        }
    }

    /** Wires bottom navigation items using explicit Intents with REORDER_TO_FRONT. */
    protected fun setupBottomNav(bottomNav: BottomNavigationView, selectedItemId: Int) {
        bottomNav.selectedItemId = selectedItemId
        bottomNav.setOnItemSelectedListener { item ->
            if (item.itemId == selectedItemId) return@setOnItemSelectedListener true
            val target = when (item.itemId) {
                R.id.nav_plan -> MainActivity::class.java
                R.id.nav_courses -> CoursesActivity::class.java
                R.id.nav_timer -> FocusTimerActivity::class.java
                R.id.nav_progress -> ProgressActivity::class.java
                R.id.nav_settings -> SettingsActivity::class.java
                else -> return@setOnItemSelectedListener false
            }
            val intent = Intent(this, target).apply {
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            startActivity(intent)
            disableTransitionAnimation()
            true
        }
    }

    /** Uses modern overrideActivityTransition on Android 14+ (avoids deprecation warning). */
    private fun disableTransitionAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    /**
     * Launches an implicit `ACTION_SEND` intent (Chapter 3: Implicit Intents) so the student
     * can share their study plan via Telegram, SMS, Email, or Notes.
     * Catches `ActivityNotFoundException` to display a friendly message if no app can handle it.
     */
    protected fun sharePlainText(text: String) {
        if (text.isBlank()) {
            Toast.makeText(this, R.string.share_empty_plan, Toast.LENGTH_SHORT).show()
            return
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.share_plan_subject))
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            startActivity(Intent.createChooser(sendIntent, getString(R.string.share_via)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_to_share, Toast.LENGTH_LONG).show()
        }
    }
}
