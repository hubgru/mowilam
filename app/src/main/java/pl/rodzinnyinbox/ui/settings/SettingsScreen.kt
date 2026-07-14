package pl.rodzinnyinbox.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.rodzinnyinbox.R
import pl.rodzinnyinbox.data.LlmProvider

private val Green = Color(0xFF2E7D32)
private val GreenBg = Color(0xFFE8F5E9)
private val RedBg = Color(0xFFFFEBEE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val diagnostics     by viewModel.diagnostics.collectAsStateWithLifecycle()
    val activeProvider  by viewModel.activeProvider.collectAsStateWithLifecycle()
    val hasAnthropicKey by viewModel.hasAnthropicKey.collectAsStateWithLifecycle()
    val anthropicModel  by viewModel.anthropicModel.collectAsStateWithLifecycle()
    val hasDeepSeekKey  by viewModel.hasDeepSeekKey.collectAsStateWithLifecycle()
    val deepSeekModel   by viewModel.deepSeekModel.collectAsStateWithLifecycle()
    val isTesting       by viewModel.isTesting.collectAsStateWithLifecycle()
    val testResult      by viewModel.testResult.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.screen_settings), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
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

            // ── Sekcja: Model AI ──────────────────────────────────────────────
            SectionHeader("Model AI")

            AiProviderSection(
                activeProvider = activeProvider,
                hasAnthropicKey = hasAnthropicKey,
                anthropicModel = anthropicModel,
                hasDeepSeekKey = hasDeepSeekKey,
                deepSeekModel = deepSeekModel,
                isTesting = isTesting,
                testResult = testResult,
                onSelectProvider = { viewModel.setProvider(it) },
                onSaveAnthropicKey = { viewModel.saveAnthropicKey(it) },
                onClearAnthropicKey = { viewModel.clearAnthropicKey() },
                onSaveAnthropicModel = { viewModel.saveAnthropicModel(it) },
                onSaveDeepSeekKey = { viewModel.saveDeepSeekKey(it) },
                onClearDeepSeekKey = { viewModel.clearDeepSeekKey() },
                onSaveDeepSeekModel = { viewModel.saveDeepSeekModel(it) },
                onTest = { viewModel.testApiConnection() },
            )

            // ── Sekcja: Diagnostyka ───────────────────────────────────────────
            SectionHeader(stringResource(R.string.settings_diagnostics_title))

            DiagRow(
                label = stringResource(R.string.diag_post_notifications),
                ok = diagnostics.postNotifications,
                onFix = if (!diagnostics.postNotifications) ({
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    })
                }) else null,
            )
            DiagRow(
                label = stringResource(R.string.diag_exact_alarm),
                ok = diagnostics.exactAlarm,
                onFix = if (!diagnostics.exactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ({
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    })
                }) else null,
            )
            DiagRow(
                label = stringResource(R.string.diag_full_screen_intent),
                ok = diagnostics.fullScreenIntent,
                onFix = if (!diagnostics.fullScreenIntent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ({
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.parse("package:${context.packageName}")
                    })
                }) else null,
            )
            DiagRow(
                label = stringResource(R.string.diag_battery_optimization),
                ok = diagnostics.batteryOptimizationDisabled,
                onFix = if (!diagnostics.batteryOptimizationDisabled) ({
                    context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    })
                }) else null,
            )

            HorizontalDivider()

            Button(
                onClick = { viewModel.scheduleTestAlarm() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
            ) {
                Icon(Icons.Default.Alarm, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.diag_btn_test_alarm))
            }

            OutlinedButton(
                onClick = { viewModel.refresh() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Refresh, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Odśwież diagnostykę")
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// AI provider section — dropdown + key card + test button
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiProviderSection(
    activeProvider: LlmProvider,
    hasAnthropicKey: Boolean,
    anthropicModel: String,
    hasDeepSeekKey: Boolean,
    deepSeekModel: String,
    isTesting: Boolean,
    testResult: String?,
    onSelectProvider: (LlmProvider) -> Unit,
    onSaveAnthropicKey: (String) -> Unit,
    onClearAnthropicKey: () -> Unit,
    onSaveAnthropicModel: (String) -> Unit,
    onSaveDeepSeekKey: (String) -> Unit,
    onClearDeepSeekKey: () -> Unit,
    onSaveDeepSeekModel: (String) -> Unit,
    onTest: () -> Unit,
) {
    var dropdownExpanded by remember { mutableStateOf(false) }

    val hasActiveKey = when (activeProvider) {
        LlmProvider.ANTHROPIC -> hasAnthropicKey
        LlmProvider.DEEPSEEK  -> hasDeepSeekKey
    }
    val activeModel = when (activeProvider) {
        LlmProvider.ANTHROPIC -> anthropicModel
        LlmProvider.DEEPSEEK  -> deepSeekModel
    }
    val activeLabel = providerLabel(activeProvider)

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(2.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {

            // ── Dropdown dostawcy ─────────────────────────────────────────────
            ExposedDropdownMenuBox(
                expanded = dropdownExpanded,
                onExpandedChange = { dropdownExpanded = it },
            ) {
                OutlinedTextField(
                    value = activeLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Dostawca AI") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (hasActiveKey) Icons.Default.SmartToy else Icons.Default.SmartToy,
                            contentDescription = null,
                            tint = if (hasActiveKey) Green else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                )
                ExposedDropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false },
                ) {
                    LlmProvider.entries.forEach { provider ->
                        val hasKey = if (provider == LlmProvider.ANTHROPIC) hasAnthropicKey else hasDeepSeekKey
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(providerLabel(provider))
                                    if (hasKey) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Green,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            },
                            onClick = {
                                onSelectProvider(provider)
                                dropdownExpanded = false
                            },
                        )
                    }
                }
            }

            // ── Status połączenia ─────────────────────────────────────────────
            ConnectionStatusBadge(connected = hasActiveKey, modelName = activeModel)

            HorizontalDivider()

            // ── Karta klucza dla aktywnego dostawcy ──────────────────────────
            when (activeProvider) {
                LlmProvider.ANTHROPIC -> ApiKeyEditor(
                    hasKey = hasAnthropicKey,
                    onSaveKey = onSaveAnthropicKey,
                    onClearKey = onClearAnthropicKey,
                )
                LlmProvider.DEEPSEEK -> ApiKeyEditor(
                    hasKey = hasDeepSeekKey,
                    onSaveKey = onSaveDeepSeekKey,
                    onClearKey = onClearDeepSeekKey,
                )
            }

            // ── Model (zaawansowane) ──────────────────────────────────────────
            ModelSection(
                currentModel = activeModel,
                placeholder = when (activeProvider) {
                    LlmProvider.ANTHROPIC -> "claude-haiku-4-5-20251001"
                    LlmProvider.DEEPSEEK  -> "deepseek-chat"
                },
                onSaveModel = when (activeProvider) {
                    LlmProvider.ANTHROPIC -> onSaveAnthropicModel
                    LlmProvider.DEEPSEEK  -> onSaveDeepSeekModel
                },
            )

            // ── Przycisk testowy ──────────────────────────────────────────────
            Button(
                onClick = onTest,
                enabled = hasActiveKey && !isTesting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Testuję połączenie…")
                } else {
                    Icon(Icons.Default.NetworkCheck, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sprawdź połączenie z $activeLabel")
                }
            }

            testResult?.let { result ->
                val isOk = result.startsWith("OK")
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isOk) GreenBg else RedBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.Error,
                            contentDescription = null,
                            tint = if (isOk) Green else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = result,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isOk) Green else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

