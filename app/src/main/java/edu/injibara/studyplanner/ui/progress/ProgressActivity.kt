package edu.injibara.studyplanner.ui.progress

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.databinding.ActivityProgressBinding
import edu.injibara.studyplanner.ui.BaseActivity
import edu.injibara.studyplanner.ui.timer.FocusTimerActivity
import edu.injibara.studyplanner.util.DateTimeUtils
import edu.injibara.studyplanner.viewmodel.StudyViewModel

/**
 * Progress Summary screen displaying total study time, completed task count,
 * and per-course study time against each course's weekly goal.
 */
class ProgressActivity : BaseActivity() {

    private lateinit var binding: ActivityProgressBinding
    private val viewModel: StudyViewModel by viewModels()
    private val adapter = ProgressAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProgressBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootProgress, binding.bottomNav)
        setupBottomNav(binding.bottomNav, R.id.nav_progress)

        // Back arrow returns cleanly to the previous screen.
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        binding.rvProgress.layoutManager = LinearLayoutManager(this)
        binding.rvProgress.adapter = adapter

        binding.btnOpenTimer.setOnClickListener {
            startActivity(Intent(this, FocusTimerActivity::class.java))
        }

        // Observe aggregated per-course progress from SQLite.
        viewModel.progress.observe(this) { list ->
            adapter.submitList(list)
            val empty = list.isEmpty()
            binding.layoutEmpty.visibility = if (empty) View.VISIBLE else View.GONE
            binding.rvProgress.visibility = if (empty) View.GONE else View.VISIBLE
        }

        viewModel.summary.observe(this) { summary ->
            binding.tvTotalStudyTime.text = DateTimeUtils.formatMinutes(summary.totalStudiedMinutes)
            binding.tvCompletedSummary.text =
                getString(R.string.tasks_completed_format, summary.completedCount)
            binding.tvCoursesSummary.text =
                getString(R.string.courses_count_format, summary.totalCourses)
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh every time user opens Progress so newly completed sessions appear immediately.
        binding.bottomNav.selectedItemId = R.id.nav_progress
        viewModel.loadProgress()
    }
}
