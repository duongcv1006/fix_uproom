# OCB — standalone Local Update

This branch is an unprivileged Android ROM inspection app. Select an A/B OTA ZIP, inspect its metadata, and open Android system update settings. Select the original ZIP again in the OEM updater if it supports Local Update. OCB does not verify signatures, install packages directly, or report system installation progress.

## Build

Install Android SDK platform 36, build-tools 37.0.0 and Java 11 or newer. Run `bash scripts/build.sh`. The standalone build explicitly compiles MainActivity and OfficialUpdateLauncher only; it excludes legacy services, AIDL, Shizuku and all assets/native libraries. Legacy files remain in the repository for reference, not in the standalone APK. Do not use the legacy integrated build script for this variant.

## Limitations

The UI is a simplified reconstruction of the original Local Update screen, not pixel-identical. ROM inspection temporarily copies the ZIP into app cache and needs sufficient free storage. Metadata is untrusted and does not establish authenticity or compatibility. The OEM updater may not expose local installation. Build and device tests are pending.
