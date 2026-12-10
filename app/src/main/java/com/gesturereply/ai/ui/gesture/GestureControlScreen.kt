package com.gesturereply.ai.ui.gesture

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gesturereply.ai.data.AppPipelineState
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.data.GestureCommand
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

@Composable
fun GestureControlScreen(
    viewModel: GestureControlViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startSession()
        }
    }

    LaunchedEffect(uiState.isSessionActive, uiState.cameraMode, previewViewRef) {
        val pv = previewViewRef
        if (uiState.isSessionActive && uiState.cameraMode == CameraMode.PHONE_FRONT && pv != null) {
            viewModel.bindCameraIfActive(lifecycleOwner, pv)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val pv = previewViewRef
                    if (uiState.isSessionActive &&
                        uiState.cameraMode == CameraMode.PHONE_FRONT &&
                        pv != null
                    ) {
                        viewModel.bindCameraIfActive(lifecycleOwner, pv)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.releaseCameraForPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.releaseCameraForPause()
        }
    }

    val pipelineColor = when (uiState.pipelineState) {
        AppPipelineState.REPLY_SUBMITTED, AppPipelineState.FACE_DETECTED -> EmeraldActive
        AppPipelineState.WAITING_FOR_CONFIRMATION, AppPipelineState.REPLY_UNAVAILABLE -> AmberWarning
        AppPipelineState.REPLY_FAILED -> RoseError
        else -> CyanAccent
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Pipeline Badge
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Gesture Control",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = uiState.cameraMode.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                StatusPill(
                    label = uiState.pipelineState.label,
                    color = pipelineColor
                )
            }
        }

        // Camera Preview OR Laptop Input Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorderColor = if (uiState.detectionState.faceDetected) EmeraldActive else null
            ) {
                if (uiState.cameraMode == CameraMode.PHONE_FRONT) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.isSessionActive) {
                            AndroidView(
                                factory = { ctx ->
                                    PreviewView(ctx).apply {
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                    }.also { previewViewRef = it }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Face,
                                    contentDescription = null,
                                    tint = TextTertiary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "Camera Inactive — Tap Start to enable front camera",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }

                        // Overlay status badges when running
                        if (uiState.isSessionActive) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusPill(
                                    label = if (uiState.detectionState.faceDetected) {
                                        if (uiState.detectionState.isCalibrated) "Face Locked" else "Calibrating..."
                                    } else {
                                        "No Face"
                                    },
                                    color = if (uiState.detectionState.faceDetected) EmeraldActive else AmberWarning
                                )
                                uiState.detectionState.activeGesture?.let { gesture ->
                                    StatusPill(
                                        label = gesture.label,
                                        color = CyanAccent
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.detectionState.lowLightWarning && uiState.isSessionActive) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = AmberWarning,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Low lighting detected. Move to brighter light for steady tracking.",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberWarning
                            )
                        }
                    }

                    val err = uiState.cameraError ?: uiState.detectionState.errorMessage
                    if (!err.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = RoseError
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Computer,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "Laptop Webcam Mode",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "WebSocket status: ${uiState.laptopStatus.label}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }

                // Smile hold progress bar
                if (uiState.detectionState.confirmHoldProgress > 0f) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Hold smile to confirm...",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldActive
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { uiState.detectionState.confirmHoldProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = EmeraldActive,
                        trackColor = GlassBorderSubtle
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (uiState.isSessionActive) {
                                viewModel.stopSession()
                            } else if (uiState.cameraMode == CameraMode.PHONE_FRONT &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                viewModel.startSession()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isSessionActive) RoseError else CyanAccent,
                            contentColor = if (uiState.isSessionActive) TextPrimary else ObsidianBg
                        )
                    ) {
                        Icon(
                            imageVector = if (uiState.isSessionActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isSessionActive) "Stop" else "Start",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (uiState.cameraMode == CameraMode.PHONE_FRONT && uiState.isSessionActive) {
                        OutlinedButton(
                            onClick = { viewModel.recalibrateNeutralPose() },
                            modifier = Modifier.height(46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = null,
                                tint = CyanAccent
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Recalibrate", color = CyanAccent)
                        }
                    }
                }
            }
        }

        // Confirmation Cancellation Window Banner
        if (uiState.replyState.isAwaitingConfirmWindow) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorderColor = AmberWarning
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sending \"${uiState.replyState.pendingReplyText.orEmpty()}\"",
                                style = MaterialTheme.typography.titleMedium,
                                color = AmberWarning
                            )
                            Text(
                                text = "Submitting in ${"%.1f".format(uiState.replyState.cancellationRemainingMs / 1000f)}s — move head left to cancel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                        OutlinedButton(onClick = { viewModel.cancelPendingReply() }) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = RoseError)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel", color = RoseError)
                        }
                    }
                }
            }
        }

        // Feedback Banner (Submitted / Unavailable / Error)
        uiState.feedbackMessage?.let { note ->
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorderColor = pipelineColor
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (uiState.pipelineState == AppPipelineState.REPLY_FAILED ||
                                uiState.pipelineState == AppPipelineState.REPLY_UNAVAILABLE
                            ) {
                                Icons.Rounded.WarningAmber
                            } else {
                                Icons.Rounded.CheckCircle
                            },
                            contentDescription = null,
                            tint = pipelineColor
                        )
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // Active WhatsApp Notification Card
        item {
            val activeNotif = uiState.activeNotification
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorderColor = if (activeNotif?.isReplySupported == true) EmeraldActive else null
            ) {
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
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = null,
                            tint = CyanAccent
                        )
                        Text(
                            text = "WhatsApp Notification",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    if (activeNotif != null) {
                        StatusPill(
                            label = if (activeNotif.isReplySupported) "Reply Ready" else activeNotif.availability.label,
                            color = if (activeNotif.isReplySupported) EmeraldActive else AmberWarning
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (activeNotif == null) {
                    Text(
                        text = "Waiting for an incoming WhatsApp notification with a reply action.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    Text(
                        text = activeNotif.senderDisplay + if (activeNotif.isGroupChat) " (Group)" else "",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    if (uiState.showMessagePreview && !activeNotif.messagePreview.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = activeNotif.messagePreview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (!uiState.showMessagePreview) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Message preview hidden (Privacy Mode enabled)",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextTertiary
                        )
                    }
                    if (!activeNotif.isReplySupported) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "This notification has no usable RemoteInput reply action. Please reply manually in WhatsApp.",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberWarning
                        )
                    }

                    if (uiState.activeNotifications.size > 1) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(uiState.activeNotifications, key = { it.notificationKey }) { item ->
                                val selected = item.notificationKey == activeNotif.notificationKey
                                Text(
                                    text = item.senderDisplay,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) ObsidianBg else TextPrimary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) CyanAccent else GlassBorderSubtle)
                                        .clickable { viewModel.selectNotification(item.notificationKey) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Predefined Reply Carousel / Selection Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Predefined Replies",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Prev",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.selectPreviousReply() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "Next",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.selectNextReply() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.replyState.replies.forEachIndexed { idx, reply ->
                        val isSelected = idx == uiState.replyState.selectedIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) CyanAccent.copy(alpha = 0.16f) else GlassBorderSubtle
                                )
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            1.dp,
                                            CyanAccent.copy(alpha = 0.55f),
                                            RoundedCornerShape(12.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = reply,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) TextPrimary else TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Text(
                                    text = "SELECTED",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanAccent
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compact Gesture Guide
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Gesture Guide",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GestureCommand.entries.forEach { cmd ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = cmd.gestureHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = cmd.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanAccent
                            )
                        }
                    }
                }
            }
        }
    }
}
