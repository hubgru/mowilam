package pl.rodzinnyinbox.ingestion

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import pl.rodzinnyinbox.data.Task
import pl.rodzinnyinbox.data.TaskSource
import pl.rodzinnyinbox.data.TaskStatus
import pl.rodzinnyinbox.domain.TaskRepository
import pl.rodzinnyinbox.llm.LlmClient
import pl.rodzinnyinbox.llm.ParsedTask
import pl.rodzinnyinbox.llm.TaskParser
import java.io.IOException

class ProcessUnprocessedWorker(
    appContext: Context,
    params: WorkerParameters,
    private val llmClient: LlmClient,
    private val taskRepository: TaskRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val unprocessed = taskRepository.getUnprocessed()
        if (unprocessed.isEmpty()) return Result.success()

        var anyFailed = false
        for (pending in unprocessed) {
            val rawText = pending.rawSource ?: pending.title
            try {
                val llmJson = llmClient.parseText(rawText)
                val parsed = TaskParser.parse(llmJson, rawText)
                taskRepository.deleteById(pending.id)
                parsed.forEach { taskRepository.save(it.toTask(pending)) }
            } catch (_: IOException) {
                anyFailed = true
            } catch (e: LlmClient.ApiException) {
                if (e.code == 401) return Result.failure()
                anyFailed = true
            }
        }
        return if (anyFailed) Result.retry() else Result.success()
    }

    private fun ParsedTask.toTask(source: Task) = Task(
        title = title,
        details = details,
        categories = categories.ifEmpty { listOf("INNE") },
        priority = priority,
        rawSource = source.rawSource,
        dueAt = suggestedDueMs,
        source = source.source.ifBlank { TaskSource.TEKST.name },
        status = TaskStatus.OTWARTE.name,
    )
}
