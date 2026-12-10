# GestureReply AI

**GestureReply AI** is a privacy-first, hands-free WhatsApp reply assistant for Android powered by on-device computer vision (MediaPipe Face Landmarker + CameraX), Android's `NotificationListenerService` + `RemoteInput`, and an optional Python laptop webcam controller over local Wi-Fi.

---

## Features

- **Hands-Free Facial & Head Gestures:** Navigate predefined replies, confirm with a sustained smile, and cancel before sending without touching the phone.
- **On-Device Computer Vision:** Runs MediaPipe `FaceLandmarker` locally via CameraX with neutral head-pose calibration, EMA smoothing, hysteresis, cooldowns, and face-loss reset.
- **Official WhatsApp Notification Integration:** Detects `com.whatsapp` notifications via `NotificationListenerService` and dispatches replies using Android `RemoteInput` + `PendingIntent` (no unofficial APIs or accessibility screen scraping).
- **Predefined Reply Management:** Customizable quick replies stored locally via DataStore, plus a pre-send cancellation countdown and duplicate-send guard.
- **Optional Laptop Webcam Controller:** Standalone Python client using OpenCV + MediaPipe over an authenticated local Wi-Fi WebSocket connection.
- **Privacy-First Onboarding & Controls:** Transparent first-time permission guide, no automatic permission prompts on launch, and a toggleable **Show Message Preview** privacy setting.

---

## Architecture Overview

```text
┌─────────────────────────┐      ┌───────────────────────────────┐
│ Phone Front Camera      │      │ Laptop Webcam (Optional)      │
│ CameraX + MediaPipe     │      │ Python OpenCV + MediaPipe     │
│ (On-device LIVE_STREAM) │      │ (Local Wi-Fi WebSocket)       │
└───────────┬─────────────┘      └───────────────┬───────────────┘
            │  GestureCommand                    │  Authenticated JSON
            │  (PREVIOUS / NEXT / CONFIRM / CANCEL)
            └──────────────────┬─────────────────┘
                               ▼
                 ┌───────────────────────────┐
                 │ GestureCoordinator        │
                 │ & ReplySelectionManager   │
                 │ (DataStore + Cancel Grace)│
                 └─────────────┬─────────────┘
                               │ Confirmed Reply
                               ▼
┌──────────────────────────────┴──────────────────────────────┐
│ WhatsAppNotificationListenerService (com.whatsapp)          │
│ WhatsAppNotificationStore + WhatsAppReplyDispatcher         │
│ (Notification.Action + RemoteInput + PendingIntent.send)    │
└─────────────────────────────────────────────────────────────┘
```

### Folder & Package Structure
- `app/src/main/java/com/gesturereply/ai/`
  - `camera/` — `CameraXSessionController` (background-thread `ImageAnalysis`, mirroring, low-light check) & `GestureForegroundService` (`camera|dataSync` foreground notification with Stop action).
  - `gestures/` — `HeadPoseMath` (4×4 transformation matrix Euler angles & blendshapes), `GestureStabilizer` (neutral calibration, EMA smoothing, hysteresis, cooldown, sustained smile-hold), and `MediaPipeGestureEngine`.
  - `replies/` — `ReplySelectionManager` (predefined reply navigation, pre-send cancellation grace window, duplicate-send guard).
  - `notifications/` — `WhatsAppNotificationListenerService`, `WhatsAppNotificationStore`, `WhatsAppReplyDispatcher`.
  - `laptop/` — `LaptopWebSocketServer` (authenticated local Wi-Fi WebSocket server).
  - `settings/` — `UserSettings` & `SettingsDataStore` (AndroidX DataStore Preferences).
  - `data/` — `GestureCoordinator`, `GestureReplyRepository`, `AppStateModels`.
  - `utils/` — `PermissionHelper`.
  - `ui/` — Jetpack Compose dark glassmorphism theme, `GestureReplyNavHost`, `onboarding/PermissionOnboardingScreen`, and 5 main screens (`home/`, `gesture/`, `laptop/`, `activity/`, `settings/`).
- `laptop-controller/` — Standalone Python webcam controller (`main.py`, `camera.py`, `gesture_detector.py`, `websocket_client.py`, `requirements.txt`, `tests/`).

---

## Gesture Mapping

| Facial / Head Gesture | Command | Behavior |
|---|---|---|
| Head movement upwards | `PREVIOUS` | Selects previous predefined reply |
| Head movement downwards | `NEXT` | Selects next predefined reply |
| Smile and hold | `CONFIRM` | Starts cancellation countdown, then submits via `RemoteInput` |
| Head movement left | `CANCEL` | Cancels pending reply submission |

---

## Tech Stack & Dependencies

- **Android:** Kotlin `2.1.10`, AGP `8.9.1`, Gradle `8.11.1`, `minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`
- **UI:** Jetpack Compose BOM `2025.05.00`, Material 3, Navigation Compose `2.8.9`
- **Camera & CV:** CameraX `1.4.2`, MediaPipe Tasks Vision `0.10.21` + bundled `app/src/main/assets/face_landmarker.task`
- **Persistence & Networking:** DataStore Preferences `1.1.4`, `org.java-websocket:Java-WebSocket:1.6.0`
- **Laptop Controller:** Python 3.10+, `opencv-python`, `mediapipe`, `websockets`, `numpy`

