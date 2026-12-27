#!/usr/bin/env bash
# Reproduce the SDK-only debug APK. Requires Java, curl, unzip, zip and SDK 35.
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_HOME:?Set ANDROID_HOME}"
BT="$SDK/build-tools/35.0.0"
A="$SDK/platforms/android-35/android.jar"
OUT="$PWD/build/direct"
D="$OUT/deps"
rm -rf "$OUT/classes" "$OUT/dex" "$OUT/apk" "$OUT/generated"
mkdir -p "$D" "$OUT/classes" "$OUT/dex" "$OUT/apk/lib/arm64-v8a" "$OUT/generated"
BASE=https://repo.maven.apache.org/maven2
test -f "$D/ecj.jar" || curl -fL "$BASE/org/eclipse/jdt/ecj/3.38.0/ecj-3.38.0.jar" -o "$D/ecj.jar"
test -f "$D/ort.aar" || curl -fL "$BASE/com/microsoft/onnxruntime/onnxruntime-android/1.20.0/onnxruntime-android-1.20.0.aar" -o "$D/ort.aar"
unzip -oq "$D/ort.aar" -d "$D/ort"
MP3_BASE="$BASE/io/github/raphimc/jump3r/1.0.6"
test -f "$D/jump3r.jar" || curl -fL "$MP3_BASE/jump3r-1.0.6.jar" -o "$D/jump3r.jar"
test -f "$D/jump3r-sources.jar" || curl -fL "$MP3_BASE/jump3r-1.0.6-sources.jar" -o "$D/jump3r-sources.jar"
echo "f9d7a7d7913ebaaff155b2d86938e6b91796128bb532bccb13f719df24883f51  $D/jump3r.jar" | sha256sum -c -
echo "4f5e2c9b6e3f1a82d2d7d619b118265aa311dfed5f60a12c01d1283bebcd5adc  $D/jump3r-sources.jar" | sha256sum -c -
MP3_JAR="${STEMLYNX_MP3_JAR:-$D/jump3r.jar}"
mkdir -p "$OUT/codec-assets/third_party"
cp "$D/jump3r-sources.jar" "$OUT/codec-assets/third_party/jump3r-1.0.6-sources.jar"
sed 's#<manifest xmlns:android="http://schemas.android.com/apk/res/android">#<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="io.leostrange.uvr" android:versionCode="34" android:versionName="0.5.0-beta02-rc1"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="34"/>#' app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
rm -f "$OUT/res.zip" "$OUT/base.apk" "$OUT/code.jar" "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BT/aapt2" link -I "$A" --manifest "$OUT/AndroidManifest.xml" -A app/src/main/assets -A "$OUT/codec-assets" --java "$OUT/generated" -o "$OUT/base.apk" "$OUT/res.zip"
java -jar "$D/ecj.jar" -source 8 -target 8 -proc:none -bootclasspath "$A:$BT/core-lambda-stubs.jar" -cp "$D/ort/classes.jar:$MP3_JAR" -d "$OUT/classes" $(find app/src/main/java "$OUT/generated" -name '*.java')
(cd "$OUT/classes" && zip -qr "$OUT/code.jar" .)
"$BT/d8" --min-api 26 --lib "$A" --output "$OUT/dex" "$OUT/code.jar" "$D/ort/classes.jar" "$MP3_JAR"
cp "$OUT"/dex/classes*.dex "$OUT/apk/"
cp "$D"/ort/jni/arm64-v8a/*.so "$OUT/apk/lib/arm64-v8a/"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/apk"; zip -q -0 -r "$OUT/unsigned.apk" .)
"$BT/zipalign" -P 16 -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
KEY="${UVR_DEBUG_KEYSTORE:-$OUT/debug.jks}"
if [[ ! -f "$KEY" ]]; then
  keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=StemLynx,C=US'
fi
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --key-pass pass:android --out "$OUT/StemLynx-0.5.0-beta02-rc1-build34-arm64.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT/StemLynx-0.5.0-beta02-rc1-build34-arm64.apk"
"$BT/zipalign" -c -P 16 4 "$OUT/StemLynx-0.5.0-beta02-rc1-build34-arm64.apk"
