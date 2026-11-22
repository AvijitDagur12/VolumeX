# VolumeX 🔊

**VolumeX** is a native Android application built in Java designed for precise, real-time audio volume control with an always-accessible floating volume overlay.

## Key Features

- **Real-Time Media Volume Control**: Seamlessly adjust media volume (`AudioManager.STREAM_MUSIC`) with immediate hardware button synchronization.
- **Hardware Button Observer**: Automatically updates sliders, percentages, and icons in real time via a `ContentObserver` on system audio settings.
- **Floating Volume Overlay (`WindowManager`)**:
  - Compact, draggable bubble with percentage display.
  - Smooth gesture handling and edge snapping.
  - Expandable to a full floating control panel with sliders, mute toggle, and volume stepping.
- **Modern Foreground Service (`FloatingVolumeService`)**:
  - Android 14+ (API 34+) compliant with `specialUse` foreground service type.
  - Ongoing notification with quick action buttons (`- Vol`, `Mute/Unmute`, `+ Vol`, `Stop`).
- **Multi-Stream Audio Dashboard**: Controls for Ringtone, Alarm, Notifications, and Voice Call volume.
- **Clean Material Design**: Sleek dark slate UI with custom-styled sliders, buttons, and responsive cards.

## Specifications

- **Language**: Java 17
- **UI**: XML Layouts & Material Components (No Kotlin, No Jetpack Compose)
- **Package**: `com.avijit.volumex`
- **Minimum SDK**: Android 8.0 (API 26)
- **Compile SDK**: 36 (Android 16 / Baklava)
- **Build System**: Gradle 8.10.2 with Android Gradle Plugin 8.7.2

## Architecture & Code Structure

```
VolumeX/
├── app/
│   ├── build.gradle
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/avijit/volumex/
│       │   ├── VolumeXApp.java               # Application class & Notification Channels
│       │   ├── manager/
│       │   │   └── VolumeManager.java         # AudioManager controller & volume observers
│       │   ├── service/
│       │   │   └── FloatingVolumeService.java # Foreground service for overlay & notifications
│       │   ├── ui/
│       │   │   ├── MainActivity.java          # Modern dashboard UI
│       │   │   └── FloatingViewManager.java   # WindowManager overlay, drag & snap gestures
│       │   └── utils/
│       │       └── PermissionHelper.java      # Overlay & notification permission utilities
│       └── res/
│           ├── drawable/                      # Vector drawables, custom sliders & shapes
│           ├── layout/
│           │   ├── activity_main.xml          # Dashboard layout
│           │   └── layout_floating_volume.xml # Bubble & expanded floating views
│           ├── values/
│           │   ├── colors.xml                 # Modern dark palette
│           │   ├── strings.xml                # Localized strings
│           │   └── themes.xml                 # Material 3 dark theme
│           └── xml/                           # Backup & data extraction rules
├── build.gradle
├── settings.gradle
├── gradle.properties
├── local.properties
└── gradlew.bat
```

## Permissions Used

- `SYSTEM_ALERT_WINDOW`: Displays the floating controller on top of other applications.
- `FOREGROUND_SERVICE`: Runs the overlay background service reliably.
- `FOREGROUND_SERVICE_SPECIAL_USE`: Required for Android 14+ utility overlays.
- `POST_NOTIFICATIONS`: Displays persistent control notification on Android 13+.
- `VIBRATE`: Provides subtle haptic feedback.

## Building the Project

To build the debug APK:

```bash
.\gradlew.bat assembleDebug
```

The APK will be generated at:
`app/build/outputs/apk/debug/app-debug.apk`
