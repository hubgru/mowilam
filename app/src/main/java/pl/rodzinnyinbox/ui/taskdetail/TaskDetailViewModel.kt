package pl.rodzinnyinbox.ui.taskdetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import pl.rodzinnyinbox.data.Task
import pl.rodzinnyinbox.domain.ReminderScheduler
import pl.rodzinnyinbox.domain.TaskRepository

class TaskDetailViewModel(
    private val taskRepository: TaskRepository,
    private val reminderScheduler: ReminderScheduler,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val taskId: String = checkNotNull(savedStateHandle["taskId"])

    private val _task = MutableStateFlow<Task?>(null)
    val task: StateFlow<Task?> = _task.asStateFlow()

    private val _isDeleted = MutableStateFlow(false)
    val isDeleted: StateFlow<Boolean> = _isDeleted.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            _task.value = taskRepository.getById(taskId)
        }
    }

    fun toggleDone() {
        val current = _task.value ?: return
        viewModelScope.launch {
            if (current.statusEnum() == pl.rodzinnyinbox.data.TaskStatus.ZROBIONE) {
                taskRepository.markOpen(taskId)
            } else {
                reminderScheduler.cancel(taskId)
                taskRepository.markDone(taskId)
            }
            reload()
        }
    }

    fun delete() {
        val current = _task.value ?: return
        viewModelScope.launch {
            reminderScheduler.cancel(taskId)
            taskRepository.delete(current)
            _isDeleted.value = true
        }
    }
}
