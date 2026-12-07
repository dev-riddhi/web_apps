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
│       │       ├── model/                            # Single-responsibility data models & stores
│       │       │   ├── AppSettingsStore.kt           # SharedPreferences store (app_settings_prefs)
│       │       │   ├── AppUpdateInfo.kt              # Update status & metadata data models
│       │       │   ├── AppUpdateManager.kt           # GitHub release HTTPS checker & APK downloader
│       │       │   ├── DeviceMaskProfile.kt          # Device & CPU architecture enums
│       │       │   ├── SavedSiteDatabase.kt          # Room DB, Entity & Dao (saved_sites table)
│       │       │   ├── SavedSiteRepository.kt        # Grid slot placement & repository coordinator
│       │       │   ├── SiteCookieExporter.kt         # CookieManager export/import/delete store
│       │       │   ├── SiteIconFetcher.kt            # HTTPS favicon/touch-icon downloader
│       │       │   ├── SiteIconMemoryCache.kt        # In-memory decoded icon cache
│       │       │   ├── SiteKeepRunningMode.kt        # Three-state site lifecycle enum
│       │       │   ├── WebTaskLinkedList.kt          # In-memory doubly linked list for running sites
│       │       │   └── WebTaskRegistry.kt            # Shared observable registry over WebTaskLinkedList
│       │       ├── viewmodel/                        # Screen-scoped ViewModels (outside ui/)
│       │       │   ├── home/                         # HomeGridViewModel & HomeGridUiState
│       │       │   ├── addsite/                      # AddWebsiteViewModel & AddWebsiteUiState
│       │       │   ├── tasks/                        # RunningTasksViewModel & RunningTasksUiState
│       │       │   ├── settings/                     # AppSettingsViewModel & AppSettingsUiState
│       │       │   └── webview/                      # WebViewScreenViewModel & WebViewScreenUiState
│       │       ├── webview/                          # WebView pool & device masking engine
│       │       │   ├── BackgroundWebViewPool.kt      # Pooled WebView lifecycle manager
│       │       │   └── WebDeviceMask.kt              # User-Agent, Client Hints & navigator mask
│       │       └── ui/                               # Presentation layer
│       │           ├── theme/                        # Material 3 Expressive theme, colors, typography
│       │           ├── components/                   # Pure UI sub-components (1 component per file; NO ViewModel/data calls)
│       │           └── view/                         # Pages/Screens ONLY (1 screen per file; only layer calling ViewModels/data)
│       ├── test/                                     # JVM unit tests
│       └── androidTest/                              # Instrumented Android tests
└── rust-adblock-jni/
    ├── Cargo.toml                                    # Rust adblock JNI crate
    └── src/
        └── lib.rs                                    # Rust native exports (nativeInitEngine, shouldBlock)
