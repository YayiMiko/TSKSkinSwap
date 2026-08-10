# Android Phone-Only Updater Prototype

This project is the phone-only successor to the Windows/ADB installer. It is not a public release yet.

The updater discovers the official game APK without asking ordinary users to navigate Android file paths. It checks, in order:

1. an APK opened or shared directly with the updater;
2. the currently installed official single-APK package;
3. recent APK files under the public Download directory.

Candidates must match the official package and the official signer learned from an installed official copy. The updater then injects the standalone TskSkinSwap Frida runtime, downloads Frida Gadget 17.16.4 from the official Frida release with pinned SHA-256 checks, signs with a device-local Android Keystore key, validates the result, and opens the system installer.

The embedded runtime can derive high-quality adult transformation Addressable keys when no current `mappings.json` exists. Missing transformation bundles are therefore fetched by the game's own Addressables system instead of being copied from a PC.

## Build

Build `android/dist/tskskinswap.js` first, then run Gradle with Android SDK 35 and JDK 17:

```powershell
.\Build-Android-Updater.ps1
```

The debug APK is written to `android-updater/app/build/outputs/apk/debug/app-debug.apk`.

## Current Safety Boundary

Android cannot overwrite the initially installed official app with a differently signed APK. The prototype detects that first-migration case and stops without uninstalling the game, protecting the existing multi-gigabyte data directory. A tested one-time migration path is still required before this updater can replace the PC-assisted public installer. Subsequent official APK updates can be patched and installed normally once the game uses the updater's stable device-local signer.
