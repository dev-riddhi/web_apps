# ==============================================================================
# github_release.ps1 - Local Release Build & GitHub Release Publishing Script
# ==============================================================================
$ErrorActionPreference = "Continue"

Write-Host "============================================================" -ForegroundColor Cyan
Write-Host " WebApps Local Build & GitHub Release System" -ForegroundColor Cyan
Write-Host "============================================================" -ForegroundColor Cyan

# 1. Parse Version Code and Version Name from app/build.gradle.kts
$buildGradle = Get-Content "app/build.gradle.kts" -Raw
$versionCodeMatch = [regex]::Match($buildGradle, 'versionCode\s*=\s*(\d+)')
$versionNameMatch = [regex]::Match($buildGradle, 'versionName\s*=\s*"([^"]+)"')

if (-not $versionCodeMatch.Success -or -not $versionNameMatch.Success) {
    Write-Error "Failed to parse versionCode or versionName from app/build.gradle.kts"
    exit 1
}

$versionCode = [int]$versionCodeMatch.Groups[1].Value
$versionName = $versionNameMatch.Groups[1].Value
$versionDecimal = [double]$versionName
$tagName = "v$versionName"

Write-Host "[1/5] Building Release Package v$versionName (Build $versionCode)..." -ForegroundColor Yellow

# 2. Build Signed Release APK locally
if (Test-Path ".\gradlew.bat") {
    & ".\gradlew.bat" assembleRelease
} else {
    & "./gradlew" assembleRelease
}

if ($LASTEXITCODE -ne 0) {
    Write-Error "Gradle build failed with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}

$apkPath = "app/build/outputs/apk/release/app-release.apk"
if (-not (Test-Path $apkPath)) {
    Write-Error "Release APK not found at $apkPath"
    exit 1
}

Write-Host "[2/5] Calculating SHA-256 Checksum..." -ForegroundColor Yellow
$sha256 = (Get-FileHash -Algorithm SHA256 $apkPath).Hash.ToLower()
Write-Host "      APK SHA-256: $sha256" -ForegroundColor Green

# 3. Generate Update Metadata JSON
Write-Host "[3/5] Generating update.json Metadata..." -ForegroundColor Yellow
$downloadUrl = "https://github.com/dev-riddhi/web_apps/releases/download/$tagName/app-release.apk"
$iconUrl = "https://raw.githubusercontent.com/dev-riddhi/web_apps/main/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
$releaseNotes = @"
Release $tagName - What's New & Changed:
- Media & YouTube Music Fix: Improved YouTube Music track/artist/artwork extraction for iQOO & Android media notifications, and eliminated lock/unlock audio jitter by removing 1Hz foreground service restarts and deduplicating redundant WebView visibility/focus events.
- Hidden Sites & Biometric Security: Added biometric-gated Hidden Sites tab & page, Security settings (Fingerprint/Face toggles, regex URL duplicate restriction), per-site Lock/Hide options, and Settings toggle for the Hidden nav tab.
- Full Site Data Backup: Export, import, and delete Cookies (including HttpOnly), localStorage, and sessionStorage per site or for all sites in Settings.
- Lifecycle & Android 16 Fixes: Per-WebView Activity lifecycle filtering, unified page top bars, minimal Tasks cards, per-permission Settings buttons, and Android 13-16 FragmentActivity permission launcher fix.
"@

$metadata = [ordered]@{
    packageName  = "com.webapp.riddhiramansarkar.com"
    name         = "WebApps"
    description  = "Lightweight Material 3 Expressive Android WebApp launcher and WebView browser with native Rust adblocking, biometric site security, and background media playback."
    versionCode  = $versionDecimal
    sha256       = $sha256
    iconUrl      = $iconUrl
    downloadUrl  = $downloadUrl
    releaseNotes = $releaseNotes
}

$metadataJson = $metadata | ConvertTo-Json -Depth 3
Set-Content -Path "update.json" -Value $metadataJson -Encoding UTF8
Write-Host "      Metadata written to update.json" -ForegroundColor Green

# 4. Check GitHub CLI Availability
Write-Host "[4/5] Checking GitHub CLI (gh)..." -ForegroundColor Yellow
$ghInstalled = Get-Command gh -ErrorAction SilentlyContinue
if (-not $ghInstalled) {
    Write-Error "GitHub CLI (gh) is not installed or not in PATH. Please install gh to publish releases."
    exit 1
}

# 5. Publish to GitHub Releases
Write-Host "[5/5] Publishing Release $tagName to GitHub..." -ForegroundColor Yellow
$repo = "dev-riddhi/web_apps"

# Try creating release first; if it already exists, upload/clobber assets
& gh release create $tagName $apkPath update.json --repo $repo --title "Release $tagName" --notes $releaseNotes 2>$null

if ($LASTEXITCODE -ne 0) {
    Write-Host "      Release $tagName exists. Updating assets..." -ForegroundColor Yellow
    & gh release upload $tagName $apkPath update.json --repo $repo --clobber
}

if ($LASTEXITCODE -eq 0) {
    Write-Host "============================================================" -ForegroundColor Green
    Write-Host " SUCCESSFULLY PUBLISHED RELEASE $tagName TO GITHUB!" -ForegroundColor Green
    Write-Host " Repository: https://github.com/$repo" -ForegroundColor Green
    Write-Host " APK Hash:   $sha256" -ForegroundColor Green
    Write-Host "============================================================" -ForegroundColor Green
} else {
    Write-Error "Failed to publish release to GitHub CLI."
    exit $LASTEXITCODE
}
