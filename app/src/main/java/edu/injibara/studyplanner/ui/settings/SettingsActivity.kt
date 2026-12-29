package edu.injibara.studyplanner.ui.settings

import android.os.Bundle
import androidx.activity.viewModels
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.data.model.PlanRange
import edu.injibara.studyplanner.data.prefs.SettingsManager
import edu.injibara.studyplanner.databinding.ActivitySettingsBinding
import edu.injibara.studyplanner.ui.BaseActivity
import edu.injibara.studyplanner.viewmodel.StudyViewModel

/**
 * Settings screen providing:
 * 1. Dark Mode toggle (System / Light / Dark), saved via SharedPreferences.
 * 2. Adjustable Text Size (Small / Normal / Large / XL), applied globally by BaseActivity.
 * 3. Export & Share Daily/Weekly study plans via implicit Intent (`ACTION_SEND`).
 */
class SettingsActivity : BaseActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val viewModel: StudyViewModel by viewModels()

    // Prevents toggle listeners from firing while initial saved buttons are checked programmatically.
    private var suppressListeners = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootSettings, binding.bottomNav)
        setupBottomNav(binding.bottomNav, R.id.nav_settings)

        // Back arrow returns cleanly to the previous screen.
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        loadCurrentSelections()
        setupListeners()
        suppressListeners = false
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNav.selectedItemId = R.id.nav_settings
    }

    /** Highlights the toggle buttons matching preferences currently saved in SharedPreferences. */
    private fun loadCurrentSelections() {
        val themeBtn = when (SettingsManager.getThemeMode(this)) {
            SettingsManager.THEME_LIGHT -> R.id.btnThemeLight
            SettingsManager.THEME_DARK -> R.id.btnThemeDark
            else -> R.id.btnThemeSystem
        }
        binding.toggleTheme.check(themeBtn)

        val scale = SettingsManager.getFontScale(this)
        val sizeBtn = when {
            scale <= 0.90f -> R.id.btnSizeSmall
            scale >= 1.25f -> R.id.btnSizeXLarge
            scale >= 1.10f -> R.id.btnSizeLarge
            else -> R.id.btnSizeNormal
        }
        binding.toggleTextSize.check(sizeBtn)
    }

    private fun setupListeners() {
        // Save theme choice and apply DayNight switch immediately.
        binding.toggleTheme.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (suppressListeners || !isChecked) return@addOnButtonCheckedListener
            val mode = when (checkedId) {
                R.id.btnThemeLight -> SettingsManager.THEME_LIGHT
                R.id.btnThemeDark -> SettingsManager.THEME_DARK
                else -> SettingsManager.THEME_SYSTEM
            }
            if (mode != SettingsManager.getThemeMode(this)) {
                SettingsManager.setThemeMode(this, mode)
            }
        }

        // Save new fontScale and recreate this screen so the preview & labels resize immediately.
        binding.toggleTextSize.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (suppressListeners || !isChecked) return@addOnButtonCheckedListener
            val newScale = when (checkedId) {
                R.id.btnSizeSmall -> SettingsManager.SCALE_SMALL
                R.id.btnSizeLarge -> SettingsManager.SCALE_LARGE
                R.id.btnSizeXLarge -> SettingsManager.SCALE_XLARGE
                else -> SettingsManager.SCALE_NORMAL
            }
            if (newScale != SettingsManager.getFontScale(this)) {
                SettingsManager.setFontScale(this, newScale)
                recreate()
            }
        }

        // Implicit Intent (ACTION_SEND) to share Daily or Weekly study plan as plain text.
        binding.btnShareToday.setOnClickListener {
            viewModel.buildShareablePlan(PlanRange.DAILY) { sharePlainText(it) }
        }
        binding.btnShareWeek.setOnClickListener {
            viewModel.buildShareablePlan(PlanRange.WEEKLY) { sharePlainText(it) }
        }
    }
}
