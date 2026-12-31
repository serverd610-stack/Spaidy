# SPAIDY AI Release ProGuard / R8 Keep Rules

# Keep Android entry points and declared services
-keep class com.example.MainActivity { *; }
-keep class com.example.overlay.SpaidyOverlayService { *; }
-keep class com.example.vision.ScreenCaptureService { *; }
-keep class com.example.control.SpaidyAccessibilityService { *; }

# Keep Room database schema and entities
-keep class com.example.memory.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}

# Preserve Compose test tags and Kotlin metadata cleanly
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*
