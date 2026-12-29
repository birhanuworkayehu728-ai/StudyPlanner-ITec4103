package edu.injibara.studyplanner.ui.task

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.data.model.Course
import edu.injibara.studyplanner.data.model.Priority
import edu.injibara.studyplanner.data.model.StudyTask
import edu.injibara.studyplanner.databinding.ActivityAddEditTaskBinding
import edu.injibara.studyplanner.ui.BaseActivity
import edu.injibara.studyplanner.ui.course.CoursesActivity
import edu.injibara.studyplanner.util.DateTimeUtils
import edu.injibara.studyplanner.util.NotificationHelper
import edu.injibara.studyplanner.util.ReminderScheduler
import edu.injibara.studyplanner.viewmodel.StudyViewModel
import java.util.Calendar

/**
 * Form screen for adding a new StudyTask or editing an existing one.
 *
 * Key course concepts demonstrated:
 * - Explicit Intent extra (`EXTRA_TASK_ID`) to load an existing task.
 * - Input validation with friendly inline errors (`tilTitle.error`).
 * - `onSaveInstanceState` to preserve deadline, priority, course, and reminder on rotation.
 * - Runtime permission (`POST_NOTIFICATIONS`) requested with a clear rationale dialog.
 * - Scheduling a `BroadcastReceiver` alarm via [ReminderScheduler].
 */
class AddEditTaskActivity : BaseActivity() {

    private lateinit var binding: ActivityAddEditTaskBinding
    private val viewModel: StudyViewModel by viewModels()

    private var editingTaskId: Long = -1L
    private var editingTaskCompleted: Boolean = false
    private var pendingCourseId: Long = -1L
    private var courses: List<Course> = emptyList()

