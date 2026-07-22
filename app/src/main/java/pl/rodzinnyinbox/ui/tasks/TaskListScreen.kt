package pl.rodzinnyinbox.ui.tasks

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.rodzinnyinbox.R
import pl.rodzinnyinbox.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskListScreen(
    viewModel: TaskListViewModel,
    onAddTask: () -> Unit,
    onEditTask: (String) -> Unit,
    onTaskClick: (String) -> Unit = onEditTask,
    onIngest: () -> Unit = {},
    onVoice: () -> Unit = {},
    onSettings: () -> Unit = {},
) {
    val tabs by viewModel.tabs.collectAsState()
    val selectedIndex by viewModel.selectedTabIndex.collectAsState()
    val tasks by viewModel.visibleTasks.collectAsState()
    val selectedTab = tabs.getOrNull(selectedIndex)

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.screen_tasks_title), fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = MaterialTheme.colorScheme.onPrimary,
                        actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    actions = {
                        IconButton(onClick = onSettings) {
                            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.screen_settings))
                        }
                    },
                )

                // ── Tab row z peek efektem ─────────────────────────────────────
                // edgePadding = 0.dp → brak odstępu na krawędziach, ostatni tab
                // jest naturalnie ucinany krawędzią ekranu
                ScrollableTabRow(
                    selectedTabIndex = selectedIndex,
                    edgePadding = 0.dp,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    indicator = { tabPositions ->
                        if (selectedIndex < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    },
                    divider = {},
                ) {
                    tabs.forEachIndexed { index, tab ->
                        Tab(
                            selected = index == selectedIndex,
                            onClick = { viewModel.selectTab(index) },
                            modifier = Modifier.widthIn(min = 110.dp),
                            selectedContentColor = MaterialTheme.colorScheme.onPrimary,
                            unselectedContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = tabIcon(tab.key),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = tab.displayName,
                                    fontSize = 13.sp,
                                    fontWeight = if (index == selectedIndex) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SmallFloatingActionButton(
                    onClick = onVoice,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Icon(Icons.Default.Mic, "Nagraj głosowo",
                        tint = MaterialTheme.colorScheme.onTertiaryContainer)
                }
                SmallFloatingActionButton(
                    onClick = onIngest,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Icon(Icons.Default.AutoAwesome, "Przetwórz przez AI",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                FloatingActionButton(
                    onClick = onAddTask,
                    containerColor = MaterialTheme.colorScheme.primary,
                ) {
                    Icon(Icons.Default.Add, stringResource(R.string.add_task_fab),
                        tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        },
    ) { padding ->
        when {
            tasks.isEmpty() -> EmptyTabContent(
                tabKey = selectedTab?.key ?: TaskListViewModel.TAB_PRIORITY,
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            else -> TabContent(
                tabKey = selectedTab?.key ?: TaskListViewModel.TAB_PRIORITY,
                tasks = tasks,
                modifier = Modifier.fillMaxSize().padding(padding),
                onToggleDone = { task ->
                    if (task.statusEnum() == TaskStatus.ZROBIONE) viewModel.markOpen(task.id)
                    else viewModel.markDone(task.id)
                },
                onEdit = { onEditTask(it.id) },
                onDelete = { viewModel.deleteTask(it) },
                onClick = { onTaskClick(it.id) },
                onRetryUnprocessed = { viewModel.retryUnprocessed() },
            )
        }
    }
}

// ── Zawartość taba ────────────────────────────────────────────────────────────

@Composable
private fun TabContent(
    tabKey: String,
    tasks: List<Task>,
    modifier: Modifier,
    onToggleDone: (Task) -> Unit,
    onEdit: (Task) -> Unit,
    onDelete: (Task) -> Unit,
    onClick: (Task) -> Unit,
    onRetryUnprocessed: () -> Unit,
) {
    val isDoneTab = tabKey == TaskListViewModel.TAB_DONE
    val isPriorityTab = tabKey == TaskListViewModel.TAB_PRIORITY
    val unprocessed = if (isPriorityTab) tasks.filter { it.statusEnum() == TaskStatus.NIEPRZETWORZONE } else emptyList()
    val mainTasks = if (isPriorityTab) tasks.filter { it.statusEnum() != TaskStatus.NIEPRZETWORZONE } else tasks

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 88.dp, top = 4.dp),
    ) {
        // Sekcja NIEPRZETWORZONE (tylko w Priorytetowe)
        if (unprocessed.isNotEmpty()) {
            item(key = "unprocessed_header") {
                UnprocessedHeader(count = unprocessed.size, onRetry = onRetryUnprocessed)
            }
            items(items = unprocessed, key = { "u_${it.id}" }) { task ->
                UnprocessedRow(task = task, onDelete = { onDelete(task) }, onRetry = onRetryUnprocessed)
            }
            if (mainTasks.isNotEmpty()) {
                item(key = "pilne_header") {
                    SectionLabel("Pilne")
                }
            }
        }

        // Główne zadania
        items(items = mainTasks, key = { it.id }) { task ->
            TaskRow(
                task = task,
                showCategoryBadge = isPriorityTab || isDoneTab,
                isDoneTab = isDoneTab,
                onToggleDone = { onToggleDone(task) },
                onEdit = { onEdit(task) },
                onDelete = { onDelete(task) },
                onClick = { onClick(task) },
            )
        }
    }
}

@Composable
private fun EmptyTabContent(tabKey: String, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                imageVector = tabIcon(tabKey),
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            )
            Text(
                text = when (tabKey) {
                    TaskListViewModel.TAB_PRIORITY -> "Brak pilnych zadań 🎉"
                    TaskListViewModel.TAB_DONE     -> "Brak zakończonych zadań"
                    else                           -> "Brak zadań w tej kategorii"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ── Wiersze ───────────────────────────────────────────────────────────────────

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onErrorContainer,
    )
}

@Composable
private fun UnprocessedHeader(count: Int, onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.HourglassEmpty, null,
            tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            "Do przetworzenia ($count)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) {
            Icon(Icons.Default.Sync, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Przetwórz", fontSize = 12.sp)
        }
    }
}

@Composable
private fun UnprocessedRow(task: Task, onDelete: () -> Unit, onRetry: () -> Unit) {
    var showMenu by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Default.HourglassEmpty, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(task.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.small) {
                    Text("nieprzetworzony",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Medium)
                }
            }
            IconButton(onClick = onRetry) {
                Icon(Icons.Default.Sync, "Przetwórz", tint = MaterialTheme.colorScheme.primary)
            }
            Box {
                IconButton(onClick = { showMenu = true }) { Icon(Icons.Default.MoreVert, null) }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(text = { Text("Usuń") }, onClick = { showMenu = false; onDelete() },
                        leadingIcon = { Icon(Icons.Default.Delete, null) })
                }
            }
        }
    }
}

