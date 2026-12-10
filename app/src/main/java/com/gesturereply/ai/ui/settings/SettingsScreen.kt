package com.gesturereply.ai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.ui.components.GlassCard
import com.gesturereply.ai.ui.theme.CyanAccent
import com.gesturereply.ai.ui.theme.GlassBorderSubtle
import com.gesturereply.ai.ui.theme.ObsidianBg
import com.gesturereply.ai.ui.theme.RoseError
import com.gesturereply.ai.ui.theme.TextPrimary
import com.gesturereply.ai.ui.theme.TextSecondary
import com.gesturereply.ai.utils.PermissionHelper
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings

    var newReplyText by remember { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingText by remember { mutableStateOf("") }

    editingIndex?.let { idx ->
        AlertDialog(
            onDismissRequest = { editingIndex = null },
            title = { Text("Edit Predefined Reply") },
            text = {
                OutlinedTextField(
                    value = editingText,
                    onValueChange = { editingText = it },
                    singleLine = true,
                    label = { Text("Reply text") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.editReply(idx, editingText)
                        editingIndex = null
                    }
                ) {
                    Text("Save", color = CyanAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingIndex = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
        }

        // Camera Mode Selection
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Camera Input Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CameraMode.entries.forEach { mode ->
                        val selected = settings.cameraMode == mode
                        Text(
                            text = mode.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) ObsidianBg else TextPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) CyanAccent else GlassBorderSubtle)
                                .clickable { viewModel.setCameraMode(mode) }
                                .padding(vertical = 10.dp, horizontal = 12.dp)
                        )
                    }
                }
            }
        }

        // Predefined Replies CRUD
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
                    TextButton(onClick = { viewModel.resetRepliesToDefault() }) {
                        Text("Reset Defaults", color = CyanAccent)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.replies.forEachIndexed { index, reply ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(GlassBorderSubtle)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}. $reply",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    editingIndex = index
                                    editingText = reply
                                }
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = CyanAccent)
                            }
                            if (uiState.replies.size > 1) {
                                IconButton(onClick = { viewModel.deleteReply(index) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = RoseError)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newReplyText,
                        onValueChange = { newReplyText = it },
                        placeholder = { Text("Add quick reply...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newReplyText.isNotBlank()) {
                                viewModel.addReply(newReplyText)
                                newReplyText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanAccent,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add")
                    }
                }
            }
        }

        // Gesture Sensitivity & Timing Sliders
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Gesture Sensitivity & Timing",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))

                SettingSlider(
                    title = "Head Up/Down Angle Threshold",
                    valueLabel = "${settings.pitchThresholdDeg.roundToInt()}°",
                    value = settings.pitchThresholdDeg,
                    range = 8f..25f,
                    onValueChange = { viewModel.updateThresholds(pitchDeg = it) }
                )

                SettingSlider(
                    title = "Head Left Cancel Threshold",
                    valueLabel = "${settings.yawThresholdDeg.roundToInt()}°",
                    value = settings.yawThresholdDeg,
                    range = 10f..30f,
                    onValueChange = { viewModel.updateThresholds(yawDeg = it) }
                )

                SettingSlider(
                    title = "Smile Confidence Threshold",
                    valueLabel = "${(settings.smileThreshold * 100).roundToInt()}%",
                    value = settings.smileThreshold,
                    range = 0.35f..0.85f,
                    onValueChange = { viewModel.updateThresholds(smileThreshold = it) }
                )

                SettingSlider(
                    title = "Smile Hold Duration",
                    valueLabel = "${settings.confirmationHoldMs} ms",
                    value = settings.confirmationHoldMs.toFloat(),
                    range = 400f..2000f,
                    onValueChange = { viewModel.updateThresholds(confirmHoldMs = it.roundToInt().toLong()) }
                )

                SettingSlider(
                    title = "Pre-Send Cancellation Window",
                    valueLabel = "${settings.cancellationWindowMs} ms",
                    value = settings.cancellationWindowMs.toFloat(),
                    range = 0f..3000f,
                    onValueChange = { viewModel.updateThresholds(cancelWindowMs = it.roundToInt().toLong()) }
                )

                SettingSlider(
                    title = "Gesture Cooldown",
                    valueLabel = "${settings.gestureCooldownMs} ms",
                    value = settings.gestureCooldownMs.toFloat(),
                    range = 300f..1500f,
                    onValueChange = { viewModel.updateThresholds(cooldownMs = it.roundToInt().toLong()) }
                )
            }
        }

        // Privacy & System Permissions
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Privacy & Permissions",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "• All facial landmarks and blendshapes are processed strictly on-device.\n• Camera frames are never uploaded or saved.\n• Android Notification Access exposes system notifications to the listener, and GestureReply AI filters strictly for com.whatsapp and ignores all other apps.\n• Message previews remain in memory only and are never written to activity history.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Show Message Preview",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "Hide incoming text on screen when others are nearby",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = settings.showMessagePreviewOnScreen,
                        onCheckedChange = { viewModel.setShowMessagePreview(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CyanAccent)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                PermissionHelper.createNotificationListenerSettingsIntent()
                            )
                        }
                    ) {
                        Text("Notification Access", color = CyanAccent)
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                PermissionHelper.createAppSettingsIntent(context)
                            )
                        }
                    ) {
                        Text("App Permissions", color = CyanAccent)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { viewModel.reopenOnboarding() }) {
                    Text("Review Permission Guide", color = CyanAccent)
                }
            }
        }
    }
}

@Composable
private fun SettingSlider(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(text = valueLabel, style = MaterialTheme.typography.labelMedium, color = CyanAccent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = CyanAccent,
                activeTrackColor = CyanAccent
            )
        )
    }
}