    // Default deadline is 3 hours from now so users don't accidentally save a past date.
    private val deadlineCal: Calendar = Calendar.getInstance().apply {
        add(Calendar.HOUR_OF_DAY, 3)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    // Parallel array matching the reminder Spinner display labels.
    private val reminderOffsets = intArrayOf(
        ReminderScheduler.OFFSET_NONE,
        15,
        60,
        1440,
        ReminderScheduler.OFFSET_DEMO_1M
    )

    private var pendingReminderSaveAction: (() -> Unit)? = null

    // Modern Activity Result API for requesting POST_NOTIFICATIONS on Android 13+.
    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, R.string.perm_notif_denied, Toast.LENGTH_LONG).show()
        }
        pendingReminderSaveAction?.invoke()
        pendingReminderSaveAction = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddEditTaskBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootAddTask)

        // Read task ID passed by MainActivity or a deadline reminder notification.
        editingTaskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        binding.toolbar.setTitle(
            if (editingTaskId > 0L) R.string.title_edit_task else R.string.title_add_task
        )
        // Toolbar back arrow closes this form and returns to the previous screen.
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        setupReminderSpinner()
        setupListeners()

        // Restore user-selected form state after screen rotation.
        if (savedInstanceState != null) {
            deadlineCal.timeInMillis = savedInstanceState.getLong(STATE_DEADLINE, deadlineCal.timeInMillis)
            pendingCourseId = savedInstanceState.getLong(STATE_COURSE_ID, -1L)
            editingTaskCompleted = savedInstanceState.getBoolean(STATE_COMPLETED, false)
            binding.spinnerReminder.setSelection(savedInstanceState.getInt(STATE_REMINDER_POS, 0))
            val priorityId = savedInstanceState.getInt(STATE_PRIORITY_ID, R.id.btnPriorityMedium)
            binding.togglePriority.check(priorityId)
            updateDeadlineButtons()
        } else {
            updateDeadlineButtons()
            if (editingTaskId > 0L) {
                loadExistingTask(editingTaskId)
            }
        }

        // Populate course Spinner once SQLite returns the saved courses.
        viewModel.courses.observe(this) { list ->
            courses = list
            if (list.isEmpty()) {
                binding.spinnerCourse.visibility = View.GONE
                binding.btnNoCourseAdd.visibility = View.VISIBLE
            } else {
                binding.spinnerCourse.visibility = View.VISIBLE
                binding.btnNoCourseAdd.visibility = View.GONE
                val adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_spinner_dropdown_item,
                    list
                )
                binding.spinnerCourse.adapter = adapter
                if (pendingCourseId > 0L) {
                    val idx = list.indexOfFirst { it.id == pendingCourseId }
                    if (idx >= 0) binding.spinnerCourse.setSelection(idx)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Reload courses in case the student tapped "Add a Course" and came back.
        viewModel.loadCourses()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_DEADLINE, deadlineCal.timeInMillis)
        val selectedCourse = courses.getOrNull(binding.spinnerCourse.selectedItemPosition)
        outState.putLong(STATE_COURSE_ID, selectedCourse?.id ?: pendingCourseId)
        outState.putBoolean(STATE_COMPLETED, editingTaskCompleted)
        outState.putInt(STATE_REMINDER_POS, binding.spinnerReminder.selectedItemPosition)
        outState.putInt(STATE_PRIORITY_ID, binding.togglePriority.checkedButtonId)
    }

    private fun setupReminderSpinner() {
        val labels = listOf(
            getString(R.string.reminder_none),
            getString(R.string.reminder_15m),
            getString(R.string.reminder_1h),
            getString(R.string.reminder_1d),
            getString(R.string.reminder_demo_1m)
        )
        binding.spinnerReminder.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            labels
        )
    }

    private fun setupListeners() {
        binding.btnNoCourseAdd.setOnClickListener {
            startActivity(Intent(this, CoursesActivity::class.java))
        }

        // Open standard Android DatePickerDialog to choose the deadline date.
        binding.btnPickDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    deadlineCal.set(Calendar.YEAR, year)
                    deadlineCal.set(Calendar.MONTH, month)
                    deadlineCal.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    updateDeadlineButtons()
                },
                deadlineCal.get(Calendar.YEAR),
                deadlineCal.get(Calendar.MONTH),
                deadlineCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        // Open standard Android TimePickerDialog to choose the deadline time.
        binding.btnPickTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hourOfDay, minute ->
                    deadlineCal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                    deadlineCal.set(Calendar.MINUTE, minute)
                    deadlineCal.set(Calendar.SECOND, 0)
                    deadlineCal.set(Calendar.MILLISECOND, 0)
                    updateDeadlineButtons()
                },
                deadlineCal.get(Calendar.HOUR_OF_DAY),
                deadlineCal.get(Calendar.MINUTE),
                false
            ).show()
        }

        binding.btnSaveTask.setOnClickListener { validateAndSave() }
    }

    /** Loads an existing task from SQLite and populates all fields for editing. */
    private fun loadExistingTask(taskId: Long) {
        viewModel.getTaskById(taskId) { task ->
            if (task == null) {
                finish()
                return@getTaskById
            }
            pendingCourseId = task.courseId
            editingTaskCompleted = task.isCompleted
            binding.etTitle.setText(task.title)
            binding.etDescription.setText(task.description)
            deadlineCal.timeInMillis = task.deadlineMillis
            updateDeadlineButtons()

            val priorityBtn = when (Priority.fromLevel(task.priority)) {
                Priority.HIGH -> R.id.btnPriorityHigh
                Priority.LOW -> R.id.btnPriorityLow
                Priority.MEDIUM -> R.id.btnPriorityMedium
            }
            binding.togglePriority.check(priorityBtn)

            val reminderIdx = reminderOffsets.indexOf(task.reminderOffsetMinutes).coerceAtLeast(0)
            binding.spinnerReminder.setSelection(reminderIdx)

            val courseIdx = courses.indexOfFirst { it.id == task.courseId }
            if (courseIdx >= 0) binding.spinnerCourse.setSelection(courseIdx)
        }
    }

    private fun updateDeadlineButtons() {
        binding.btnPickDate.text = DateTimeUtils.formatDateOnly(deadlineCal.timeInMillis)
        binding.btnPickTime.text = DateTimeUtils.formatTimeOnly(deadlineCal.timeInMillis)
    }

    /** Validates inputs, asks for notification permission if needed, saves task, and schedules alarm. */
    private fun validateAndSave() {
        binding.tilTitle.error = null
        val selectedCourse = courses.getOrNull(binding.spinnerCourse.selectedItemPosition)
        if (selectedCourse == null) {
            Toast.makeText(this, R.string.error_no_course, Toast.LENGTH_LONG).show()
            return
        }

        val title = binding.etTitle.text?.toString()?.trim().orEmpty()
        if (title.isEmpty()) {
            binding.tilTitle.error = getString(R.string.error_empty_title)
            return
        }
        if (title.length < 3) {
            binding.tilTitle.error = getString(R.string.error_title_too_short)
            return
        }

        val description = binding.etDescription.text?.toString()?.trim().orEmpty()
        val priority = when (binding.togglePriority.checkedButtonId) {
            R.id.btnPriorityHigh -> Priority.HIGH.level
            R.id.btnPriorityLow -> Priority.LOW.level
            else -> Priority.MEDIUM.level
        }
        val offset = reminderOffsets.getOrElse(binding.spinnerReminder.selectedItemPosition) {
            ReminderScheduler.OFFSET_NONE
        }

        val doSave: () -> Unit = {
            val task = StudyTask(
                id = if (editingTaskId > 0L) editingTaskId else 0L,
                courseId = selectedCourse.id,
                title = title,
                description = description,
                priority = priority,
                deadlineMillis = deadlineCal.timeInMillis,
                reminderOffsetMinutes = offset,
                isCompleted = editingTaskCompleted
            )
            viewModel.saveTask(task) { savedId ->
                if (offset != ReminderScheduler.OFFSET_NONE) {
                    val scheduled = ReminderScheduler.scheduleReminder(
                        context = this,
                        taskId = savedId,
                        taskTitle = title,
                        courseCode = selectedCourse.code,
                        deadlineMillis = deadlineCal.timeInMillis,
                        offsetMinutes = offset
                    )
                    if (scheduled) {
                        Toast.makeText(this, R.string.msg_reminder_set, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, R.string.warning_past_deadline, Toast.LENGTH_LONG).show()
                    }
                } else {
                    ReminderScheduler.cancelReminder(this, savedId)
                    Toast.makeText(this, R.string.msg_task_saved, Toast.LENGTH_SHORT).show()
                }
                finish()
            }
        }

        // Show a clear explanation dialog before asking Android 13+ notification permission.
        if (offset != ReminderScheduler.OFFSET_NONE &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(this)
        ) {
            pendingReminderSaveAction = doSave
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.perm_notif_title)
                .setMessage(R.string.perm_notif_message)
                .setNegativeButton(R.string.perm_notif_not_now) { _, _ ->
                    doSave()
                    pendingReminderSaveAction = null
                }
                .setPositiveButton(R.string.perm_notif_allow) { _, _ ->
                    notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                .show()
        } else {
            doSave()
        }
    }

    companion object {
        const val EXTRA_TASK_ID = "extra_task_id"
        private const val STATE_DEADLINE = "state_deadline"
        private const val STATE_COURSE_ID = "state_course_id"
        private const val STATE_COMPLETED = "state_completed"
        private const val STATE_REMINDER_POS = "state_reminder_pos"
        private const val STATE_PRIORITY_ID = "state_priority_id"
    }
}
