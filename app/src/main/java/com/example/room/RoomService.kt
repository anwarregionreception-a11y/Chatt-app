package com.example.room

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity

/**
 * Runs while the user is in a group room, so Android does not stop the connection when the app
 * is minimised. It shows a quiet notification with a button to leave the room.
 */
class RoomService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_LEAVE) {
            StageRoom.leave(this)
            stopSelf()
            return START_NOT_STICKY
        }
        val room = StageRoom.current.value
        if (room == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching { startForeground(NOTIFICATION_ID, notification(room.groupName)) }
        if (wakeLock == null) {
            val power = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "millionaire:room").apply {
                setReferenceCounted(false)
            }
        }
        wakeLock?.acquire(MAX_AWAKE_MS)
        return START_NOT_STICKY
    }

    /** The user swiped the app away: that closes the ID in the room. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        StageRoom.leave(this)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    /**
     * Android 15+ limits a dataSync foreground service to about 6 hours a day. When the system
     * says time is up the service must stop right away (otherwise the app is stopped with an error).
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        StageRoom.leave(this)
        stopSelf()
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    private fun notification(groupName: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, "Online in a group", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val open = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val leave = PendingIntent.getService(
            this,
            2,
            Intent(this, RoomService::class.java).setAction(ACTION_LEAVE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("You are online in $groupName")
            .setContentText("Tap \"Leave\" to leave the group.")
            .setContentIntent(open)
            .addAction(0, "Leave", leave)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL = "room"
        private const val NOTIFICATION_ID = 77
        private const val ACTION_LEAVE = "com.example.room.LEAVE"
        private const val MAX_AWAKE_MS = 8L * 60L * 60L * 1000L
    }
}
