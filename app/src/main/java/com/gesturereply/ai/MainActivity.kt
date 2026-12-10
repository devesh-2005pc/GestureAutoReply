package com.gesturereply.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gesturereply.ai.ui.navigation.GestureReplyNavHost
import com.gesturereply.ai.ui.theme.GestureReplyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as GestureReplyApp
        setContent {
            GestureReplyTheme {
                GestureReplyNavHost(coordinator = app.coordinator)
            }
        }
    }
}
