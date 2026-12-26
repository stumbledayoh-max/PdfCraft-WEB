#!/usr/bin/env bash
# Manual API-34 build for environments without a complete Android SDK/Gradle.
# Required environment: JAVA, ANDROID_JAR, AAPT2, DX_JAR, JAVAC_TOOLS_JAR,
# APKSIGNER_JAR, KEYSTORE and KEYSTORE_PASSWORD. KEY_ALIAS defaults to boardcraft.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
: "${JAVA:?set JAVA}"
: "${ANDROID_JAR:?set ANDROID_JAR}"
: "${AAPT2:?set AAPT2}"
: "${DX_JAR:?set DX_JAR}"
: "${JAVAC_TOOLS_JAR:?set JAVAC_TOOLS_JAR}"
: "${APKSIGNER_JAR:?set APKSIGNER_JAR}"
: "${KEYSTORE:?set KEYSTORE}"
: "${KEYSTORE_PASSWORD:?set KEYSTORE_PASSWORD}"
KEY_ALIAS="${KEY_ALIAS:-boardcraft}"
AAR="$ROOT/app/libs/Pojlib-release.aar"
WORK="${TMPDIR:-/tmp}/boardcraft-build"
OUT="$ROOT/dist/BoardCraft-1.0.0.apk"
# Clean generated outputs only; KEYSTORE may intentionally live in this directory.
rm -rf "$WORK/gen" "$WORK/classes" "$WORK/libs"
rm -f "$WORK/res.zip" "$WORK/resources.apk" "$WORK/app-classes.jar" \
  "$WORK/pojlib-classes.jar" "$WORK/classes.dex" "$WORK/BoardCraft-unsigned.apk" \
  "$WORK/sources.txt"
mkdir -p "$WORK/gen" "$WORK/classes" "$WORK/libs" "$ROOT/dist"

"$AAPT2" compile --dir "$ROOT/app/src/main/res" -o "$WORK/res.zip"
"$AAPT2" link --auto-add-overlay -o "$WORK/resources.apk" \
  -I "$ANDROID_JAR" --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  -R "$WORK/res.zip" --java "$WORK/gen" --min-sdk-version 29 \
  --target-sdk-version 34 --version-code 1 --version-name 1.0.0

# Unpack the AAR classes.jar into a normal jar accepted by dx.
python3 - "$AAR" "$WORK/pojlib-classes.jar" <<'PY'
import io, sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as aar:
    data = aar.read('classes.jar')
with zipfile.ZipFile(io.BytesIO(data)) as classes, zipfile.ZipFile(sys.argv[2], 'w') as out:
    for info in classes.infolist():
        out.writestr(info, classes.read(info.filename))
PY

CP="$ANDROID_JAR:$WORK/pojlib-classes.jar:$ROOT/app/libs/unity-classes.jar:$ROOT/app/libs/gson-2.10.1.jar:$ROOT/app/libs/guava-29.0-android.jar:$ROOT/app/libs/annotation-1.7.1.jar"
find "$ROOT/app/src/main/java" "$WORK/gen" -name '*.java' > "$WORK/sources.txt"
"$JAVA" -cp "$JAVAC_TOOLS_JAR" com.sun.tools.javac.Main \
  -encoding UTF-8 -source 1.8 -target 1.8 -bootclasspath "$ANDROID_JAR" \
  -classpath "$CP" -d "$WORK/classes" @"$WORK/sources.txt"

python3 - "$ROOT" "$WORK" <<'PY'
import os, sys, zipfile
root, work = sys.argv[1:]
with zipfile.ZipFile(work + '/app-classes.jar', 'w', zipfile.ZIP_DEFLATED) as z:
    for base, dirs, files in os.walk(work + '/classes'):
        for name in files:
            path = os.path.join(base, name)
            z.write(path, os.path.relpath(path, work + '/classes'))
files = [
    root + '/app/libs/unity-classes.jar',
    root + '/app/libs/gson-2.10.1.jar',
    root + '/app/libs/guava-29.0-android.jar',
    work + '/pojlib-classes.jar',
    work + '/app-classes.jar',
]
for path in files:
    dest = os.path.join(work + '/libs', os.path.basename(path))
    with zipfile.ZipFile(path) as source, zipfile.ZipFile(dest, 'w', zipfile.ZIP_DEFLATED) as target:
        for info in source.infolist():
            name = info.filename
            # Old dx cannot parse Java 9 module-info class files.
            if name.startswith('META-INF/versions/') or name.endswith('module-info.class') or name == 'META-INF/INDEX.LIST':
                continue
            target.writestr(info, source.read(name))
PY

"$JAVA" -jar "$DX_JAR" --dex --no-strict --min-sdk-version=29 \
  --output="$WORK/classes.dex" \
  "$WORK/libs/app-classes.jar" "$WORK/libs/pojlib-classes.jar" \
  "$WORK/libs/unity-classes.jar" "$WORK/libs/gson-2.10.1.jar" \
  "$WORK/libs/guava-29.0-android.jar"

python3 - "$ROOT" "$WORK" <<'PY'
import os, sys, zipfile
root, work = sys.argv[1:]
aar = root + '/app/libs/Pojlib-release.aar'
out = work + '/BoardCraft-unsigned.apk'
with zipfile.ZipFile(work + '/resources.apk') as base, \
     zipfile.ZipFile(aar) as library, \
     zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=6) as target:
    for info in base.infolist():
        target.writestr(info, base.read(info.filename))
    target.write(work + '/classes.dex', 'classes.dex')
    for info in library.infolist():
        name = info.filename
        if name.startswith('assets/') and not name.endswith('/'):
            target.writestr(name, library.read(name))
        elif name.startswith('jni/arm64-v8a/') and not name.endswith('/'):
            target.writestr('lib/arm64-v8a/' + name.rsplit('/', 1)[-1], library.read(name))
PY

if [[ ! -f "$KEYSTORE" ]]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  KEYTOOL="${KEYTOOL:-$(dirname "$JAVA")/keytool}"
  "$KEYTOOL" -genkeypair -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASSWORD" \
    -keypass "$KEYSTORE_PASSWORD" -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 \
    -validity 10000 -dname 'CN=BoardCraft' -noprompt
fi
# Keep all three signature schemes. The manifest still declares minSdk 29;
# the explicit signing SDK merely retains compatibility signatures for older
# devices and makes each scheme independently verifiable.
"$JAVA" -jar "$APKSIGNER_JAR" sign --ks "$KEYSTORE" \
  --ks-pass "pass:$KEYSTORE_PASSWORD" --key-pass "pass:$KEYSTORE_PASSWORD" \
  --ks-key-alias "$KEY_ALIAS" --v1-signing-enabled true \
  --v2-signing-enabled true --v3-signing-enabled true --min-sdk-version=18 \
  --out "$OUT" "$WORK/BoardCraft-unsigned.apk"
rm -f "$OUT.idsig"
# apksigner reports only the scheme preferred at each API level as true when
# verifying a single range. Check the full range, then the real minSdk range.
"$JAVA" -jar "$APKSIGNER_JAR" verify --verbose --min-sdk-version=18 --max-sdk-version=34 "$OUT"
"$JAVA" -jar "$APKSIGNER_JAR" verify --verbose "$OUT"
"$AAPT2" dump badging "$OUT" | sed -n '1,18p'
sha256sum "$OUT"
echo "Build completed; installation and hardware behavior still require a device test."