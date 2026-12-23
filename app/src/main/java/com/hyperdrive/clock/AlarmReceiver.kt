package com.hyperdrive.clock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("alarm_id") ?: return
        val label = intent.getStringExtra("alarm_label") ?: "Hyperdrive alarm"
        val hour = intent.getIntExtra("alarm_hour", 7)
        val minute = intent.getIntExtra("alarm_minute", 0)
        val manager = context.getSystemService(NotificationManager::class.java)
        val channelId = "hyperdrive_alarm_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.getNotificationChannel(channelId) == null) {
            val channel = NotificationChannel(channelId, "Hyperdrive alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Daily HYPERDRIVE CLOCK alarms"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 120, 250, 120, 500)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            }
            manager.createNotificationChannel(channel)
        }
        val openApp = PendingIntent.getActivity(context, 4200, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(context, channelId) else Notification.Builder(context)
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("HYPERDRIVE ALARM")
            .setContentText(label)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        manager.notify(id.hashCode(), notification)
        val vibrator = if (Build.VERSION.SDK_INT >= 31)
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)
        if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250, 120, 500), -1))
        else legacyVibrate(vibrator)
        AlarmScheduler.scheduleNextDaily(context, id, label, hour, minute)
    }

    @Suppress("DEPRECATION")
    private fun legacyVibrate(vibrator: Vibrator?) {
        vibrator?.vibrate(longArrayOf(0, 250, 120, 250, 120, 500), -1)
    }
}
