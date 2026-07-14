package pl.rodzinnyinbox.ui.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.rodzinnyinbox.data.TaskSource
import pl.rodzinnyinbox.ui.confirm.ConfirmTasksScreen
import pl.rodzinnyinbox.ui.confirm.ConfirmTasksViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceScreen(
    voiceVm: VoiceViewModel,
    confirmVm: ConfirmTasksViewModel,
    onDone: () -> Unit,
    onCancel: () -> Unit,
) {
    val voiceState by voiceVm.uiState.collectAsStateWithLifecycle()
    val confirmState by confirmVm.uiState.collectAsStateWithLifecycle()
    var processingStarted by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) voiceVm.start() else onCancel() }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) voiceVm.start() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    DisposableEffect(Unit) { onDispose { voiceVm.reset() } }

    LaunchedEffect(voiceState) {
        if (voiceState is VoiceViewModel.UiState.Done && !processingStarted) {
            processingStarted = true
            val t = (voiceState as VoiceViewModel.UiState.Done).transcript
            confirmVm.start(t, null, TaskSource.GLOS)
        }
    }

    if (!processingStarted) {
        RecordingPhase(
            state = voiceState,
            onStop = { voiceVm.stop() },
            onRetry = { voiceVm.reset(); voiceVm.start() },
            onCancel = { voiceVm.reset(); onCancel() },
        )
    } else {
        when (val cs = confirmState) {
            is ConfirmTasksViewModel.UiState.Loading ->
                FullScreenLoading(cs.message)
            is ConfirmTasksViewModel.UiState.Confirm ->
                ConfirmTasksScreen(confirmVm, onDone, onCancel)
            is ConfirmTasksViewModel.UiState.Error ->
                FullScreenError(
                    message = cs.message,
                    onRetry = { processingStarted = false; voiceVm.reset(); voiceVm.start() },
                    onCancel = onCancel,
                )
            is ConfirmTasksViewModel.UiState.SavedOffline -> LaunchedEffect(Unit) { onDone() }
            is ConfirmTasksViewModel.UiState.Done         -> LaunchedEffect(Unit) { onDone() }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Faza nagrywania
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordingPhase(
    state: VoiceViewModel.UiState,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nagrywanie głosowe", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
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
            when (state) {
                is VoiceViewModel.UiState.Listening ->
                    RecordingBottomBar(onStop = onStop, onCancel = onCancel)
                is VoiceViewModel.UiState.Error ->
                    ErrorBottomBar(onRetry = onRetry, onCancel = onCancel)
                else -> {}
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (state) {
                is VoiceViewModel.UiState.Idle -> {
                    Spacer(Modifier.weight(1f))
                    CircularProgressIndicator()
                    Spacer(Modifier.weight(1f))
                }
                is VoiceViewModel.UiState.Listening  -> ListeningContent(state)
                is VoiceViewModel.UiState.Error       -> ErrorContent(state.message)
                is VoiceViewModel.UiState.Done        -> {
                    Spacer(Modifier.weight(1f))
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Przetwarzanie...", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

// ColumnScope receivers pozwalają używać Modifier.weight wewnątrz Column
@Composable
private fun ColumnScope.ListeningContent(state: VoiceViewModel.UiState.Listening) {
    val isHearingSpeech = state.partial.isNotBlank()

    val infiniteTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isHearingSpeech) 1.35f else 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isHearingSpeech) 400 else 900,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    Spacer(Modifier.height(16.dp))

    if (state.confirmed.isBlank() && state.partial.isBlank()) {
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Zacznij mówić...",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(0.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
            ) {
                if (state.confirmed.isNotBlank()) {
                    Text(state.confirmed, style = MaterialTheme.typography.bodyLarge)
                }
                if (state.partial.isNotBlank()) {
                    Text(
                        state.partial,
                        style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(24.dp))

    // Animowany mikrofon
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .scale(pulseScale)
                .background(
                    color = MaterialTheme.colorScheme.primary.copy(
                        alpha = if (isHearingSpeech) 0.25f else 0.12f
                    ),
                    shape = CircleShape,
                )
        )
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(32.dp),
            )
        }
    }

    Spacer(Modifier.height(12.dp))

    Text(
        text = if (isHearingSpeech) "Słyszę..." else "Czekam na słowa...",
        style = MaterialTheme.typography.bodyMedium,
        color = if (isHearingSpeech) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (isHearingSpeech) FontWeight.SemiBold else FontWeight.Normal,
    )

    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.ErrorContent(message: String) {
    Spacer(Modifier.weight(1f))
    Icon(
        Icons.Default.MicOff,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(64.dp),
    )
    Spacer(Modifier.height(16.dp))
    Text(
        text = message,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.weight(1f))
}

// ── Bottom bary ───────────────────────────────────────────────────────────────

@Composable
private fun RecordingBottomBar(onStop: () -> Unit, onCancel: () -> Unit) {
    Surface(shadowElevation = 8.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("Anuluj")
            }
            Button(
                onClick = onStop,
                modifier = Modifier.weight(2f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(Icons.Default.Stop, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Zatrzymaj i przetwórz")
            }
        }
    }
}

@Composable
private fun ErrorBottomBar(onRetry: () -> Unit, onCancel: () -> Unit) {
    Surface(shadowElevation = 8.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("Anuluj")
            }
            Button(onClick = onRetry, modifier = Modifier.weight(2f)) {
                Icon(Icons.Default.Refresh, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Spróbuj ponownie")
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Pomocnicze ekrany (loading / error po fazie LLM)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun FullScreenLoading(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CircularProgressIndicator()
            Text(message, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreenError(message: String, onRetry: () -> Unit, onCancel: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Błąd", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Default.ErrorOutline, null,
                tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            Text(message,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Mic, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Nagraj ponownie")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text("Anuluj")
            }
        }
    }
}
