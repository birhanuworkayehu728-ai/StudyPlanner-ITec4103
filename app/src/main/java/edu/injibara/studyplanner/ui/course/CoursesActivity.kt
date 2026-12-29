package edu.injibara.studyplanner.ui.course

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import edu.injibara.studyplanner.R
import edu.injibara.studyplanner.data.model.Course
import edu.injibara.studyplanner.databinding.ActivityCoursesBinding
import edu.injibara.studyplanner.databinding.DialogCourseBinding
import edu.injibara.studyplanner.ui.BaseActivity
import edu.injibara.studyplanner.ui.timer.FocusTimerActivity
import edu.injibara.studyplanner.viewmodel.StudyViewModel

/**
 * Manages university courses (add, edit, delete) and provides a one-tap "Study" button
 * that launches FocusTimerActivity with explicit Intent extras (`EXTRA_COURSE_ID`).
 */
class CoursesActivity : BaseActivity() {

    private lateinit var binding: ActivityCoursesBinding
    private val viewModel: StudyViewModel by viewModels()
    private lateinit var adapter: CourseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCoursesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(binding.rootCourses, binding.bottomNav)
        setupBottomNav(binding.bottomNav, R.id.nav_courses)

        // Back arrow in the toolbar returns cleanly to the previous screen.
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        adapter = CourseAdapter(
            onEditClick = { course -> showCourseDialog(course) },
            onDeleteClick = { course -> confirmDelete(course) },
            onStudyClick = { course ->
                // Explicit Intent passing the chosen course so FocusTimerActivity pre-selects it.
                val intent = Intent(this, FocusTimerActivity::class.java).apply {
                    putExtra(FocusTimerActivity.EXTRA_COURSE_ID, course.id)
                    putExtra(FocusTimerActivity.EXTRA_COURSE_NAME, "${course.code} — ${course.name}")
                }
                startActivity(intent)
            }
        )

        binding.rvCourses.layoutManager = LinearLayoutManager(this)
        binding.rvCourses.adapter = adapter
        binding.fabAddCourse.setOnClickListener { showCourseDialog(null) }

        viewModel.courses.observe(this) { list ->
            adapter.submitList(list)
            val empty = list.isEmpty()
            binding.layoutEmpty.visibility = if (empty) View.VISIBLE else View.GONE
            binding.rvCourses.visibility = if (empty) View.GONE else View.VISIBLE
        }
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNav.selectedItemId = R.id.nav_courses
        viewModel.loadCourses()
    }

    /**
     * Opens a custom Material dialog to add or edit a course.
     * Overrides the Save button click listener inside `setOnShowListener` so the dialog
     * stays open and displays inline errors if validation fails.
     */
    private fun showCourseDialog(existing: Course?) {
        val dialogBinding = DialogCourseBinding.inflate(LayoutInflater.from(this))
        if (existing != null) {
            dialogBinding.etCode.setText(existing.code)
            dialogBinding.etName.setText(existing.name)
            val hours = (existing.targetMinutesPerWeek / 60).coerceAtLeast(1)
            dialogBinding.etHours.setText(hours.toString())
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) R.string.dialog_add_course else R.string.dialog_edit_course)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                dialogBinding.tilCode.error = null
                dialogBinding.tilName.error = null
                dialogBinding.tilHours.error = null

                val code = dialogBinding.etCode.text?.toString()?.trim().orEmpty()
                val name = dialogBinding.etName.text?.toString()?.trim().orEmpty()
                val hoursStr = dialogBinding.etHours.text?.toString()?.trim().orEmpty()
                val hours = hoursStr.toIntOrNull()

                var valid = true
                if (code.isEmpty()) {
                    dialogBinding.tilCode.error = getString(R.string.error_empty_code)
                    valid = false
                }
                if (name.isEmpty()) {
                    dialogBinding.tilName.error = getString(R.string.error_empty_name)
                    valid = false
                }
                if (hours == null || hours !in 1..40) {
                    dialogBinding.tilHours.error = getString(R.string.error_invalid_hours)
                    valid = false
                }
                if (!valid) return@setOnClickListener

                val course = Course(
                    id = existing?.id ?: 0L,
                    code = code,
                    name = name,
                    targetMinutesPerWeek = (hours ?: 4) * 60
                )
                viewModel.saveCourse(course) {
                    Toast.makeText(this, R.string.msg_course_saved, Toast.LENGTH_SHORT).show()
                }
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    /** Confirms deletion because ON DELETE CASCADE also removes the course's tasks and sessions. */
    private fun confirmDelete(course: Course) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_course_title)
            .setMessage(getString(R.string.delete_course_message, course.name))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewModel.deleteCourse(course.id)
            }
            .show()
    }
}
