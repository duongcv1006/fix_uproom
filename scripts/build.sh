#!/usr/bin/env bash
# build.sh — Build + sign X9RootOTA.apk without Gradle (aapt2 + javac + d8).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP="$ROOT/app"

SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/37.0.0"
ANDROID_JAR="$SDK/platforms/android-36/android.jar"
FRAMEWORK_AIDL="$SDK/platforms/android-36/framework.aidl"
PLATFORM_DIR="$SDK/platforms/android-36"

VERSION_CODE="${VERSION_CODE:-3002}"
VERSION_NAME="${VERSION_NAME:-3.2}"
OUT="${OUT:-$ROOT/build}"

WORK="$OUT/work"
rm -rf "$WORK"
mkdir -p "$WORK/src" "$WORK/gen" "$WORK/classes" "$WORK/dex" "$WORK/aidl" \
         "$WORK/stubs/androidx/annotation"

echo "[*] copying standalone sources"
mkdir -p "$WORK/src/com/bhlnk/ocb"
for f in MainActivity.java OfficialUpdateLauncher.java; do
  cp "$APP/src/main/java/com/bhlnk/ocb/$f" "$WORK/src/com/bhlnk/ocb/"
done

echo "[*] javac"
find "$WORK/src" "$WORK/gen" "$WORK/stubs" -name '*.java' > "$WORK/sources.txt"
javac --release 11 -nowarn -classpath "$ANDROID_JAR" -d "$WORK/classes" @"$WORK/sources.txt"

echo "[*] d8"
find "$WORK/classes" -name '*.class' > "$WORK/classes.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 30 --output "$WORK/dex" @"$WORK/classes.txt"

echo "[*] aapt2"
"$BT/aapt2" compile --dir "$APP/src/main/res" -o "$WORK/res.zip"
"$BT/aapt2" link -o "$WORK/base.apk" -I "$ANDROID_JAR" \
  --manifest "$APP/src/main/AndroidManifest.xml" \
  --min-sdk-version 30 --target-sdk-version 36 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  "$WORK/res.zip"

echo "[*] package + align"
cp "$WORK/base.apk" "$WORK/unsigned.apk"
( cd "$WORK/dex" && zip -q -X "$WORK/unsigned.apk" classes.dex )
# No native or privileged assets are packaged.
# -P 16: align uncompressed .so files to 16 KB page boundaries (Android 15+)
"$BT/zipalign" -f -P 16 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"

echo "[*] sign"
KEYSTORE="${KEYSTORE:-$HOME/.android/debug.keystore}"
STORE_PASS="${STORE_PASS:-android}"
KEY_ALIAS="${KEY_ALIAS:-androiddebugkey}"
KEY_PASS="${KEY_PASS:-android}"
if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
mkdir -p "$OUT"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$STORE_PASS" \
  --key-pass "pass:$KEY_PASS" --ks-key-alias "$KEY_ALIAS" \
  --out "$OUT/VSOCB-${VERSION_NAME}.apk" "$WORK/aligned.apk"

echo "built $OUT/VSOCB-${VERSION_NAME}.apk"
