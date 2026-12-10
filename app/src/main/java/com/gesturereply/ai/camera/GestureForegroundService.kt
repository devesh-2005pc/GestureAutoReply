package com.gesturereply.ai.camera

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.gesturereply.ai.GestureReplyApp
import com.gesturereply.ai.MainActivity
import com.gesturereply.ai.R
import com.gesturereply.ai.data.CameraMode

/**
 * Transparent foreground service active only during an explicit user-started gesture session.
 * Provides an obvious status notification and an immediate Stop action.
 */
class GestureForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            (application as? GestureReplyApp)?.repository?.setGestureControlActive(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val modeName = intent?.getStringExtra(EXTRA_CAMERA_MODE) ?: CameraMode.PHONE_FRONT.name
        val mode = runCatching { CameraMode.valueOf(modeName) }.getOrDefault(CameraMode.PHONE_FRONT)

        ensureNotificationChannel()
        val notification = buildSessionNotification(mode)

        val hasCameraPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (mode == CameraMode.PHONE_FRONT && hasCameraPerm) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (mode == CameraMode.PHONE_FRONT && hasCameraPerm) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            } else {
                0
            }
        } else {
            0
        }

        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        return START_NOT_STICKY
    }

    private fun buildSessionNotification(mode: CameraMode): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, GestureForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = when (mode) {
            CameraMode.PHONE_FRONT -> "Front-camera gesture detection is active"
            CameraMode.LAPTOP_WEBCAM -> "Laptop webcam gesture bridge is active"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("GestureReply AI Active")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Gesture Control Session",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shown while GestureReply AI gesture detection is actively running."
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "gesture_session_channel"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_STOP = "com.gesturereply.ai.action.STOP_SESSION"
        const val EXTRA_CAMERA_MODE = "extra_camera_mode"

        fun start(context: Context, mode: CameraMode) {
            val intent = Intent(context, GestureForegroundService::class.java).apply {
                putExtra(EXTRA_CAMERA_MODE, mode.name)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GestureForegroundService::class.java))
        }
    }
}
