package pl.rodzinnyinbox.notifications

import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.*
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import pl.rodzinnyinbox.App
import pl.rodzinnyinbox.R
import pl.rodzinnyinbox.ui.theme.RodzinnyInboxTheme
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmActivity : ComponentActivity() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var taskId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Wybudź ekran
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        taskId = intent.getStringExtra(AlarmReceiver.EXTRA_TASK_ID)
        val taskTitle = intent.getStringExtra(AlarmReceiver.EXTRA_TASK_TITLE)
            ?: getString(R.string.alarm_screen_title)

        startAlarmSound()
        startVibration()

        setContent {
            RodzinnyInboxTheme {
                AlarmScreen(
                    taskTitle = taskTitle,
                    onDone = { handleDone() },
                    onSnooze = { minutes -> handleSnooze(minutes) },
                )
            }
        }
    }

    private fun startAlarmSound() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(applicationContext, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) { /* fallback: brak dźwięku */ }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
        val pattern = longArrayOf(0, 600, 300, 600)
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
    }

    private fun stopAlarm() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
        vibrator?.cancel()
        taskId?.let { id ->
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(id.hashCode() + 1)
        }
    }

    private fun handleDone() {
        stopAlarm()
        taskId?.let { id ->
            CoroutineScope(Dispatchers.IO).launch {
                (applicationContext as App).container.taskRepository.markDone(id)
            }
        }
        finish()
    }

    private fun handleSnooze(minutes: Int) {
        stopAlarm()
        taskId?.let { id ->
            CoroutineScope(Dispatchers.IO).launch {
                val app = applicationContext as App
                val task = app.container.taskRepository.getById(id) ?: return@launch
                val snoozeMs = if (minutes == -1) {
                    // Jutro 9:00
                    val tomorrow9 = ZonedDateTime.now(ZoneId.of("Europe/Warsaw"))
                        .plusDays(1)
                        .with(LocalTime.of(9, 0))
                    tomorrow9.toInstant().toEpochMilli()
                } else {
                    System.currentTimeMillis() + minutes * 60_000L
                }
                val snoozed = task.copy(dueAt = snoozeMs)
                app.container.taskRepository.save(snoozed)
                app.container.reminderScheduler.schedule(snoozed)
            }
        }
        finish()
    }

    override fun onDestroy() {
        stopAlarm()
        super.onDestroy()
    }
}

@Composable
private fun AlarmScreen(
    taskTitle: String,
    onDone: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    var showSnoozeMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.errorContainer),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Text(
                text = stringResource(R.string.alarm_screen_title),
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = taskTitle,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2E7D32),
                ),
            ) {
                Text(
                    stringResource(R.string.alarm_btn_done),
                    fontSize = 18.sp,
                    color = Color.White,
                )
            }

            OutlinedButton(
                onClick = { showSnoozeMenu = true },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Text(stringResource(R.string.alarm_btn_snooze), fontSize = 16.sp)
            }

            if (showSnoozeMenu) {
                SnoozeMenu(
                    onSelect = { minutes ->
                        showSnoozeMenu = false
                        onSnooze(minutes)
                    },
                    onDismiss = { showSnoozeMenu = false },
                )
            }
        }
    }
}

@Composable
private fun SnoozeMenu(
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.alarm_btn_snooze)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onSelect(30) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.alarm_snooze_30min))
                }
                TextButton(onClick = { onSelect(120) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.alarm_snooze_2h))
                }
                TextButton(onClick = { onSelect(-1) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.alarm_snooze_tomorrow))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) }
        },
    )
}
