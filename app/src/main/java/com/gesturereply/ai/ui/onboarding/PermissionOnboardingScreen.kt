package com.gesturereply.ai.ui.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gesturereply.ai.ui.components.GlassCard
import com.gesturereply.ai.ui.components.StatusPill
import com.gesturereply.ai.ui.theme.AmberWarning
import com.gesturereply.ai.ui.theme.CyanAccent
import com.gesturereply.ai.ui.theme.EmeraldActive
import com.gesturereply.ai.ui.theme.ObsidianBg
import com.gesturereply.ai.ui.theme.TextPrimary
import com.gesturereply.ai.ui.theme.TextSecondary
import com.gesturereply.ai.utils.PermissionHelper

/**
 * Privacy-first onboarding screen explaining Camera and Notification Access clearly
 * without automatically prompting for permissions at app launch.
 */
@Composable
fun PermissionOnboardingScreen(
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var snapshot by remember { mutableStateOf(PermissionHelper.checkPermissions(context)) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        snapshot = PermissionHelper.checkPermissions(context)
    }

    DisposableEffect(lifecycleOwner) {
        snapshot = PermissionHelper.checkPermissions(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                snapshot = PermissionHelper.checkPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(CyanAccent, EmeraldActive))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = ObsidianBg,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column {
                    Text(
                        text = "Privacy & Permissions",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Understand what GestureReply AI uses before enabling",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            OnboardingPermissionCard(
                icon = Icons.Rounded.CameraAlt,
                title = "1. Camera Access",
                description = "Required for head movements and smile-to-confirm gestures.\n\n" +
                    "• Processed strictly on-device with MediaPipe.\n" +
                    "• Runs only when you explicitly start Gesture Control.\n" +
                    "• Camera frames and facial data are never saved or uploaded.",
                isGranted = snapshot.cameraGranted,
                buttonLabel = "Allow Camera",
                onAction = { cameraLauncher.launch(Manifest.permission.CAMERA) }
            )
        }

        item {
            OnboardingPermissionCard(
                icon = Icons.Rounded.NotificationsActive,
                title = "2. Notification Access",
                description = "Required to receive incoming WhatsApp notifications and submit replies via Android's reply action.\n\n" +
                    "• Transparency note: Android grants Notification Access visibility across system notifications, not per-app.\n" +
                    "• GestureReply AI immediately ignores all apps except com.whatsapp.\n" +
                    "• Message text stays in memory only while active and is never uploaded or written to history.",
                isGranted = snapshot.notificationAccessGranted,
                buttonLabel = "Open Notification Settings",
                onAction = {
                    context.startActivity(PermissionHelper.createNotificationListenerSettingsIntent())
                }
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "You stay in control",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "You can skip permission prompts now and grant them later when you activate gesture control or WhatsApp replies.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanAccent,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text(
                        text = if (snapshot.allCoreGranted) "Continue to GestureReply AI" else "Continue (Setup Later)",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingPermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    buttonLabel: String,
    onAction: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentBorderColor = if (isGranted) EmeraldActive else CyanAccent
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isGranted) EmeraldActive else CyanAccent
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            StatusPill(
                label = if (isGranted) "Granted" else "Optional until use",
                color = if (isGranted) EmeraldActive else AmberWarning
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        if (!isGranted) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(buttonLabel, color = CyanAccent)
            }
        }
    }
}
