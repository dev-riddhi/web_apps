# GEMINI.md - WebApps Project Instructions & Conventions

This document provides developer and AI guidelines, architectural rules, and project context for working on the **WebApps** Android project.

---

## 1. Project Overview & Context

**WebApps** is a lightweight, Material 3 Expressive Android WebApp launcher and WebView browser featuring a native Rust ad-blocking engine (`rust-adblock-jni`).

- **Application ID:** `com.webapp.riddhiramansarkar.com`
- **Minimum SDK:** 26 (Android 8.0) | **Target & Compile SDK:** 37
- **UI Framework:** Jetpack Compose (Material 3 Expressive `1.5.0`)
- **Architecture:** MVVM + Repository Pattern + Room Database + Coroutines/Flow
- **Native Interop:** JNI over Rust (`rust-adblock-jni`) via prebuilt binaries in `app/src/main/jniLibs/`

---

## 2. Directory Structure & Architecture Guidelines

When adding, modifying, or refactoring features, strictly adhere to the existing package layout:

```text
WebApps/
├── GEMINI.md                                         # AI & Developer project rules (this file)
├── README.md                                         # Project description & user guide
├── build.gradle.kts                                  # Root Gradle build script
├── settings.gradle.kts                               # Subproject settings
├── app/
│   ├── build.gradle.kts                              # Module build script (plugins, dependencies, proguard, ndk)
│   ├── proguard-rules.pro                            # Keep rules for R8 (JNI, Room, JS Bridges, WebKit)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml                   # Manifest (permissions, activity, media service)
│       │   ├── jniLibs/                              # Prebuilt native librust_adblock_jni.so (arm64-v8a, x86_64)
│       │   │   ├── arm64-v8a/
│       │   │   └── x86_64/
│       │   └── java/com/webapp/riddhiramansarkar/com/
│       │       ├── AdBlockEngine.kt                  # JNI bridge to librust_adblock_jni.so (@Keep)
│       │       ├── MainActivity.kt                   # Activity root, ServiceWorker blocker & theme sync
│       │       ├── adblock/                          # Network adblocking & theme bridge
│       │       │   ├── WebPageThemeBridge.kt         # Meta theme-color observer (@JavascriptInterface)
│       │       │   ├── WebRequestBlocker.kt          # Intercepts WebResourceRequest via AdBlockEngine
│       │       │   └── YouTubeAdBlocker.kt           # Cosmetic CSS & YouTube ad script filters
│       │       ├── media/                            # Media session & background playback
│       │       │   ├── WebMediaBridge.kt             # JS <-> MediaSession bridge (@JavascriptInterface)
│       │       │   └── WebMediaPlaybackService.kt    # Foreground service & media notification
│       │       ├── model/                            # Data layer & persistence
│       │       │   ├── AppSettingsStore.kt           # SharedPreferences (grid size, theme, camera padding)
│       │       │   ├── SavedSiteDatabase.kt          # Room DB, Entity & Dao (saved_sites)
│       │       │   ├── SavedSiteRepository.kt        # Grid slot placement, seeding & favicons
│       │       │   └── SiteIconFetcher.kt            # Favicon/touch-icon downloader & PNG encoder
│       │       └── ui/                               # Presentation layer
│       │           ├── theme/                        # Material 3 Expressive theme, colors, typography
│       │           ├── view/                         # Composable views (Grid, WebView, TopBar, Dialogs)
│       │           └── viewmodel/                    # WebAppsViewModel & WebAppsUiState
│       ├── test/                                     # JVM unit tests
│       └── androidTest/                              # Instrumented Android tests
└── rust-adblock-jni/
    ├── Cargo.toml                                    # Rust adblock JNI crate
    └── src/
        └── lib.rs                                    # Rust native exports (nativeInitEngine, shouldBlock)
```

---

## 3. Core Technical Conventions & Rules

### A. JNI & Native Safety (`AdBlockEngine.kt`)
- `AdBlockEngine` loads `librust_adblock_jni.so`.
- **Rule:** Never execute raw native methods without wrapping `System.loadLibrary` in exception handlers (`try-catch`).
- **Rule:** Guard all native functions with `isNativeLoaded` to prevent `UnsatisfiedLinkError` or `ExceptionInInitializerError` on unsupported ABIs or stripped binaries.
- **Rule:** Maintain `@Keep` annotation on `AdBlockEngine` and preserve native signatures in `proguard-rules.pro`.

### B. ProGuard & R8 Optimization Rules (`app/build.gradle.kts`)
- Do **NOT** specify `optimization { packageScope = setOf("androidx.**", "kotlin.**") }` in `build.gradle.kts`. This breaks internal package-private visibility of Kotlin standard library classes in minified builds.
- Always annotate classes used reflectively (such as `@JavascriptInterface` bridges like `JsBridge`) with `@androidx.annotation.Keep`.
- Ensure `app/proguard-rules.pro` includes rules for `@Keep` classes, `@JavascriptInterface` methods, Room Database entities, and WebKit components.

### C. WebView Pool & Background Playback (`BackgroundWebViewPool.kt`)
- `BackgroundWebViewPool` acquires and retains WebView instances per site ID to preserve page state when navigating.
- Ensure `allowBackgroundPlayback` is synced when sites configure **"Keep running in background"**.
- Always call `destroy(siteId)` or `destroyAll()` when deleting sites or closing app processes.

### D. Foreground Service & Notification Permissions (`WebMediaPlaybackService.kt`)
- `WebMediaPlaybackService` manages active media playback notifications using `MediaSessionCompat`.
- **Rule:** Wrap calls to `ContextCompat.startForegroundService` and `startForeground` in `runCatching` blocks to prevent `ForegroundServiceStartNotAllowedException` on Android 12+ (API 31+) / Android 14+ (API 34+).
- Respect `POST_NOTIFICATIONS` permission checks before promoting to foreground service.

### E. Room Database & Persistence (`SavedSiteDatabase.kt`)
- `SavedSiteEntity` stores saved sites with column migrations (`MIGRATION_1_2`, `MIGRATION_2_3`).
- **Rule:** Include `.fallbackToDestructiveMigration(dropAllTables = true)` on Room Database initialization as a fallback to prevent schema crash exceptions during version updates.

### F. Theme & System Insets Synchronization
- App theme modes (`SYSTEM`, `LIGHT`, `DARK`) are saved in `AppSettingsStore` and applied via `UiModeManager` and Compose `WebAppsTheme`.
- Insets for edge-to-edge camera cutouts are handled dynamically in `SystemBarsFullscreenEffect` and `CameraCutoutTopBar`.

---

## 4. Common Build & Testing Commands

### Build Debug APK
```bash
./gradlew assembleDebug
```

### Build Minified Release APK
```bash
./gradlew assembleRelease
```

### Run JVM Unit Tests
```bash
./gradlew testDebugUnitTest
```

### Deploy to Connected Device
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -n com.webapp.riddhiramansarkar.com/.MainActivity
```
