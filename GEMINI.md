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
├── github_release.ps1                                # PowerShell local release & GitHub publish script
├── release.sh                                        # Bash local release & GitHub publish script
├── update.json                                       # Generated release metadata (SHA-256, version, asset URLs)
├── build.gradle.kts                                  # Root Gradle build script
├── settings.gradle.kts                               # Subproject settings
├── app/
│   ├── build.gradle.kts                              # Module build script (plugins, dependencies, proguard, ndk)
│   ├── proguard-rules.pro                            # Keep rules for R8 (JNI, Room, JS Bridges, WebKit, FileProvider)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml                   # Manifest (permissions, activity, media service, FileProvider)
│       │   ├── jniLibs/                              # Prebuilt native librust_adblock_jni.so (arm64-v8a, x86_64)
│       │   │   ├── arm64-v8a/
│       │   │   └── x86_64/
│       │   ├── res/xml/file_paths.xml                # FileProvider cache path config for update APKs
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
│       │       │   ├── AppSettingsStore.kt           # SharedPreferences (grid size, theme)
│       │       │   ├── AppUpdateInfo.kt              # Update status & metadata data models
│       │       │   ├── AppUpdateManager.kt           # GitHub release checker, SHA-256 verifier & installer
│       │       │   ├── SavedSiteDatabase.kt          # Room DB, Entity & Dao (saved_sites)
│       │       │   ├── SavedSiteRepository.kt        # Grid slot placement, seeding & favicons
│       │       │   ├── SiteIconFetcher.kt            # Favicon/touch-icon downloader & PNG encoder
│       │       │   └── WebTaskLinkedList.kt          # Doubly linked list for active running websites
│       │       └── ui/                               # Presentation layer
│       │           ├── theme/                        # Material 3 Expressive theme, colors, typography
│       │           ├── view/                         # Composable views (Grid, WebView, Dialogs, AppSettingsScreen, RunningTasksScreen, AddWebsiteScreen)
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

### A. Fullscreen WebView Screen (`FullscreenWebViewScreen.kt`)
- WebView is rendered **full edge-to-edge** without top camera cutout bars or top padding.
- All WebView controls (Back, Forward, Reload, RAM usage, Exit Home) are grouped into distinct, elevated Material 3 Cards inside a floating **WebViewFloatingControlsFab**.
- **Transparency & Gestures**: Automatically fades to near-transparent (`alpha = 0.22f`) after 2 seconds idle. Single taps pass through to the underlying webpage; **double tap** expands/collapses the floating controls menu.
- **Color Palette**: Strictly uses **White** or **Black** based on theme mode (`isDarkTheme`).
- **Memory Display**: Shows **ONLY** the memory consumed by the current web page (`X MB`).

### B. Home Grid & RAM Card
- Grid launcher sectors use `Arrangement.SpaceEvenly` to distribute grid tiles evenly across available visible height.
- Website icons can be moved into **any** slot in the grid (empty or occupied).
- **RAM Card on Home:** Positioned at the **TOP** of the home grid layout. Shows total app RAM and detailed memory usage chips for each active background website task.
- **RAM Card Toggle:** Can be shown or hidden via a toggle switch in Settings.

### C. Categorized App Settings Page (`AppSettingsScreen.kt`)
- Divided into Material 3 elevated section cards:
  1. **Appearance & Display** (App Theme, RAM Card visibility toggle)
  2. **Home Grid Layout** (Grid Columns, Grid Rows, Website Icon Size)
  3. **Permissions & Background Controls** (Media Notification Permission status)
  4. **App Updates** (Installed Version, Check Updates, Update Banner)
  5. **Creator Signature** (Signature card)

### D. Doubly Linked List Task Manager (`WebTaskLinkedList.kt` & `RunningTasksScreen.kt`)
- Active running websites are managed via a custom **Doubly Linked List** (`WebTaskLinkedList.kt`) storing `WebTaskNode` instances in memory order.
- **Tasks View (`RunningTasksScreen.kt`):**
  - Shows all running websites as horizontal cards slidable left and right.
  - **Swipe Gesture:** Swiping a card **UP** or **DOWN** removes the site from `WebTaskLinkedList` and destroys its WebView session.
  - **Close All Button:** A prominent **Close All Tabs** button with a cross icon at the bottom destroys all active sessions in one tap.

