package pl.rodzinnyinbox.llm

import kotlinx.coroutines.flow.first
import pl.rodzinnyinbox.data.ApiKeyStore
import pl.rodzinnyinbox.data.LlmProvider

class LlmRouter(
    private val apiKeyStore: ApiKeyStore,
    private val claudeClient: ClaudeClient,
    private val deepSeekClient: DeepSeekClient,
) : LlmClient {
    override suspend fun parseText(rawText: String): String =
        when (apiKeyStore.activeProvider.first()) {
            LlmProvider.ANTHROPIC -> claudeClient.parseText(rawText)
            LlmProvider.DEEPSEEK  -> deepSeekClient.parseText(rawText)
        }
}
