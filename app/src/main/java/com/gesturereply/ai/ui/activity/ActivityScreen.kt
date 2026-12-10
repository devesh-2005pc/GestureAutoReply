package com.gesturereply.ai.ui.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gesturereply.ai.data.ActivityEvent
import com.gesturereply.ai.ui.components.GlassCard
import com.gesturereply.ai.ui.theme.CyanAccent
import com.gesturereply.ai.ui.theme.TextPrimary
import com.gesturereply.ai.ui.theme.TextSecondary
import com.gesturereply.ai.ui.theme.TextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ActivityScreen(
    activities: List<ActivityEvent>,
    onClearHistory: () -> Unit
) {
    val timeFormat = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Activity Log",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                if (activities.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text("Clear", color = CyanAccent)
                    }
                }
            }
        }

        if (activities.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No activity yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Notification detection events, submitted replies, and failures will appear here with timestamps. Private message bodies are never logged.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(activities, key = { it.id }) { event ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = event.type.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanAccent
                            )
                            Text(
                                text = timeFormat.format(Date(event.timestampMs)),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextTertiary
                            )
                        }
                        Text(
                            text = event.summary,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
    }
}
