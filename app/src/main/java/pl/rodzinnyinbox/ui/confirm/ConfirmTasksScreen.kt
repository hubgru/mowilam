package pl.rodzinnyinbox.ui.confirm

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.rodzinnyinbox.data.Category
import pl.rodzinnyinbox.data.Priority
import pl.rodzinnyinbox.data.ReminderLevel
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConfirmTasksScreen(
    viewModel: ConfirmTasksViewModel,
    onDone: () -> Unit,
    onCancel: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val customCategories by viewModel.availableCategories.collectAsStateWithLifecycle(emptyList())

    // Nawiguj po zakończeniu zapisu — nie wołamy onDone() bezpośrednio z przycisku,
    // bo popBackStack() niszczyłoby ViewModel zanim korutyna zdążyłaby zapisać wszystkie zadania.
    LaunchedEffect(state) {
        if (state is ConfirmTasksViewModel.UiState.Done) onDone()
    }

    val confirmState = state as? ConfirmTasksViewModel.UiState.Confirm ?: return

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Potwierdź zadania", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Anuluj")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                        Text("Anuluj")
                    }
                    Button(
                        onClick = { viewModel.saveAll() },
                        modifier = Modifier.weight(2f),
                        enabled = confirmState.tasks.isNotEmpty(),
                    ) {
                        Icon(Icons.Default.Save, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Zapisz ${confirmState.tasks.size} zad.")
                    }
                }
            }
        }
    ) { padding ->
        if (confirmState.tasks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Brak zadań do zapisania", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items = confirmState.tasks, key = { it.localId }) { task ->
                EditableTaskCard(
                    task = task,
                    customCategoryNames = customCategories.map { it.name },
                    onUpdate = { viewModel.updateTask(task.localId, it) },
                    onRemove = { viewModel.removeTask(task.localId) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditableTaskCard(
    task: EditableTask,
    customCategoryNames: List<String>,
    onUpdate: (EditableTask) -> Unit,
    onRemove: () -> Unit,
) {
    var expanded by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(2.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Nagłówek karty z przyciskiem usunięcia
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = task.title,
                    onValueChange = { onUpdate(task.copy(title = it)) },
                    label = { Text("Tytuł") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                )
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.DeleteOutline, "Usuń zadanie", tint = MaterialTheme.colorScheme.error)
                }
            }

            // Kategoria (wielokrotny wybór)
            Text("Kategoria", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val builtIn = Category.entries.map { it.name }
                (builtIn + customCategoryNames.filter { it !in builtIn }).forEach { key ->
                    val isSelected = key in task.categories
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val updated = if (isSelected) {
                                (task.categories - key).ifEmpty { listOf("INNE") }
                            } else {
                                task.categories + key
                            }
                            onUpdate(task.copy(categories = updated))
                        },
                        label = { Text(categoryLabel(key), fontSize = 12.sp) },
                    )
                }
            }

            // Priorytet
            Text("Priorytet", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Priority.entries.forEach { p ->
                    FilterChip(
                        selected = task.priority == p,
                        onClick = { onUpdate(task.copy(priority = p)) },
                        label = { Text(priorityLabel(p), fontSize = 12.sp) },
                    )
                }
            }

            // Termin
            val zone = ZoneId.of("Europe/Warsaw")
            val dueFmt = task.suggestedDueMs?.let {
                Instant.ofEpochMilli(it).atZone(zone)
                    .format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale("pl")))
            }

            DueDateRow(
                label = dueFmt ?: "Bez terminu",
                hasDate = task.suggestedDueMs != null,
                onPick = { ms -> onUpdate(task.copy(suggestedDueMs = ms)) },
                onClear = { onUpdate(task.copy(suggestedDueMs = null)) },
                currentMs = task.suggestedDueMs,
            )

            // Przypomnienie (tylko gdy jest termin)
            if (task.suggestedDueMs != null) {
                Text("Przypomnienie", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReminderLevel.entries.forEach { lvl ->
                        FilterChip(
                            selected = task.reminderLevel == lvl,
                            onClick = { onUpdate(task.copy(reminderLevel = lvl)) },
                            label = { Text(reminderLabel(lvl), fontSize = 12.sp) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DueDateRow(
    label: String,
    hasDate: Boolean,
    currentMs: Long?,
    onPick: (Long) -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    val zone = ZoneId.of("Europe/Warsaw")

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                val now = currentMs?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: ZonedDateTime.now(zone)
                DatePickerDialog(context, { _, y, m, d ->
                    TimePickerDialog(context, { _, h, min ->
                        onPick(ZonedDateTime.of(y, m + 1, d, h, min, 0, 0, zone).toInstant().toEpochMilli())
                    }, now.hour, now.minute, true).show()
                }, now.year, now.monthValue - 1, now.dayOfMonth).show()
            },
            modifier = Modifier.weight(1f),
        ) {
            Icon(Icons.Default.DateRange, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, fontSize = 13.sp)
        }
        if (hasDate) {
            IconButton(onClick = onClear) {
                Icon(Icons.Default.Clear, "Usuń termin")
            }
        }
    }
}

private fun categoryLabel(key: String) = when (key) {
    "ZAKUPY"     -> "Zakupy"
    "SPRZATANIE" -> "Sprzątanie"
    "DOM"        -> "Dom"
    "DZIECKO"    -> "Dziecko"
    "MALZENSTWO" -> "Małżeństwo"
    "INNE"       -> "Inne"
    else         -> key
}

private fun priorityLabel(p: Priority) = when (p) {
    Priority.PILNE    -> "Pilne"
    Priority.NORMALNE -> "Normalne"
    Priority.KIEDYS   -> "Kiedyś"
}

private fun reminderLabel(l: ReminderLevel) = when (l) {
    ReminderLevel.BRAK     -> "Brak"
    ReminderLevel.STANDARD -> "Standardowe"
    ReminderLevel.ALARM    -> "Alarm"
}
