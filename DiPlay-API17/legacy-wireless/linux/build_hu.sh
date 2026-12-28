#!/usr/bin/env bash
# Run from a legacy-wireless checkout with the Linux toolchain from HUCP.md.
set -euo pipefail
cd "$(dirname "$0")/.."
tc=${DIPLAY_TOOLCHAIN:?}
bt=${DIPLAY_BUILD_TOOLS:?}
out=${DIPLAY_BUILD:-"$PWD/build/hu"}
mkdir -p "$out"/{generated,classes,dex}
android="$tc/android17.jar"
stdlib=("$tc"/kotlin22/kotlin-stdlib-*.jar)
deps=("${stdlib[0]}" "${DIPLAY_ANNOTATIONS:?}" "$tc"/{bcprov,bctls,bcutil}.jar)
cp=$(IFS=:; echo "${deps[*]}")
stage=${1:-all}
if [[ "$stage" == all || "$stage" == kotlin ]]; then
  "$bt/aapt" package -f -m -J "$out/generated" -M AndroidManifest.xml -S res -A assets \
    -I "${DIPLAY_RESOURCE_ANDROID_JAR:?}" -F "$out/base.apk"
  find src "$out/generated" -type f \( -name '*.kt' -o -name '*.java' \) -print | sort > "$out/core.args"
  java -Xmx2400m -cp "$tc/kotlin22/*:$DIPLAY_ANNOTATIONS" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
    -no-stdlib -no-reflect -jvm-target 1.8 -Xlambdas=class -classpath "$android:$cp" \
    -d "$out/core.jar" @"$out/core.args"
fi
if [[ "$stage" == all || "$stage" == java ]]; then
  find src "$out/generated" -type f -name '*.java' -print | sort > "$out/java.args"
  javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$android" \
    -classpath "$out/core.jar:$cp" -d "$out/classes" @"$out/java.args"
  jar cf "$out/java.jar" -C "$out/classes" .
fi
if [[ "$stage" == all || "$stage" == dex ]]; then
  java -Xmx2800m -cp "${DIPLAY_R8:?}" com.android.tools.r8.R8 --release --min-api 17 \
    --lib "$android" --pg-conf proguard.pro --output "$out/dex" --pg-map-output "$out/mapping.txt" \
    "$out/core.jar" "$out/java.jar" "${deps[@]}"
fi
if [[ "$stage" == all || "$stage" == apk ]]; then
  python3 - "$out" <<'PY'
from pathlib import Path
import shutil, sys, zipfile
out = Path(sys.argv[1])
shutil.copyfile(out/'base.apk', out/'unsigned.apk')
with zipfile.ZipFile(out/'unsigned.apk', 'a', compression=zipfile.ZIP_DEFLATED) as apk:
    dex = out/'dex/classes.dex'
    if list(dex.parent.glob('*.dex')) != [dex] or not dex.read_bytes().startswith(b'dex\n035\0'):
        raise ValueError("Expected a single DEX 035 file")
    apk.write(dex, dex.name)
    for name in ('libdiplayusb.so', 'libdiplay_mic_opus.so', 'libdiplay_call_echo.so'):
        lib = out/'libs'/name
        data = lib.read_bytes()
        if not data.startswith(b'\x7fELF\x01\x01') or data[18:20] != b'\x28\x00':
            raise ValueError(f"Expected an ARMv7 library: {name}")
        apk.write(lib, 'lib/armeabi-v7a/'+name)
PY
  "$bt/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
  apk="$out/DiPlay-Wireless-CM390.apk"
  "$bt/apksigner" sign --ks "${DIPLAY_SIGNING_KEYSTORE:?}" --ks-key-alias "${DIPLAY_SIGNING_ALIAS:?}" \
    --ks-pass env:DIPLAY_SIGNING_STORE_PASSWORD --key-pass env:DIPLAY_SIGNING_KEY_PASSWORD \
    --min-sdk-version 17 --v1-signing-enabled true --v2-signing-enabled true \
    --v3-signing-enabled false --v4-signing-enabled false --out "$apk" "$out/aligned.apk"
  "$bt/zipalign" -c 4 "$apk"
  "$bt/apksigner" verify --min-sdk-version 17 --verbose --print-certs "$apk"
  "$bt/aapt" dump badging "$apk"
  sha256sum "$apk"
fi
