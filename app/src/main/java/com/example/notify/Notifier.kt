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
    private const val QUIET = "quiet_v1"

    private fun prefs(context: Context) = context.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE)
    /** Sound of every notification except private messages. */
    fun soundOn(context: Context) = prefs(context).getBoolean("notif", true)
    fun setSoundOn(context: Context, on: Boolean) { prefs(context).edit().putBoolean("notif", on).apply() }
    /** Sound of new private messages. */
    fun messageSoundOn(context: Context) = prefs(context).getBoolean("msg", true)
    fun setMessageSoundOn(context: Context, on: Boolean) { prefs(context).edit().putBoolean("msg", on).apply() }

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
            val quiet = NotificationChannel(QUIET, "Silent notifications", NotificationManager.IMPORTANCE_DEFAULT)
            quiet.setSound(null, null)
            manager.createNotificationChannel(quiet)
        }
    }

    /** The phone's notification sound, for a tag or a message while the app is open. */
    fun beep(context: Context) {
        if (!soundOn(context)) return
        runCatching {
            val player = android.media.MediaPlayer.create(context, com.rabbta.chatapp.v1.R.raw.soft_chime)
            player?.setOnCompletionListener { it.release() }
            player?.setVolume(0.6f, 0.6f)
            player?.start()
        }
    }

    fun show(context: Context, id: Int, title: String, text: String, message: Boolean = false) {
        createChannel(context)
        val sound = if (message) messageSoundOn(context) else soundOn(context)
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, if (sound) SOFT else QUIET)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .apply {
                if (sound) {
                    setDefaults(NotificationCompat.DEFAULT_VIBRATE)
                    setSound(android.net.Uri.parse("android.resource://${context.packageName}/${com.rabbta.chatapp.v1.R.raw.soft_chime}"))
                } else setSilent(true)
            }
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Fails quietly when the user has not allowed notifications.
        runCatching { context.getSystemService(NotificationManager::class.java).notify(id, notification) }
    }
}
