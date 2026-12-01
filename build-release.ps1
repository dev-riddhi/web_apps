<#
.SYNOPSIS
    Builds a signed Android release APK (and optional AAB) into the project's build/ folder.
.EXAMPLE
    .\build-release.ps1
    .\build-release.ps1 -Clean
    .\build-release.ps1 -SkipRust -Bundle
#>
[CmdletBinding()]
param(
    [switch]$SkipRust,
    [switch]$Clean,
    [switch]$Bundle
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ProjectRoot

function Resolve-JdkHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        return $env:JAVA_HOME
    }
    $jdkCandidates = @(
        "C:\Program Files\Java\jdk-21.0.12.1",
        (Get-ChildItem "C:\Program Files\Java" -Directory -Filter "jdk-21*" -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName),
        (Get-ChildItem "C:\Program Files\Java" -Directory -Filter "jdk-*" -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName)
    ) | Where-Object { $_ -and (Test-Path (Join-Path $_ "bin\java.exe")) }

    $resolved = $jdkCandidates | Select-Object -First 1
    if (-not $resolved) {
        throw "Could not find a valid JDK installation. Set JAVA_HOME and retry."
    }
    return $resolved
}

function Resolve-AndroidSdk {
    if ($env:ANDROID_HOME -and (Test-Path $env:ANDROID_HOME)) {
        return $env:ANDROID_HOME
    }
    $localProps = Join-Path $ProjectRoot "local.properties"
    if (Test-Path $localProps) {
        $sdkLine = Get-Content $localProps | Where-Object { $_ -match "^sdk\.dir=" } | Select-Object -First 1
        if ($sdkLine) {
            $raw = ($sdkLine -replace "^sdk\.dir=", "").Replace("\\:", ":").Replace("\\", "\")
            if (Test-Path $raw) { return $raw }
        }
    }
    if (Test-Path "C:\Sdks\Android") { return "C:\Sdks\Android" }
    return $null
}

$env:JAVA_HOME = Resolve-JdkHome
Write-Host "Using JAVA_HOME: $env:JAVA_HOME" -ForegroundColor Cyan

$androidSdk = Resolve-AndroidSdk
if ($androidSdk) {
    $env:ANDROID_HOME = $androidSdk
    if (-not $env:ANDROID_NDK_HOME) {
        $latestNdk = Get-ChildItem (Join-Path $androidSdk "ndk") -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            Select-Object -First 1 -ExpandProperty FullName
        if ($latestNdk) { $env:ANDROID_NDK_HOME = $latestNdk }
    }
}

# 1. Optional Rust JNI native build
if (-not $SkipRust) {
    $cargoCmd = Get-Command cargo -ErrorAction SilentlyContinue
    if ($cargoCmd -and $env:ANDROID_NDK_HOME) {
        Write-Host "==> Running Rust tests and building JNI libraries (arm64-v8a, x86_64)..." -ForegroundColor Cyan
        & cargo test --manifest-path "rust-adblock-jni\Cargo.toml"
        if ($LASTEXITCODE -ne 0) { throw "cargo test failed." }

        Push-Location "rust-adblock-jni"
        try {
            & cargo ndk -t arm64-v8a -t x86_64 -P 26 -o "..\app\src\main\jniLibs" build --release
            if ($LASTEXITCODE -ne 0) { throw "cargo ndk build failed." }
        } finally {
            Pop-Location
        }
    } else {
        Write-Host "==> Skipping Rust rebuild (cargo or ANDROID_NDK_HOME unavailable); using existing jniLibs." -ForegroundColor Yellow
    }
}

# 2. Ensure persistent release signing keystore exists (unless env vars are supplied)
$hasEnvSigning = $env:RELEASE_KEYSTORE_PATH -and $env:RELEASE_KEYSTORE_PASSWORD -and $env:RELEASE_KEY_ALIAS -and $env:RELEASE_KEY_PASSWORD
$keystorePropsPath = Join-Path $ProjectRoot "keystore.properties"
if (-not $hasEnvSigning -and -not (Test-Path $keystorePropsPath)) {
    $keystoreDir = Join-Path $ProjectRoot "keystore"
    $keystoreFile = Join-Path $keystoreDir "webapps-release.jks"
    New-Item -ItemType Directory -Force -Path $keystoreDir | Out-Null

    $alias = "webapps_release"
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $bytes = New-Object byte[] 24
    $rng.GetBytes($bytes)
    $password = [Convert]::ToBase64String($bytes) -replace '[^a-zA-Z0-9]', 'A'

    if (-not (Test-Path $keystoreFile)) {
        Write-Host "==> Generating new persistent release keystore at keystore\webapps-release.jks..." -ForegroundColor Yellow
        $keytool = Join-Path $env:JAVA_HOME "bin\keytool.exe"
        & $keytool -genkeypair -v `
            -keystore $keystoreFile `
            -alias $alias `
            -keyalg RSA `
            -keysize 2048 `
            -validity 10000 `
            -storepass $password `
            -keypass $password `
            -dname "CN=Riddhi Raman Sarkar, OU=Mobile, O=WebApps, L=Unknown, ST=Unknown, C=IN"
        if ($LASTEXITCODE -ne 0) { throw "keytool failed to generate release keystore." }
    }

    $propsLines = @(
        "storeFile=keystore/webapps-release.jks"
        "storePassword=$password"
        "keyAlias=$alias"
        "keyPassword=$password"
    )
    [System.IO.File]::WriteAllLines($keystorePropsPath, $propsLines, (New-Object System.Text.UTF8Encoding $false))

    Write-Host "IMPORTANT: Back up keystore\webapps-release.jks and keystore.properties safely. Never commit them to Git." -ForegroundColor Yellow
}

# 3. Extract versionName from app/build.gradle.kts
$appGradle = Get-Content (Join-Path $ProjectRoot "app\build.gradle.kts") -Raw
$versionName = if ($appGradle -match 'versionName\s*=\s*"([^"]+)"') { $matches[1] } else { "1.0" }
$versionCode = if ($appGradle -match 'versionCode\s*=\s*(\d+)') { $matches[1] } else { "1" }

# 4. Run Gradle release build
$gradleTasks = @()
if ($Clean) { $gradleTasks += "clean" }
$gradleTasks += "assembleRelease"
if ($Bundle) { $gradleTasks += "bundleRelease" }

Write-Host "==> Running .\gradlew.bat $($gradleTasks -join ' ')..." -ForegroundColor Cyan
& .\gradlew.bat @gradleTasks
if ($LASTEXITCODE -ne 0) { throw "Gradle release build failed." }

# 5. Copy release artifacts to root build/ folder
$outDir = Join-Path $ProjectRoot "build"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$apkSource = Join-Path $ProjectRoot "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apkSource)) {
    throw "Expected release APK not found at $apkSource"
}

$apkDest = Join-Path $outDir "app-release.apk"
$versionedApkDest = Join-Path $outDir "WebApps-v$versionName-release.apk"
Copy-Item -Path $apkSource -Destination $apkDest -Force
Copy-Item -Path $apkSource -Destination $versionedApkDest -Force

$sha256 = (Get-FileHash -Path $apkDest -Algorithm SHA256).Hash.ToLowerInvariant()
"$sha256  WebApps-v$versionName-release.apk" | Set-Content -Path (Join-Path $outDir "app-release.apk.sha256") -Encoding UTF8

if ($Bundle) {
    $aabSource = Join-Path $ProjectRoot "app\build\outputs\bundle\release\app-release.aab"
    if (Test-Path $aabSource) {
        Copy-Item -Path $aabSource -Destination (Join-Path $outDir "WebApps-v$versionName-release.aab") -Force
    }
}

$sizeMb = [Math]::Round((Get-Item $apkDest).Length / 1MB, 2)
Write-Host ""
Write-Host "Release build complete (v$versionName, versionCode=$versionCode, $sizeMb MB):" -ForegroundColor Green
Write-Host "  - $apkDest"
Write-Host "  - $versionedApkDest"
Write-Host "  - SHA256: $sha256"
