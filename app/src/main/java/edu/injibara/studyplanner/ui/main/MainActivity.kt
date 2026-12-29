package edu.injibara.studyplanner.ui.main

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.data.model.PlanRange
import edu.injibara.studyplanner.databinding.ActivityMainBinding
import edu.injibara.studyplanner.ui.BaseActivity
import edu.injibara.studyplanner.ui.task.AddEditTaskActivity
import edu.injibara.studyplanner.util.DateTimeUtils
import edu.injibara.studyplanner.util.ReminderScheduler
import edu.injibara.studyplanner.viewmodel.StudyViewModel

/**
 * Home screen (Root Activity — no back arrow needed here).
 *
 * Displays:
 * - Dashboard summary counters (Pending tasks, Done tasks, Minutes studied today).
 * - Daily (Today) and Weekly (Next 7 days) toggle filters.
 * - Interactive task list with edit (explicit Intent + extra), complete toggle, and delete.
 * - Toolbar Share button (implicit Intent `ACTION_SEND`).
 */
class MainActivity : BaseActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: StudyViewModel by viewModels() // Survives screen rotation
    private lateinit var adapter: TaskAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootMain, binding.bottomNav)
        setupBottomNav(binding.bottomNav, R.id.nav_plan)

        // Restore the user's selected Daily/Weekly tab after screen rotation.
        if (savedInstanceState != null) {
            val savedRange = savedInstanceState.getString(STATE_RANGE, PlanRange.DAILY.name)
            val range = PlanRange.valueOf(savedRange)
            viewModel.setPlanRange(range)
            binding.toggleRange.check(
                if (range == PlanRange.DAILY) R.id.btnDaily else R.id.btnWeekly
            )
        }

        setupRecyclerView()
        setupListeners()
        observeData()
    }

    override fun onResume() {
        super.onResume()
        // Keep the correct bottom tab highlighted and refresh data when returning from other screens.
        binding.bottomNav.selectedItemId = R.id.nav_plan
        viewModel.refreshPlan()
    }

    /** Saves Daily/Weekly tab selection into the state Bundle before rotation/destruction. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val range = viewModel.selectedRange.value ?: PlanRange.DAILY
        outState.putString(STATE_RANGE, range.name)
    }

    private fun setupRecyclerView() {
        adapter = TaskAdapter(
            onTaskClick = { item ->
                // Explicit Intent passing the task ID extra so AddEditTaskActivity loads it for editing.
                val intent = Intent(this, AddEditTaskActivity::class.java).apply {
                    putExtra(AddEditTaskActivity.EXTRA_TASK_ID, item.task.id)
                }
                startActivity(intent)
            },
            onToggleDone = { item, isDone ->
                viewModel.setTaskCompleted(item.task.id, isDone)
                // Cancel any pending deadline reminder once the student marks the task done.
                if (isDone) {
                    ReminderScheduler.cancelReminder(this, item.task.id)
                }
            },
            onDeleteClick = { item ->
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.delete_task_title)
                    .setMessage(getString(R.string.delete_task_message, item.task.title))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.delete) { _, _ ->
                        ReminderScheduler.cancelReminder(this, item.task.id)
                        viewModel.deleteTask(item.task.id)
                    }
                    .show()
            }
        )
        binding.rvTasks.layoutManager = LinearLayoutManager(this)
        binding.rvTasks.adapter = adapter
    }

    private fun setupListeners() {
        // Toolbar share action exports the visible Daily/Weekly plan via Intent.ACTION_SEND.
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            if (menuItem.itemId == R.id.action_share) {
                val range = viewModel.selectedRange.value ?: PlanRange.DAILY
                viewModel.buildShareablePlan(range) { sharePlainText(it) }
                true
            } else {
                false
            }
        }

        // Toggle between Today (DAILY) and This Week (WEEKLY) study plans.
        binding.toggleRange.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val range = if (checkedId == R.id.btnWeekly) PlanRange.WEEKLY else PlanRange.DAILY
            viewModel.setPlanRange(range)
        }

        // Floating Action Button opens AddEditTaskActivity in "Add" mode (no EXTRA_TASK_ID).
        binding.fabAddTask.setOnClickListener {
            startActivity(Intent(this, AddEditTaskActivity::class.java))
        }
    }

    /** Observes LiveData from StudyViewModel so the UI updates automatically on every change. */
    private fun observeData() {
        viewModel.tasks.observe(this) { list ->
            adapter.submitList(list)
            val isEmpty = list.isEmpty()
            binding.layoutEmpty.visibility = if (isEmpty) View.VISIBLE else View.GONE
            binding.rvTasks.visibility = if (isEmpty) View.GONE else View.VISIBLE

            val isWeekly = viewModel.selectedRange.value == PlanRange.WEEKLY
            binding.tvEmptyTitle.setText(
                if (isWeekly) R.string.empty_weekly_title else R.string.empty_daily_title
            )
            binding.tvEmptyMessage.setText(
                if (isWeekly) R.string.empty_weekly_message else R.string.empty_daily_message
            )
        }

        viewModel.summary.observe(this) { summary ->
            binding.tvPendingCount.text = summary.pendingCount.toString()
            binding.tvDoneCount.text = summary.completedCount.toString()
            binding.tvStudiedToday.text = DateTimeUtils.formatMinutes(summary.studiedTodayMinutes)
        }
    }

    companion object {
        private const val STATE_RANGE = "state_plan_range"
    }
}
