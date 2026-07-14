package pl.rodzinnyinbox.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {

    @Query("""
        SELECT * FROM tasks
        WHERE status IN ('OTWARTE', 'NIEPRZETWORZONE')
        ORDER BY
            CASE status WHEN 'NIEPRZETWORZONE' THEN 0 ELSE 1 END ASC,
            categories ASC,
            CASE priority WHEN 'PILNE' THEN 0 WHEN 'NORMALNE' THEN 1 ELSE 2 END ASC,
            createdAt DESC
    """)
    fun observeOpen(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE status = 'ZROBIONE' ORDER BY completedAt DESC")
    fun observeDone(): Flow<List<Task>>

    @Query("""
        SELECT * FROM tasks ORDER BY
            CASE status WHEN 'NIEPRZETWORZONE' THEN 0 ELSE 1 END ASC,
            categories ASC,
            CASE priority WHEN 'PILNE' THEN 0 WHEN 'NORMALNE' THEN 1 ELSE 2 END ASC,
            createdAt DESC
    """)
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE status = 'NIEPRZETWORZONE' ORDER BY createdAt ASC")
    suspend fun getUnprocessed(): List<Task>

    @Query("SELECT * FROM tasks WHERE reminderLevel != 'BRAK' AND status = 'OTWARTE' AND dueAt IS NOT NULL AND dueAt > :nowMs")
    suspend fun getActiveReminders(nowMs: Long): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: String): Task?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: Task)

    @Update
    suspend fun update(task: Task)

    @Delete
    suspend fun delete(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE tasks SET status = 'ZROBIONE', completedAt = :ts WHERE id = :id")
    suspend fun markDone(id: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE tasks SET status = 'OTWARTE', completedAt = NULL WHERE id = :id")
    suspend fun markOpen(id: String)
}
