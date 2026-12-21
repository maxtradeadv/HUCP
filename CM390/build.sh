#!/bin/bash
set -eu
cd "$(dirname "$0")"
t=$(mktemp -d)
: "${BT:=/tmp/sdk/android-14}" "${JAR:=/tmp/sdk/android-9/android.jar}" "${KEY:=/tmp/test390.p12}"
if [ ! -f "$KEY" ]; then keytool -genkeypair -keystore "$KEY" -alias diag -keyalg RSA -validity 3650 -storepass android -dname CN=CM390-Diagnostic; fi
if command -v javac >/dev/null; then javac -source 8 -target 8 -classpath "$JAR" -d "$t" *.java
else java -jar /tmp/sdk/ecj.jar -8 -proc:none -classpath "$JAR" -d "$t" *.java; fi
"$BT/d8" --min-api 26 --lib "$JAR" --output "$t" "$t"/id/hu/cm390/*.class
"$BT/aapt" package -M AndroidManifest.xml -A assets -I "$JAR" -F "$t/base.apk"
(cd "$t"; zip -q base.apk classes.dex)
"$BT/zipalign" 4 "$t/base.apk" "$t/aligned.apk"
"$BT/apksigner" sign --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled false --ks "$KEY" --ks-pass pass:android --out ../CM390.apk "$t/aligned.apk"
"$BT/apksigner" verify --verbose ../CM390.apk
