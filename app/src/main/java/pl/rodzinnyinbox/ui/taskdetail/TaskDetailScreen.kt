package pl.rodzinnyinbox.ui.taskdetail

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.rodzinnyinbox.data.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    viewModel: TaskDetailViewModel,
    onEdit: (String) -> Unit,
    onBack: () -> Unit,
) {
    val task by viewModel.task.collectAsState()
    val isDeleted by viewModel.isDeleted.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(isDeleted) {
        if (isDeleted) onBack()
    }

    // Odśwież dane po powrocie z ekranu edycji (np. gdy tytuł lub opis zostały zmienione)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.reload()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val current = task

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Szczegóły zadania", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                    }
                },
                actions = {
                    if (current != null) {
                        IconButton(onClick = { onEdit(current.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edytuj")
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Usuń")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
        bottomBar = {
            if (current != null) {
                val isDone = current.statusEnum() == TaskStatus.ZROBIONE
                Surface(shadowElevation = 8.dp) {
                    Button(
                        onClick = viewModel::toggleDone,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(12.dp)
                            .height(52.dp),
                        colors = if (isDone) ButtonDefaults.outlinedButtonColors()
                        else ButtonDefaults.buttonColors(),
                    ) {
                        Icon(
                            if (isDone) Icons.Default.Replay else Icons.Default.Check,
                            null, modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (isDone) "Otwórz ponownie" else "Oznacz jako zrobione")
                    }
                }
            }
        },
    ) { padding ->
        if (current == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val isDone = current.statusEnum() == TaskStatus.ZROBIONE

            Text(
                text = current.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
            )

            if (!current.details.isNullOrBlank()) {
                DetailSection(label = "Opis") {
                    Text(current.details, style = MaterialTheme.typography.bodyLarge)
                }
            }

            DetailSection(label = "Kategorie") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    current.categories.forEach { key ->
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                            Text(categoryLabel(key), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }

            DetailSection(label = "Priorytet") {
                Text(priorityLabel(current.priorityEnum()), style = MaterialTheme.typography.bodyLarge)
            }

            if (current.dueAt != null) {
                DetailSection(label = "Termin") {
                    val zone = ZoneId.of("Europe/Warsaw")
                    val formatted = Instant.ofEpochMilli(current.dueAt).atZone(zone)
                        .format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale("pl")))
                    Text(formatted, style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (current.reminderLevelEnum() != ReminderLevel.BRAK) {
                DetailSection(label = "Przypomnienie") {
                    Text(reminderLabel(current.reminderLevelEnum()), style = MaterialTheme.typography.bodyLarge)
                }
            }

            val attachments = current.attachmentList()
            if (attachments.isNotEmpty()) {
                DetailSection(label = "Zdjęcia / załączniki") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        attachments.forEach { path -> AttachmentPreview(path) }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Usuń zadanie?") },
            text = { Text("Tej operacji nie można cofnąć.") },
            confirmButton = {
                TextButton(
                    onClick = { showDeleteDialog = false; viewModel.delete() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Usuń") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
private fun DetailSection(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
        content()
    }
}

@Composable
private fun AttachmentPreview(path: String) {
    val bitmap by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            modifier = Modifier
                .size(140.dp)
                .clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            modifier = Modifier
                .size(140.dp)
                .clip(RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
        }
    }
}

private fun categoryLabel(key: String) = when (key.uppercase()) {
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
    ReminderLevel.ALARM    -> "Alarm nadrzędny"
}
