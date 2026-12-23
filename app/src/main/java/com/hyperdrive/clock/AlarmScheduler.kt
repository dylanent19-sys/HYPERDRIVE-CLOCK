package com.hyperdrive.clock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object AlarmScheduler {
    private const val PREFS = "hyperdrive_native_alarms"
    private const val KEY = "active_alarms"

    fun scheduleFromJson(context: Context, raw: String) {
        val item = JSONObject(raw)
        val id = item.optString("id")
        if (id.isBlank()) return
        if (!item.optBoolean("enabled", true)) {
            cancel(context, id)
            return
        }
        val parts = item.optString("time", "07:00").split(":")
        if (parts.size != 2) return
        val hour = parts[0].toIntOrNull() ?: return
        val minute = parts[1].toIntOrNull() ?: return
        val label = item.optString("label", "Hyperdrive alarm").ifBlank { "Hyperdrive alarm" }
        save(context, id, label, hour, minute)
        scheduleNextDaily(context, id, label, hour, minute)
    }

    fun scheduleNextDaily(context: Context, id: String, label: String, hour: Int, minute: Int) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("alarm_id", id)
            putExtra("alarm_label", label)
            putExtra("alarm_hour", hour)
            putExtra("alarm_minute", minute)
        }
        val pending = PendingIntent.getBroadcast(context, id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
            val showIntent = PendingIntent.getActivity(context, 4100, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(next.timeInMillis, showIntent), pending)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pending)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, next.timeInMillis, pending)
        }
    }

    fun cancel(context: Context, id: String) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, AlarmReceiver::class.java)
        val pending = PendingIntent.getBroadcast(context, id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarmManager.cancel(pending)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        val kept = JSONArray()
        for (i in 0 until old.length()) {
            val row = old.optJSONObject(i) ?: continue
            if (row.optString("id") != id) kept.put(row)
        }
        prefs.edit().putString(KEY, kept.toString()).apply()
    }

    private fun save(context: Context, id: String, label: String, hour: Int, minute: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        val kept = JSONArray()
        for (i in 0 until old.length()) {
            val row = old.optJSONObject(i) ?: continue
            if (row.optString("id") != id) kept.put(row)
        }
        kept.put(JSONObject().put("id", id).put("label", label).put("hour", hour).put("minute", minute))
        prefs.edit().putString(KEY, kept.toString()).apply()
    }

    fun restoreAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        for (i in 0 until saved.length()) {
            val row = saved.optJSONObject(i) ?: continue
            scheduleNextDaily(context, row.optString("id"), row.optString("label", "Hyperdrive alarm"),
                row.optInt("hour"), row.optInt("minute"))
        }
    }
}
