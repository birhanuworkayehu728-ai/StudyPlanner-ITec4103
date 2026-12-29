package edu.injibara.studyplanner.ui.main

import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.data.model.Priority
import edu.injibara.studyplanner.data.model.TaskWithCourse
import edu.injibara.studyplanner.databinding.ItemTaskBinding
import edu.injibara.studyplanner.util.DateTimeUtils

/**
 * RecyclerView adapter displaying study tasks with priority color bars,
 * overdue warnings, completion checkboxes, and delete buttons.
 *
 * Uses [ListAdapter] + [DiffUtil] so only changed rows redraw smoothly.
 */
class TaskAdapter(
    private val onTaskClick: (TaskWithCourse) -> Unit,
    private val onToggleDone: (TaskWithCourse, Boolean) -> Unit,
    private val onDeleteClick: (TaskWithCourse) -> Unit
) : ListAdapter<TaskWithCourse, TaskAdapter.TaskViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
        val binding = ItemTaskBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return TaskViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TaskViewHolder(private val b: ItemTaskBinding) :
        RecyclerView.ViewHolder(b.root) {

        fun bind(item: TaskWithCourse) {
            val ctx = b.root.context
            val task = item.task

            b.tvCourseCode.text = item.courseCode
            b.tvTaskTitle.text = task.title

            // Highlight overdue incomplete tasks in red so urgent items stand out.
            val deadlineStr = DateTimeUtils.formatDateTime(task.deadlineMillis)
            val isOverdue = !task.isCompleted && task.deadlineMillis < System.currentTimeMillis()
            b.tvDeadline.text = if (isOverdue) {
                "${ctx.getString(R.string.due_prefix, deadlineStr)} · ${ctx.getString(R.string.overdue_label)}"
            } else {
                ctx.getString(R.string.due_prefix, deadlineStr)
            }
            b.tvDeadline.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (isOverdue) R.color.priority_high else R.color.text_secondary
                )
            )

            // Apply left accent bar and badge colors matching task priority.
            val (labelRes, fgColor, bgColor) = when (Priority.fromLevel(task.priority)) {
                Priority.HIGH -> Triple(R.string.priority_high, R.color.priority_high, R.color.priority_high_bg)
                Priority.LOW -> Triple(R.string.priority_low, R.color.priority_low, R.color.priority_low_bg)
                Priority.MEDIUM -> Triple(R.string.priority_medium, R.color.priority_medium, R.color.priority_medium_bg)
            }
            b.viewPriorityBar.setBackgroundColor(ContextCompat.getColor(ctx, fgColor))
            b.tvPriorityBadge.text = ctx.getString(labelRes)
            b.tvPriorityBadge.setTextColor(ContextCompat.getColor(ctx, fgColor))
            b.tvPriorityBadge.background = GradientDrawable().apply {
                cornerRadius = 16f
                setColor(ContextCompat.getColor(ctx, bgColor))
            }

            // Clear old listener before setting isChecked so recycled views don't trigger callbacks.
            b.cbDone.setOnCheckedChangeListener(null)
            b.cbDone.isChecked = task.isCompleted

            // Apply strike-through and dimmed alpha for completed tasks.
            if (task.isCompleted) {
                b.tvTaskTitle.paintFlags = b.tvTaskTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                b.tvTaskTitle.setTextColor(ContextCompat.getColor(ctx, R.color.completed_text))
                b.root.alpha = 0.72f
            } else {
                b.tvTaskTitle.paintFlags = b.tvTaskTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                b.tvTaskTitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                b.root.alpha = 1f
            }

            // Forward UI events back to MainActivity.
            b.cbDone.setOnCheckedChangeListener { _, isChecked ->
                onToggleDone(item, isChecked)
            }
            b.root.setOnClickListener { onTaskClick(item) }
            b.btnDelete.setOnClickListener { onDeleteClick(item) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<TaskWithCourse>() {
            override fun areItemsTheSame(oldItem: TaskWithCourse, newItem: TaskWithCourse): Boolean =
                oldItem.task.id == newItem.task.id

            override fun areContentsTheSame(oldItem: TaskWithCourse, newItem: TaskWithCourse): Boolean =
                oldItem == newItem
        }
    }
}
