package com.example.chronicles

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object ReminderManager {

    private const val PREFS_NAME = "chronicle_reminders_prefs"
    private const val KEY_REMINDERS = "active_reminders_json"

    fun scheduleReminder(context: Context, id: Int, title: String, message: String, hour: Int, minute: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val intent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            putExtra("reminder_id", id)
            putExtra("reminder_title", title)
            putExtra("reminder_message", message)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

            if (before(Calendar.getInstance())) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) && !alarmManager.canScheduleExactAlarms()) {
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pendingIntent,
            )
        } else {
            alarmManager.setRepeating(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pendingIntent,
            )
        }

        saveReminderToPrefs(context, id, title, message, hour, minute)
    }

    fun cancelReminder(context: Context, id: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderBroadcastReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }

        removeReminderFromPrefs(context, id)
    }

    fun rescheduleAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_REMINDERS, null) ?: return
        try {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.getInt("id")
                val title = obj.getString("title")
                val message = obj.getString("message")
                val hour = obj.getInt("hour")
                val minute = obj.getInt("minute")
                scheduleReminder(context, id, title, message, hour, minute)
            }
        } catch (_: Exception) {
            // Ignore parse errors
        }
    }

    private fun saveReminderToPrefs(context: Context, id: Int, title: String, message: String, hour: Int, minute: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_REMINDERS, "[]") ?: "[]"
        try {
            val array = JSONArray(jsonStr)
            val newArray = JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                if (obj.getInt("id") != id) {
                    newArray.put(obj)
                }
            }
            val obj = JSONObject().apply {
                put("id", id)
                put("title", title)
                put("message", message)
                put("hour", hour)
                put("minute", minute)
            }
            newArray.put(obj)
            prefs.edit { putString(KEY_REMINDERS, newArray.toString()) }
        } catch (_: Exception) {
            // Ignore parse errors
        }
    }

    private fun removeReminderFromPrefs(context: Context, id: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_REMINDERS, "[]") ?: "[]"
        try {
            val array = JSONArray(jsonStr)
            val newArray = JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                if (obj.getInt("id") != id) {
                    newArray.put(obj)
                }
            }
            prefs.edit { putString(KEY_REMINDERS, newArray.toString()) }
        } catch (_: Exception) {
            // Ignore parse errors
        }
    }
}
