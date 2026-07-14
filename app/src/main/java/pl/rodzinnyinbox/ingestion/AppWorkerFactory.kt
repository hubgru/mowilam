package pl.rodzinnyinbox.ingestion

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import pl.rodzinnyinbox.AppContainer

class AppWorkerFactory(private val container: AppContainer) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? {
        return when (workerClassName) {
            ProcessUnprocessedWorker::class.java.name ->
                ProcessUnprocessedWorker(appContext, workerParameters, container.llmRouter, container.taskRepository)
            else -> null
        }
    }
}
