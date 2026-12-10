package com.gesturereply.ai

import android.app.Application
import com.gesturereply.ai.camera.CameraXSessionController
import com.gesturereply.ai.data.GestureCoordinator
import com.gesturereply.ai.data.GestureReplyRepository
import com.gesturereply.ai.gestures.MediaPipeGestureEngine
import com.gesturereply.ai.laptop.LaptopWebSocketServer
import com.gesturereply.ai.notifications.WhatsAppNotificationStore
import com.gesturereply.ai.notifications.WhatsAppReplyDispatcher
import com.gesturereply.ai.settings.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class GestureReplyApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var repository: GestureReplyRepository
        private set

    lateinit var settingsDataStore: SettingsDataStore
        private set

    lateinit var notificationStore: WhatsAppNotificationStore
        private set

    lateinit var coordinator: GestureCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        repository = GestureReplyRepository()
        settingsDataStore = SettingsDataStore(this)
        notificationStore = WhatsAppNotificationStore()

        val gestureEngine = MediaPipeGestureEngine(this)
        val cameraController = CameraXSessionController(this, gestureEngine)
        val replyDispatcher = WhatsAppReplyDispatcher(this, notificationStore)
        val laptopServer = LaptopWebSocketServer()

        coordinator = GestureCoordinator(
            appContext = this,
            scope = appScope,
            repository = repository,
            settingsDataStore = settingsDataStore,
            notificationStore = notificationStore,
            replyDispatcher = replyDispatcher,
            gestureEngine = gestureEngine,
            cameraController = cameraController,
            laptopServer = laptopServer
        )
    }
}
