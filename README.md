# Web Apps

A lightweight, Material 3 Expressive Android WebApp launcher and distraction-free WebView browser powered by a native Rust ad-blocking engine (`rust-adblock-jni`).

**Package / Application ID:** `com.webapp.riddhiramansarkar.com`  
**Minimum SDK:** Android 8.0 (API 26) | **Target / Compile SDK:** API 37  
**Created by:** **Riddhi Raman Sarkar**

---

## Features

- **Interactive Launcher Grid Home Screen**
  - Clean launcher grid (`3 × 5` by default, with no empty slot outlines shown at rest) where website icons can be placed in **any** grid slot.
  - Customizable **Grid Columns** (`2`–`5`), **Grid Rows** (`3`–`8`), and **Website Icon Size** (`42 dp`–`90 dp`) in Home Settings.
  - Drag-and-drop any saved website icon into any empty or occupied grid slot (empty target cells highlight only while dragging), or tap an open cell / the floating action menu (`+`) to add a website.
  - Long-press any saved website icon to open its quick menu (**Edit**, **Settings**, **Delete**) or drag it across the grid.
  - Pre-seeded cleanly on fresh installation with **YouTube** (`https://m.youtube.com`) and **YouTube Music** (`https://music.youtube.com`), with automatic favicon fetching (`SiteIconFetcher`) and custom PNG launcher icons.

- **Synchronized App & WebView Theme**
  - Switch between **System**, **Light**, and **Dark** in Home Settings (`AppSettingsDialog`).
  - Applies Material 3 Expressive color schemes (with dynamic color on Android 12+) to the app UI and synchronizes Android `UiModeManager` night mode and `androidx.webkit` darkening (`ALGORITHMIC_DARKENING` / `FORCE_DARK`) inside WebView.

- **Fullscreen WebView & Adaptive Camera Cutout Bar**
  - Displays a clean loading screen with the site's icon and circular progress indicator until page load completes.
  - Features an edge-to-edge camera-cutout top bar (`CameraCutoutTopBar`) with **Home**, **Back / Exit**, **Forward**, **Reload**, and live app **RAM usage (`MB`)**; tapping Back once (or using the back navigation gesture) goes to the previous page or exits to the home screen.
  - Masks WebView `User-Agent`, Client Hints (`Sec-CH-UA-*`), and JS `navigator` platform metadata as **Linux (Ubuntu Touch) ARMv7 Mobile** while keeping mobile website layouts (`Mobile` UA & form factor).
  - Dynamically observes `<meta name="theme-color">` and computed page backgrounds via `WebPageThemeBridge`, smoothly animating top bar background and icon contrast.
  - Adjustable extra camera cutout padding (`+0 dp` to `+40 dp`) in Home Settings.

- **Rust Native Ad & Tracker Blocker (`rust-adblock-jni`)**
  - Uses Brave's Rust [`adblock`](https://crates.io/crates/adblock) crate (`v0.13.6`) over JNI (`AdBlockEngine`) for fast network request blocking (`WebRequestBlocker`) and cosmetic CSS injection (`YouTubeAdBlocker`), covering both WebView and `ServiceWorkerController` fetches.
  - Per-site toggles for **Ad Blocking** and **JavaScript**.

- **Optional Background Playback & Media Controls**
  - Per-site **"Keep running in background"** toggle in Website Settings.
  - When enabled, `BackgroundWebViewPool`, `WebMediaBridge`, and `WebMediaPlaybackService` keep the page active with `MediaSessionCompat` notification controls while minimized or on the home screen, and automatically clean up when the app is swiped away from Recents.
  - When disabled, media pauses and WebView timers suspend when leaving the page or backgrounding the app.
  - Prompts for `POST_NOTIFICATIONS` permission on first launch (Android 13+) for media playback controls.

---

## Project Structure

```text
WebApps/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/webapp/riddhiramansarkar/com/
│       │   │   ├── AdBlockEngine.kt                 # JNI bridge to librust_adblock_jni.so
│       │   │   ├── MainActivity.kt                  # App root, ServiceWorker blocker hook & theme sync
│       │   │   ├── adblock/
│       │   │   │   ├── WebPageThemeBridge.kt        # <meta name="theme-color"> & page color observer
│       │   │   │   ├── WebRequestBlocker.kt         # Network request interception via Rust adblock
│       │   │   │   └── YouTubeAdBlocker.kt          # Script/cosmetic ad mitigation helpers
│       │   │   ├── media/
│       │   │   │   ├── WebMediaBridge.kt            # JS <-> Android media session sync
│       │   │   │   └── WebMediaPlaybackService.kt   # Foreground media service & task cleanup
│       │   │   ├── model/
│       │   │   │   ├── AppSettingsStore.kt          # SharedPreferences for theme & camera padding
│       │   │   │   ├── SavedSiteDatabase.kt         # Room database & DAO (saved_sites)
│       │   │   │   ├── SavedSiteRepository.kt       # Seeding, slot placement & icon management
│       │   │   │   └── SiteIconFetcher.kt           # Favicon / touch-icon downloader
│       │   │   └── ui/
│       │   │       ├── theme/                       # Material 3 Expressive theme, colors, typography
│       │   │       ├── view/                        # Home grid, tiles, dialogs, WebView & top bar
│       │   │       └── viewmodel/                   # WebAppsViewModel & WebAppsUiState
│       │   ├── jniLibs/                             # Prebuilt arm64-v8a & x86_64 .so libraries
│       │   └── res/                                 # PNG adaptive & density launcher icons
│       ├── test/                                    # JVM unit tests
│       └── androidTest/                             # Instrumented tests
└── rust-adblock-jni/
    ├── Cargo.toml                                   # Rust crate (adblock + jni)
    └── src/
        └── lib.rs                                   # Native JNI exports & Rust unit tests
```

---

## Tech Stack

- **Language & UI:** Kotlin `2.2.10`, Jetpack Compose (BOM `2026.02.01`), Material 3 Expressive (`1.5.0`)
- **Persistence:** Room `2.8.5` (with KSP `2.3.6`) & `SharedPreferences`
- **Web & Media:** AndroidX WebKit `1.18.0`, AndroidX Media `1.7.0`
- **Native Ad-Blocking:** Rust (`adblock` `0.13.6`, `jni` `0.21.1`) compiled via `cargo-ndk`

---

## Building from Source

### 1. Prerequisites
- **JDK 21**
- **Android SDK** (Compile SDK 37, NDK `28.2.13676358` if rebuilding Rust libraries)
- **Rust toolchain & `cargo-ndk`** (optional; prebuilt `.so` files are included under `app/src/main/jniLibs/`)

### 2. Rebuild Native Rust AdBlock Library (Optional)
```bash
cargo test --manifest-path rust-adblock-jni/Cargo.toml
cd rust-adblock-jni
cargo ndk -t arm64-v8a -t x86_64 -P 26 -o ../app/src/main/jniLibs build --release
```

### 3. Build & Test Android App
```bash
./gradlew assembleDebug testDebugUnitTest
```
The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

---

## Creator

**Riddhi Raman Sarkar**

## License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.
