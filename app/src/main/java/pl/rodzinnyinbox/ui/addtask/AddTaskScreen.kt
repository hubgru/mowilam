package pl.rodzinnyinbox.ui.addtask

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.rodzinnyinbox.R
import pl.rodzinnyinbox.data.Priority
import pl.rodzinnyinbox.data.ReminderLevel
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTaskScreen(
    viewModel: AddTaskViewModel,
    isEdit: Boolean,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { viewModel.addAttachment(it) } }

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isEdit) stringResource(R.string.screen_edit_task)
                        else stringResource(R.string.screen_add_task),
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.btn_cancel))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Tytuł
            OutlinedTextField(
                value = uiState.title,
                onValueChange = viewModel::setTitle,
                label = { Text(stringResource(R.string.field_title)) },
                placeholder = { Text(stringResource(R.string.field_title_hint)) },
                isError = uiState.titleError != null,
                supportingText = uiState.titleError?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                maxLines = 3,
            )

            // Opis
            SectionLabel("Opis (opcjonalnie)")
            OutlinedTextField(
                value = uiState.details,
                onValueChange = viewModel::setDetails,
                label = { Text("Szczegóły, notatki, instrukcje...") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 8,
            )

            // Kategoria
            SectionLabel(stringResource(R.string.field_category))
            CategorySelector(
                categories = uiState.availableCategories,
                selectedKey = uiState.selectedCategoryKey,
                onSelect = viewModel::selectCategory,
                onAddNew = viewModel::addCustomCategory,
                onDeleteCustom = viewModel::deleteCustomCategory,
            )

            // Priorytet
            SectionLabel(stringResource(R.string.field_priority))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Priority.entries.forEach { priority ->
                    FilterChip(
                        selected = uiState.priority == priority,
                        onClick = { viewModel.setPriority(priority) },
                        label = { Text(priorityLabel(priority)) },
                    )
                }
            }

            // Termin
            SectionLabel(stringResource(R.string.field_due_date))
            DueDatePicker(
                dueDateMs = uiState.dueDateMs,
                onDateSelected = viewModel::setDueDate,
                onClear = { viewModel.setDueDate(null) },
            )

            // Przypomnienie
            SectionLabel(stringResource(R.string.field_reminder))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReminderLevel.entries.forEach { level ->
                    FilterChip(
                        selected = uiState.reminderLevel == level,
                        onClick = { viewModel.setReminderLevel(level) },
                        label = { Text(reminderLabel(level)) },
                    )
                }
            }
            uiState.reminderError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            // Załączniki graficzne
            SectionLabel("Zdjęcia / załączniki")
            AttachmentSection(
                paths = uiState.attachmentPaths,
                onAdd = { imagePicker.launch("image/*") },
                onRemove = viewModel::removeAttachment,
            )

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = viewModel::save,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(stringResource(R.string.btn_save), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Sekcja załączników
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttachmentSection(
    paths: List<String>,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        paths.forEach { path ->
            AttachmentThumbnail(path = path, onRemove = { onRemove(path) })
        }
        OutlinedButton(
            onClick = onAdd,
            modifier = Modifier.size(88.dp),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Default.AddPhotoAlternate, null, modifier = Modifier.size(28.dp))
                Spacer(Modifier.height(2.dp))
                Text("Dodaj", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun AttachmentThumbnail(path: String, onRemove: () -> Unit) {
    val bitmap by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
        }
    }

    Box(modifier = Modifier.size(88.dp)) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Image, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(24.dp),
        ) {
            Icon(
                Icons.Default.Cancel,
                contentDescription = "Usuń zdjęcie",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Kategoria
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorySelector(
    categories: List<CategoryOption>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onAddNew: (String) -> Unit,
    onDeleteCustom: (String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var categoryToDelete by remember { mutableStateOf<CategoryOption?>(null) }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.forEach { option ->
            CategoryChip(
                option = option,
                isSelected = option.key == selectedKey,
                onSelect = { onSelect(option.key) },
                onDelete = if (!option.isBuiltIn) ({ categoryToDelete = option }) else null,
            )
        }
        InputChip(
            selected = false,
            onClick = { showAddDialog = true },
            label = { Text("+ Dodaj") },
            leadingIcon = { Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp)) },
        )
    }

    if (showAddDialog) {
        AddCategoryDialog(
            onConfirm = { name -> onAddNew(name); showAddDialog = false },
            onDismiss = { showAddDialog = false },
        )
    }

    categoryToDelete?.let { option ->
        DeleteCategoryDialog(
            categoryName = option.displayName,
            onConfirm = { onDeleteCustom(option.key); categoryToDelete = null },
            onDismiss = { categoryToDelete = null },
        )
    }
}

@Composable
private fun CategoryChip(
    option: CategoryOption,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = isSelected, onClick = onSelect, label = { Text(option.displayName) })
        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(20.dp).offset(x = (-4).dp),
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Usuń kategorię ${option.displayName}",
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AddCategoryDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nowa kategoria") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = false },
                label = { Text("Nazwa kategorii") },
                placeholder = { Text("np. Praca, Hobby, Zdrowie") },
                isError = error,
                supportingText = if (error) ({ Text("Podaj nazwę kategorii") }) else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.isBlank()) { error = true; return@TextButton }
                onConfirm(text)
            }) { Text("Dodaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

@Composable
private fun DeleteCategoryDialog(categoryName: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Usuń kategorię?") },
        text = { Text("Kategoria \"$categoryName\" zostanie usunięta. Zadania z tą kategorią pozostaną, ale nie będą wyświetlać się w tej grupie.") },
        confirmButton = {
            TextButton(onClick = onConfirm, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text("Usuń")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun DueDatePicker(dueDateMs: Long?, onDateSelected: (Long) -> Unit, onClear: () -> Unit) {
    val context = LocalContext.current
    val zone = ZoneId.of("Europe/Warsaw")

    val formatted = dueDateMs?.let {
        Instant.ofEpochMilli(it).atZone(zone)
            .format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale("pl")))
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                val now = dueDateMs?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: ZonedDateTime.now(zone)
                DatePickerDialog(context, { _, year, month, day ->
                    TimePickerDialog(context, { _, hour, minute ->
                        onDateSelected(ZonedDateTime.of(year, month + 1, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli())
                    }, now.hour, now.minute, true).show()
                }, now.year, now.monthValue - 1, now.dayOfMonth).show()
            },
            modifier = Modifier.weight(1f),
        ) {
            Icon(Icons.Default.DateRange, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(formatted ?: stringResource(R.string.date_no_date))
        }
        if (dueDateMs != null) {
            IconButton(onClick = onClear) {
                Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.btn_clear_date))
            }
        }
    }
}

@Composable
private fun priorityLabel(priority: Priority) = stringResource(
    when (priority) {
        Priority.PILNE    -> R.string.priority_pilne
        Priority.NORMALNE -> R.string.priority_normalne
        Priority.KIEDYS   -> R.string.priority_kiedys
    }
)

@Composable
private fun reminderLabel(level: ReminderLevel) = stringResource(
    when (level) {
        ReminderLevel.BRAK     -> R.string.reminder_brak
        ReminderLevel.STANDARD -> R.string.reminder_standard
        ReminderLevel.ALARM    -> R.string.reminder_alarm
    }
)
