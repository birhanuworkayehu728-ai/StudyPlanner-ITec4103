package edu.injibara.studyplanner.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import edu.injibara.studyplanner.data.model.Course
import edu.injibara.studyplanner.data.model.CourseProgress
import edu.injibara.studyplanner.data.model.PlanSummary
import edu.injibara.studyplanner.data.model.Priority
import edu.injibara.studyplanner.data.model.StudySession
import edu.injibara.studyplanner.data.model.StudyTask
import edu.injibara.studyplanner.data.model.TaskWithCourse
import edu.injibara.studyplanner.util.DateTimeUtils
import java.util.Calendar

/**
 * Local offline SQLite database helper (Chapter 3: Local Data Storage).
 *
 * Manages three related tables:
 * 1. `courses`  — university subjects and weekly target study minutes.
 * 2. `tasks`    — assignments/exams linked to a course via foreign key.
 * 3. `sessions` — completed focus timer sessions linked to a course via foreign key.
 *
 * Using `ON DELETE CASCADE` ensures deleting a course automatically removes its
 * tasks and study sessions so no orphan rows remain in the database.
 */
class StudyDatabaseHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    /** Enable SQLite foreign key enforcement (disabled by default in SQLite). */
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    /** Called once when the database file does not exist yet on the device. */
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_COURSES (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_CODE TEXT NOT NULL,
                $COL_NAME TEXT NOT NULL,
                $COL_TARGET_MIN INTEGER NOT NULL DEFAULT 240
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_TASKS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_COURSE_ID INTEGER NOT NULL,
                $COL_TITLE TEXT NOT NULL,
                $COL_DESCRIPTION TEXT NOT NULL DEFAULT '',
                $COL_PRIORITY INTEGER NOT NULL DEFAULT 2,
                $COL_DEADLINE INTEGER NOT NULL,
                $COL_REMINDER_OFFSET INTEGER NOT NULL DEFAULT -1,
                $COL_COMPLETED INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY($COL_COURSE_ID) REFERENCES $TABLE_COURSES($COL_ID) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_SESSIONS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_COURSE_ID INTEGER NOT NULL,
                $COL_DURATION_MIN INTEGER NOT NULL,
                $COL_STARTED_AT INTEGER NOT NULL,
                $COL_SESSION_TYPE TEXT NOT NULL DEFAULT 'STUDY',
                FOREIGN KEY($COL_COURSE_ID) REFERENCES $TABLE_COURSES($COL_ID) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        // Pre-populate realistic sample data so the app looks helpful on first launch.
        seedSampleData(db)
    }

    /** Called when DATABASE_VERSION increases; recreates tables cleanly. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_SESSIONS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_TASKS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_COURSES")
        onCreate(db)
    }

    /** Inserts all 7 courses from the student's timetable key plus sample tasks and sessions. */
    private fun seedSampleData(db: SQLiteDatabase) {
        val cDistributed = db.insert(TABLE_COURSES, null, ContentValues().apply {
            put(COL_CODE, "ITec3102")
            put(COL_NAME, "Introduction to Distributed Systems")
            put(COL_TARGET_MIN, 240) // 4 hours/week
        })
        val cProjectMgmt = db.insert(TABLE_COURSES, null, ContentValues().apply {
            put(COL_CODE, "ITec3062")
            put(COL_NAME, "IT Project Management")
            put(COL_TARGET_MIN, 180) // 3 hours/week
        })
        db.insert(TABLE_COURSES, null, ContentValues().apply {
            put(COL_CODE, "ITec3054")
            put(COL_NAME, "Event Driven Programming")
            put(COL_TARGET_MIN, 240) // 4 hours/week
        })
        db.insert(TABLE_COURSES, null, ContentValues().apply {
            put(COL_CODE, "ITec3082")
            put(COL_NAME, "Information Storage and Retrieval")
            put(COL_TARGET_MIN, 240) // 4 hours/week
        })
        val cAdvancedProg = db.insert(TABLE_COURSES, null, ContentValues().apply {
            put(COL_CODE, "ITec3058")
            put(COL_NAME, "Advanced Programming")
            put(COL_TARGET_MIN, 300) // 5 hours/week
        })
        val cMobileApp = db.insert(TABLE_COURSES, null, ContentValues().apply {
            put(COL_CODE, "ITec3056")
            put(COL_NAME, "Mobile Application Development")
            put(COL_TARGET_MIN, 300) // 5 hours/week
        })
        db.insert(TABLE_COURSES, null, ContentValues().apply {
            put(COL_CODE, "ITec4131")
            put(COL_NAME, "Seminar on Current Trends in IT")
            put(COL_TARGET_MIN, 120) // 2 hours/week
        })

        // Deadlines relative to the current date so Today & This Week tabs always have items.
        val todayEvening = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 19)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayNight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 21)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val threeDaysLater = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 3)
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        db.insert(TABLE_TASKS, null, ContentValues().apply {
            put(COL_COURSE_ID, cMobileApp)
            put(COL_TITLE, "Implement Focus Timer Foreground Service")
            put(COL_DESCRIPTION, "Bind FocusTimerActivity and show remaining time notification.")
            put(COL_PRIORITY, Priority.HIGH.level)
            put(COL_DEADLINE, todayEvening)
            put(COL_REMINDER_OFFSET, 60)
            put(COL_COMPLETED, 0)
        })
        db.insert(TABLE_TASKS, null, ContentValues().apply {
            put(COL_COURSE_ID, cDistributed)
            put(COL_TITLE, "Review Distributed System Architecture Notes")
            put(COL_DESCRIPTION, "Summarize client-server and peer-to-peer models before quiz.")
            put(COL_PRIORITY, Priority.MEDIUM.level)
            put(COL_DEADLINE, todayNight)
            put(COL_REMINDER_OFFSET, -1)
            put(COL_COMPLETED, 0)
        })
        db.insert(TABLE_TASKS, null, ContentValues().apply {
            put(COL_COURSE_ID, cProjectMgmt)
            put(COL_TITLE, "Finalize Project Schedule & WBS")
            put(COL_DESCRIPTION, "Prepare task breakdown and milestones for group report submission.")
            put(COL_PRIORITY, Priority.LOW.level)
            put(COL_DEADLINE, threeDaysLater)
            put(COL_REMINDER_OFFSET, 1440)
            put(COL_COMPLETED, 0)
        })

        // Two sample completed study sessions so ProgressActivity shows initial bars.
        val now = System.currentTimeMillis()
        db.insert(TABLE_SESSIONS, null, ContentValues().apply {
            put(COL_COURSE_ID, cMobileApp)
            put(COL_DURATION_MIN, 50)
            put(COL_STARTED_AT, now - 2 * 60 * 60 * 1000L)
            put(COL_SESSION_TYPE, StudySession.TYPE_STUDY)
        })
        db.insert(TABLE_SESSIONS, null, ContentValues().apply {
            put(COL_COURSE_ID, cAdvancedProg)
            put(COL_DURATION_MIN, 25)
            put(COL_STARTED_AT, now - 26 * 60 * 60 * 1000L)
            put(COL_SESSION_TYPE, StudySession.TYPE_STUDY)
        })
    }

    // ==================== COURSE CRUD OPERATIONS ====================

    /** Returns every course along with its count of incomplete (active) tasks. */
    fun getAllCourses(): List<Course> {
        val list = mutableListOf<Course>()
        val sql = """
            SELECT c.$COL_ID, c.$COL_CODE, c.$COL_NAME, c.$COL_TARGET_MIN,
                   COUNT(CASE WHEN t.$COL_COMPLETED = 0 THEN 1 END) AS active_count
            FROM $TABLE_COURSES c
            LEFT JOIN $TABLE_TASKS t ON c.$COL_ID = t.$COL_COURSE_ID
            GROUP BY c.$COL_ID
            ORDER BY c.$COL_CODE ASC
        """.trimIndent()

        // `.use { }` safely closes the Cursor even if an exception occurs.
        readableDatabase.rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    Course(
                        id = cursor.getLong(0),
                        code = cursor.getString(1),
                        name = cursor.getString(2),
                        targetMinutesPerWeek = cursor.getInt(3),
                        activeTaskCount = cursor.getInt(4)
                    )
                )
            }
        }
        return list
    }

    fun insertCourse(course: Course): Long {
        val cv = ContentValues().apply {
            put(COL_CODE, course.code.trim())
            put(COL_NAME, course.name.trim())
            put(COL_TARGET_MIN, course.targetMinutesPerWeek)
        }
        return writableDatabase.insert(TABLE_COURSES, null, cv)
    }

    fun updateCourse(course: Course): Int {
        val cv = ContentValues().apply {
            put(COL_CODE, course.code.trim())
            put(COL_NAME, course.name.trim())
            put(COL_TARGET_MIN, course.targetMinutesPerWeek)
        }
        return writableDatabase.update(TABLE_COURSES, cv, "$COL_ID = ?", arrayOf(course.id.toString()))
    }

    fun deleteCourse(courseId: Long): Int {
        return writableDatabase.delete(TABLE_COURSES, "$COL_ID = ?", arrayOf(courseId.toString()))
    }

    // ==================== TASK CRUD OPERATIONS ====================

    /**
     * Queries tasks whose deadline falls between [startMillis] and [endMillis],
     * PLUS any incomplete overdue tasks from earlier days so Pending counts match the list.
     * Sorted so incomplete tasks appear first, then by priority (High->Low), then earliest deadline.
     */
    fun getTasksInRange(startMillis: Long, endMillis: Long): List<TaskWithCourse> {
        val list = mutableListOf<TaskWithCourse>()
        val sql = """
            SELECT t.$COL_ID, t.$COL_COURSE_ID, t.$COL_TITLE, t.$COL_DESCRIPTION,
                   t.$COL_PRIORITY, t.$COL_DEADLINE, t.$COL_REMINDER_OFFSET, t.$COL_COMPLETED,
                   c.$COL_CODE, c.$COL_NAME
            FROM $TABLE_TASKS t
            INNER JOIN $TABLE_COURSES c ON t.$COL_COURSE_ID = c.$COL_ID
            WHERE (t.$COL_DEADLINE >= ? AND t.$COL_DEADLINE <= ?)
               OR (t.$COL_COMPLETED = 0 AND t.$COL_DEADLINE < ?)
            ORDER BY t.$COL_COMPLETED ASC, t.$COL_PRIORITY ASC, t.$COL_DEADLINE ASC
        """.trimIndent()

        // Parameterized `?` arguments prevent SQL injection.
        readableDatabase.rawQuery(
            sql,
            arrayOf(startMillis.toString(), endMillis.toString(), startMillis.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val task = StudyTask(
                    id = cursor.getLong(0),
                    courseId = cursor.getLong(1),
                    title = cursor.getString(2),
                    description = cursor.getString(3),
                    priority = cursor.getInt(4),
                    deadlineMillis = cursor.getLong(5),
                    reminderOffsetMinutes = cursor.getInt(6),
                    isCompleted = cursor.getInt(7) == 1
                )
                list.add(
                    TaskWithCourse(
                        task = task,
                        courseCode = cursor.getString(8),
                        courseName = cursor.getString(9)
                    )
                )
            }
        }
        return list
    }

    /** Loads a single task by primary key (used when editing or tapping a reminder notification). */
    fun getTaskById(taskId: Long): StudyTask? {
        val sql = """
            SELECT $COL_ID, $COL_COURSE_ID, $COL_TITLE, $COL_DESCRIPTION,
                   $COL_PRIORITY, $COL_DEADLINE, $COL_REMINDER_OFFSET, $COL_COMPLETED
            FROM $TABLE_TASKS WHERE $COL_ID = ?
        """.trimIndent()

        readableDatabase.rawQuery(sql, arrayOf(taskId.toString())).use { cursor ->
            if (cursor.moveToFirst()) {
                return StudyTask(
                    id = cursor.getLong(0),
                    courseId = cursor.getLong(1),
                    title = cursor.getString(2),
                    description = cursor.getString(3),
                    priority = cursor.getInt(4),
                    deadlineMillis = cursor.getLong(5),
                    reminderOffsetMinutes = cursor.getInt(6),
                    isCompleted = cursor.getInt(7) == 1
                )
            }
        }
        return null
    }

    fun insertTask(task: StudyTask): Long {
        val cv = ContentValues().apply {
            put(COL_COURSE_ID, task.courseId)
            put(COL_TITLE, task.title.trim())
            put(COL_DESCRIPTION, task.description.trim())
            put(COL_PRIORITY, task.priority)
            put(COL_DEADLINE, task.deadlineMillis)
            put(COL_REMINDER_OFFSET, task.reminderOffsetMinutes)
            put(COL_COMPLETED, if (task.isCompleted) 1 else 0)
        }
        return writableDatabase.insert(TABLE_TASKS, null, cv)
    }

    fun updateTask(task: StudyTask): Int {
        val cv = ContentValues().apply {
            put(COL_COURSE_ID, task.courseId)
            put(COL_TITLE, task.title.trim())
            put(COL_DESCRIPTION, task.description.trim())
            put(COL_PRIORITY, task.priority)
            put(COL_DEADLINE, task.deadlineMillis)
            put(COL_REMINDER_OFFSET, task.reminderOffsetMinutes)
            put(COL_COMPLETED, if (task.isCompleted) 1 else 0)
        }
        return writableDatabase.update(TABLE_TASKS, cv, "$COL_ID = ?", arrayOf(task.id.toString()))
    }

    /** Updates only the completion checkbox state without rewriting the rest of the row. */
    fun setTaskCompleted(taskId: Long, completed: Boolean): Int {
        val cv = ContentValues().apply {
            put(COL_COMPLETED, if (completed) 1 else 0)
        }
        return writableDatabase.update(TABLE_TASKS, cv, "$COL_ID = ?", arrayOf(taskId.toString()))
    }

    fun deleteTask(taskId: Long): Int {
        return writableDatabase.delete(TABLE_TASKS, "$COL_ID = ?", arrayOf(taskId.toString()))
    }

    // ==================== STUDY SESSIONS & PROGRESS ====================

    /** Logs a finished focus timer session so ProgressActivity updates immediately. */
    fun insertSession(session: StudySession): Long {
        val cv = ContentValues().apply {
            put(COL_COURSE_ID, session.courseId)
            put(COL_DURATION_MIN, session.durationMinutes)
            put(COL_STARTED_AT, session.startedAtMillis)
            put(COL_SESSION_TYPE, session.sessionType)
        }
        return writableDatabase.insert(TABLE_SESSIONS, null, cv)
    }

    /** Aggregates total STUDY minutes per course using LEFT JOIN so 0m courses still appear. */
    fun getCourseProgress(): List<CourseProgress> {
        val list = mutableListOf<CourseProgress>()
        val sql = """
            SELECT c.$COL_ID, c.$COL_CODE, c.$COL_NAME,
                   COALESCE(SUM(CASE WHEN s.$COL_SESSION_TYPE = 'STUDY' THEN s.$COL_DURATION_MIN ELSE 0 END), 0) AS total_min,
                   c.$COL_TARGET_MIN
            FROM $TABLE_COURSES c
            LEFT JOIN $TABLE_SESSIONS s ON c.$COL_ID = s.$COL_COURSE_ID
            GROUP BY c.$COL_ID
            ORDER BY total_min DESC, c.$COL_CODE ASC
        """.trimIndent()

        readableDatabase.rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    CourseProgress(
                        courseId = cursor.getLong(0),
                        courseCode = cursor.getString(1),
                        courseName = cursor.getString(2),
                        totalMinutes = cursor.getInt(3),
                        targetMinutesPerWeek = cursor.getInt(4)
                    )
                )
            }
        }
        return list
    }

    /** Computes overall counts (pending, completed, studied today, total studied, total courses). */
    fun getSummary(
        startOfDayMillis: Long = DateTimeUtils.startOfTodayMillis(),
        endOfDayMillis: Long = DateTimeUtils.endOfTodayMillis()
    ): PlanSummary {
        var pending = 0
        var completed = 0
        readableDatabase.rawQuery(
            "SELECT $COL_COMPLETED, COUNT(*) FROM $TABLE_TASKS GROUP BY $COL_COMPLETED",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getInt(0) == 1) completed = cursor.getInt(1)
                else pending = cursor.getInt(1)
            }
        }

        var studiedToday = 0
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM($COL_DURATION_MIN), 0) FROM $TABLE_SESSIONS WHERE $COL_SESSION_TYPE = 'STUDY' AND $COL_STARTED_AT >= ? AND $COL_STARTED_AT <= ?",
            arrayOf(startOfDayMillis.toString(), endOfDayMillis.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) studiedToday = cursor.getInt(0)
        }

        var totalStudied = 0
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM($COL_DURATION_MIN), 0) FROM $TABLE_SESSIONS WHERE $COL_SESSION_TYPE = 'STUDY'",
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) totalStudied = cursor.getInt(0)
        }

        var totalCourses = 0
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_COURSES", null).use { cursor ->
            if (cursor.moveToFirst()) totalCourses = cursor.getInt(0)
        }

        return PlanSummary(
            pendingCount = pending,
            completedCount = completed,
            studiedTodayMinutes = studiedToday,
            totalStudiedMinutes = totalStudied,
            totalCourses = totalCourses
        )
    }

    companion object {
        private const val DATABASE_NAME = "study_planner.db"
        private const val DATABASE_VERSION = 2

        // Table names
        private const val TABLE_COURSES = "courses"
        private const val TABLE_TASKS = "tasks"
        private const val TABLE_SESSIONS = "sessions"

        // Column names
        private const val COL_ID = "id"
        private const val COL_CODE = "code"
        private const val COL_NAME = "name"
        private const val COL_TARGET_MIN = "target_minutes_per_week"
        private const val COL_COURSE_ID = "course_id"
        private const val COL_TITLE = "title"
        private const val COL_DESCRIPTION = "description"
        private const val COL_PRIORITY = "priority"
        private const val COL_DEADLINE = "deadline_millis"
        private const val COL_REMINDER_OFFSET = "reminder_offset_minutes"
        private const val COL_COMPLETED = "is_completed"
        private const val COL_DURATION_MIN = "duration_minutes"
        private const val COL_STARTED_AT = "started_at_millis"
        private const val COL_SESSION_TYPE = "session_type"

        // Thread-safe Singleton so all screens share one database connection.
        @Volatile
        private var INSTANCE: StudyDatabaseHelper? = null

        fun getInstance(context: Context): StudyDatabaseHelper {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: StudyDatabaseHelper(context).also { INSTANCE = it }
            }
        }
    }
}
