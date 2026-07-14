package pl.rodzinnyinbox.ingestion

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.rodzinnyinbox.App
import pl.rodzinnyinbox.data.TaskSource
import pl.rodzinnyinbox.ui.confirm.ConfirmTasksScreen
import pl.rodzinnyinbox.ui.confirm.ConfirmTasksViewModel
import pl.rodzinnyinbox.ui.theme.RodzinnyInboxTheme

class ShareReceiverActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = applicationContext as App

        // Wyciągnij dane z Intentu natychmiast (URI traci ważność po onCreate)
        val (rawText, imageUri) = extractShareData(intent)

        if (rawText == null && imageUri == null) {
            Toast.makeText(this, "Nie rozpoznano udostępnionej treści", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setContent {
            RodzinnyInboxTheme {
                val vm: ConfirmTasksViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                        ConfirmTasksViewModel(
                            pipeline = app.container.ingestionPipeline,
                            ocrProcessor = app.container.ocrProcessor,
                            taskRepository = app.container.taskRepository,
                            categoryRepository = app.container.categoryRepository,
                            reminderScheduler = app.container.reminderScheduler,
                        ) as T
                })

                LaunchedEffect(Unit) {
                    vm.start(
                        rawText = rawText,
                        imageUri = imageUri,
                        source = if (imageUri != null) TaskSource.SCREENSHOT else TaskSource.TEKST,
                    )
                }

                val state by vm.uiState.collectAsState()

                when (val s = state) {
                    is ConfirmTasksViewModel.UiState.Loading -> LoadingScreen(s.message)
                    is ConfirmTasksViewModel.UiState.Confirm -> ConfirmTasksScreen(
                        viewModel = vm,
                        onDone = { finish() },
                        onCancel = { finish() },
                    )
                    is ConfirmTasksViewModel.UiState.SavedOffline -> {
                        LaunchedEffect(Unit) {
                            Toast.makeText(
                                this@ShareReceiverActivity,
                                "Zapisano jako nieprzetworzony — przetworzymy po połączeniu z siecią",
                                Toast.LENGTH_LONG,
                            ).show()
                            finish()
                        }
                    }
                    is ConfirmTasksViewModel.UiState.Error -> ErrorScreen(
                        message = s.message,
                        onDismiss = { finish() },
                    )
                    is ConfirmTasksViewModel.UiState.Done -> {
                        LaunchedEffect(Unit) { finish() }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun extractShareData(intent: Intent?): Pair<String?, Uri?> {
        if (intent?.action != Intent.ACTION_SEND) return Pair(null, null)
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val imageUri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        return Pair(text, imageUri)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoadingScreen(message: String) {
    Scaffold(topBar = { TopAppBar(title = { Text("Przetwarzanie...") }) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                CircularProgressIndicator()
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ErrorScreen(message: String, onDismiss: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Błąd") },
                navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                Button(onClick = onDismiss) { Text("Zamknij") }
            }
        }
    }
}
