#!/usr/bin/env bash
set -euo pipefail

VARIANT="${1:-}"
PACKAGE_NAME="com.webapp.riddhiramansarkar.com"

resolve_adb() {
  if command -v adb >/dev/null 2>&1; then
    command -v adb
    return 0
  fi

  local candidates=()
  if [[ -n "${ANDROID_HOME:-}" ]]; then
    candidates+=("${ANDROID_HOME}/platform-tools/adb")
  fi
  if [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then
    candidates+=("${ANDROID_SDK_ROOT}/platform-tools/adb")
  fi
  if [[ -n "${HOME:-}" ]]; then
    candidates+=("${HOME}/Android/Sdk/platform-tools/adb")
    candidates+=("${HOME}/Library/Android/sdk/platform-tools/adb")
  fi
  if [[ -f "local.properties" ]]; then
    local sdk_dir
    sdk_dir=$(grep -E '^sdk\.dir=' local.properties | head -n1 | cut -d'=' -f2- | sed 's/\\\\/\//g; s/\\:/:/g' | tr -d '\r')
    if [[ -n "$sdk_dir" ]]; then
      candidates+=("${sdk_dir}/platform-tools/adb")
    fi
  fi

  for path in "${candidates[@]}"; do
    if [[ -x "$path" ]]; then
      echo "$path"
      return 0
    fi
  done
  return 1
}

ADB_EXE="$(resolve_adb || true)"
if [[ -z "$ADB_EXE" ]]; then
  echo "Error: Could not find 'adb'. Add Android SDK platform-tools to PATH or set ANDROID_HOME." >&2
  exit 1
fi

# 1. Select build variant
if [[ -z "$VARIANT" ]]; then
  echo "Select build variant:"
  echo "  1) debug"
  echo "  2) release"
  read -r -p "Enter choice [1/2] (default: 1): " choice
  if [[ "$choice" == "2" || "${choice,,}" == "release" ]]; then
    VARIANT="release"
  else
    VARIANT="debug"
  fi
elif [[ "$VARIANT" != "debug" && "$VARIANT" != "release" ]]; then
  echo "Error: Invalid variant '$VARIANT'. Use 'debug' or 'release'." >&2
  exit 1
fi

# 2. Discover connected ADB devices
mapfile -t DEVICES < <("$ADB_EXE" devices | awk 'NR>1 && $2=="device" {print $1}')

if [[ ${#DEVICES[@]} -eq 0 ]]; then
  echo "Error: No connected ADB devices found. Connect a device or start an emulator." >&2
  exit 1
fi

if [[ ${#DEVICES[@]} -eq 1 ]]; then
  SELECTED_DEVICE="${DEVICES[0]}"
  echo "Using default ADB device: $SELECTED_DEVICE"
else
  echo "Select ADB device:"
  for i in "${!DEVICES[@]}"; do
    echo "  $((i + 1))) ${DEVICES[$i]}"
  done
  read -r -p "Enter device number [1-${#DEVICES[@]}]: " dev_choice
  if ! [[ "$dev_choice" =~ ^[0-9]+$ ]] || (( dev_choice < 1 || dev_choice > ${#DEVICES[@]} )); then
    echo "Error: Invalid device selection." >&2
    exit 1
  fi
  SELECTED_DEVICE="${DEVICES[$((dev_choice - 1))]}"
fi

# 3. Build and install selected variant
if [[ "$VARIANT" == "release" ]]; then
  echo -e "\nRunning './gradlew assembleRelease'..."
  ./gradlew assembleRelease
  APK_FILE=$(find app/build/outputs/apk/release -maxdepth 1 -name '*.apk' | head -n1)
  if [[ -z "$APK_FILE" ]]; then
    echo "Error: No release APK found in app/build/outputs/apk/release." >&2
    exit 1
  fi
  echo "Installing $(basename "$APK_FILE") on '$SELECTED_DEVICE'..."
  "$ADB_EXE" -s "$SELECTED_DEVICE" install -r "$APK_FILE"
else
  echo -e "\nRunning './gradlew installDebug' for device '$SELECTED_DEVICE'..."
  ANDROID_SERIAL="$SELECTED_DEVICE" ./gradlew installDebug
fi

# 4. Launch app
echo -e "\nLaunching $PACKAGE_NAME on $SELECTED_DEVICE..."
"$ADB_EXE" -s "$SELECTED_DEVICE" shell am start -n "${PACKAGE_NAME}/.MainActivity" >/dev/null

# 5. Clear old logs and stream Warnings & Errors (*:W)
echo -e "\nStreaming Warnings & Errors (*:W) from '$SELECTED_DEVICE' (Ctrl+C to stop)...\n"
"$ADB_EXE" -s "$SELECTED_DEVICE" logcat -c
"$ADB_EXE" -s "$SELECTED_DEVICE" logcat "*:W"
