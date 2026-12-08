package com.example.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** A notification that arrives at a set time even when the app is closed (spin ready, ...). */
object Reminders {
    private const val SPIN = 7001

    fun scheduleSpin(context: Context, at: Long) {
        schedule(context, SPIN, at, "Spin ready! 🎡", "Your free spin is ready. Come and spin the wheel.")
    }

    fun cancelSpin(context: Context) = cancel(context, SPIN)

    private fun intent(context: Context, id: Int, title: String, text: String) =
        PendingIntent.getBroadcast(
            context, id,
            Intent(context, ReminderReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("text", text),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun schedule(context: Context, id: Int, at: Long, title: String, text: String) {
        if (at <= System.currentTimeMillis()) return
        runCatching {
            context.getSystemService(AlarmManager::class.java)
                .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context, id, title, text))
        }
    }

    private fun cancel(context: Context, id: Int) {
        runCatching { context.getSystemService(AlarmManager::class.java).cancel(intent(context, id, "", "")) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notifier.show(
            context, intent.getIntExtra("id", 1),
            intent.getStringExtra("title").orEmpty(), intent.getStringExtra("text").orEmpty()
        )
    }
}
