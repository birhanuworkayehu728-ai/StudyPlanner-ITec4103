package edu.injibara.studyplanner.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import edu.injibara.studyplanner.data.model.Course
import edu.injibara.studyplanner.data.model.CourseProgress
import edu.injibara.studyplanner.data.model.PlanRange
import edu.injibara.studyplanner.data.model.PlanSummary
import edu.injibara.studyplanner.data.model.StudyTask
import edu.injibara.studyplanner.data.model.TaskWithCourse
import edu.injibara.studyplanner.data.repository.StudyRepository

/**
 * MVVM ViewModel (Chapter 2: Activity Lifecycle & Chapter 3: MVVM).
 *
 * Holds observable `LiveData` that survives screen rotation, so Activities do not
 * lose loaded lists or selected filters when destroyed and recreated by Android.
 * All database work is delegated to [StudyRepository].
 */
class StudyViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = StudyRepository(application)

    // Backing MutableLiveData stays private; UI observes read-only LiveData.
    private val _selectedRange = MutableLiveData(PlanRange.DAILY)
    val selectedRange: LiveData<PlanRange> = _selectedRange

    private val _tasks = MutableLiveData<List<TaskWithCourse>>(emptyList())
    val tasks: LiveData<List<TaskWithCourse>> = _tasks

    private val _courses = MutableLiveData<List<Course>>(emptyList())
    val courses: LiveData<List<Course>> = _courses

    private val _progress = MutableLiveData<List<CourseProgress>>(emptyList())
    val progress: LiveData<List<CourseProgress>> = _progress

    private val _summary = MutableLiveData<PlanSummary>()
    val summary: LiveData<PlanSummary> = _summary

    /** Switches between Daily (Today) and Weekly (Next 7 days) and reloads matching tasks. */
    fun setPlanRange(range: PlanRange) {
        _selectedRange.value = range
        loadTasks(range)
    }

    /** Reloads both the currently selected task list and the top dashboard summary counters. */
    fun refreshPlan() {
        loadTasks(_selectedRange.value ?: PlanRange.DAILY)
        loadSummary()
    }

    fun loadTasks(range: PlanRange = _selectedRange.value ?: PlanRange.DAILY) {
        repository.getTasksForRange(range) { list ->
            _tasks.value = list
        }
    }

    fun loadCourses() {
        repository.getCourses { list ->
            _courses.value = list
        }
    }

    fun loadProgress() {
        repository.getCourseProgress { list ->
            _progress.value = list
        }
        loadSummary()
    }

    fun loadSummary() {
        repository.getSummary { s ->
            _summary.value = s
        }
    }

    fun saveCourse(course: Course, onSaved: (Long) -> Unit) {
        repository.saveCourse(course) { id ->
            loadCourses()
            loadSummary()
            onSaved(id)
        }
    }

    fun deleteCourse(courseId: Long) {
        repository.deleteCourse(courseId) {
            loadCourses()
            refreshPlan()
        }
    }

    fun getTaskById(taskId: Long, onResult: (StudyTask?) -> Unit) {
        repository.getTaskById(taskId, onResult)
    }

    fun saveTask(task: StudyTask, onSaved: (Long) -> Unit) {
        repository.saveTask(task) { id ->
            refreshPlan()
            onSaved(id)
        }
    }

    fun setTaskCompleted(taskId: Long, completed: Boolean) {
        repository.setTaskCompleted(taskId, completed) {
            refreshPlan()
        }
    }

    fun deleteTask(taskId: Long, onDeleted: () -> Unit = {}) {
        repository.deleteTask(taskId) {
            refreshPlan()
            onDeleted()
        }
    }

    fun buildShareablePlan(range: PlanRange, onResult: (String) -> Unit) {
        repository.buildShareablePlan(range, onResult)
    }
}
