#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$PWD"
APK_VERSION=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' app/src/main/AndroidManifest.xml)
WITH_GBA="${RETROLAN_GBA:-0}"
if [[ "$WITH_GBA" == 1 ]]; then APK_VERSION="${RETROLAN_VERSION:-0.5.0-dev}"; fi
APK_GBA_VERSION_CODE="${RETROLAN_VERSION_CODE:-7}"
[[ "$APK_GBA_VERSION_CODE" =~ ^[1-9][0-9]*$ ]]
APK_NAME="RetroLAN-${APK_VERSION/0.1.0-dev/0.1-dev}.apk"
TOOLS="${RETROLAN_TOOLS:-/tmp/retrolan-tools}"
: "${ANDROID_JAR:=$TOOLS/android-4.4.2/android.jar}"
: "${ANDROID_BUILD_TOOLS:=$TOOLS/android-15}"
: "${ECJ_JAR:=$TOOLS/ecj.jar}"
: "${ANDROID_NDK_HOME:=$TOOLS/ndk}"
export ANDROID_NDK_HOME
for f in "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS/aapt2" "$ANDROID_BUILD_TOOLS/d8" "$ECJ_JAR"; do
  if [[ ! -r "$f" ]]; then printf 'Missing build dependency: %s\n' "$f" >&2; exit 1; fi
done
if [[ "${SKIP_NATIVE:-0}" != 1 ]]; then ./scripts/build-native.sh; fi
test -s app/src/main/jniLibs/armeabi-v7a/libretrolan.so
test -s app/src/main/assets/index.html
OUT="$ROOT/build/apk"
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/stage" "$OUT/dex"
cp -r app/src/main/assets "$OUT/assets"
cp app/src/main/AndroidManifest.xml "$OUT/AndroidManifest.xml"
if [[ "$WITH_GBA" == 1 ]]; then
  test -s app/src/main/jniLibs/armeabi-v7a/libretrolan_mgba.so
  test -s app/src/main/jniLibs/x86/libretrolan_mgba.so
  printf '%s\n' 'gba' > "$OUT/assets/gba-enabled"
  cp app/src/main/cpp/mGBA-LICENSE.txt "$OUT/assets/licenses/"
  sed -i -e 's/android:versionCode="3"/android:versionCode="'"$APK_GBA_VERSION_CODE"'"/' -e 's/android:versionName="0.2.0-dev"/android:versionName="'"$APK_VERSION"'"/' "$OUT/AndroidManifest.xml"
else
  rm -f "$OUT/assets/catalog/gba.tsv.gz" "$OUT/assets/catalog/gba-art.tsv.gz" "$OUT/assets/catalog/gba-codes.tsv.gz"
fi
# Test fixtures are explicit and never used for release packaging.
if [[ -n "${RETROLAN_TEST_ASSETS:-}" ]]; then
  cp -r "$RETROLAN_TEST_ASSETS"/. "$OUT/assets/"
  APK_NAME="RetroLAN-test-$APK_VERSION.apk"
fi
"$ANDROID_BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$ANDROID_BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$OUT/AndroidManifest.xml" -A "$OUT/assets" -o "$OUT/unsigned.apk" "$OUT/res.zip"
find app/src/main/java third_party/java -name '*.java' | LC_ALL=C sort > "$OUT/sources.txt"
java -jar "$ECJ_JAR" -1.8 -proc:none -nowarn -encoding UTF-8 -bootclasspath "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"
(cd "$OUT/classes"; zip -q -r "$OUT/classes.jar" .)
"$ANDROID_BUILD_TOOLS/d8" --min-api 19 --lib "$ANDROID_JAR" --output "$OUT/dex" "$OUT/classes.jar"
cp "$OUT/dex/classes.dex" "$OUT/stage/"
cp -r app/src/main/jniLibs "$OUT/stage/lib"
if [[ "$WITH_GBA" != 1 ]]; then find "$OUT/stage/lib" -name 'libretrolan_mgba.so' -delete; fi
(cd "$OUT/stage"; zip -q -0 -r "$OUT/unsigned.apk" classes.dex lib)
"$ANDROID_BUILD_TOOLS/zipalign" -p -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
# Development signature only. Set RETROLAN_KEYSTORE and RETROLAN_KEYPASS to use another key.
KEY="${RETROLAN_KEYSTORE:-$ROOT/build/retrolan-dev.jks}"
export RETROLAN_KEYPASS="${RETROLAN_KEYPASS:-android}"
if [[ ! -e "$KEY" ]]; then
  keytool -genkeypair -keystore "$KEY" -storetype JKS -storepass:env RETROLAN_KEYPASS -keypass:env RETROLAN_KEYPASS -alias retrolan -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=RetroLAN Development"
fi
"$ANDROID_BUILD_TOOLS/apksigner" sign --ks "$KEY" --ks-key-alias retrolan --ks-pass env:RETROLAN_KEYPASS --key-pass env:RETROLAN_KEYPASS --min-sdk-version 19 --v1-signing-enabled true --v2-signing-enabled true --out "$ROOT/build/$APK_NAME" "$OUT/aligned.apk"
"$ANDROID_BUILD_TOOLS/apksigner" verify --min-sdk-version 19 --verbose "$ROOT/build/$APK_NAME"
"$ANDROID_BUILD_TOOLS/aapt" dump badging "$ROOT/build/$APK_NAME" | grep -E "package:|sdkVersion:|targetSdkVersion:|native-code:"
