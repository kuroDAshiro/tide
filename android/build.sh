#!/usr/bin/env bash
# Builds dist/tide.apk from the web app in the folder above.
# Needs (Ubuntu): android-sdk-platform-23 aapt zipalign apksigner dalvik-exchange, and a JDK.
# Signing: set TIDE_KEYSTORE (path to .jks) and TIDE_KS_PASS (its password).
# Updates must be signed with the SAME keystore, or Android refuses to install them over the old app.
set -euo pipefail
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
: "${TIDE_KEYSTORE:?Set TIDE_KEYSTORE to your keystore file}"
: "${TIDE_KS_PASS:?Set TIDE_KS_PASS to the keystore password}"

rm -rf build && mkdir -p build/gen build/classes build/assets/www build/dex dist
cp ../index.html ../manifest.webmanifest ../sw.js build/assets/www/
cp -r ../icons build/assets/www/

aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$JAR"
javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$JAR" -d build/classes \
  build/gen/app/tide/player/R.java src/app/tide/player/*.java
dalvik-exchange --dex --min-sdk-version=24 --output=build/dex/classes.dex build/classes

aapt package -f -M AndroidManifest.xml -S res -A build/assets -I "$JAR" -0 arsc -F build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
zipalign -p -f 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks "$TIDE_KEYSTORE" --ks-pass env:TIDE_KS_PASS --ks-key-alias tide --out dist/tide.apk build/aligned.apk
apksigner verify --print-certs dist/tide.apk | head -2
ls -l dist/tide.apk
