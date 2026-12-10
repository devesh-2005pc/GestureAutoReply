package com.gesturereply.ai.data

enum class CameraMode(val displayName: String, val subtitle: String) {
    PHONE_FRONT("Phone Front Camera", "On-device CameraX + MediaPipe"),
    LAPTOP_WEBCAM("Laptop Webcam", "Local Wi-Fi WebSocket stream")
}

enum class AppOperationalStatus(val label: String, val description: String) {
    SETUP_REQUIRED("Setup Required", "Grant required permissions to enable hands-free replies"),
    READY("Ready", "Permissions verified. Tap Start Gesture Control when ready"),
    ACTIVE("Active", "Gesture recognition session is running"),
    PAUSED("Paused", "Gesture recognition is paused")
}

enum class AppPipelineState(val label: String) {
    CAMERA_INACTIVE("Camera Inactive"),
    CAMERA_ACTIVE("Camera Active"),
    FACE_DETECTED("Face Detected"),
    WAITING_FOR_NOTIFICATION("Waiting for WhatsApp Message"),
    NOTIFICATION_RECEIVED("Notification Received"),
    REPLY_AVAILABLE("Reply Action Available"),
    REPLY_UNAVAILABLE("Reply Action Unavailable"),
    REPLY_SELECTED("Reply Selected"),
    WAITING_FOR_CONFIRMATION("Confirming — Look Left to Cancel"),
    REPLY_SUBMITTED("Reply Submitted via Notification"),
    REPLY_FAILED("Reply Submission Failed")
}

enum class LaptopConnectionStatus(val label: String) {
    DISCONNECTED("Disconnected"),
    LISTENING("Waiting for Laptop"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    ERROR("Connection Error")
}

enum class ActivityEventType(val label: String) {
    NOTIFICATION_DETECTED("Notification Detected"),
    REPLY_SENT("Reply Submitted"),
    REPLY_FAILED("Reply Failed"),
    UNSUPPORTED_NOTIFICATION("Unsupported Notification"),
    SESSION_EVENT("Session Update")
}

/**
 * Privacy-conscious activity log entry.
 * Intentionally excludes raw WhatsApp message text and biometric data.
 */
data class ActivityEvent(
    val id: String,
    val timestampMs: Long,
    val type: ActivityEventType,
    val summary: String
)

enum class GestureCommand(val label: String, val gestureHint: String) {
    PREVIOUS("Previous Reply", "Move head up"),
    NEXT("Next Reply", "Move head down"),
    CONFIRM("Confirm & Send", "Smile and hold"),
    CANCEL("Cancel", "Move head left")
}

object DefaultReplies {
    val initialList: List<String> = listOf(
        "Okay.",
        "Yes, definitely.",
        "No, I won't be available.",
        "I'll let you know.",
        "I'll call you later."
    )
}
