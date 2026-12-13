#!/usr/bin/env bash
# Compila o app Janela Simulado sem Gradle, usando so as ferramentas do SDK.
set -e

SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/35.0.0"
AJ="$SDK/platforms/android-35/android.jar"
MIN_SDK=24
KEYSTORE="debug.keystore"

rm -rf out
mkdir -p out/res out/gen out/classes

echo "1/6 recursos"
"$BT/aapt2" compile --dir res -o out/res.zip

echo "2/6 link"
"$BT/aapt2" link \
  -o out/app.unsigned.apk \
  -I "$AJ" \
  --manifest AndroidManifest.xml \
  --java out/gen \
  --min-sdk-version "$MIN_SDK" \
  --target-sdk-version 35 \
  out/res.zip

echo "3/6 java"
javac -nowarn -source 8 -target 8 \
  -bootclasspath "$AJ:$BT/core-lambda-stubs.jar" \
  -d out/classes $(find java out/gen -name '*.java')

echo "4/6 dex"
jar cf out/classes.jar -C out/classes .
"$BT/d8" --lib "$AJ" --min-api "$MIN_SDK" --output out out/classes.jar
(cd out && zip -q app.unsigned.apk classes.dex)

echo "5/6 alinhar"
"$BT/zipalign" -f 4 out/app.unsigned.apk out/app.aligned.apk

echo "6/6 assinar"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Debug" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out out/app.apk out/app.aligned.apk

echo "OK: $(pwd)/out/app.apk"
