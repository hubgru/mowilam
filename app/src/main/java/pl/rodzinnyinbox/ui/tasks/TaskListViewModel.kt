package pl.rodzinnyinbox.ui.tasks

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import pl.rodzinnyinbox.data.Category
import pl.rodzinnyinbox.data.Priority
import pl.rodzinnyinbox.data.Task
import pl.rodzinnyinbox.data.TaskStatus
import pl.rodzinnyinbox.domain.CategoryRepository
import pl.rodzinnyinbox.domain.ReminderScheduler
import pl.rodzinnyinbox.domain.TaskRepository
import pl.rodzinnyinbox.ingestion.ProcessUnprocessedWorker

data class CategoryTab(val key: String, val displayName: String)

@OptIn(ExperimentalCoroutinesApi::class)
class TaskListViewModel(
    private val taskRepository: TaskRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderScheduler: ReminderScheduler,
    private val appContext: Context,
) : ViewModel() {

    companion object {
        const val TAB_PRIORITY = "PRIORYTETOWE"
        const val TAB_DONE = "ZROBIONE"
    }

    private val _selectedTabIndex = MutableStateFlow(0)
    val selectedTabIndex: StateFlow<Int> = _selectedTabIndex.asStateFlow()

    val tabs: StateFlow<List<CategoryTab>> = categoryRepository.observeCustom()
        .map { customCats ->
            buildList {
                add(CategoryTab(TAB_PRIORITY, "Priorytetowe"))
                Category.entries.forEach { add(CategoryTab(it.name, catDisplayName(it))) }
                customCats.forEach { c ->
                    if (c.name !in Category.entries.map { it.name }) {
                        add(CategoryTab(c.name, c.name))
                    }
                }
                add(CategoryTab(TAB_DONE, "Zrobione"))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), defaultTabs())

    val visibleTasks: StateFlow<List<Task>> = combine(_selectedTabIndex, tabs) { idx, tabs ->
        tabs.getOrElse(idx) { tabs.first() }.key
    }
        .flatMapLatest { tabKey ->
            when (tabKey) {
                TAB_PRIORITY -> taskRepository.observeOpen().map { all ->
                    val unprocessed = all.filter { it.statusEnum() == TaskStatus.NIEPRZETWORZONE }
                    val pilne = all.filter {
                        it.statusEnum() == TaskStatus.OTWARTE && it.priorityEnum() == Priority.PILNE
                    }.sortedWith(compareBy(nullsLast()) { it.dueAt })
                    unprocessed + pilne
                }
                TAB_DONE -> taskRepository.observeDone()
                else -> taskRepository.observeOpen().map { all ->
                    all.filter { tabKey in it.categories && it.statusEnum() == TaskStatus.OTWARTE }
                        .sortedBy { it.priorityEnum().sortOrder() }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectTab(index: Int) {
        _selectedTabIndex.value = index.coerceIn(0, (tabs.value.size - 1).coerceAtLeast(0))
    }

    fun markDone(taskId: String) = viewModelScope.launch {
        reminderScheduler.cancel(taskId)
        taskRepository.markDone(taskId)
    }

    fun markOpen(taskId: String) = viewModelScope.launch {
        taskRepository.markOpen(taskId)
    }

    fun deleteTask(task: Task) = viewModelScope.launch {
        reminderScheduler.cancel(task.id)
        taskRepository.delete(task)
    }

    fun retryUnprocessed() {
        val request = OneTimeWorkRequestBuilder<ProcessUnprocessedWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(appContext).enqueue(request)
    }

    private fun defaultTabs() = buildList {
        add(CategoryTab(TAB_PRIORITY, "Priorytetowe"))
        Category.entries.forEach { add(CategoryTab(it.name, catDisplayName(it))) }
        add(CategoryTab(TAB_DONE, "Zrobione"))
    }
}

internal fun catDisplayName(cat: Category) = when (cat) {
    Category.ZAKUPY     -> "Zakupy"
    Category.SPRZATANIE -> "Sprzątanie"
    Category.DOM        -> "Dom"
    Category.DZIECKO    -> "Dziecko"
    Category.MALZENSTWO -> "Małżeństwo"
    Category.INNE       -> "Inne"
}
