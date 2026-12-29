package edu.injibara.studyplanner.ui.progress

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.data.model.CourseProgress
import edu.injibara.studyplanner.databinding.ItemProgressBinding
import edu.injibara.studyplanner.util.DateTimeUtils

/**
 * RecyclerView adapter showing time studied per course with a horizontal progress bar
 * comparing actual logged minutes against the weekly target goal.
 */
class ProgressAdapter : ListAdapter<CourseProgress, ProgressAdapter.ProgressViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProgressViewHolder {
        val binding = ItemProgressBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ProgressViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ProgressViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ProgressViewHolder(private val b: ItemProgressBinding) :
        RecyclerView.ViewHolder(b.root) {

        fun bind(item: CourseProgress) {
            val ctx = b.root.context
            b.tvCourseCode.text = item.courseCode
            b.tvCourseName.text = item.courseName
            b.tvTimeStudied.text = DateTimeUtils.formatMinutes(item.totalMinutes)

            // Clamp completion percentage between 0 and 100 for the progress bar.
            val percent = if (item.targetMinutesPerWeek > 0) {
                ((item.totalMinutes * 100) / item.targetMinutesPerWeek).coerceIn(0, 100)
            } else {
                0
            }
            b.progressBar.progress = percent
            b.tvTargetDetail.text = ctx.getString(
                R.string.progress_of_target,
                DateTimeUtils.formatMinutes(item.totalMinutes),
                DateTimeUtils.formatMinutes(item.targetMinutesPerWeek),
                percent
            )
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<CourseProgress>() {
            override fun areItemsTheSame(oldItem: CourseProgress, newItem: CourseProgress): Boolean =
                oldItem.courseId == newItem.courseId

            override fun areContentsTheSame(oldItem: CourseProgress, newItem: CourseProgress): Boolean =
                oldItem == newItem
        }
    }
}
