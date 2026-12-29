package edu.injibara.studyplanner.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import edu.injibara.studyplanner.service.DeadlineReminderReceiver

/**
 * Schedules and cancels task deadline reminders using Android's [AlarmManager].
 *
 * Uses `setAndAllowWhileIdle(...)` rather than `setExact(...)` so the app does not
 * crash with a SecurityException on Android 12+ devices where exact alarm access
 * requires special user permission.
 */
object ReminderScheduler {

    const val OFFSET_NONE = -1    // Reminder disabled
    const val OFFSET_DEMO_1M = 0  // Fires 1 minute from now (useful for live project demo)

    /**
     * Schedules a broadcast to [DeadlineReminderReceiver].
     * @return true if the reminder was scheduled, false if disabled or trigger time is in the past.
     */
    fun scheduleReminder(
        context: Context,
        taskId: Long,
        taskTitle: String,
        courseCode: String,
        deadlineMillis: Long,
        offsetMinutes: Int
    ): Boolean {
        // Always cancel any previous alarm for the same task ID first to avoid duplicate alerts.
        cancelReminder(context, taskId)
        if (offsetMinutes == OFFSET_NONE) return false

        val triggerMillis = if (offsetMinutes == OFFSET_DEMO_1M) {
            System.currentTimeMillis() + 60_000L
        } else {
            deadlineMillis - (offsetMinutes * 60_000L)
        }

        // Skip scheduling if the chosen reminder time has already passed.
        if (triggerMillis <= System.currentTimeMillis()) return false

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val pendingIntent = buildPendingIntent(context, taskId, taskTitle, courseCode, deadlineMillis)

        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        return true
    }

    /** Cancels a scheduled reminder when a task is completed, edited, or deleted. */
    fun cancelReminder(context: Context, taskId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context, taskId, "", "", 0L)
        alarmManager.cancel(pendingIntent)
    }

    /** Uses `taskId.toInt()` as the requestCode so each task has its own independent alarm. */
    private fun buildPendingIntent(
        context: Context,
        taskId: Long,
        taskTitle: String,
        courseCode: String,
        deadlineMillis: Long
    ): PendingIntent {
        val intent = Intent(context, DeadlineReminderReceiver::class.java).apply {
            putExtra(DeadlineReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(DeadlineReminderReceiver.EXTRA_TASK_TITLE, taskTitle)
            putExtra(DeadlineReminderReceiver.EXTRA_COURSE_CODE, courseCode)
            putExtra(DeadlineReminderReceiver.EXTRA_DEADLINE_MILLIS, deadlineMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
