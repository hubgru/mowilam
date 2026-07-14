package pl.rodzinnyinbox.ui.addtask

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import pl.rodzinnyinbox.data.*
import pl.rodzinnyinbox.domain.CategoryRepository
import pl.rodzinnyinbox.domain.ReminderScheduler
import pl.rodzinnyinbox.domain.TaskRepository

/** Reprezentacja pojedynczej opcji kategorii w UI formularza. */
data class CategoryOption(
    val key: String,
    val displayName: String,
    val isBuiltIn: Boolean,
)

data class AddTaskUiState(
    val title: String = "",
    val selectedCategoryKey: String = Category.INNE.name,
    val priority: Priority = Priority.NORMALNE,
    val reminderLevel: ReminderLevel = ReminderLevel.BRAK,
    val dueDateMs: Long? = null,
    val availableCategories: List<CategoryOption> = emptyList(),
    val titleError: String? = null,
    val reminderError: String? = null,
    val isSaved: Boolean = false,
)

class AddTaskViewModel(
    private val taskRepository: TaskRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderScheduler: ReminderScheduler,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val editTaskId: String? = savedStateHandle["taskId"]

    private val _state = MutableStateFlow(AddTaskUiState())
    val uiState: StateFlow<AddTaskUiState> = _state.asStateFlow()

    init {
        // Ładuj listę kategorii na żywo
        viewModelScope.launch {
            categoryRepository.observeCustom().collect { customCategories ->
                _state.update { state ->
                    val all = buildCategoryOptions(customCategories.map { it.name })
                    // Jeśli aktualnie wybrana kategoria nie istnieje w nowej liście — zostaw
                    state.copy(availableCategories = all)
                }
            }
        }

        // Załaduj dane edytowanego zadania
        editTaskId?.let { id ->
            viewModelScope.launch {
                val task = taskRepository.getById(id) ?: return@launch
                _state.update {
                    it.copy(
                        title = task.title,
                        selectedCategoryKey = task.categories.firstOrNull() ?: Category.INNE.name,
                        priority = task.priorityEnum(),
                        reminderLevel = task.reminderLevelEnum(),
                        dueDateMs = task.dueAt,
                    )
                }
            }
        }
    }

    fun setTitle(value: String) = _state.update { it.copy(title = value, titleError = null) }

    fun selectCategory(key: String) = _state.update { it.copy(selectedCategoryKey = key) }

    fun setPriority(value: Priority) = _state.update { it.copy(priority = value) }

    fun setReminderLevel(value: ReminderLevel) =
        _state.update { it.copy(reminderLevel = value, reminderError = null) }

    fun setDueDate(ms: Long?) = _state.update { it.copy(dueDateMs = ms) }

    fun addCustomCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            categoryRepository.add(trimmed)
            // Automatycznie wybierz nowo dodaną kategorię
            _state.update { it.copy(selectedCategoryKey = trimmed) }
        }
    }

    fun deleteCustomCategory(key: String) {
        viewModelScope.launch {
            categoryRepository.delete(key)
            // Jeśli usuwana kategoria była wybrana — wróć do INNE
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
            val task = (existing ?: Task(title = "")).copy(
                title = titleTrimmed,
                categories = listOf(state.selectedCategoryKey),
                priority = state.priority.name,
                reminderLevel = state.reminderLevel.name,
                dueAt = state.dueDateMs,
                source = TaskSource.RECZNE.name,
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
