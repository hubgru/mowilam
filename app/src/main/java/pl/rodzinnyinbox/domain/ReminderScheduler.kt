package pl.rodzinnyinbox.domain

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.*
import pl.rodzinnyinbox.data.ReminderLevel
import pl.rodzinnyinbox.data.Task
import pl.rodzinnyinbox.notifications.AlarmReceiver
import pl.rodzinnyinbox.notifications.ReminderWorker
import java.util.concurrent.TimeUnit

class ReminderScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val workManager get() = WorkManager.getInstance(context)

    fun schedule(task: Task) {
        val dueAt = task.dueAt ?: return
        if (dueAt <= System.currentTimeMillis()) return

        when (task.reminderLevelEnum()) {
            ReminderLevel.STANDARD -> scheduleStandard(task, dueAt)
            ReminderLevel.ALARM -> scheduleAlarm(task, dueAt)
            ReminderLevel.BRAK -> cancel(task.id)
        }
    }

    fun cancel(taskId: String) {
        cancelAlarm(taskId)
        cancelWorker(taskId)
    }

    fun rescheduleAll(tasks: List<Task>) {
        val now = System.currentTimeMillis()
        tasks.forEach { task ->
            val dueAt = task.dueAt ?: return@forEach
            if (dueAt > now) schedule(task)
        }
    }

    private fun scheduleStandard(task: Task, dueAt: Long) {
        val delay = dueAt - System.currentTimeMillis()
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(
                ReminderWorker.KEY_TASK_ID to task.id,
                ReminderWorker.KEY_TASK_TITLE to task.title,
            ))
            .addTag(workerTag(task.id))
            .build()
        workManager.enqueueUniqueWork(
            workerTag(task.id),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private fun scheduleAlarm(task: Task, dueAt: Long) {
        val intent = alarmIntent(task)
        val alarmInfo = AlarmManager.AlarmClockInfo(dueAt, intent)
        alarmManager.setAlarmClock(alarmInfo, intent)
    }

    private fun cancelAlarm(taskId: String) {
        val pi = alarmPendingIntent(taskId, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        pi?.let { alarmManager.cancel(it) }
    }

    private fun cancelWorker(taskId: String) {
        workManager.cancelAllWorkByTag(workerTag(taskId))
    }

    private fun alarmIntent(task: Task): PendingIntent = alarmPendingIntent(
        task.id,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        task.title,
    )!!

    private fun alarmPendingIntent(
        taskId: String,
        flags: Int,
        taskTitle: String? = null,
    ): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId)
            taskTitle?.let { putExtra(AlarmReceiver.EXTRA_TASK_TITLE, it) }
        }
        val requestCode = taskId.hashCode()
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    private fun workerTag(taskId: String) = "reminder_$taskId"
}
