package pl.rodzinnyinbox.llm

import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object TaskParser {

    private val VALID_CATEGORIES = setOf("ZAKUPY", "SPRZATANIE", "DOM", "DZIECKO", "MALZENSTWO", "INNE")
    private val VALID_PRIORITIES  = setOf("PILNE", "NORMALNE", "KIEDYS")
    private val ZONE = ZoneId.of("Europe/Warsaw")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(llmResponse: String, rawSource: String): List<ParsedTask> {
        val cleaned = stripJsonFences(llmResponse)
        return try {
            val taskList = json.decodeFromString<LlmTaskList>(cleaned)
            if (taskList.tasks.isEmpty()) {
                listOf(fallbackTask(rawSource))
            } else {
                taskList.tasks.map { it.toValidated() }
            }
        } catch (_: Exception) {
            listOf(fallbackTask(rawSource))
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun LlmTask.toValidated(): ParsedTask {
        // Obsługa zarówno nowego formatu (categories: [...]) jak i legacy (category: "...")
        val rawCats = when {
            categories.isNotEmpty() -> categories
            category.isNotBlank()   -> listOf(category)
            else                    -> listOf("INNE")
        }
        val validCats = rawCats
            .map { it.trim().uppercase() }
            .filter { it in VALID_CATEGORIES }
            .ifEmpty { listOf("INNE") }

        return ParsedTask(
            title = title.trim().take(200).ifBlank { "Zadanie" },
            details = details?.trim()?.ifBlank { null },
            categories = validCats,
            priority = if (priority in VALID_PRIORITIES) priority else "NORMALNE",
            suggestedDueMs = suggestedDue?.let { parseDue(it) },
        )
    }

    private fun fallbackTask(rawSource: String) = ParsedTask(
        title = rawSource.trim().take(80).ifBlank { "Tekst do przetworzenia" },
        details = null,
        categories = listOf("INNE"),
        priority = "NORMALNE",
        suggestedDueMs = null,
    )

    internal fun stripJsonFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        val lastFence = trimmed.lastIndexOf("```")
        return if (firstNewline in 1 until lastFence) {
            trimmed.substring(firstNewline + 1, lastFence).trim()
        } else trimmed
    }

    internal fun parseDue(due: String): Long? {
        return try {
            val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
            LocalDateTime.parse(due.trim(), fmt)
                .atZone(ZONE)
                .toInstant()
                .toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }
}
