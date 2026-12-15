#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export PATH="${BUILD_TOOLS:-$sdk/build-tools/34.0.0}:$PATH"
jar="${ANDROID_JAR:-$sdk/platforms/android-30/android.jar}"
test -f "$jar" || { echo "Missing Android SDK: $jar" >&2; exit 1; }
mkdir -p build
tmp=$(mktemp -d build/tmp.XXXXXXXX)
trap 'rm -rf "$tmp"' EXIT
aapt2 compile --dir res -o "$tmp/res.zip"
aapt2 link -I "$jar" --manifest AndroidManifest.xml -o "$tmp/raw.apk" "$tmp/res.zip"
javac -encoding UTF-8 --release 8 -classpath "$jar" -d "$tmp/classes" Dim.java Recovery.java Control.java
d8 --min-api 26 --lib "$jar" --output "$tmp" "$tmp"/classes/local/s55/dim/*.class
(cd "$tmp"; zip -q raw.apk classes.dex)
zipalign -f 4 "$tmp/raw.apk" "$tmp/aligned.apk"
apksigner sign --ks "${S55_KEYSTORE:-.signing/local.jks}" --out build/S55.apk "$tmp/aligned.apk"
apksigner verify build/S55.apk
echo "Verified build/S55.apk"
