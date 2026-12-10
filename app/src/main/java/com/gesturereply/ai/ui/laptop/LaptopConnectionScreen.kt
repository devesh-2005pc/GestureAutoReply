package com.gesturereply.ai.ui.laptop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

@Composable
fun LaptopConnectionScreen(
    viewModel: LaptopConnectionViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var portInput by remember(uiState.port) { mutableStateOf(uiState.port.toString()) }

    LaunchedEffect(Unit) {
        viewModel.refreshLocalIp()
    }

    val statusColor = when (uiState.status) {
        LaptopConnectionStatus.CONNECTED -> EmeraldActive
        LaptopConnectionStatus.LISTENING, LaptopConnectionStatus.CONNECTING -> CyanAccent
        LaptopConnectionStatus.ERROR -> RoseError
        LaptopConnectionStatus.DISCONNECTED -> TextSecondary
    }

    val isRunning = uiState.status != LaptopConnectionStatus.DISCONNECTED &&
        uiState.status != LaptopConnectionStatus.ERROR

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Laptop Controller",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                StatusPill(label = uiState.status.label, color = statusColor)
            }
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorderColor = statusColor
            ) {
                Text(
                    text = "Local Wi-Fi WebSocket Bridge",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Your laptop processes webcam gestures locally and sends only authenticated NEXT, PREVIOUS, CONFIRM, and CANCEL commands.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Phone Wi-Fi IP", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Text(
                            text = uiState.localIpAddress ?: "Connect phone to Wi-Fi",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (uiState.localIpAddress != null) CyanAccent else AmberWarning
                        )
                    }
                    IconButton(onClick = { viewModel.refreshLocalIp() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh IP", tint = CyanAccent)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Pairing Token", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Text(
                            text = uiState.authToken,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            color = EmeraldActive
                        )
                    }
                    OutlinedButton(onClick = { viewModel.regenerateToken() }) {
                        Text("New Token", color = CyanAccent)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { raw ->
                            portInput = raw.filter { it.isDigit() }.take(5)
                            portInput.toIntOrNull()?.let { viewModel.updatePort(it) }
                        },
                        label = { Text("Port (1024-65535)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        enabled = !isRunning,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!uiState.connectedClient.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Connected client: ${uiState.connectedClient}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmeraldActive
                    )
                }

                if (!uiState.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = uiState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RoseError
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { viewModel.toggleServer() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRunning) RoseError else CyanAccent,
                        contentColor = if (isRunning) TextPrimary else ObsidianBg
                    )
                ) {
                    Text(
                        text = if (isRunning) "Stop Listening" else "Start Listening",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        item {
            val ipText = uiState.localIpAddress ?: "<PHONE_WIFI_IP>"
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Pairing Instructions",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "1. Ensure your laptop and phone are on the same local Wi-Fi network.\n2. Tap Start Listening above.\n3. Run the Python controller from laptop-controller/:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "python main.py --ip $ipText --port ${uiState.port} --token ${uiState.authToken}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = CyanAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(GlassBorderSubtle)
                        .padding(12.dp)
                )
            }
        }
    }
}
