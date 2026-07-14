package pl.rodzinnyinbox.ui.settings

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import pl.rodzinnyinbox.App
import pl.rodzinnyinbox.data.ApiKeyStore
import pl.rodzinnyinbox.data.LlmProvider
import pl.rodzinnyinbox.data.ReminderLevel
import pl.rodzinnyinbox.data.Task
import pl.rodzinnyinbox.data.TaskSource
import pl.rodzinnyinbox.llm.LlmClient

data class DiagnosticsState(
    val postNotifications: Boolean = false,
    val exactAlarm: Boolean = false,
    val fullScreenIntent: Boolean = false,
    val batteryOptimizationDisabled: Boolean = false,
)

class SettingsViewModel(private val app: App) : ViewModel() {

    private val store get() = app.container.apiKeyStore

    // ── Diagnostics ───────────────────────────────────────────────────────────

    private val _diagnostics = MutableStateFlow(DiagnosticsState())
    val diagnostics: StateFlow<DiagnosticsState> = _diagnostics.asStateFlow()

    // ── Anthropic ─────────────────────────────────────────────────────────────

    val hasAnthropicKey: StateFlow<Boolean> = store.hasKey
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val anthropicModel: StateFlow<String> = store.model
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ApiKeyStore.DEFAULT_MODEL)

    // ── DeepSeek ──────────────────────────────────────────────────────────────

    val hasDeepSeekKey: StateFlow<Boolean> = store.hasDeepSeekKey
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val deepSeekModel: StateFlow<String> = store.deepSeekModel
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ApiKeyStore.DEFAULT_DEEPSEEK_MODEL)

    // ── Provider ──────────────────────────────────────────────────────────────

    val activeProvider: StateFlow<LlmProvider> = store.activeProvider
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LlmProvider.ANTHROPIC)

    // ── Test połączenia ───────────────────────────────────────────────────────

    private val _isTesting = MutableStateFlow(false)
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    private val _testResult = MutableStateFlow<String?>(null)
    val testResult: StateFlow<String?> = _testResult.asStateFlow()

    // ── Actions ───────────────────────────────────────────────────────────────

    fun refresh() {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        _diagnostics.value = DiagnosticsState(
            postNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                nm.areNotificationsEnabled() else true,
            exactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                am.canScheduleExactAlarms() else true,
            fullScreenIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                nm.canUseFullScreenIntent() else true,
            batteryOptimizationDisabled = pm.isIgnoringBatteryOptimizations(app.packageName),
        )
    }

    fun saveAnthropicKey(key: String) = viewModelScope.launch { store.saveApiKey(key.trim()) }
    fun clearAnthropicKey()           = viewModelScope.launch { store.clearApiKey() }
    fun saveAnthropicModel(m: String) = viewModelScope.launch { store.saveModel(m.trim()) }

    fun saveDeepSeekKey(key: String)  = viewModelScope.launch { store.saveDeepSeekKey(key.trim()) }
    fun clearDeepSeekKey()            = viewModelScope.launch { store.clearDeepSeekKey() }
    fun saveDeepSeekModel(m: String)  = viewModelScope.launch { store.saveDeepSeekModel(m.trim()) }

    fun setProvider(provider: LlmProvider) = viewModelScope.launch { store.saveProvider(provider) }

    fun testApiConnection() {
        viewModelScope.launch {
            _isTesting.value = true
            _testResult.value = null
            try {
                app.container.llmRouter.parseText("Kup mleko")
                val providerName = when (activeProvider.value) {
                    LlmProvider.ANTHROPIC -> "Claude"
                    LlmProvider.DEEPSEEK  -> "DeepSeek"
                }
                _testResult.value = "OK — $providerName odpowiada!"
            } catch (e: LlmClient.ApiException) {
                _testResult.value = when (e.code) {
                    401  -> "Błąd: nieprawidłowy klucz API (401)"
                    429  -> "Błąd: limit zapytań przekroczony (429)"
                    else -> "Błąd serwera: ${e.message}"
                }
            } catch (e: Exception) {
                _testResult.value = "Brak sieci lub inny błąd: ${e.message}"
            } finally {
                _isTesting.value = false
            }
        }
    }

    fun scheduleTestAlarm() {
        viewModelScope.launch {
            val testTask = Task(
                title = app.getString(pl.rodzinnyinbox.R.string.diag_test_alarm_title),
                details = app.getString(pl.rodzinnyinbox.R.string.diag_test_alarm_body),
                reminderLevel = ReminderLevel.ALARM.name,
                dueAt = System.currentTimeMillis() + 60_000L,
                source = TaskSource.RECZNE.name,
            )
            app.container.taskRepository.save(testTask)
            app.container.reminderScheduler.schedule(testTask)
        }
    }
}
