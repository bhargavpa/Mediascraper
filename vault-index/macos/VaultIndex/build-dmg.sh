#!/bin/bash
# Builds VaultIndex.app and packages it into a distributable VaultIndex.dmg
# with a drag-to-Applications layout. Pure built-in tooling (hdiutil) — no deps.
# Usage: ./build-dmg.sh   (run from vault-index/macos/VaultIndex/)
set -e

APP_NAME="VaultIndex"
VOL_NAME="VaultIndex"
DMG_NAME="VaultIndex.dmg"
APP_BUNDLE="$APP_NAME.app"
STAGING="dmg-staging"

# 1. Build the signed .app bundle
./build-app.sh

# 2. Stage the DMG contents: the app + a symlink to /Applications
echo "▶ Staging DMG contents…"
rm -rf "$STAGING" "$DMG_NAME"
mkdir -p "$STAGING"
cp -R "$APP_BUNDLE" "$STAGING/"
ln -s /Applications "$STAGING/Applications"

# 3. Build a compressed, read-only DMG directly from the folder
echo "▶ Creating $DMG_NAME…"
hdiutil create \
  -volname "$VOL_NAME" \
  -srcfolder "$STAGING" \
  -ov -format UDZO \
  "$DMG_NAME"

# 4. Clean up staging
rm -rf "$STAGING"

echo ""
echo "✓ Done: $(pwd)/$DMG_NAME"
echo "  Double-click it, then drag VaultIndex to Applications."