### E. Local Release Build & GitHub Release Workflow (`github_release.ps1` / `release.sh`)
- **Version Bump Rule:** Every time the user asks to push code to GitHub, **always increment the app version by `+1`** (`versionCode` + 1 and `versionName` minor step, e.g., `1.2` -> `1.3`) in `app/build.gradle.kts` (and fallback defaults in `WebAppsUiState.kt` / `WebAppsViewModel.kt`) before building, releasing, and pushing.
- Local release builds are created locally on developer machine and published via GitHub CLI (`gh`).
- **Workflow:**
  1. Run `.\github_release.ps1` (or `./release.sh`).
  2. Parses `versionCode` and `versionName` from `app/build.gradle.kts`.
  3. Builds signed release APK locally at `app/build/outputs/apk/release/app-release.apk`.
  4. Automatically computes the SHA-256 checksum.
  5. Generates `update.json` containing `applicationId`, `versionCode`, `versionName`, `sha256`, `downloadUrl`, and `releaseNotes`.
  6. Uses `gh release create v$versionName` (or `gh release upload`) to publish the release with assets to `dev-riddhi/web_apps`.

### F. In-App GitHub Update System (`AppUpdateManager.kt`)
- Checks GitHub Releases public API (`https://api.github.com/repos/dev-riddhi/web_apps/releases/latest`).
- Fetches and parses `update.json` from the latest release assets.
- Compares remote `versionCode` with installed app `versionCode`.
- Downloads update APK with streaming progress (`0% .. 100%`) to `context.cacheDir/updates/`.
- **Security Rule:** Computes SHA-256 checksum of downloaded APK and verifies matching hash before triggering installation.
- Triggers native Android Package Installer using `FileProvider` (`com.webapp.riddhiramansarkar.com.fileprovider`) and `Intent.ACTION_VIEW`. Handles `REQUEST_INSTALL_PACKAGES` permission on Android 8.0+.

### G. JNI & Native Safety (`AdBlockEngine.kt`)
- `AdBlockEngine` loads `librust_adblock_jni.so`.
- **Rule:** Never execute raw native methods without wrapping `System.loadLibrary` in exception handlers (`try-catch`).
- **Rule:** Guard all native functions with `isNativeLoaded` to prevent `UnsatisfiedLinkError` or `ExceptionInInitializerError` on unsupported ABIs or stripped binaries.
- **Rule:** Maintain `@Keep` annotation on `AdBlockEngine` and preserve native signatures in `proguard-rules.pro`.

### H. ProGuard & R8 Optimization Rules (`app/build.gradle.kts`)
- Do **NOT** specify `optimization { packageScope = setOf("androidx.**", "kotlin.**") }` in `build.gradle.kts`. This breaks internal package-private visibility of Kotlin standard library classes in minified builds.
- Always annotate classes used reflectively (such as `@JavascriptInterface` bridges like `JsBridge`) with `@androidx.annotation.Keep`.
- Ensure `app/proguard-rules.pro` includes rules for `@Keep` classes, `@JavascriptInterface` methods, Room Database entities, FileProvider, and WebKit components.

### I. WebView Pool & Background Playback (`BackgroundWebViewPool.kt`)
- `BackgroundWebViewPool` acquires and retains WebView instances per site ID to preserve page state when navigating.
- Ensure `allowBackgroundPlayback` is synced when sites configure **"Keep running on app exit or locking phone"**.
- Always call `destroy(siteId)` or `destroyAll()` when deleting sites or closing app processes.

---

## 4. Common Build & Testing Commands

### Publish Local Build to GitHub Releases
```powershell
.\github_release.ps1
```
*(or `./release.sh` on Bash)*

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
