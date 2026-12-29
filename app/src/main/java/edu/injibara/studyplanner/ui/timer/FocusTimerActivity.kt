package edu.injibara.studyplanner.ui.timer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.data.model.Course
import edu.injibara.studyplanner.databinding.ActivityFocusTimerBinding
import edu.injibara.studyplanner.service.FocusTimerService
import edu.injibara.studyplanner.ui.BaseActivity
import edu.injibara.studyplanner.util.DateTimeUtils
import edu.injibara.studyplanner.util.NotificationHelper
import edu.injibara.studyplanner.viewmodel.StudyViewModel

/**
 * Focus Timer screen (Study & Break sessions).
 *
 * Demonstrates Service Binding lifecycle:
 * - Binds to [FocusTimerService] in `onStart()` to receive live remaining time updates.
 * - Unbinds in `onStop()` to prevent memory leaks.
 * - Because Start calls `startForegroundService(...)`, the timer KEEPS RUNNING in the
 *   background even after leaving this screen, locking the phone, or rotating the device.
 */
class FocusTimerActivity : BaseActivity() {

    private lateinit var binding: ActivityFocusTimerBinding
    private val viewModel: StudyViewModel by viewModels()

    private var timerService: FocusTimerService? = null
    private var isBound: Boolean = false
    private var lastObservedState: FocusTimerService.TimerState = FocusTimerService.TimerState()

    private var courses: List<Course> = emptyList()
    private var pendingCourseId: Long = -1L
    private var isStudyMode: Boolean = true
    private var selectedMinutes: Int = 25

    // Preset durations in minutes (1m Demo makes live presentation easy).
    private val studyDurations = intArrayOf(1, 15, 25, 45)
    private val breakDurations = intArrayOf(1, 5, 10, 15)

