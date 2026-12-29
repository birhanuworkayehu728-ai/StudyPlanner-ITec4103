package edu.injibara.studyplanner.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.service.FocusTimerService
import edu.injibara.studyplanner.ui.task.AddEditTaskActivity
import edu.injibara.studyplanner.ui.timer.FocusTimerActivity

/**
 * Central helper for creating notification channels and building/showing all notifications:
 * 1. Ongoing Focus Timer countdown notification (with Pause/Resume and Reset action buttons).
 * 2. Session-complete high-priority alert when a study/break timer finishes.
 * 3. Task deadline reminder alert that opens the exact task when tapped.
 */
object NotificationHelper {
    const val CHANNEL_TIMER = "study_timer_channel"
    const val CHANNEL_ALERTS = "study_alerts_channel"
    const val TIMER_NOTIFICATION_ID = 1001
    const val SESSION_COMPLETE_NOTIFICATION_ID = 1002

    /** Creates required Android 8.0+ notification channels (called once from StudyPlannerApp). */
    fun createNotificationChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        // Low importance so ticking countdown updates stay silent and do not spam sound/vibration.
        val timerChannel = NotificationChannel(
            CHANNEL_TIMER,
            context.getString(R.string.channel_timer_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_timer_desc)
            setShowBadge(false)
        }

        // High importance so completed sessions and upcoming deadlines alert the student clearly.
        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.channel_alerts_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_alerts_desc)
            enableVibration(true)
        }

        manager.createNotificationChannel(timerChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    /** Checks POST_NOTIFICATIONS runtime permission (only required on Android 13 / API 33+). */
    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Builds the persistent foreground notification displayed while FocusTimerService runs.
     * Uses FLAG_IMMUTABLE on every PendingIntent as required on Android 12+ for security.
     */
    fun buildTimerNotification(
        context: Context,
        remainingText: String,
        isStudySession: Boolean,
        isRunning: Boolean,
        courseName: String
    ): Notification {
        // Tapping the notification body brings the student back to FocusTimerActivity.
        val openTimerIntent = Intent(context, FocusTimerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            openTimerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action button 1: Pause (if running) or Resume (if paused).
        val toggleActionIntent = Intent(context, FocusTimerService::class.java).apply {
            action = if (isRunning) FocusTimerService.ACTION_PAUSE else FocusTimerService.ACTION_RESUME
        }
        val togglePending = PendingIntent.getService(
            context,
            1,
            toggleActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action button 2: Reset / stop the background service.
        val stopActionIntent = Intent(context, FocusTimerService::class.java).apply {
            action = FocusTimerService.ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            context,
            2,
            stopActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            !isRunning -> context.getString(R.string.notif_timer_paused_title)
            isStudySession -> context.getString(R.string.notif_timer_study_title)
            else -> context.getString(R.string.notif_timer_break_title)
        }
        val subtitle = if (isStudySession && courseName.isNotBlank()) {
            "$courseName · ${context.getString(R.string.notif_timer_remaining, remainingText)}"
        } else {
            context.getString(R.string.notif_timer_remaining, remainingText)
        }

        return NotificationCompat.Builder(context, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_notif_alert)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(contentIntent)
            .setOngoing(true)        // Cannot be swiped away while the timer is active
            .setOnlyAlertOnce(true)  // Updates smoothly without re-triggering sound
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(
                if (isRunning) R.drawable.ic_pause else R.drawable.ic_play,
                context.getString(if (isRunning) R.string.btn_pause else R.string.btn_resume),
                togglePending
            )
            .addAction(
                R.drawable.ic_stop,
                context.getString(R.string.btn_reset),
                stopPending
            )
            .build()
    }

    /** Updates the existing countdown notification text each second. */
    fun updateTimerNotification(
        context: Context,
        remainingText: String,
        isStudySession: Boolean,
        isRunning: Boolean,
        courseName: String
    ) {
        if (!hasNotificationPermission(context)) return
        try {
            val notification = buildTimerNotification(context, remainingText, isStudySession, isRunning, courseName)
            NotificationManagerCompat.from(context).notify(TIMER_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked from system settings while running.
        }
    }

    /** Displays a high-priority notification when a Study or Break countdown reaches 00:00. */
    fun showSessionCompleteNotification(
        context: Context,
        isStudySession: Boolean,
        durationMinutes: Int,
        courseName: String
    ) {
        if (!hasNotificationPermission(context)) return
        val openIntent = Intent(context, FocusTimerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isStudySession) {
            context.getString(R.string.notif_study_done_title)
        } else {
            context.getString(R.string.notif_break_done_title)
        }
        val body = if (isStudySession) {
            val label = courseName.ifBlank { context.getString(R.string.app_name) }
            context.getString(R.string.notif_study_done_body, durationMinutes, label)
        } else {
            context.getString(R.string.notif_break_done_body)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notif_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(SESSION_COMPLETE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    /**
     * Displays a task deadline reminder notification.
     * Tapping it launches AddEditTaskActivity with an explicit intent extra (`EXTRA_TASK_ID`).
     */
    fun showDeadlineReminderNotification(
        context: Context,
        taskId: Long,
        taskTitle: String,
        courseCode: String,
        deadlineMillis: Long
    ) {
        if (!hasNotificationPermission(context)) return
        val openTaskIntent = Intent(context, AddEditTaskActivity::class.java).apply {
            putExtra(AddEditTaskActivity.EXTRA_TASK_ID, taskId)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            taskId.toInt(),
            openTaskIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = context.getString(R.string.notif_deadline_title, courseCode.ifBlank { "Task" })
        val body = context.getString(
            R.string.notif_deadline_body,
            taskTitle,
            DateTimeUtils.formatDateTime(deadlineMillis)
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notif_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        try {
            // Offset notification ID by 2000 so deadline alerts never overwrite timer notifications.
            NotificationManagerCompat.from(context).notify(2000 + taskId.toInt(), notification)
        } catch (_: SecurityException) {
        }
    }
}
