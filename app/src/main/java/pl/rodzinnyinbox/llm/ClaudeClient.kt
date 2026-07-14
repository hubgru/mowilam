package pl.rodzinnyinbox.llm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import pl.rodzinnyinbox.data.ApiKeyStore
import java.util.concurrent.TimeUnit

class ClaudeClient(private val apiKeyStore: ApiKeyStore) : LlmClient {

    companion object {
        private const val ENDPOINT = "https://api.anthropic.com/v1/messages"
        private const val ANTHROPIC_VERSION = "2023-06-01"
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonCodec = Json { ignoreUnknownKeys = true }

    override suspend fun parseText(rawText: String): String =
        withContext(Dispatchers.IO) {
            val apiKey = apiKeyStore.loadApiKey()
                ?: throw LlmClient.ApiException(401, "Brak klucza API Anthropic — wpisz go w Ustawieniach")
            val model = apiKeyStore.model.first()

            val requestBody = jsonCodec.encodeToString(
                ClaudeRequest(
                    model = model,
                    system = buildSystemPrompt(),
                    messages = listOf(ClaudeMessage(role = "user", content = rawText)),
                )
            )

            val request = Request.Builder()
                .url(ENDPOINT)
                .addHeader("x-api-key", apiKey)
                .addHeader("anthropic-version", ANTHROPIC_VERSION)
                .addHeader("content-type", "application/json")
                .post(requestBody.toRequestBody("application/json".toMediaType()))
                .build()

            val response = http.newCall(request).execute()
            val body = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                throw LlmClient.ApiException(
                    response.code,
                    when (response.code) {
                        401 -> "Nieprawidłowy klucz API Anthropic — sprawdź ustawienia"
                        429 -> "Przekroczony limit zapytań Anthropic — poczekaj chwilę"
                        else -> "Błąd serwera Claude (${response.code})"
                    }
                )
            }

            val parsed = jsonCodec.decodeFromString<ClaudeResponse>(body)
            parsed.content.firstOrNull { it.type == "text" }?.text
                ?: throw LlmClient.ApiException(0, "Pusta odpowiedź od Claude")
        }
}
