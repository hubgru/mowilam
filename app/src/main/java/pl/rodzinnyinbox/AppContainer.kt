package pl.rodzinnyinbox

import android.content.Context
import androidx.room.Room
import pl.rodzinnyinbox.data.ApiKeyStore
import pl.rodzinnyinbox.data.AppDatabase
import pl.rodzinnyinbox.data.MIGRATION_1_2
import pl.rodzinnyinbox.data.MIGRATION_2_3
import pl.rodzinnyinbox.data.MIGRATION_3_4
import pl.rodzinnyinbox.data.appDataStore
import pl.rodzinnyinbox.domain.CategoryRepository
import pl.rodzinnyinbox.domain.ReminderScheduler
import pl.rodzinnyinbox.domain.TaskRepository
import pl.rodzinnyinbox.ingestion.IngestionPipeline
import pl.rodzinnyinbox.ingestion.OcrProcessor
import pl.rodzinnyinbox.llm.ClaudeClient
import pl.rodzinnyinbox.llm.DeepSeekClient
import pl.rodzinnyinbox.llm.LlmRouter

class AppContainer(context: Context) {

    val database: AppDatabase = Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        "rodzinny_inbox.db",
    )
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
        .build()

    val taskRepository = TaskRepository(database.taskDao())
    val categoryRepository = CategoryRepository(database.categoryDao())
    val reminderScheduler = ReminderScheduler(context.applicationContext)

    val apiKeyStore = ApiKeyStore(context.applicationContext.appDataStore)
    val claudeClient = ClaudeClient(apiKeyStore)
    val deepSeekClient = DeepSeekClient(apiKeyStore)
    val llmRouter = LlmRouter(apiKeyStore, claudeClient, deepSeekClient)

    val ocrProcessor = OcrProcessor(context.applicationContext)
    val ingestionPipeline = IngestionPipeline(llmRouter, taskRepository, context.applicationContext)
}
