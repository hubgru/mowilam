package pl.rodzinnyinbox.ui.voice

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class VoiceViewModel(app: Application) : AndroidViewModel(app) {

    sealed class UiState {
        object Idle : UiState()
        data class Listening(
            val confirmed: String,
            val partial: String = "",
        ) : UiState()
        data class Done(val transcript: String) : UiState()
        data class Error(val message: String) : UiState()
    }

    private val _state = MutableStateFlow<UiState>(UiState.Idle)
    val uiState: StateFlow<UiState> = _state.asStateFlow()

    private var recognizer: SpeechRecognizer? = null
    private val confirmed = StringBuilder()
    private var active = false
    private val mainHandler = Handler(Looper.getMainLooper())

    // ── Publiczne API ─────────────────────────────────────────────────────────

    fun start() {
        if (active) return
        if (!SpeechRecognizer.isRecognitionAvailable(getApplication())) {
            _state.value = UiState.Error("Rozpoznawanie mowy niedostępne na tym urządzeniu")
            return
        }
        active = true
        confirmed.clear()
        buildRecognizer()
        listen()
    }

    fun stop() {
        if (!active) return
        active = false
        recognizer?.stopListening()
        val text = confirmed.toString().trim()
        _state.value =
            if (text.isBlank()) UiState.Error("Nie wykryto żadnych słów — spróbuj ponownie")
            else UiState.Done(text)
    }

    fun reset() {
        active = false
        mainHandler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        confirmed.clear()
        _state.value = UiState.Idle
    }

    override fun onCleared() {
        active = false
        mainHandler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
    }

    // ── Wewnętrzne ────────────────────────────────────────────────────────────

    private fun buildRecognizer() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(getApplication()).also {
            it.setRecognitionListener(listener)
        }
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pl-PL")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer?.startListening(intent)
        _state.value = UiState.Listening(confirmed.toString(), "")
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle) {}
        override fun onBeginningOfSpeech() {}
        override fun onBufferReceived(buffer: ByteArray) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle) {}

        override fun onRmsChanged(rmsdB: Float) {
            val cur = _state.value as? UiState.Listening ?: return
            // Nie robimy full rekomposycji tylko przy RMS — aktualizujemy partial jeśli nie zmieniony
            if (cur.partial.isBlank()) {
                _state.value = cur.copy(partial = "")
            }
        }

        override fun onResults(results: Bundle) {
            if (!active) return
            val best = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim()
            if (!best.isNullOrBlank()) {
                if (confirmed.isNotEmpty()) confirmed.append(". ")
                confirmed.append(best)
            }
            if (active) listen()
        }

        override fun onPartialResults(partialResults: Bundle) {
            if (!active) return
            val text = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull() ?: ""
            _state.value = UiState.Listening(confirmed.toString(), text)
        }

        override fun onError(error: Int) {
            if (!active) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    // Normalny stan — brak mowy, restartuj nasłuch
                    if (active) listen()
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                SpeechRecognizer.ERROR_CLIENT -> {
                    // Chwilowa blokada — poczekaj i odtwórz
                    mainHandler.postDelayed({
                        if (active) { buildRecognizer(); listen() }
                    }, 400L)
                }
                else -> {
                    active = false
                    _state.value = UiState.Error(errorDescription(error))
                }
            }
        }
    }

    private fun errorDescription(code: Int) = when (code) {
        SpeechRecognizer.ERROR_AUDIO                -> "Błąd mikrofonu"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Brak uprawnień do mikrofonu"
        SpeechRecognizer.ERROR_NETWORK              -> "Brak połączenia z siecią"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT      -> "Timeout połączenia sieciowego"
        SpeechRecognizer.ERROR_SERVER               -> "Błąd serwera rozpoznawania mowy"
        else                                        -> "Błąd rozpoznawania (kod $code)"
    }
}
