package pl.rodzinnyinbox.llm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import pl.rodzinnyinbox.data.ApiKeyStore
import java.util.concurrent.TimeUnit

class DeepSeekClient(private val apiKeyStore: ApiKeyStore) : LlmClient {

    companion object {
        private const val ENDPOINT = "https://api.deepseek.com/v1/chat/completions"
        const val DEFAULT_MODEL = "deepseek-chat"
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonCodec = Json { ignoreUnknownKeys = true }

    override suspend fun parseText(rawText: String): String =
        withContext(Dispatchers.IO) {
            val apiKey = apiKeyStore.loadDeepSeekKey()
                ?: throw LlmClient.ApiException(401, "Brak klucza API DeepSeek — wpisz go w Ustawieniach")
            val model = apiKeyStore.deepSeekModel.first()

            val requestBody = jsonCodec.encodeToString(
                OaiRequest(
                    model = model,
                    messages = listOf(
                        OaiMessage(role = "system", content = buildSystemPrompt()),
                        OaiMessage(role = "user", content = rawText),
                    ),
                )
            )

            val request = Request.Builder()
                .url(ENDPOINT)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(requestBody.toRequestBody("application/json".toMediaType()))
                .build()

            val response = http.newCall(request).execute()
            val body = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                throw LlmClient.ApiException(
                    response.code,
                    when (response.code) {
                        401 -> "Nieprawidłowy klucz API DeepSeek — sprawdź ustawienia"
                        429 -> "Przekroczony limit zapytań DeepSeek — poczekaj chwilę"
                        else -> "Błąd serwera DeepSeek (${response.code})"
                    }
                )
            }

            val parsed = jsonCodec.decodeFromString<OaiResponse>(body)
            parsed.choices.firstOrNull()?.message?.content
                ?: throw LlmClient.ApiException(0, "Pusta odpowiedź od DeepSeek")
        }
}

// ── Modele OpenAI-compatible ──────────────────────────────────────────────────

@Serializable
private data class OaiRequest(
    val model: String,
    val messages: List<OaiMessage>,
    @SerialName("max_tokens") val maxTokens: Int = 1024,
    val temperature: Double = 0.0,
)

@Serializable
internal data class OaiMessage(val role: String, val content: String)

@Serializable
private data class OaiResponse(val choices: List<OaiChoice>)

@Serializable
private data class OaiChoice(val message: OaiMessage)
