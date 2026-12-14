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
mkdir -p "$APP_BUNDLE/Contents/Frameworks"

cp "$BUILD_DIR/$APP_NAME" "$APP_BUNDLE/Contents/MacOS/$APP_NAME"
cp Info.plist "$APP_BUNDLE/Contents/Info.plist"
[ -f AppIcon.icns ] && cp AppIcon.icns "$APP_BUNDLE/Contents/Resources/AppIcon.icns"
[ -f "Sources/VaultIndex/Resources/curated_folders.json" ] && cp "Sources/VaultIndex/Resources/curated_folders.json" "$APP_BUNDLE/Contents/Resources/curated_folders.json"
if [ -d "$BUILD_DIR/VaultIndex_VaultIndex.bundle" ]; then
    ditto "$BUILD_DIR/VaultIndex_VaultIndex.bundle" "$APP_BUNDLE/Contents/Resources/VaultIndex_VaultIndex.bundle"
fi

VLCKIT_FW=".build/artifacts/vlckit-spm/VLCKit-all/VLCKit-all.xcframework/macos-arm64_x86_64/VLCKit.framework"
if [ -d "$VLCKIT_FW" ]; then
    echo "▶ Embedding VLCKit.framework…"
    ditto "$VLCKIT_FW" "$APP_BUNDLE/Contents/Frameworks/VLCKit.framework"
    codesign --force --deep --sign - "$APP_BUNDLE/Contents/Frameworks/VLCKit.framework" || true
fi

echo "▶ Ad-hoc code signing…"
codesign --force --deep --sign - "$APP_BUNDLE" || true

echo "✓ Done: $(pwd)/$APP_BUNDLE"
echo "  Launch with:  open $APP_BUNDLE"
