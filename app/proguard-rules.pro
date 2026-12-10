# ProGuard / R8 rules for GestureReply AI
-keepattributes Signature,InnerClasses,EnclosingMethod

# MediaPipe Face Landmarker & JNI
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn javax.annotation.processing.**
-dontwarn javax.lang.model.**

# Java-WebSocket (local Wi-Fi controller server)
-keep class org.java_websocket.** { *; }
-dontwarn org.java_websocket.**
-dontwarn org.slf4j.**
