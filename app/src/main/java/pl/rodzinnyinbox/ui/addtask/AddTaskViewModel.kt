package pl.rodzinnyinbox.ui.addtask

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import pl.rodzinnyinbox.data.*
import pl.rodzinnyinbox.domain.CategoryRepository
import pl.rodzinnyinbox.domain.ReminderScheduler
import pl.rodzinnyinbox.domain.TaskRepository
import java.io.File
import java.util.UUID

data class CategoryOption(
    val key: String,
    val displayName: String,
    val isBuiltIn: Boolean,
)

data class AddTaskUiState(
    val title: String = "",
    val details: String = "",
    val selectedCategoryKey: String = Category.INNE.name,
    val priority: Priority = Priority.NORMALNE,
    val reminderLevel: ReminderLevel = ReminderLevel.BRAK,
    val dueDateMs: Long? = null,
    val availableCategories: List<CategoryOption> = emptyList(),
    val attachmentPaths: List<String> = emptyList(),
    val titleError: String? = null,
    val reminderError: String? = null,
    val isSaved: Boolean = false,
)

class AddTaskViewModel(
    application: Application,
    private val taskRepository: TaskRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderScheduler: ReminderScheduler,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val editTaskId: String? = savedStateHandle["taskId"]

    // Stabilne ID zadania — dla nowych zadań generujemy z góry, żeby folder załączników
    // mógł być tworzony przed faktycznym zapisem.
    private val pendingTaskId: String = editTaskId ?: UUID.randomUUID().toString()

    private val _state = MutableStateFlow(AddTaskUiState())
    val uiState: StateFlow<AddTaskUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            categoryRepository.observeCustom().collect { customCategories ->
                _state.update { state ->
                    state.copy(availableCategories = buildCategoryOptions(customCategories.map { it.name }))
                }
            }
        }

        editTaskId?.let { id ->
            viewModelScope.launch {
                val task = taskRepository.getById(id) ?: return@launch
                _state.update {
                    it.copy(
                        title = task.title,
                        details = task.details ?: "",
                        selectedCategoryKey = task.categories.firstOrNull() ?: Category.INNE.name,
                        priority = task.priorityEnum(),
                        reminderLevel = task.reminderLevelEnum(),
                        dueDateMs = task.dueAt,
                        attachmentPaths = task.attachmentList(),
                    )
                }
            }
        }
    }

    fun setTitle(value: String) = _state.update { it.copy(title = value, titleError = null) }

    fun setDetails(value: String) = _state.update { it.copy(details = value) }

    fun selectCategory(key: String) = _state.update { it.copy(selectedCategoryKey = key) }

    fun setPriority(value: Priority) = _state.update { it.copy(priority = value) }

    fun setReminderLevel(value: ReminderLevel) =
        _state.update { it.copy(reminderLevel = value, reminderError = null) }

    fun setDueDate(ms: Long?) = _state.update { it.copy(dueDateMs = ms) }

    fun addAttachment(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(context.filesDir, "attachments/$pendingTaskId").also { it.mkdirs() }
            val mimeType = context.contentResolver.getType(uri)
            val ext = when {
                mimeType?.contains("png")  == true -> ".png"
                mimeType?.contains("webp") == true -> ".webp"
                mimeType?.contains("gif")  == true -> ".gif"
                mimeType?.contains("bmp")  == true -> ".bmp"
                else                               -> ".jpg"
            }
            val dest = File(dir, "${System.currentTimeMillis()}$ext")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { out -> input.copyTo(out) }
                }
                _state.update { it.copy(attachmentPaths = it.attachmentPaths + dest.absolutePath) }
            } catch (_: Exception) { /* brak dostępu do pliku — ignorujemy */ }
        }
    }

    fun removeAttachment(path: String) {
        File(path).delete()
        _state.update { it.copy(attachmentPaths = it.attachmentPaths - path) }
    }

    fun addCustomCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            categoryRepository.add(trimmed)
            _state.update { it.copy(selectedCategoryKey = trimmed) }
        }
    }

    fun deleteCustomCategory(key: String) {
        viewModelScope.launch {
            categoryRepository.delete(key)
            _state.update { state ->
                if (state.selectedCategoryKey == key)
                    state.copy(selectedCategoryKey = Category.INNE.name)
                else state
            }
        }
    }

    fun save() {
        val state = _state.value
        val titleTrimmed = state.title.trim()
        if (titleTrimmed.isEmpty()) {
            _state.update { it.copy(titleError = "Podaj tytuł zadania") }
            return
        }
        if (state.reminderLevel == ReminderLevel.ALARM && state.dueDateMs == null) {
            _state.update { it.copy(reminderError = "Alarm nadrzędny wymaga ustawienia terminu") }
            return
        }
        viewModelScope.launch {
            val existing = editTaskId?.let { taskRepository.getById(it) }
            val task = (existing ?: Task(id = pendingTaskId, title = "")).copy(
                title = titleTrimmed,
                details = state.details.ifBlank { null },
                categories = listOf(state.selectedCategoryKey),
                priority = state.priority.name,
                reminderLevel = state.reminderLevel.name,
                dueAt = state.dueDateMs,
                source = TaskSource.RECZNE.name,
                attachmentPaths = state.attachmentPaths.joinToString(","),
            )
            taskRepository.save(task)
            reminderScheduler.cancel(task.id)
            if (state.reminderLevel != ReminderLevel.BRAK && state.dueDateMs != null) {
                reminderScheduler.schedule(task)
            }
            _state.update { it.copy(isSaved = true) }
        }
    }

    private fun buildCategoryOptions(customNames: List<String>): List<CategoryOption> = buildList {
        Category.entries.forEach { cat ->
            add(CategoryOption(cat.name, builtInDisplayName(cat.name), isBuiltIn = true))
        }
        customNames.forEach { name ->
            if (Category.entries.none { it.name == name }) {
                add(CategoryOption(name, name, isBuiltIn = false))
            }
        }
    }

    private fun builtInDisplayName(key: String) = when (key) {
        "ZAKUPY"     -> "Zakupy"
        "SPRZATANIE" -> "Sprzątanie"
        "DOM"        -> "Dom"
        "DZIECKO"    -> "Dziecko"
        "MALZENSTWO" -> "Małżeństwo"
        else         -> "Inne"
    }
}
