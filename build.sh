#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-/opt/homebrew/share/android-commandlinetools}"
JDK="${LUMA_JDK:-/opt/homebrew/opt/openjdk@17}"
BT="$SDK/build-tools/36.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
export JAVA_HOME="$JDK"
export PATH="$JDK/bin:$PATH"
# fireos6 serves the 1st-gen Fire TV Stick 4K (Fire OS 6, Android 7.1.2).
case "${LUMA_TARGET:-default}" in
    default) MIN_SDK=26 APK=dist/luma-tv.apk ;;
    fireos6) MIN_SDK=25 APK=dist/luma-tv-fireos6.apk ;;
    *) echo "Unknown LUMA_TARGET '$LUMA_TARGET'. Use default or fireos6." >&2; exit 2 ;;
esac
rm -rf build/classes build/generated build/dex build/resources.zip build/resources.apk build/unsigned.apk build/overlay build/overlay.zip
mkdir -p build/classes build/dex dist
GREETING="${LUMA_GREETING:-$(head -n 1 .local/greeting.txt 2>/dev/null || true)}"
GREETING="${GREETING:-Hello}"
mkdir -p build/overlay/values
python3 - "$GREETING" > build/overlay/values/greeting.xml <<'PY'
import sys, html
text = html.escape(sys.argv[1], quote=False)
for raw, escaped in (("\\", "\\\\"), ("'", "\\'"), ('"', '\\"'), ("@", "\\@"), ("?", "\\?")):
    text = text.replace(raw, escaped)
print('<resources><string name="greeting">' + text + '</string></resources>')
PY
"$BT/aapt2" compile --dir res -o build/resources.zip
"$BT/aapt2" compile --dir build/overlay -o build/overlay.zip
"$BT/aapt2" link -o build/resources.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml --min-sdk-version "$MIN_SDK" --java build/generated --auto-add-overlay build/resources.zip -R build/overlay.zip
find src build/generated -name '*.java' > build/sources.txt
javac -encoding UTF-8 --release 8 -classpath "$ANDROID_JAR" -d build/classes @build/sources.txt
find build/classes -name '*.class' > build/classes.txt
"$BT/d8" --lib "$ANDROID_JAR" --min-api "$MIN_SDK" --output build/dex @build/classes.txt
cp build/resources.apk build/unsigned.apk
(cd build/dex && zip -q -u ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
KEYSTORE="${LUMA_KEYSTORE:-.signing/local.keystore}"
if [ ! -f .signing/local.keystore ] && [ "$KEYSTORE" = .signing/local.keystore ]; then
    mkdir -p .signing
    keytool -genkeypair -keystore .signing/local.keystore -storepass android -keypass android -alias luma-local -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Luma TV, O=Local build'
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --ks-key-alias luma-local --out "$APK" build/aligned.apk
"$BT/apksigner" verify "$APK"
ls -lh "$APK"
