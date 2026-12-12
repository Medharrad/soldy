#!/bin/bash
# Build and sign the APK with the Android build tools (no Gradle).
set -euo pipefail
cd "$(dirname "$0")"
SDK=/opt/homebrew/share/android-commandlinetools
BT=$SDK/build-tools/36.0.0
AJ=$SDK/platforms/android-37.0/android.jar
export PATH=/opt/homebrew/opt/openjdk/bin:$PATH
rm -rf build && mkdir -p build/gen build/classes build/dex
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I $AJ --manifest AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 3 --version-name 1.2 --java build/gen build/res.zip
javac --release 17 -Xlint:-options -d build/classes -cp $AJ $(find src build/gen -name '*.java')
$BT/d8 --lib $AJ --min-api 26 --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -qj ../base.apk classes.dex)
$BT/zipalign -f 4 build/base.apk build/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias key -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=InwiBalance" >/dev/null 2>&1
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out build/inwi-balance.apk build/aligned.apk
ls -l build/inwi-balance.apk
