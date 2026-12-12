#!/bin/bash
# Build and sign the APK with the Android build tools (no Gradle).
# Works on a Mac with Homebrew's SDK and on GitHub Actions (ANDROID_HOME).
#   VERSION=1.4.0 ./build.sh          version name; the version code is derived from it
#   KEYSTORE=release.keystore ...     signing key (default: soldy.keystore, created if missing)
set -euo pipefail
cd "$(dirname "$0")"
VERSION=${VERSION:-1.4.2}
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/homebrew/share/android-commandlinetools}}
BT=$SDK/build-tools/36.0.0
AJ=$SDK/platforms/android-37.0/android.jar
KEYSTORE=${KEYSTORE:-soldy.keystore}
KS_PASS=${KS_PASS:-android}
[ -d /opt/homebrew/opt/openjdk/bin ] && export PATH=/opt/homebrew/opt/openjdk/bin:$PATH

IFS=. read -r MA MI PA <<< "$VERSION"
CODE=$(( MA * 10000 + MI * 100 + ${PA:-0} ))     # 1.4.0 -> 10400

rm -rf build && mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$CODE" --version-name "$VERSION" --java build/gen build/res.zip
javac --release 17 -Xlint:-options -d build/classes -cp "$AJ" $(find src build/gen -name '*.java')
"$BT/d8" --lib "$AJ" --min-api 26 --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -qj ../base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" -alias key -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=Soldy" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" --out "build/soldy-$VERSION.apk" build/aligned.apk
rm -f build/aligned.apk
echo "Soldy $VERSION (code $CODE): build/soldy-$VERSION.apk, $(ls -l "build/soldy-$VERSION.apk" | awk '{print $5}') bytes"
