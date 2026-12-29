package edu.injibara.studyplanner.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import edu.injibara.studyplanner.data.model.StudySession
import edu.injibara.studyplanner.data.repository.StudyRepository
import edu.injibara.studyplanner.util.DateTimeUtils
import edu.injibara.studyplanner.util.NotificationHelper

/**
 * Combined Started Foreground Service + Bound Service (Chapter 3: Android Services).
 *
 * Why BOTH patterns are used together in Project 4:
 * 1. Started Foreground Service (`startForegroundService` + `startForeground`):
 *    Keeps the timer running reliably when the user minimizes the app or locks the phone,
 *    with a persistent notification showing Pause/Resume and Reset controls.
 * 2. Bound Service (`onBind` + `TimerBinder`):
 *    Allows `FocusTimerActivity` to connect directly and observe live `timerState`
 *    updates for the circular progress ring and `MM:SS` countdown text.
 */
class FocusTimerService : Service() {

    enum class TimerStatus { IDLE, RUNNING, PAUSED, COMPLETED }

    /** Immutable snapshot of everything the UI needs to render the timer. */
    data class TimerState(
        val status: TimerStatus = TimerStatus.IDLE,
        val remainingMillis: Long = DEFAULT_STUDY_MIN * 60_000L,
        val totalMillis: Long = DEFAULT_STUDY_MIN * 60_000L,
        val isStudySession: Boolean = true,
        val courseId: Long = -1L,
        val courseName: String = ""
    )

    /** Local Binder returned to FocusTimerActivity so it can read `timerState` and call methods. */
    inner class TimerBinder : Binder() {
        fun getService(): FocusTimerService = this@FocusTimerService
    }

    private val binder = TimerBinder()
    private val handler = Handler(Looper.getMainLooper())
    private val _timerState = MutableLiveData(TimerState())
    val timerState: LiveData<TimerState> = _timerState

    // Using SystemClock.elapsedRealtime() prevents drift and ignores manual clock changes.
    private var endRealtimeMillis: Long = 0L
    private var startedAtWallMillis: Long = 0L

