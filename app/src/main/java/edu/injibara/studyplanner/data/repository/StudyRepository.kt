package edu.injibara.studyplanner.data.repository

import android.content.Context
import android.os.Handler
import android.os.Looper
import edu.injibara.studyplanner.data.local.StudyDatabaseHelper
import edu.injibara.studyplanner.data.model.Course
import edu.injibara.studyplanner.data.model.CourseProgress
import edu.injibara.studyplanner.data.model.PlanRange
import edu.injibara.studyplanner.data.model.PlanSummary
import edu.injibara.studyplanner.data.model.StudySession
import edu.injibara.studyplanner.data.model.StudyTask
import edu.injibara.studyplanner.data.model.TaskWithCourse
import edu.injibara.studyplanner.util.DateTimeUtils
import java.util.concurrent.Executors

/**
 * MVVM Repository layer (Chapter 3: Architecture & Chapter 2: Off-Main-Thread Work).
 *
 * Sits between the ViewModel/Service and the SQLite database so UI classes never
 * write SQL directly. Every database operation runs on a background ExecutorService
 * thread, then posts the result back to the main (UI) thread via Handler.
 */
class StudyRepository(context: Context) {

    private val db = StudyDatabaseHelper.getInstance(context.applicationContext)

    /** Helper that runs [work] off the main thread and calls [onResult] on the main thread. */
    private fun <T> runAsync(work: () -> T, onResult: (T) -> Unit) {
        ioExecutor.execute {
            val result = work()
            mainHandler.post { onResult(result) }
        }
    }

    fun getCourses(onResult: (List<Course>) -> Unit) =
        runAsync({ db.getAllCourses() }, onResult)

    /** Inserts a new course (id == 0) or updates an existing one (id > 0). */
    fun saveCourse(course: Course, onResult: (Long) -> Unit) =
        runAsync({
            if (course.id == 0L) db.insertCourse(course)
            else {
                db.updateCourse(course)
                course.id
            }
        }, onResult)

    fun deleteCourse(courseId: Long, onResult: () -> Unit) =
        runAsync({ db.deleteCourse(courseId); Unit }, { onResult() })

    /** Fetches tasks for either Today (DAILY) or the next 7 days (WEEKLY). */
    fun getTasksForRange(range: PlanRange, onResult: (List<TaskWithCourse>) -> Unit) =
        runAsync({
            val start = DateTimeUtils.startOfTodayMillis()
            val end = if (range == PlanRange.DAILY) {
                DateTimeUtils.endOfTodayMillis()
            } else {
                DateTimeUtils.endOfWeekMillis()
            }
            db.getTasksInRange(start, end)
        }, onResult)

    fun getTaskById(taskId: Long, onResult: (StudyTask?) -> Unit) =
        runAsync({ db.getTaskById(taskId) }, onResult)

    /** Inserts a new task (id == 0) or updates an existing one (id > 0). */
    fun saveTask(task: StudyTask, onResult: (Long) -> Unit) =
        runAsync({
            if (task.id == 0L) db.insertTask(task)
            else {
                db.updateTask(task)
                task.id
            }
        }, onResult)

    fun setTaskCompleted(taskId: Long, completed: Boolean, onResult: () -> Unit) =
        runAsync({ db.setTaskCompleted(taskId, completed); Unit }, { onResult() })

    fun deleteTask(taskId: Long, onResult: () -> Unit) =
        runAsync({ db.deleteTask(taskId); Unit }, { onResult() })

    /** Saves a completed focus session (called from FocusTimerService when countdown reaches 0). */
    fun insertSession(session: StudySession, onResult: ((Long) -> Unit)? = null) {
        ioExecutor.execute {
            val id = db.insertSession(session)
            if (onResult != null) {
                mainHandler.post { onResult(id) }
            }
        }
    }

    fun getCourseProgress(onResult: (List<CourseProgress>) -> Unit) =
        runAsync({ db.getCourseProgress() }, onResult)

    fun getSummary(onResult: (PlanSummary) -> Unit) =
        runAsync({ db.getSummary() }, onResult)

    /** Formats the Daily or Weekly study plan as clean plain text for Intent.ACTION_SEND sharing. */
    fun buildShareablePlan(range: PlanRange, onResult: (String) -> Unit) {
        getTasksForRange(range) { items ->
            if (items.isEmpty()) {
                onResult("")
                return@getTasksForRange
            }
            val header = if (range == PlanRange.DAILY) {
                "Study Plan — Today (${DateTimeUtils.formatDateOnly(System.currentTimeMillis())})"
            } else {
                "Study Plan — Next 7 Days"
            }
            val sb = StringBuilder()
            sb.appendLine(header)
            sb.appendLine("=".repeat(header.length))
            items.forEachIndexed { index, item ->
                val status = if (item.task.isCompleted) "[DONE]" else "[TODO]"
                val priority = when (item.task.priority) {
                    1 -> "HIGH"
                    3 -> "LOW"
                    else -> "MEDIUM"
                }
                sb.appendLine("${index + 1}. $status ${item.task.title}")
                sb.appendLine("   Course: ${item.courseCode} | Priority: $priority | Due: ${DateTimeUtils.formatDateTime(item.task.deadlineMillis)}")
                if (item.task.description.isNotBlank()) {
                    sb.appendLine("   Notes: ${item.task.description}")
                }
            }
            onResult(sb.toString().trim())
        }
    }

    companion object {
        // Shared single background thread prevents leaking idle Executor threads across screens.
        private val ioExecutor = Executors.newSingleThreadExecutor()
        private val mainHandler = Handler(Looper.getMainLooper())
    }
}
