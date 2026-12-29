package edu.injibara.studyplanner.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Shared formatting and date-boundary helpers used by SQLite queries, UI adapters,
 * notifications, and the Focus Timer countdown display.
 */
object DateTimeUtils {
    private val dateTimeFormat = SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault())
    private val dateOnlyFormat = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())
    private val timeOnlyFormat = SimpleDateFormat("h:mm a", Locale.getDefault())

    fun formatDateTime(millis: Long): String = dateTimeFormat.format(Date(millis))
    fun formatDateOnly(millis: Long): String = dateOnlyFormat.format(Date(millis))
    fun formatTimeOnly(millis: Long): String = timeOnlyFormat.format(Date(millis))

    /** Timestamp representing 00:00:00.000 of today (start of the Daily and Weekly window). */
    fun startOfTodayMillis(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Timestamp representing 23:59:59.999 of today (end of the Daily window). */
    fun endOfTodayMillis(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    /** Timestamp representing 23:59:59.999 six days from today (7-day Weekly window). */
    fun endOfWeekMillis(): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, 6)
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    /** Formats remaining milliseconds as `MM:SS` (e.g., `24:59`). */
    fun formatCountdown(millis: Long): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }

    /** Formats study minutes cleanly as `"2h 15m"`, `"1h"`, or `"25m"`. */
    fun formatMinutes(totalMinutes: Int): String {
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }
}
