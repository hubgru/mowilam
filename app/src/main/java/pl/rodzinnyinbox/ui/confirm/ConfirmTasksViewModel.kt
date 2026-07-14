package pl.rodzinnyinbox.ui.confirm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.rodzinnyinbox.data.Category
import pl.rodzinnyinbox.data.Priority
import pl.rodzinnyinbox.data.ReminderLevel
import pl.rodzinnyinbox.data.Task
import pl.rodzinnyinbox.data.TaskSource
import pl.rodzinnyinbox.data.TaskStatus
import pl.rodzinnyinbox.domain.CategoryRepository
import pl.rodzinnyinbox.domain.ReminderScheduler
import pl.rodzinnyinbox.domain.TaskRepository
import pl.rodzinnyinbox.ingestion.IngestionPipeline
import pl.rodzinnyinbox.ingestion.OcrProcessor
import pl.rodzinnyinbox.llm.ParsedTask
import java.util.UUID

data class EditableTask(
    val localId: String = UUID.randomUUID().toString(),
    val title: String,
    val details: String? = null,
    val categories: List<String>,
    val priority: Priority,
    val suggestedDueMs: Long? = null,
    val reminderLevel: ReminderLevel = ReminderLevel.BRAK,
)

fun ParsedTask.toEditable() = EditableTask(
    title = title,
    details = details,
    categories = categories.ifEmpty { listOf(Category.INNE.name) },
    priority = Priority.fromString(priority),
    suggestedDueMs = suggestedDueMs,
)

class ConfirmTasksViewModel(
    private val pipeline: IngestionPipeline,
    private val ocrProcessor: OcrProcessor,
    private val taskRepository: TaskRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {

    sealed class UiState {
        data class Loading(val message: String = "Przetwarzanie...") : UiState()
        data class Confirm(val tasks: List<EditableTask>, val rawSource: String) : UiState()
        object SavedOffline : UiState()
        data class Error(val message: String) : UiState()
        object Done : UiState()
    }

    private val _uiState = MutableStateFlow<UiState>(UiState.Loading())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    val availableCategories = categoryRepository.observeCustom()

    private var rawSource: String = ""
    private var taskSource: TaskSource = TaskSource.TEKST

    fun start(rawText: String?, imageUri: android.net.Uri?, source: TaskSource) {
        viewModelScope.launch {
            try {
                val textToProcess = when {
                    imageUri != null -> {
                        _uiState.value = UiState.Loading("Odczytywanie tekstu z obrazu...")
                        val ocr = ocrProcessor.extractText(imageUri)
                        if (ocr.isBlank() && rawText.isNullOrBlank()) {
                            _uiState.value = UiState.Error("Nie udało się odczytać tekstu z obrazu")
                            return@launch
                        }
                        listOfNotNull(ocr.ifBlank { null }, rawText?.ifBlank { null }).joinToString("\n")
                    }
                    !rawText.isNullOrBlank() -> rawText
                    else -> {
                        _uiState.value = UiState.Error("Brak treści do przetworzenia")
                        return@launch
                    }
                }

                _uiState.value = UiState.Loading("Analizowanie zadań...")
                rawSource = textToProcess
                taskSource = source

                when (val result = pipeline.process(textToProcess, source)) {
                    is IngestionPipeline.Result.Parsed ->
                        _uiState.value = UiState.Confirm(result.tasks.map { it.toEditable() }, result.rawSource)
                    is IngestionPipeline.Result.SavedOffline ->
                        _uiState.value = UiState.SavedOffline
                    is IngestionPipeline.Result.ApiError ->
                        _uiState.value = UiState.Error(result.userMessage)
                }
            } catch (e: Exception) {
                _uiState.value = UiState.Error("Błąd: ${e.message ?: "nieznany"}")
            }
        }
    }

    fun updateTask(localId: String, updated: EditableTask) {
        val current = _uiState.value as? UiState.Confirm ?: return
        _uiState.value = current.copy(
            tasks = current.tasks.map { if (it.localId == localId) updated else it }
        )
    }

    fun removeTask(localId: String) {
        val current = _uiState.value as? UiState.Confirm ?: return
        val newList = current.tasks.filter { it.localId != localId }
        _uiState.value = if (newList.isEmpty()) UiState.Done
        else current.copy(tasks = newList)
    }

    fun saveAll() {
        val current = _uiState.value as? UiState.Confirm ?: return
        viewModelScope.launch {
            // NonCancellable: nawigacja popBackStack() niszczy ViewModel zaraz po wywołaniu
            // saveAll() — bez NonCancellable scope zostałby anulowany w trakcie zapisu.
            withContext(NonCancellable) {
                current.tasks.forEach { editable ->
                    val task = Task(
                        title = editable.title,
                        details = editable.details,
                        categories = editable.categories.ifEmpty { listOf(Category.INNE.name) },
                        priority = editable.priority.name,
                        rawSource = current.rawSource,
                        dueAt = editable.suggestedDueMs,
                        reminderLevel = editable.reminderLevel.name,
                        source = taskSource.name,
                        status = TaskStatus.OTWARTE.name,
                    )
                    taskRepository.save(task)
                    if (editable.reminderLevel != ReminderLevel.BRAK && editable.suggestedDueMs != null) {
                        reminderScheduler.schedule(task)
                    }
                }
            }
            _uiState.value = UiState.Done
        }
    }
}
