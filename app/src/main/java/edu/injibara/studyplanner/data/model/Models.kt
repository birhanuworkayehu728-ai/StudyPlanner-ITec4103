package edu.injibara.studyplanner.data.model

/**
 * Data models shared across SQLite, Repository, ViewModel, and UI layers.
 * Keeping models in a dedicated package follows clean MVVM separation.
 */

/**
 * Priority levels for a study task.
 * Lower integer level = higher urgency so SQL `ORDER BY priority ASC` sorts High tasks first.
 */
enum class Priority(val level: Int, val label: String) {
    HIGH(1, "High"),
    MEDIUM(2, "Medium"),
    LOW(3, "Low");

    companion object {
        /** Converts a stored database integer back into a Priority enum (defaults to MEDIUM). */
        fun fromLevel(level: Int): Priority = entries.find { it.level == level } ?: MEDIUM
    }
}

/** Filter options displayed on MainActivity (Daily = Today, Weekly = Next 7 days). */
enum class PlanRange {
    DAILY,
    WEEKLY
}

/**
 * Represents a university course stored in the `courses` table.
 * @param targetMinutesPerWeek Student's weekly study goal in minutes (hours * 60).
 * @param activeTaskCount Computed count of incomplete tasks belonging to this course.
 */
data class Course(
    val id: Long = 0,
    val code: String,
    val name: String,
    val targetMinutesPerWeek: Int,
    val activeTaskCount: Int = 0
) {
    /** Used automatically by Android's ArrayAdapter inside Spinner dropdowns. */
    override fun toString(): String = "$code — $name"
}

/**
 * Represents an assignment, exam, or study task stored in the `tasks` table.
 * @param courseId Foreign key referencing `Course.id`.
 * @param priority Integer matching Priority.level (1=High, 2=Medium, 3=Low).
 * @param deadlineMillis Unix timestamp (ms) when the task is due.
 * @param reminderOffsetMinutes Minutes before deadline to notify (-1 = none, 0 = 1m demo alert).
 */
data class StudyTask(
    val id: Long = 0,
    val courseId: Long,
    val title: String,
    val description: String = "",
    val priority: Int = Priority.MEDIUM.level,
    val deadlineMillis: Long,
    val reminderOffsetMinutes: Int = -1,
    val isCompleted: Boolean = false
)

/** Join projection combining a StudyTask with its parent course's code and name for display. */
data class TaskWithCourse(
    val task: StudyTask,
    val courseCode: String,
    val courseName: String
)

/**
 * Represents a completed focus timer session logged in the `sessions` table.
 * Only STUDY sessions are counted toward course progress summaries.
 */
data class StudySession(
    val id: Long = 0,
    val courseId: Long,
    val durationMinutes: Int,
    val startedAtMillis: Long,
    val sessionType: String = TYPE_STUDY
) {
    companion object {
        const val TYPE_STUDY = "STUDY"
        const val TYPE_BREAK = "BREAK"
    }
}

/** Aggregated study time per course shown on ProgressActivity. */
data class CourseProgress(
    val courseId: Long,
    val courseCode: String,
    val courseName: String,
    val totalMinutes: Int,
    val targetMinutesPerWeek: Int
)

/** Dashboard counts shown on MainActivity and ProgressActivity summary cards. */
data class PlanSummary(
    val pendingCount: Int,
    val completedCount: Int,
    val studiedTodayMinutes: Int,
    val totalStudiedMinutes: Int,
    val totalCourses: Int
)
