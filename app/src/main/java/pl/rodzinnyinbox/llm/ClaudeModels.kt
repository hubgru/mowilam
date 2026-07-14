package pl.rodzinnyinbox.llm

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── Żądanie ──────────────────────────────────────────────────────────────────

@Serializable
data class ClaudeRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int = 1024,
    val temperature: Double = 0.0,
    val system: String,
    val messages: List<ClaudeMessage>,
)

@Serializable
data class ClaudeMessage(
    val role: String,
    val content: String,
)

// ── Odpowiedź ─────────────────────────────────────────────────────────────────

@Serializable
data class ClaudeResponse(
    val content: List<ContentBlock>,
)

@Serializable
data class ContentBlock(
    val type: String,
    val text: String = "",
)

// ── Pośredni model parsera ────────────────────────────────────────────────────

/** Zadanie zwrócone przez LLM, przed walidacją i konwersją do Room entity. */
data class ParsedTask(
    val title: String,
    val details: String?,
    val categories: List<String>,
    val priority: String,
    val suggestedDueMs: Long?,
)

// ── Wewnętrzny model odpowiedzi LLM ──────────────────────────────────────────

@Serializable
internal data class LlmTaskList(
    val tasks: List<LlmTask> = emptyList(),
)

@Serializable
internal data class LlmTask(
    val title: String = "",
    val details: String? = null,
    val categories: List<String> = emptyList(),
    val category: String = "",          // legacy: jeśli LLM zwróci stary format
    val priority: String = "NORMALNE",
    @SerialName("suggestedDue") val suggestedDue: String? = null,
)
