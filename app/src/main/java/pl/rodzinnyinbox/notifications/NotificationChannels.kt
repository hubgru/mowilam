package pl.rodzinnyinbox.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import pl.rodzinnyinbox.R

object NotificationChannels {

    const val CHANNEL_STANDARD = "channel_standard"
    const val CHANNEL_ALARM = "channel_alarm"

    fun createAll(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val standard = NotificationChannel(
            CHANNEL_STANDARD,
            context.getString(R.string.notification_channel_standard_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notification_channel_standard_desc)
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alarm = NotificationChannel(
            CHANNEL_ALARM,
            context.getString(R.string.notification_channel_alarm_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_alarm_desc)
            setSound(alarmSound, audioAttrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 200, 500)
        }

        nm.createNotificationChannel(standard)
        nm.createNotificationChannel(alarm)
    }
}