// ── Status badge ──────────────────────────────────────────────────────────────

@Composable
private fun ConnectionStatusBadge(connected: Boolean, modelName: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (connected) GreenBg else Color(0xFFFFF8E1),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (connected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (connected) Green else Color(0xFFF57F17),
                modifier = Modifier.size(20.dp),
            )
            Column {
                Text(
                    text = if (connected) "Połączono" else "Brak klucza API",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (connected) Green else Color(0xFFF57F17),
                )
                if (connected) {
                    Text(
                        text = "Model: $modelName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Wpisz klucz API poniżej, aby aktywować",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ── Edytor klucza ─────────────────────────────────────────────────────────────

@Composable
private fun ApiKeyEditor(
    hasKey: Boolean,
    onSaveKey: (String) -> Unit,
    onClearKey: () -> Unit,
) {
    var keyInput by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var editing by remember(hasKey) { mutableStateOf(!hasKey) }
    var justSaved by remember { mutableStateOf(false) }

    LaunchedEffect(hasKey) {
        if (hasKey) {
            editing = false
            if (keyInput.isNotBlank()) {
                justSaved = true
                keyInput = ""
            }
        }
    }
    LaunchedEffect(justSaved) {
        if (justSaved) {
            kotlinx.coroutines.delay(2_000)
            justSaved = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!editing && hasKey) {
            // Widok "klucz zapisany"
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { editing = true; justSaved = false },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Edit, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Zmień klucz")
                }
                OutlinedButton(
                    onClick = onClearKey,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Icons.Default.LinkOff, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Rozłącz")
                }
            }
        } else {
            // Widok formularza klucza
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                label = { Text(if (hasKey) "Nowy klucz API (zastąpi obecny)" else "Klucz API") },
                placeholder = { Text("sk-…") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { keyVisible = !keyVisible }) {
                        Icon(
                            if (keyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                        )
                    }
                },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (keyInput.isNotBlank()) {
                            onSaveKey(keyInput.trim())
                        }
                    },
                    enabled = keyInput.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Save, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Zapisz i połącz")
                }

                if (hasKey) {
                    OutlinedButton(
                        onClick = { editing = false; keyInput = "" },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Anuluj")
                    }
                }
            }
        }

        AnimatedVisibility(visible = justSaved) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Default.CheckCircle, null, tint = Green, modifier = Modifier.size(16.dp))
                Text("Klucz zapisany!", color = Green, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// ── Sekcja modelu (zaawansowane) ──────────────────────────────────────────────

@Composable
private fun ModelSection(
    currentModel: String,
    placeholder: String,
    onSaveModel: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var modelInput by remember(currentModel) { mutableStateOf(currentModel) }

    TextButton(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
    ) {
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text("Zaawansowane — model")
        Spacer(Modifier.weight(1f))
        Text(
            currentModel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    AnimatedVisibility(visible = expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = modelInput,
                onValueChange = { modelInput = it },
                label = { Text("Identyfikator modelu") },
                placeholder = { Text(placeholder) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                supportingText = { Text("Zostaw domyślny, jeśli nie wiesz co zmienić") },
            )
            OutlinedButton(
                onClick = { if (modelInput.isNotBlank()) onSaveModel(modelInput.trim()) },
                enabled = modelInput.isNotBlank() && modelInput != currentModel,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Zapisz model")
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────────────────────────────────────

private fun providerLabel(provider: LlmProvider) = when (provider) {
    LlmProvider.ANTHROPIC -> "Anthropic (Claude)"
    LlmProvider.DEEPSEEK  -> "DeepSeek"
}

@Composable
private fun SectionHeader(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        HorizontalDivider()
    }
}

@Composable
private fun DiagRow(label: String, ok: Boolean, onFix: (() -> Unit)?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (ok) GreenBg else RedBg
        ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Cancel,
                contentDescription = null,
                tint = if (ok) Green else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp),
            )
            Text(text = label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (onFix != null) {
                TextButton(onClick = onFix) {
                    Text(
                        stringResource(R.string.diag_btn_fix),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
