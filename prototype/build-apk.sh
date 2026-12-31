#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" && -f ../.prototype-tools/sdk-path ]]; then
  SDK="$(cat ../.prototype-tools/sdk-path)"
fi
if [[ -z "$SDK" ]]; then
  printf 'Set ANDROID_HOME to an SDK with platforms;android-35 and build-tools;35.0.0.\n' >&2
  exit 1
fi
tools="$SDK/build-tools/35.0.0"
platform="$SDK/platforms/android-35/android.jar"
mkdir -p build/classes build/dex
javac --release 8 -classpath "$platform" -d build/classes android/src/id/couplemood/pairing/*.java
find build/classes -name '*.class' -print0 | xargs -0 "$tools/d8" --min-api 26 --lib "$platform" --output build/dex
"$tools/aapt2" link -I "$platform" --manifest android/AndroidManifest.xml -o build/prototype-unsigned.apk
(cd build/dex && zip -q -j ../prototype-unsigned.apk classes.dex)
"$tools/zipalign" -f 4 build/prototype-unsigned.apk build/prototype-aligned.apk
if [[ ! -f build/local-debug.jks ]]; then
  keytool -genkeypair -keystore build/local-debug.jks -storepass android -keypass android -alias localdebug \
    -dname 'CN=Couple Mood Local Debug' -keyalg RSA -keysize 2048 -validity 3650
fi
"$tools/apksigner" sign --ks build/local-debug.jks --ks-pass pass:android --key-pass pass:android \
  --out build/couple-mood-pairing.apk build/prototype-aligned.apk
"$tools/apksigner" verify build/couple-mood-pairing.apk
printf '%s\n' 'APK: prototype/build/couple-mood-pairing.apk'
