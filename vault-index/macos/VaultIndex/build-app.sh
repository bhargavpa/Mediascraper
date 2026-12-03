#!/bin/bash
# Builds VaultIndex.app — a self-contained, double-clickable macOS app bundle.
# Usage: ./build-app.sh   (run from vault-index/macos/VaultIndex/)
set -e

APP_NAME="VaultIndex"
BUILD_DIR=".build/release"
APP_BUNDLE="$APP_NAME.app"

echo "▶ Building release binary…"
swift build -c release

echo "▶ Assembling $APP_BUNDLE…"
rm -rf "$APP_BUNDLE"
mkdir -p "$APP_BUNDLE/Contents/MacOS"
mkdir -p "$APP_BUNDLE/Contents/Resources"

cp "$BUILD_DIR/$APP_NAME" "$APP_BUNDLE/Contents/MacOS/$APP_NAME"
cp Info.plist "$APP_BUNDLE/Contents/Info.plist"
[ -f AppIcon.icns ] && cp AppIcon.icns "$APP_BUNDLE/Contents/Resources/AppIcon.icns"

echo "▶ Ad-hoc code signing…"
codesign --force --deep --sign - "$APP_BUNDLE" || true

echo "✓ Done: $(pwd)/$APP_BUNDLE"
echo "  Launch with:  open $APP_BUNDLE"