---

## Permissions & Privacy

- `CAMERA` — Requested only when enabling gesture control; active only during explicit user-started sessions; stopped immediately on pause or Stop.
- `BIND_NOTIFICATION_LISTENER_SERVICE` — Required to inspect `com.whatsapp` notification actions and `RemoteInput`. *Transparency note:* Android grants Notification Access system-wide notification visibility; GestureReply AI immediately ignores every app other than `com.whatsapp`, keeps previews in memory only, and never logs or uploads message text.
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS` — Shows a persistent, transparent *"GestureReply AI Active"* indicator with a one-tap Stop button while gesture detection is running.
- `INTERNET` — Used exclusively for the optional local Wi-Fi WebSocket server (`usesCleartextTraffic="false"`). Transitive telemetry services (`com.google.android.datatransport.*`) and `ACCESS_NETWORK_STATE` are stripped from the manifest.
- **Privacy Commitments:** Facial landmarks and blendshapes run strictly on-device; camera frames and biometric vectors are never saved or uploaded; activity history logs timestamps and high-level events without message bodies.

---

## Setup & Build Instructions

### 1. Android Application (Debug & Tests)
1. Install **Android Studio** (or Android SDK Command-Line Tools with **Platform 35** and **Build-Tools 35.0.0**).
2. Ensure `ANDROID_HOME` is set (or `sdk.dir=...` in `local.properties`) and **JDK 17** is active.
3. From the project root:
   ```powershell
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```

### 2. Signed Release APK Build
1. Generate a local release keystore (kept outside Git):
   ```powershell
   mkdir signing
   keytool -genkeypair -v -keystore signing/gesturereply-release.jks -alias gesturereply -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Copy `keystore.properties.example` to `keystore.properties` and fill in your private passwords (or provide `GESTUREREPLY_STORE_FILE`, `GESTUREREPLY_STORE_PASSWORD`, `GESTUREREPLY_KEY_ALIAS`, `GESTUREREPLY_KEY_PASSWORD` as environment variables).
3. Build the signed release APK:
   ```powershell
   .\gradlew.bat assembleRelease --no-daemon
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`

### 3. Installation on Device
Install on a physical Android 10+ (API 29+) phone with WhatsApp installed:
```powershell
adb install -r app/build/outputs/apk/release/app-release.apk
```
Or copy `app-release.apk` to the device and install directly via Android's package installer.

### 4. Laptop Webcam Alternative (Optional)
```bash
cd laptop-controller
pip install -r requirements.txt
python main.py --ip <PHONE_WIFI_IP> --port 8765 --token <PAIRING_TOKEN>
```

---

## Testing Guide

### Automated Unit & Protocol Tests (Verified Without Physical Device)
- **Android JVM tests** (`app/src/test/java/com/gesturereply/ai/`):
  - `HeadPoseMathTest`, `GestureStabilizerTest`, `ReplySelectionManagerTest`, `WhatsAppNotificationStoreTest`, `GestureReplyRepositoryTest`
  - Run with: `.\gradlew.bat testDebugUnitTest`
- **Python tests** (`laptop-controller/tests/test_laptop_controller.py`):
  - Run with: `python -m pytest laptop-controller/tests/test_laptop_controller.py -v`

### Physical-Device Verification Checklist (Requires Real Phone + 2 WhatsApp Accounts)
1. Complete onboarding, then test granting and denying `CAMERA` and Notification Access permissions.
2. Open the Gesture tab -> verify front-camera preview, face lock badge, recalibration, and low-light warning.
3. Send a message from a second WhatsApp account -> verify notification detection, sender display, and `Reply Action Available`.
4. Navigate predefined replies with head up/down, smile-and-hold to trigger countdown, test head-left cancellation, then confirm and verify the message arrives in WhatsApp on the sender's phone.
5. Verify a second confirmation on the same notification is blocked (duplicate-send prevention).
6. Verify incoming calls / summary / media-only notifications without `RemoteInput` show `Reply Action Unavailable`.
7. Test app backgrounding, screen lock, Stop button, and laptop Wi-Fi WebSocket disconnect/reconnect.

---

## Known Limitations & Troubleshooting

- **No UI Text Box Pre-filling:** Android does not provide a public API to populate another app's expanded notification text input without submitting. GestureReply AI uses WhatsApp's official `RemoteInput` + `PendingIntent` action.
- **No Guaranteed Delivery Receipt:** `PendingIntent.send()` hands the reply to WhatsApp; Android does not guarantee an immediate delivery receipt callback. Status accurately reports *Reply Submitted via Notification*.
- **Notification Listener Stopped by OEM Battery Optimizers:** On aggressive OEM ROMs (MIUI, ColorOS, OneUI), disable battery optimization for GestureReply AI if Android unbinds `WhatsAppNotificationListenerService`.
- **Laptop Connection Refused:** Confirm both devices are on the same Wi-Fi subnet (not AP-isolated guest Wi-Fi), firewall allows local LAN connections, and the pairing token matches the one shown on your phone.
