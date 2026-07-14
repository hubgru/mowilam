package pl.rodzinnyinbox.ingestion

import android.content.Context
import androidx.work.*
import pl.rodzinnyinbox.data.Task
import pl.rodzinnyinbox.data.TaskSource
import pl.rodzinnyinbox.data.TaskStatus
import pl.rodzinnyinbox.domain.TaskRepository
import pl.rodzinnyinbox.llm.LlmClient
import pl.rodzinnyinbox.llm.ParsedTask
import pl.rodzinnyinbox.llm.TaskParser
import java.io.IOException

class IngestionPipeline(
    private val claudeClient: LlmClient,
    private val taskRepository: TaskRepository,
    private val context: Context,
) {
    sealed class Result {
        /** LLM zwrócił zadania — przekaż do ekranu potwierdzenia. */
        data class Parsed(val tasks: List<ParsedTask>, val rawSource: String) : Result()

        /** Brak sieci — zapisano jako NIEPRZETWORZONE, WorkManager spróbuje później. */
        object SavedOffline : Result()

        /** Błąd API (zły klucz, limit, itp.) */
        data class ApiError(val userMessage: String, val rawSource: String) : Result()
    }

    /** Główny punkt wejścia: tekst (po ewentualnym OCR) → Result. */
    suspend fun process(rawText: String, source: TaskSource): Result {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return Result.ApiError("Pusty tekst — brak zadań do przetworzenia.", "")

        return try {
            val llmJson = claudeClient.parseText(trimmed)
            val parsed = TaskParser.parse(llmJson, trimmed)
            Result.Parsed(parsed, trimmed)
        } catch (e: IOException) {
            // Brak sieci
            saveAsUnprocessed(trimmed, source)
            scheduleOfflineRetry()
            Result.SavedOffline
        } catch (e: LlmClient.ApiException) {
            if (e.code == 401) {
                Result.ApiError(e.message ?: "Błąd autoryzacji", trimmed)
            } else {
                // Inne błędy serwera — zapisz offline jako fallback
                saveAsUnprocessed(trimmed, source)
                scheduleOfflineRetry()
                Result.SavedOffline
            }
        }
    }

    private suspend fun saveAsUnprocessed(rawText: String, source: TaskSource) {
        val task = Task(
            title = rawText.trim().take(80).ifBlank { "Tekst do przetworzenia" },
            rawSource = rawText,
            source = source.name,
            status = TaskStatus.NIEPRZETWORZONE.name,
            categories = listOf("INNE"),
        )
        taskRepository.save(task)
    }

    private fun scheduleOfflineRetry() {
        val request = OneTimeWorkRequestBuilder<ProcessUnprocessedWorker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(
                "process_unprocessed",
                ExistingWorkPolicy.KEEP,
                request,
            )
    }
}