@Composable
private fun TaskRow(
    task: Task,
    showCategoryBadge: Boolean,
    isDoneTab: Boolean,
    onToggleDone: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    val isDone = task.statusEnum() == TaskStatus.ZROBIONE

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .clickable(onClick = onClick)
            .animateContentSize(),
        colors = CardDefaults.cardColors(
            containerColor = if (isDone) MaterialTheme.colorScheme.surfaceVariant
            else MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(if (isDone) 0.dp else 2.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = isDone, onCheckedChange = { onToggleDone() })
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!task.details.isNullOrBlank()) {
                    Text(
                        text = task.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showCategoryBadge) {
                        task.categories.take(2).forEach { CategoryBadge(it) }
                    } else {
                        PriorityBadge(task.priorityEnum())
                    }
                    task.dueAt?.let { DueDateLabel(it, isDone) }
                    if (!isDone && task.reminderLevelEnum() == ReminderLevel.ALARM) {
                        Icon(Icons.Default.Alarm, null, modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.error)
                    }
                    val attachCount = task.attachmentList().size
                    if (attachCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(Icons.Default.AttachFile, null, modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$attachCount", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Box {
                IconButton(onClick = { showMenu = true }) { Icon(Icons.Default.MoreVert, null) }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    if (!isDoneTab) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.screen_edit_task)) },
                            onClick = { showMenu = false; onEdit() },
                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Usuń") },
                        onClick = { showMenu = false; onDelete() },
                        leadingIcon = { Icon(Icons.Default.Delete, null) },
                    )
                }
            }
        }
    }
}

// ── Badges ────────────────────────────────────────────────────────────────────

@Composable
private fun PriorityBadge(priority: Priority) {
    val (label, color) = when (priority) {
        Priority.PILNE    -> "Pilne" to MaterialTheme.colorScheme.error
        Priority.NORMALNE -> "Normalne" to MaterialTheme.colorScheme.primary
        Priority.KIEDYS   -> "Kiedyś" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    if (priority == Priority.KIEDYS) return // nie pokazuj dla nieistotnych
    Surface(color = color.copy(alpha = 0.12f), shape = MaterialTheme.shapes.small) {
        Text(label, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            fontSize = 11.sp, color = color, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CategoryBadge(categoryKey: String) {
    val name = when (categoryKey.uppercase()) {
        "ZAKUPY"     -> "Zakupy"
        "SPRZATANIE" -> "Sprzątanie"
        "DOM"        -> "Dom"
        "DZIECKO"    -> "Dziecko"
        "MALZENSTWO" -> "Małżeństwo"
        "INNE"       -> "Inne"
        else         -> categoryKey
    }
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
        Text(name, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DueDateLabel(dueAt: Long, isDone: Boolean) {
    val zone = ZoneId.of("Europe/Warsaw")
    val now = LocalDate.now(zone)
    val due = Instant.ofEpochMilli(dueAt).atZone(zone).toLocalDate()
    val isOverdue = !isDone && due.isBefore(now)
    val label = when {
        due == now             -> stringResource(R.string.date_today)
        due == now.plusDays(1) -> stringResource(R.string.date_tomorrow)
        else -> due.format(DateTimeFormatter.ofPattern("d MMM", Locale("pl")))
    }
    Text(label, fontSize = 11.sp,
        color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (isOverdue) FontWeight.Bold else FontWeight.Normal)
}

// ── Ikony tabów ───────────────────────────────────────────────────────────────

private fun tabIcon(key: String): ImageVector = when (key) {
    TaskListViewModel.TAB_PRIORITY -> Icons.Default.Star
    "ZAKUPY"                       -> Icons.Default.ShoppingCart
    "SPRZATANIE"                   -> Icons.Default.CleaningServices
    "DOM"                          -> Icons.Default.Home
    "DZIECKO"                      -> Icons.Default.ChildCare
    "MALZENSTWO"                   -> Icons.Default.Favorite
    TaskListViewModel.TAB_DONE     -> Icons.Default.CheckCircle
    else                           -> Icons.Default.Label
}
