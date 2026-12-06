param(
    [ValidateSet("debug", "release", "")]
    [string]$Variant = ""
)

$PackageName = "com.webapp.riddhiramansarkar.com"

function Resolve-Adb {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidates = @()
    if ($env:ANDROID_HOME) { $candidates += Join-Path $env:ANDROID_HOME "platform-tools\adb.exe" }
    if ($env:ANDROID_SDK_ROOT) { $candidates += Join-Path $env:ANDROID_SDK_ROOT "platform-tools\adb.exe" }
    if ($env:LOCALAPPDATA) { $candidates += Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe" }

    if (Test-Path "local.properties") {
        $sdkLine = Get-Content "local.properties" | Where-Object { $_ -match "^sdk\.dir\s*=" } | Select-Object -First 1
        if ($sdkLine) {
            $sdkDir = ($sdkLine -replace "^sdk\.dir\s*=\s*", "").Trim() -replace "\\\\", "\" -replace "\\:", ":"
            $candidates += Join-Path $sdkDir "platform-tools\adb.exe"
        }
    }

    foreach ($path in $candidates) {
        if (Test-Path $path) { return $path }
    }
    return $null
}

$AdbExe = Resolve-Adb
if (-not $AdbExe) {
    Write-Error "Could not find 'adb'. Add Android SDK platform-tools to PATH or set ANDROID_HOME."
    exit 1
}

# 1. Select build variant
if ([string]::IsNullOrWhiteSpace($Variant)) {
    Write-Host "Select build variant:"
    Write-Host "  1) debug"
    Write-Host "  2) release"
    $choice = Read-Host "Enter choice [1/2] (default: 1)"
    if ($choice -eq "2" -or $choice.ToLower() -eq "release") {
        $Variant = "release"
    } else {
        $Variant = "debug"
    }
}

# 2. Discover connected ADB devices
$adbOutput = & $AdbExe devices 2>&1
if ($LASTEXITCODE -ne 0) {
    Write-Error "Failed to run 'adb devices': $adbOutput"
    exit 1
}

$devices = @()
foreach ($line in ($adbOutput | Select-Object -Skip 1)) {
    $trimmed = $line.Trim()
    if ($trimmed -match "^(\S+)\s+device$") {
        $devices += $matches[1]
    }
}

if ($devices.Count -eq 0) {
    Write-Error "No connected ADB devices found. Connect a device or start an emulator."
    exit 1
}

if ($devices.Count -eq 1) {
    $selectedDevice = $devices[0]
    Write-Host "Using default ADB device: $selectedDevice"
} else {
    Write-Host "Select ADB device:"
    for ($i = 0; $i -lt $devices.Count; $i++) {
        Write-Host "  $($i + 1)) $($devices[$i])"
    }
    $devChoice = Read-Host "Enter device number [1-$($devices.Count)]"
    $idx = 0
    if (-not [int]::TryParse($devChoice, [ref]$idx) -or $idx -lt 1 -or $idx -gt $devices.Count) {
        Write-Error "Invalid device selection."
        exit 1
    }
    $selectedDevice = $devices[$idx - 1]
}

# 3. Build and install selected variant
if ($Variant -eq "release") {
    Write-Host "`nRunning '.\gradlew.bat assembleRelease'..."
    & .\gradlew.bat assembleRelease
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Gradle task 'assembleRelease' failed with exit code $LASTEXITCODE."
        exit $LASTEXITCODE
    }
    $apkFile = Get-ChildItem -Path "app\build\outputs\apk\release" -Filter "*.apk" | Select-Object -First 1
    if (-not $apkFile) {
        Write-Error "No release APK found in app\build\outputs\apk\release."
        exit 1
    }
    Write-Host "Installing $($apkFile.Name) on '$selectedDevice'..."
    & $AdbExe -s $selectedDevice install -r $apkFile.FullName
    if ($LASTEXITCODE -ne 0) {
        Write-Error "adb install failed with exit code $LASTEXITCODE."
        exit $LASTEXITCODE
    }
} else {
    Write-Host "`nRunning '.\gradlew.bat installDebug' for device '$selectedDevice'..."
    $env:ANDROID_SERIAL = $selectedDevice
    & .\gradlew.bat installDebug
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Gradle task 'installDebug' failed with exit code $LASTEXITCODE."
        exit $LASTEXITCODE
    }
}

# 4. Launch app
Write-Host "`nLaunching $PackageName on $selectedDevice..."
& $AdbExe -s $selectedDevice shell am start -n "$PackageName/.MainActivity" | Out-Null

# 5. Clear old logs and stream Warnings & Errors (*:W)
Write-Host "`nStreaming Warnings & Errors (*:W) from '$selectedDevice' (Ctrl+C to stop)...`n"
& $AdbExe -s $selectedDevice logcat -c
& $AdbExe -s $selectedDevice logcat "*:W"
