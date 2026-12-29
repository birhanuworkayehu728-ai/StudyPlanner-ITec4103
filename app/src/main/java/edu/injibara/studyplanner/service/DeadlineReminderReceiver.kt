package edu.injibara.studyplanner.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import edu.injibara.studyplanner.util.NotificationHelper

/**
 * BroadcastReceiver component (Chapter 3: Broadcast Receivers).
 *
 * Triggered automatically by AlarmManager when a scheduled task deadline reminder fires,
 * even if the user closed the app. Reads task details passed via Intent extras and displays
 * the deadline notification.
 */
class DeadlineReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        val taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty()
        val courseCode = intent.getStringExtra(EXTRA_COURSE_CODE).orEmpty()
        val deadlineMillis = intent.getLongExtra(EXTRA_DEADLINE_MILLIS, System.currentTimeMillis())

        // Guard against malformed or empty broadcasts before showing a notification.
        if (taskId > 0 && taskTitle.isNotBlank()) {
            NotificationHelper.showDeadlineReminderNotification(
                context = context,
                taskId = taskId,
                taskTitle = taskTitle,
                courseCode = courseCode,
                deadlineMillis = deadlineMillis
            )
        }
    }

    companion object {
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"
        const val EXTRA_COURSE_CODE = "extra_course_code"
        const val EXTRA_DEADLINE_MILLIS = "extra_deadline_millis"
    }
}
