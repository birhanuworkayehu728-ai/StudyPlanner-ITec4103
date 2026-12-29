package edu.injibara.studyplanner.ui.course

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.data.model.Course
import edu.injibara.studyplanner.databinding.ItemCourseBinding
import edu.injibara.studyplanner.util.DateTimeUtils

/**
 * RecyclerView adapter displaying university courses, their weekly study targets,
 * active task count, delete button, and a quick "Study" button to launch the Focus Timer.
 */
class CourseAdapter(
    private val onEditClick: (Course) -> Unit,
    private val onDeleteClick: (Course) -> Unit,
    private val onStudyClick: (Course) -> Unit
) : ListAdapter<Course, CourseAdapter.CourseViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CourseViewHolder {
        val binding = ItemCourseBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return CourseViewHolder(binding)
    }

    override fun onBindViewHolder(holder: CourseViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class CourseViewHolder(private val b: ItemCourseBinding) :
        RecyclerView.ViewHolder(b.root) {

        fun bind(course: Course) {
            val ctx = b.root.context
            b.tvCode.text = course.code
            b.tvName.text = course.name
            b.tvTarget.text = ctx.getString(
                R.string.course_target_format,
                DateTimeUtils.formatMinutes(course.targetMinutesPerWeek)
            )
            // Handle singular ("1 active task") vs plural ("3 active tasks") grammar cleanly.
            b.tvActiveTasks.text = if (course.activeTaskCount == 1) {
                ctx.getString(R.string.course_tasks_single)
            } else {
                ctx.getString(R.string.course_tasks_count, course.activeTaskCount)
            }

            b.root.setOnClickListener { onEditClick(course) }
            b.btnDeleteCourse.setOnClickListener { onDeleteClick(course) }
            b.btnStartStudy.setOnClickListener { onStudyClick(course) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Course>() {
            override fun areItemsTheSame(oldItem: Course, newItem: Course): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: Course, newItem: Course): Boolean =
                oldItem == newItem
        }
    }
}
