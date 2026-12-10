package com.gesturereply.ai.utils

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class PermissionSnapshot(
    val cameraGranted: Boolean,
    val notificationAccessGranted: Boolean,
    val postNotificationsGranted: Boolean
) {
    val allCoreGranted: Boolean
        get() = cameraGranted && notificationAccessGranted
}

object PermissionHelper {

    fun checkPermissions(context: Context): PermissionSnapshot {
        val cameraGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        val postNotificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val notificationAccessGranted = NotificationManagerCompat
            .getEnabledListenerPackages(context)
            .contains(context.packageName)

        return PermissionSnapshot(
            cameraGranted = cameraGranted,
            notificationAccessGranted = notificationAccessGranted,
            postNotificationsGranted = postNotificationsGranted
        )
    }

    fun createNotificationListenerSettingsIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createAppSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
