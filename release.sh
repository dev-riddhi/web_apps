#!/usr/bin/env bash
set -e

echo "============================================================"
echo " WebApps Local Build & GitHub Release System"
echo "============================================================"

VERSION_CODE=$(grep -E 'versionCode\s*=\s*' app/build.gradle.kts | head -n1 | sed -E 's/.*versionCode\s*=\s*([0-9]+).*/\1/')
VERSION_NAME=$(grep -E 'versionName\s*=\s*' app/build.gradle.kts | head -n1 | sed -E 's/.*versionName\s*=\s*"([^"]+)".*/\1/')
TAG_NAME="v${VERSION_NAME}"

echo "[1/5] Building Release Package v${VERSION_NAME} (Build ${VERSION_CODE})..."
./gradlew assembleRelease

APK_PATH="app/build/outputs/apk/release/app-release.apk"
if [ ! -f "$APK_PATH" ]; then
    echo "Error: Release APK not found at $APK_PATH"
    exit 1
fi

echo "[2/5] Calculating SHA-256 Checksum..."
SHA256=$(sha256sum "$APK_PATH" | cut -d' ' -f1 | tr '[:upper:]' '[:lower:]')
echo "      APK SHA-256: $SHA256"

echo "[3/5] Generating update.json Metadata..."
DOWNLOAD_URL="https://github.com/dev-riddhi/web_apps/releases/download/${TAG_NAME}/app-release.apk"
RELEASE_NOTES="Release ${TAG_NAME} - Native Rust adblocking, in-app GitHub update system, and performance improvements."

cat <<EOF > update.json
{
  "packageName": "com.webapp.riddhiramansarkar.com",
  "name": "WebApps",
  "description": "Lightweight Material 3 Expressive Android WebApp launcher and WebView browser with native Rust adblocking, biometric site security, and background media playback.",
  "versionCode": ${VERSION_NAME},
  "sha256": "${SHA256}",
  "iconUrl": "https://raw.githubusercontent.com/dev-riddhi/web_apps/main/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
  "downloadUrl": "${DOWNLOAD_URL}",
  "releaseNotes": "${RELEASE_NOTES}"
}
EOF

echo "[4/5] Publishing Release ${TAG_NAME} to GitHub..."
REPO="dev-riddhi/web_apps"

if gh release view "${TAG_NAME}" --repo "$REPO" >/dev/null 2>&1; then
    echo "      Release ${TAG_NAME} already exists. Uploading updated assets..."
    gh release upload "${TAG_NAME}" "$APK_PATH" update.json --repo "$REPO" --clobber
else
    echo "      Creating release ${TAG_NAME}..."
    gh release create "${TAG_NAME}" "$APK_PATH" update.json --repo "$REPO" --title "Release ${TAG_NAME}" --notes "${RELEASE_NOTES}"
fi

echo "============================================================"
echo " SUCCESSFULLY PUBLISHED RELEASE ${TAG_NAME} TO GITHUB!"
echo "============================================================"
