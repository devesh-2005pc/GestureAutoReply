package com.gesturereply.ai.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gesturereply.ai.data.AppOperationalStatus
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.data.LaptopConnectionStatus
import com.gesturereply.ai.ui.components.GlassCard
import com.gesturereply.ai.ui.components.StatusPill
import com.gesturereply.ai.ui.theme.AmberWarning
import com.gesturereply.ai.ui.theme.CyanAccent
import com.gesturereply.ai.ui.theme.EmeraldActive
import com.gesturereply.ai.ui.theme.GlassBorderSubtle
import com.gesturereply.ai.ui.theme.ObsidianBg
import com.gesturereply.ai.ui.theme.RoseError
import com.gesturereply.ai.ui.theme.TextPrimary
import com.gesturereply.ai.ui.theme.TextSecondary
import com.gesturereply.ai.ui.theme.TextTertiary
import com.gesturereply.ai.utils.PermissionHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenGestureControl: () -> Unit,
    onOpenLaptopConnection: () -> Unit,
    onOpenActivity: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showNotificationAccessDialog by remember { mutableStateOf(false) }

    if (showNotificationAccessDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationAccessDialog = false },
            title = { Text("Enable Notification Access") },
            text = {
                Text(
                    "GestureReply AI needs Notification Access to detect incoming WhatsApp messages and submit your chosen reply via WhatsApp's notification action.\n\n" +
                        "Transparency note: Android's Notification Access grants system-wide notification visibility. GestureReply AI immediately ignores all apps except com.whatsapp, keeps previews in memory only, and never logs or uploads message text."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotificationAccessDialog = false
                        context.startActivity(
                            PermissionHelper.createNotificationListenerSettingsIntent()
                        )
                    }
                ) {
                    Text("Open Settings", color = CyanAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationAccessDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions(context)
    }

    DisposableEffect(lifecycleOwner) {
        viewModel.refreshPermissions(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val statusColor by animateColorAsState(
        targetValue = when (uiState.appStatus) {
            AppOperationalStatus.ACTIVE -> EmeraldActive
            AppOperationalStatus.READY -> CyanAccent
            AppOperationalStatus.SETUP_REQUIRED -> AmberWarning
            AppOperationalStatus.PAUSED -> TextSecondary
        },
        label = "statusColor"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Branding + App Status Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(CyanAccent, EmeraldActive)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Face,
                                contentDescription = null,
                                tint = ObsidianBg,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "GestureReply AI",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Hands-free WhatsApp assistant",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
                StatusPill(
                    label = uiState.appStatus.label,
                    color = statusColor
                )
            }
        }

        // 2. Hero Control Card (Status + Start/Stop CTA)
        item {
            GlassCard(
                accentBorderColor = statusColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "GESTURE SESSION",
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = uiState.appStatus.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (!uiState.cameraPermissionGranted &&
                                uiState.cameraMode == CameraMode.PHONE_FRONT
                            ) {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            } else if (!uiState.notificationAccessGranted) {
                                showNotificationAccessDialog = true
                            } else {
                                viewModel.toggleGestureControlSession()
                                if (!uiState.isGestureControlActive) {
                                    onOpenGestureControl()
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isGestureControlActive) RoseError else CyanAccent,
                            contentColor = if (uiState.isGestureControlActive) TextPrimary else ObsidianBg
                        )
                    ) {
                        Icon(
                            imageVector = if (uiState.isGestureControlActive) {
                                Icons.Rounded.Stop
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                uiState.isGestureControlActive -> "Stop Gesture Control"
                                !uiState.canStartGestureControl -> "Complete Setup First"
                                else -> "Start Gesture Control"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${uiState.replyCountConfigured} quick replies • ${uiState.activeNotificationCount} active chats",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = uiState.pipelineState.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmeraldActive
                    )
                }
            }
        }

        // 3. Input Source / Camera Mode Selector
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Input Source",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Choose how gestures are captured.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CameraModeOption(
                        mode = CameraMode.PHONE_FRONT,
                        icon = Icons.Rounded.CameraAlt,
                        selected = uiState.cameraMode == CameraMode.PHONE_FRONT,
                        onClick = { viewModel.selectCameraMode(CameraMode.PHONE_FRONT) },
                        modifier = Modifier.weight(1f)
                    )
                    CameraModeOption(
                        mode = CameraMode.LAPTOP_WEBCAM,
                        icon = Icons.Rounded.Computer,
                        selected = uiState.cameraMode == CameraMode.LAPTOP_WEBCAM,
                        onClick = { viewModel.selectCameraMode(CameraMode.LAPTOP_WEBCAM) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 4. Permissions & Connection Diagnostics
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Permissions & Connectivity",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))

                StatusActionRow(
                    icon = Icons.Rounded.CameraAlt,
                    title = "Camera Permission",
                    subtitle = if (uiState.cameraPermissionGranted) {
                        "Granted for active front-camera sessions"
                    } else {
                        "Required to recognize facial gestures"
                    },
                    isHealthy = uiState.cameraPermissionGranted,
                    actionLabel = if (uiState.cameraPermissionGranted) null else "Grant",
                    onAction = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                StatusActionRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Notification Access",
                    subtitle = if (uiState.notificationAccessGranted) {
                        "Listening for WhatsApp reply actions"
                    } else {
                        "Required to detect & reply to WhatsApp messages"
                    },
                    isHealthy = uiState.notificationAccessGranted,
                    actionLabel = if (uiState.notificationAccessGranted) null else "Enable",
                    onAction = {
                        showNotificationAccessDialog = true
                    }
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !uiState.postNotificationsGranted
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    StatusActionRow(
                        icon = Icons.Rounded.Shield,
                        title = "Foreground Status Notice",
                        subtitle = "Allows displaying active camera session indicator",
                        isHealthy = false,
                        actionLabel = "Allow",
                        onAction = {
                            notificationPermissionLauncher.launch(
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                StatusActionRow(
                    icon = Icons.Rounded.Computer,
                    title = "Laptop Controller",
                    subtitle = "Status: ${uiState.laptopConnectionStatus.label}",
                    isHealthy = uiState.laptopConnectionStatus == LaptopConnectionStatus.CONNECTED,
                    neutralWhenInactive = uiState.laptopConnectionStatus == LaptopConnectionStatus.DISCONNECTED,
                    actionLabel = "Configure",
                    onAction = onOpenLaptopConnection
                )
            }
        }

        // 5. Recent Activity Summary
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Recent Activity",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "View all",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenActivity)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (uiState.recentActivities.isEmpty()) {
                    Text(
                        text = "No gesture or notification events recorded yet. Private message content is never persisted here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.recentActivities.forEach { event ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(GlassBorderSubtle)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = event.type.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CyanAccent
                                    )
                                    Text(
                                        text = event.summary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary
                                    )
                                }
                                Text(
                                    text = timeFormat.format(Date(event.timestampMs)),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextTertiary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraModeOption(
    mode: CameraMode,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) CyanAccent.copy(alpha = 0.14f) else GlassBorderSubtle
    val tint = if (selected) CyanAccent else TextSecondary

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = mode.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) TextPrimary else TextSecondary
        )
        Text(
            text = mode.subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = TextTertiary
        )
    }
}

@Composable
private fun StatusActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isHealthy: Boolean,
    neutralWhenInactive: Boolean = false,
    actionLabel: String?,
    onAction: () -> Unit
) {
    val indicatorColor = when {
        isHealthy -> EmeraldActive
        neutralWhenInactive -> TextSecondary
        else -> AmberWarning
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(indicatorColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = indicatorColor,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
                Icon(
                    imageVector = if (isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = indicatorColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        if (actionLabel != null) {
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanAccent
                )
            }
        }
    }
}
