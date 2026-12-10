package com.gesturereply.ai.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.data.DefaultReplies
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import java.security.SecureRandom

private val Context.gestureReplyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gesturereply_preferences"
)

class SettingsDataStore(private val context: Context) {

    private val dataStore = context.gestureReplyDataStore

    val userSettings: Flow<UserSettings> = dataStore.data.map { prefs ->
        val modeName = prefs[KEY_CAMERA_MODE] ?: CameraMode.PHONE_FRONT.name
        val cameraMode = runCatching { CameraMode.valueOf(modeName) }
            .getOrDefault(CameraMode.PHONE_FRONT)

        UserSettings(
            cameraMode = cameraMode,
            confirmationHoldMs = prefs[KEY_CONFIRM_HOLD_MS] ?: 900L,
            cancellationWindowMs = prefs[KEY_CANCEL_WINDOW_MS] ?: 1500L,
            pitchThresholdDeg = prefs[KEY_PITCH_THRESHOLD] ?: 14f,
            yawThresholdDeg = prefs[KEY_YAW_THRESHOLD] ?: 18f,
            smileThreshold = prefs[KEY_SMILE_THRESHOLD] ?: 0.55f,
            gestureCooldownMs = prefs[KEY_COOLDOWN_MS] ?: 750L,
            laptopPort = prefs[KEY_LAPTOP_PORT] ?: 8765,
            laptopAuthToken = prefs[KEY_LAPTOP_TOKEN] ?: "",
            storeMessagePreviewInMemoryOnly = prefs[KEY_PRIVACY_MEMORY_ONLY] ?: true,
            showMessagePreviewOnScreen = prefs[KEY_SHOW_PREVIEW] ?: true,
            onboardingCompleted = prefs[KEY_ONBOARDING_DONE] ?: false
        )
    }

    val predefinedReplies: Flow<List<String>> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_REPLIES_JSON]
        if (raw.isNullOrBlank()) {
            DefaultReplies.initialList
        } else {
            parseRepliesJson(raw).ifEmpty { DefaultReplies.initialList }
        }
    }

    suspend fun saveCameraMode(mode: CameraMode) {
        dataStore.edit { it[KEY_CAMERA_MODE] = mode.name }
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        dataStore.edit { prefs ->
            val current = UserSettings(
                cameraMode = runCatching {
                    CameraMode.valueOf(prefs[KEY_CAMERA_MODE] ?: CameraMode.PHONE_FRONT.name)
                }.getOrDefault(CameraMode.PHONE_FRONT),
                confirmationHoldMs = prefs[KEY_CONFIRM_HOLD_MS] ?: 900L,
                cancellationWindowMs = prefs[KEY_CANCEL_WINDOW_MS] ?: 1500L,
                pitchThresholdDeg = prefs[KEY_PITCH_THRESHOLD] ?: 14f,
                yawThresholdDeg = prefs[KEY_YAW_THRESHOLD] ?: 18f,
                smileThreshold = prefs[KEY_SMILE_THRESHOLD] ?: 0.55f,
                gestureCooldownMs = prefs[KEY_COOLDOWN_MS] ?: 750L,
                laptopPort = prefs[KEY_LAPTOP_PORT] ?: 8765,
                laptopAuthToken = prefs[KEY_LAPTOP_TOKEN] ?: "",
                storeMessagePreviewInMemoryOnly = prefs[KEY_PRIVACY_MEMORY_ONLY] ?: true,
                showMessagePreviewOnScreen = prefs[KEY_SHOW_PREVIEW] ?: true,
                onboardingCompleted = prefs[KEY_ONBOARDING_DONE] ?: false
            )
            val updated = transform(current)
            prefs[KEY_CAMERA_MODE] = updated.cameraMode.name
            prefs[KEY_CONFIRM_HOLD_MS] = updated.confirmationHoldMs
            prefs[KEY_CANCEL_WINDOW_MS] = updated.cancellationWindowMs
            prefs[KEY_PITCH_THRESHOLD] = updated.pitchThresholdDeg
            prefs[KEY_YAW_THRESHOLD] = updated.yawThresholdDeg
            prefs[KEY_SMILE_THRESHOLD] = updated.smileThreshold
            prefs[KEY_COOLDOWN_MS] = updated.gestureCooldownMs
            prefs[KEY_LAPTOP_PORT] = updated.laptopPort
            prefs[KEY_LAPTOP_TOKEN] = updated.laptopAuthToken
            prefs[KEY_PRIVACY_MEMORY_ONLY] = updated.storeMessagePreviewInMemoryOnly
            prefs[KEY_SHOW_PREVIEW] = updated.showMessagePreviewOnScreen
            prefs[KEY_ONBOARDING_DONE] = updated.onboardingCompleted
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_DONE] = completed }
    }

    suspend fun savePredefinedReplies(replies: List<String>) {
        val cleaned = replies.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return
        val array = JSONArray()
        cleaned.forEach { array.put(it) }
        dataStore.edit { it[KEY_REPLIES_JSON] = array.toString() }
    }

    suspend fun regenerateLaptopToken(): String {
        val random = SecureRandom()
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val code = buildString {
            repeat(6) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
        val newToken = "GR-$code"
        dataStore.edit { it[KEY_LAPTOP_TOKEN] = newToken }
        return newToken
    }

    private fun parseRepliesJson(json: String): List<String> {
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        val KEY_CAMERA_MODE = stringPreferencesKey("camera_mode")
        val KEY_CONFIRM_HOLD_MS = longPreferencesKey("confirm_hold_ms")
        val KEY_CANCEL_WINDOW_MS = longPreferencesKey("cancel_window_ms")
        val KEY_PITCH_THRESHOLD = floatPreferencesKey("pitch_threshold_deg")
        val KEY_YAW_THRESHOLD = floatPreferencesKey("yaw_threshold_deg")
        val KEY_SMILE_THRESHOLD = floatPreferencesKey("smile_threshold")
        val KEY_COOLDOWN_MS = longPreferencesKey("gesture_cooldown_ms")
        val KEY_LAPTOP_PORT = intPreferencesKey("laptop_port")
        val KEY_LAPTOP_TOKEN = stringPreferencesKey("laptop_auth_token")
        val KEY_PRIVACY_MEMORY_ONLY = booleanPreferencesKey("privacy_memory_only")
        val KEY_SHOW_PREVIEW = booleanPreferencesKey("show_preview_on_screen")
        val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val KEY_REPLIES_JSON = stringPreferencesKey("predefined_replies_json")
    }
}
