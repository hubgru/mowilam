package pl.rodzinnyinbox.llm

interface LlmClient {
    suspend fun parseText(rawText: String): String

    class ApiException(val code: Int, message: String) : Exception(message)
}