```

---

## 3. Core Technical Conventions & Rules

### 0. Layering, UI Components & ViewModel Separation Rules
- **Screens vs Components:**
  - `ui/view/` must contain **only page/screen composables** (1 screen/page per file).
  - `ui/components/` holds all sub-part / reusable UI composables extracted from screens (**1 component per file**). If a screen contains multiple UI sub-components, extract each one into its own file in `ui/components/`.
  - **Strict Pure-UI Rule for `ui/components/`:** Composables in `ui/components/` must **never** call `ViewModel`s, repositories, database DAOs, or data/utility functions directly. Pass all display values and event callbacks from the parent screen/page in `ui/view/`.
  - Only screens/pages in `ui/view/` (and `MainActivity`) may read state from `ViewModel`s or trigger data/utility calls.
- **ViewModels (`viewmodel/` outside `ui/`):**
  - The `viewmodel/` package lives at `com.webapp.riddhiramansarkar.com.viewmodel` (**outside** `ui/`), grouped into subfolders by screen/page (e.g., `viewmodel/home/`, `viewmodel/addsite/`, `viewmodel/tasks/`, `viewmodel/settings/`, `viewmodel/webview/`).
  - **Never share the same `ViewModel` across different screens/pages.** Each screen/page owns its own dedicated `ViewModel` + UI state file.
- **Models (`model/`):**
  - Each model file corresponds to a **single** Room DB table/DAO (`SavedSiteDatabase.kt`), a **single** in-memory data structure/cache (`WebTaskLinkedList.kt`, `SiteIconMemoryCache.kt`), a **single** preferences store (`AppSettingsStore.kt`), or a **specific** HTTPS network operation (`SiteIconFetcher.kt`, `AppUpdateManager.kt`).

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
- **Release vs. Code Push Rule:**
  - **Regular Code Push:** When requested to push code only, push git commits to GitHub without version bumping or publishing a release.
  - **App Release Push:** When requested to **push an app release** (or publish a release):
    1. **Version Bump:** Increment the app version by `+1` (`versionCode` + 1 and `versionName` minor step, e.g., `1.3` -> `1.4`) in `app/build.gradle.kts` and fallback defaults in `AppSettingsUiState.kt` / `AppSettingsViewModel.kt`.
    2. **Publish App Release First:** Run `.\github_release.ps1` (or `./release.sh`) to build signed release APK (`app-release.apk`), calculate SHA-256 checksum, generate `update.json`, and publish the release asset to GitHub Releases using `gh release create`.
    3. **Push Code Second:** Stage, commit, and push all updated code files, `app/build.gradle.kts`, and `update.json` to the git repository on GitHub (`origin/main`).

### F. In-App GitHub Update System (`AppUpdateManager.kt`)
- Checks GitHub Releases public API (`https://api.github.com/repos/dev-riddhi/web_apps/releases/latest`).
- Fetches and parses `update.json` from the latest release assets.
- Compares remote `versionCode` with installed app `versionCode`.
- Downloads update APK with streaming progress (`0% .. 100%`) to `context.cacheDir/updates/`.
- **Security Rule:** Computes SHA-256 checksum of downloaded APK and verifies matching hash before triggering installation.
- Triggers native Android Package Installer using `FileProvider` (`com.webapp.riddhiramansarkar.com.fileprovider`) and `Intent.ACTION_VIEW`. Handles `REQUEST_INSTALL_PACKAGES` permission on Android 8.0+.
- **Required `update.json` Structure** (generated by `github_release.ps1` / `release.sh` and attached to GitHub Releases):
  ```json
  {
    "packageName": "com.webapp.riddhiramansarkar.com",
    "name": "WebApps",
    "description": "...",
    "versionCode": 1.1,
    "sha256": "...",
    "iconUrl": "https://raw.githubusercontent.com/dev-riddhi/web_apps/main/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
    "downloadUrl": "https://github.com/dev-riddhi/web_apps/releases/download/v1.1/app-release.apk",
    "releaseNotes": "..."
  }
  ```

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

### J. Media Notification & OriginOS Artwork Caching (`web_media_monitor.js`, `WebMediaBridge.kt`, `WebMediaPlaybackService.kt`)
- **OriginOS (`VivoQsMixMusicController` / `LegacyMediaDataManagerImpl`) Artwork Lock:** Once the first `MediaMetadataCompat` + `MediaStyle` notification is posted for a track (`title` + `artist`), OriginOS caches that initial artwork (including `null` or a fallback site icon) and ignores subsequent artwork bitmap updates for the same track.
- **Rule:** Never emit an initial `MediaMetadataCompat` with `null`/placeholder artwork before real artwork is ready on artwork-enabled sites (`siteUsesAsyncArtwork()` in `web_media_monitor.js` waits for artwork with no timer; other sites wait `1500ms` before falling back to `state.icon`). Do not call `mediaSession.setMetadata(null)` before updating metadata, and keep all async artwork probing/retries on the JS side.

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

---

## 🚀 Git Release Push Workflow

Every time a **git release push** is requested:
1. Build the release APK (`./gradlew app:assembleRelease`).
2. Create or update `build/update.json` with values based on the current changes (`versionCode` as decimal from `versionName`, `sha256` checksum of `app-release.apk`, `downloadUrl`, and `releaseNotes`).
3. Keep all `build/` folder files out of GitHub (ignored via `.gitignore`).
4. Publish the GitHub release (`gh release create <tag> app/build/outputs/apk/release/app-release.apk build/update.json ...`) with both the release APK and `build/update.json` attached.
