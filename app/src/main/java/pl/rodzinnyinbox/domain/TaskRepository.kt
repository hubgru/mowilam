package pl.rodzinnyinbox.domain

import kotlinx.coroutines.flow.Flow
import pl.rodzinnyinbox.data.Task
import pl.rodzinnyinbox.data.TaskDao

class TaskRepository(private val dao: TaskDao) {

    fun observeOpen(): Flow<List<Task>> = dao.observeOpen()
    fun observeDone(): Flow<List<Task>> = dao.observeDone()
    fun observeAll(): Flow<List<Task>> = dao.observeAll()

    suspend fun getById(id: String): Task? = dao.getById(id)

    suspend fun save(task: Task) = dao.upsert(task)

    suspend fun delete(task: Task) = dao.delete(task)

    suspend fun markDone(id: String) = dao.markDone(id)

    suspend fun markOpen(id: String) = dao.markOpen(id)

    suspend fun getActiveReminders(nowMs: Long): List<Task> = dao.getActiveReminders(nowMs)

    suspend fun getUnprocessed(): List<Task> = dao.getUnprocessed()

    suspend fun deleteById(id: String) = dao.deleteById(id)
}
