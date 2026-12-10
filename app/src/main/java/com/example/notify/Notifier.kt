package com.example.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity

/** Heads-up notifications for messages from the Owner. */
object Notifier {
    // The same id is the default channel for Firebase console messages (see the manifest).
    private const val CHANNEL = "announcements"
    // The soft two-note chime used for every notification of the app
    private const val SOFT = "soft_chime_v1"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, "Owner messages", NotificationManager.IMPORTANCE_HIGH)
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
            val soft = NotificationChannel(SOFT, "Notifications", NotificationManager.IMPORTANCE_HIGH)
            soft.setSound(
                android.net.Uri.parse("android.resource://${context.packageName}/${com.rabbta.chatapp.v1.R.raw.soft_chime}"),
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            manager.createNotificationChannel(soft)
        }
    }

    /** The phone's notification sound, for a tag or a message while the app is open. */
    fun beep(context: Context) {
        runCatching {
            val player = android.media.MediaPlayer.create(context, com.rabbta.chatapp.v1.R.raw.soft_chime)
            player?.setOnCompletionListener { it.release() }
            player?.setVolume(0.6f, 0.6f)
            player?.start()
        }
    }

    fun show(context: Context, id: Int, title: String, text: String) {
        createChannel(context)
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, SOFT)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            .setSound(android.net.Uri.parse("android.resource://${context.packageName}/${com.rabbta.chatapp.v1.R.raw.soft_chime}"))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Fails quietly when the user has not allowed notifications.
        runCatching { context.getSystemService(NotificationManager::class.java).notify(id, notification) }
    }
}
