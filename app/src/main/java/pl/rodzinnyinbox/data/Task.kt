package pl.rodzinnyinbox.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val details: String? = null,
    val categories: List<String> = listOf(Category.INNE.name),
    val priority: String = Priority.NORMALNE.name,
    val source: String = TaskSource.RECZNE.name,
    val rawSource: String? = null,
    val dueAt: Long? = null,
    val reminderLevel: String = ReminderLevel.BRAK.name,
    val status: String = TaskStatus.OTWARTE.name,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val attachmentPaths: String = "",
) {
    fun priorityEnum(): Priority = Priority.fromString(priority)
    fun reminderLevelEnum(): ReminderLevel = ReminderLevel.fromString(reminderLevel)
    fun statusEnum(): TaskStatus = TaskStatus.fromString(status)
    fun attachmentList(): List<String> = attachmentPaths.split(",").filter { it.isNotBlank() }
}
