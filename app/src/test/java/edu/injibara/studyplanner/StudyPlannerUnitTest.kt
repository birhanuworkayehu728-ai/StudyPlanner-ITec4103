package edu.injibara.studyplanner

import edu.injibara.studyplanner.data.model.Priority
import edu.injibara.studyplanner.util.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Local JUnit unit tests verifying core StudyPlanner logic (runs on JVM without an emulator).
 * Run in Android Studio via right-click -> Run 'StudyPlannerUnitTest' or `./gradlew testDebugUnitTest`.
 */
class StudyPlannerUnitTest {

    @Test
    fun formatCountdown_standardAndEdgeCases() {
        assertEquals("25:00", DateTimeUtils.formatCountdown(25 * 60_000L))
        assertEquals("00:59", DateTimeUtils.formatCountdown(59_000L))
        assertEquals("00:00", DateTimeUtils.formatCountdown(0L))
        assertEquals("00:00", DateTimeUtils.formatCountdown(-5_000L)) // Negative clamped safely
    }

    @Test
    fun formatMinutes_formatsHoursAndMinutesCleanly() {
        assertEquals("0m", DateTimeUtils.formatMinutes(0))
        assertEquals("45m", DateTimeUtils.formatMinutes(45))
        assertEquals("1h", DateTimeUtils.formatMinutes(60))
        assertEquals("2h 15m", DateTimeUtils.formatMinutes(135))
    }

    @Test
    fun dateRangeBoundaries_areOrderedCorrectly() {
        val startToday = DateTimeUtils.startOfTodayMillis()
        val endToday = DateTimeUtils.endOfTodayMillis()
        val endWeek = DateTimeUtils.endOfWeekMillis()

        assertTrue(endToday > startToday)
        assertTrue(endWeek > endToday)
    }

    @Test
    fun priorityFromLevel_mapsValidAndUnknownValues() {
        assertEquals(Priority.HIGH, Priority.fromLevel(1))
        assertEquals(Priority.MEDIUM, Priority.fromLevel(2))
        assertEquals(Priority.LOW, Priority.fromLevel(3))
        assertEquals(Priority.MEDIUM, Priority.fromLevel(99)) // Defaults safely
    }
}