    /** Repeating 1-second loop updating remaining time and the ongoing notification. */
    private val tickRunnable = object : Runnable {
        override fun run() {
            val current = _timerState.value ?: return
            if (current.status != TimerStatus.RUNNING) return

            val remaining = (endRealtimeMillis - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            if (remaining <= 0L) {
                completeSession(current)
            } else {
                _timerState.value = current.copy(remainingMillis = remaining)
                NotificationHelper.updateTimerNotification(
                    this@FocusTimerService,
                    DateTimeUtils.formatCountdown(remaining),
                    current.isStudySession,
                    true,
                    current.courseName
                )
                handler.postDelayed(this, 1000L)
            }
        }
    }

    /** Called by Android when FocusTimerActivity calls `bindService(...)`. */
    override fun onBind(intent: Intent?): IBinder = binder

    /**
     * Called when started via `startForegroundService(...)` OR when the user taps a
     * Pause/Resume/Reset action button inside the persistent notification.
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val minutes = intent.getIntExtra(EXTRA_DURATION_MINUTES, DEFAULT_STUDY_MIN)
                val isStudy = intent.getBooleanExtra(EXTRA_IS_STUDY, true)
                val courseId = intent.getLongExtra(EXTRA_COURSE_ID, -1L)
                val courseName = intent.getStringExtra(EXTRA_COURSE_NAME).orEmpty()
                startSession(minutes, isStudy, courseId, courseName)
            }
            ACTION_PAUSE -> pauseSession()
            ACTION_RESUME -> resumeSession()
            ACTION_STOP -> stopAndReset()
        }
        // START_NOT_STICKY: don't auto-restart an old finished timer if the OS kills the process.
        return START_NOT_STICKY
    }

    /** Initializes a fresh countdown session and promotes this service to foreground. */
    private fun startSession(minutes: Int, isStudy: Boolean, courseId: Long, courseName: String) {
        val totalMs = minutes.coerceAtLeast(1) * 60_000L
        startedAtWallMillis = System.currentTimeMillis()
        endRealtimeMillis = SystemClock.elapsedRealtime() + totalMs

        val newState = TimerState(
            status = TimerStatus.RUNNING,
            remainingMillis = totalMs,
            totalMillis = totalMs,
            isStudySession = isStudy,
            courseId = courseId,
            courseName = courseName
        )
        _timerState.value = newState
        promoteToForeground(newState)

        handler.removeCallbacks(tickRunnable)
        handler.postDelayed(tickRunnable, 1000L)
    }

    /** Freezes the remaining time and switches the notification button to "Resume". */
    fun pauseSession() {
        val current = _timerState.value ?: return
        if (current.status != TimerStatus.RUNNING) return

        handler.removeCallbacks(tickRunnable)
        val remaining = (endRealtimeMillis - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        val pausedState = current.copy(status = TimerStatus.PAUSED, remainingMillis = remaining)
        _timerState.value = pausedState

        NotificationHelper.updateTimerNotification(
            this,
            DateTimeUtils.formatCountdown(remaining),
            pausedState.isStudySession,
            false,
            pausedState.courseName
        )
    }

    /** Continues counting down from the paused remaining milliseconds. */
    fun resumeSession() {
        val current = _timerState.value ?: return
        if (current.status != TimerStatus.PAUSED) return

        endRealtimeMillis = SystemClock.elapsedRealtime() + current.remainingMillis
        val runningState = current.copy(status = TimerStatus.RUNNING)
        _timerState.value = runningState
        promoteToForeground(runningState)

        handler.removeCallbacks(tickRunnable)
        handler.postDelayed(tickRunnable, 1000L)
    }

    /** Stops the timer, resets state back to IDLE, removes notification, and stops the service. */
    fun stopAndReset() {
        handler.removeCallbacks(tickRunnable)
        val current = _timerState.value ?: TimerState()
        _timerState.value = TimerState(
            status = TimerStatus.IDLE,
            remainingMillis = current.totalMillis,
            totalMillis = current.totalMillis,
            isStudySession = current.isStudySession,
            courseId = current.courseId,
            courseName = current.courseName
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * Runs when the countdown hits 00:00:
     * 1. Logs STUDY sessions into SQLite (off the main thread via StudyRepository).
     * 2. Shows a high-priority completion alert notification.
     * 3. Removes the foreground notification and stops the service.
     */
    private fun completeSession(current: TimerState) {
        handler.removeCallbacks(tickRunnable)
        val durationMinutes = (current.totalMillis / 60_000L).toInt().coerceAtLeast(1)

        if (current.isStudySession && current.courseId > 0L) {
            val repo = StudyRepository(applicationContext)
            repo.insertSession(
                StudySession(
                    courseId = current.courseId,
                    durationMinutes = durationMinutes,
                    startedAtMillis = if (startedAtWallMillis > 0L) startedAtWallMillis else System.currentTimeMillis(),
                    sessionType = StudySession.TYPE_STUDY
                )
            )
        }

        _timerState.value = current.copy(
            status = TimerStatus.COMPLETED,
            remainingMillis = 0L
        )

        NotificationHelper.showSessionCompleteNotification(
            this,
            current.isStudySession,
            durationMinutes,
            current.courseName
        )

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * Calls `startForeground(...)` with `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` on Android 14+
     * to satisfy strict modern foreground service policies declared in AndroidManifest.xml.
     */
    private fun promoteToForeground(state: TimerState) {
        val notification = NotificationHelper.buildTimerNotification(
            context = this,
            remainingText = DateTimeUtils.formatCountdown(state.remainingMillis),
            isStudySession = state.isStudySession,
            isRunning = state.status == TimerStatus.RUNNING,
            courseName = state.courseName
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.TIMER_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.TIMER_NOTIFICATION_ID, notification)
        }
    }

    /** Always cancel pending Handler callbacks to prevent memory leaks when destroyed. */
    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        super.onDestroy()
    }

    companion object {
        const val DEFAULT_STUDY_MIN = 25

        // Intent actions sent by FocusTimerActivity and notification action buttons
        const val ACTION_START = "edu.injibara.studyplanner.ACTION_START"
        const val ACTION_PAUSE = "edu.injibara.studyplanner.ACTION_PAUSE"
        const val ACTION_RESUME = "edu.injibara.studyplanner.ACTION_RESUME"
        const val ACTION_STOP = "edu.injibara.studyplanner.ACTION_STOP"

        // Explicit intent extras configuring a new timer session
        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
        const val EXTRA_IS_STUDY = "extra_is_study"
        const val EXTRA_COURSE_ID = "extra_course_id"
        const val EXTRA_COURSE_NAME = "extra_course_name"
    }
}
