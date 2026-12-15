---
name: install-release
description: Install Jarngreipr's local hidden release APK on the connected device. Use when the user says "install release".
---

# Install release

APK: `app/hidden/release/app-hidden-release.apk`.

1. Check it's signed (`apksigner verify --print-certs <apk>` from the Android SDK `build-tools`).
2. Not signed:
   - If you can sign it yourself (keystore `/Users/brianjr/Desktop/jks/jarngreipr.jks` exists, `zipalign` and `apksigner` are available, and you have the alias and passwords), zipalign, sign, verify, then install. No need to ask.
   - Otherwise ask "Did you already sign the APK on your side?" If no, stop and let the user sign it.
3. `adb install -r app/hidden/release/app-hidden-release.apk`. On a signature mismatch, stop and ask. Never uninstall.