    private var pendingStartAction: (() -> Unit)? = null

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, R.string.perm_notif_denied, Toast.LENGTH_LONG).show()
        }
        pendingStartAction?.invoke()
        pendingStartAction = null
    }

    /** Callback receiving the local TimerBinder when connected to FocusTimerService. */
    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as FocusTimerService.TimerBinder
            timerService = binder.getService()
            isBound = true
            binding.tvServiceBadge.visibility = View.VISIBLE
            timerService?.timerState?.observe(this@FocusTimerActivity) { state ->
                renderTimerState(state)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            isBound = false
            timerService = null
            binding.tvServiceBadge.visibility = View.INVISIBLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFocusTimerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootTimer, binding.bottomNav)
        setupBottomNav(binding.bottomNav, R.id.nav_timer)

        // Back arrow returns cleanly to the previous screen (timer keeps running if active).
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        pendingCourseId = intent.getLongExtra(EXTRA_COURSE_ID, -1L)

        // Restore selected session mode and duration across screen rotation.
        if (savedInstanceState != null) {
            isStudyMode = savedInstanceState.getBoolean(STATE_IS_STUDY, true)
            selectedMinutes = savedInstanceState.getInt(STATE_MINUTES, 25)
            pendingCourseId = savedInstanceState.getLong(STATE_COURSE_ID, pendingCourseId)
            binding.toggleMode.check(if (isStudyMode) R.id.btnModeStudy else R.id.btnModeBreak)
        }

        updateDurationChips()
        updateIdlePreview()
        setupListeners()

        viewModel.courses.observe(this) { list ->
            courses = list
            binding.spinnerCourse.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                list
            )
            if (pendingCourseId > 0L) {
                val idx = list.indexOfFirst { it.id == pendingCourseId }
                if (idx >= 0) binding.spinnerCourse.setSelection(idx)
            }
        }
    }

    /** Handles receiving a new course extra while this singleTop Activity is already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val cid = intent.getLongExtra(EXTRA_COURSE_ID, -1L)
        if (cid > 0L) {
            pendingCourseId = cid
            val idx = courses.indexOfFirst { it.id == cid }
            if (idx >= 0) binding.spinnerCourse.setSelection(idx)
        }
    }

    override fun onStart() {
        super.onStart()
        // Bind to FocusTimerService whenever this screen becomes visible.
        val bindIntent = Intent(this, FocusTimerService::class.java)
        bindService(bindIntent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNav.selectedItemId = R.id.nav_timer
        viewModel.loadCourses()
    }

    override fun onStop() {
        super.onStop()
        // Unbind when hidden to avoid leaks; the foreground service continues counting down.
        if (isBound) {
            timerService?.timerState?.removeObservers(this)
            unbindService(serviceConnection)
            isBound = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_IS_STUDY, isStudyMode)
        outState.putInt(STATE_MINUTES, selectedMinutes)
        val selectedCourse = courses.getOrNull(binding.spinnerCourse.selectedItemPosition)
        outState.putLong(STATE_COURSE_ID, selectedCourse?.id ?: pendingCourseId)
    }

    private fun setupListeners() {
        binding.toggleMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isActiveTimer()) return@addOnButtonCheckedListener
            isStudyMode = checkedId == R.id.btnModeStudy
            selectedMinutes = if (isStudyMode) 25 else 5
            binding.cardCoursePicker.visibility = if (isStudyMode) View.VISIBLE else View.GONE
            updateDurationChips()
            updateIdlePreview()
        }

        binding.chipGroupDuration.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isActiveTimer() || checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val durations = if (isStudyMode) studyDurations else breakDurations
            selectedMinutes = when (checkedIds.first()) {
                R.id.chipOpt1 -> durations[0]
                R.id.chipOpt2 -> durations[1]
                R.id.chipOpt3 -> durations[2]
                R.id.chipOpt4 -> durations[3]
                else -> if (isStudyMode) 25 else 5
            }
            updateIdlePreview()
        }

        binding.btnStartPause.setOnClickListener {
            when (lastObservedState.status) {
                FocusTimerService.TimerStatus.RUNNING -> timerService?.pauseSession()
                FocusTimerService.TimerStatus.PAUSED -> timerService?.resumeSession()
                else -> checkPermissionAndStart()
            }
        }

        binding.btnReset.setOnClickListener {
            if (isActiveTimer()) {
                timerService?.stopAndReset()
            } else {
                updateIdlePreview()
            }
        }
    }

    /** Validates course selection, requests notification permission if needed, then starts service. */
    private fun checkPermissionAndStart() {
        val selectedCourse = courses.getOrNull(binding.spinnerCourse.selectedItemPosition)
        if (isStudyMode && selectedCourse == null) {
            Toast.makeText(this, R.string.error_select_course, Toast.LENGTH_LONG).show()
            return
        }

        val startAction = {
            val startIntent = Intent(this, FocusTimerService::class.java).apply {
                action = FocusTimerService.ACTION_START
                putExtra(FocusTimerService.EXTRA_DURATION_MINUTES, selectedMinutes)
                putExtra(FocusTimerService.EXTRA_IS_STUDY, isStudyMode)
                putExtra(FocusTimerService.EXTRA_COURSE_ID, selectedCourse?.id ?: -1L)
                putExtra(FocusTimerService.EXTRA_COURSE_NAME, selectedCourse?.code.orEmpty())
            }
            // Start as a Foreground Service so countdown continues when app goes to background.
            ContextCompat.startForegroundService(this, startIntent)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(this)
        ) {
            pendingStartAction = startAction
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.perm_notif_title)
                .setMessage(R.string.perm_notif_message)
                .setNegativeButton(R.string.perm_notif_not_now) { _, _ ->
                    startAction()
                    pendingStartAction = null
                }
                .setPositiveButton(R.string.perm_notif_allow) { _, _ ->
                    notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                .show()
        } else {
            startAction()
        }
    }

    /** Updates countdown text, ring progress, status message, and button labels from service state. */
    private fun renderTimerState(state: FocusTimerService.TimerState) {
        lastObservedState = state
        val active = state.status == FocusTimerService.TimerStatus.RUNNING ||
            state.status == FocusTimerService.TimerStatus.PAUSED

        // Lock mode/duration/course pickers while a session is active.
        setControlsEnabled(!active)

        val ringColor = ContextCompat.getColor(
            this,
            if (if (active) state.isStudySession else isStudyMode) R.color.timer_study else R.color.timer_break
        )
        binding.progressRing.setIndicatorColor(ringColor)

        when (state.status) {
            FocusTimerService.TimerStatus.RUNNING -> {
                binding.tvCountdown.text = DateTimeUtils.formatCountdown(state.remainingMillis)
                val progress = if (state.totalMillis > 0) {
                    ((state.remainingMillis * 1000L) / state.totalMillis).toInt()
                } else 0
                binding.progressRing.progress = progress
                binding.tvTimerStatus.text = if (state.isStudySession) {
                    getString(R.string.status_studying, state.courseName.ifBlank { getString(R.string.app_name) })
                } else {
                    getString(R.string.status_break)
                }
                binding.btnStartPause.setText(R.string.btn_pause)
                binding.btnStartPause.setIconResource(R.drawable.ic_pause)
            }

            FocusTimerService.TimerStatus.PAUSED -> {
                binding.tvCountdown.text = DateTimeUtils.formatCountdown(state.remainingMillis)
                val progress = if (state.totalMillis > 0) {
                    ((state.remainingMillis * 1000L) / state.totalMillis).toInt()
                } else 0
                binding.progressRing.progress = progress
                binding.tvTimerStatus.setText(R.string.status_paused)
                binding.btnStartPause.setText(R.string.btn_resume)
                binding.btnStartPause.setIconResource(R.drawable.ic_play)
            }

            FocusTimerService.TimerStatus.COMPLETED -> {
                binding.tvCountdown.text = "00:00"
                binding.progressRing.progress = 0
                binding.tvTimerStatus.setText(
                    if (state.isStudySession) R.string.notif_study_done_title else R.string.notif_break_done_title
                )
                binding.btnStartPause.setText(R.string.btn_start)
                binding.btnStartPause.setIconResource(R.drawable.ic_play)
            }

            FocusTimerService.TimerStatus.IDLE -> {
                updateIdlePreview()
                binding.btnStartPause.setText(R.string.btn_start)
                binding.btnStartPause.setIconResource(R.drawable.ic_play)
            }
        }
    }

    private fun updateDurationChips() {
        if (isStudyMode) {
            binding.chipOpt1.setText(R.string.chip_1m_demo)
            binding.chipOpt2.setText(R.string.chip_15m)
            binding.chipOpt3.setText(R.string.chip_25m)
            binding.chipOpt4.setText(R.string.chip_45m)
            val id = when (selectedMinutes) {
                1 -> R.id.chipOpt1
                15 -> R.id.chipOpt2
                45 -> R.id.chipOpt4
                else -> R.id.chipOpt3
            }
            binding.chipGroupDuration.check(id)
        } else {
            binding.chipOpt1.setText(R.string.chip_1m_demo)
            binding.chipOpt2.setText(R.string.chip_5m)
            binding.chipOpt3.setText(R.string.chip_10m)
            binding.chipOpt4.setText(R.string.chip_15m)
            val id = when (selectedMinutes) {
                1 -> R.id.chipOpt1
                10 -> R.id.chipOpt3
                15 -> R.id.chipOpt4
                else -> R.id.chipOpt2
            }
            binding.chipGroupDuration.check(id)
        }
    }

    private fun updateIdlePreview() {
        binding.tvCountdown.text = DateTimeUtils.formatCountdown(selectedMinutes * 60_000L)
        binding.progressRing.progress = 1000
        binding.tvTimerStatus.setText(R.string.status_ready)
        val color = ContextCompat.getColor(
            this,
            if (isStudyMode) R.color.timer_study else R.color.timer_break
        )
        binding.progressRing.setIndicatorColor(color)
        binding.cardCoursePicker.visibility = if (isStudyMode) View.VISIBLE else View.GONE
    }

    private fun setControlsEnabled(enabled: Boolean) {
        binding.toggleMode.isEnabled = enabled
        binding.btnModeStudy.isEnabled = enabled
        binding.btnModeBreak.isEnabled = enabled
        binding.spinnerCourse.isEnabled = enabled
        binding.chipOpt1.isEnabled = enabled
        binding.chipOpt2.isEnabled = enabled
        binding.chipOpt3.isEnabled = enabled
        binding.chipOpt4.isEnabled = enabled
    }

    private fun isActiveTimer(): Boolean =
        lastObservedState.status == FocusTimerService.TimerStatus.RUNNING ||
            lastObservedState.status == FocusTimerService.TimerStatus.PAUSED

    companion object {
        const val EXTRA_COURSE_ID = "extra_course_id"
        const val EXTRA_COURSE_NAME = "extra_course_name"
        private const val STATE_IS_STUDY = "state_is_study"
        private const val STATE_MINUTES = "state_minutes"
        private const val STATE_COURSE_ID = "state_course_id"
    }
}
