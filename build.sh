#!/usr/bin/env bash
# Build BudsMate APK without Gradle: aapt2 + javac + d8 + apksigner.
set -euo pipefail
cd "$(dirname "$0")"

# A decoded release keystore must never linger on disk, even on failure.
trap 'rm -f build/release.keystore' EXIT

if [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/workspace/toolchain/jdk17" ]; then
  export JAVA_HOME="$HOME/workspace/toolchain/jdk17"
fi
if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/workspace/toolchain/sdk}}"
BT="$SDK/build-tools/${BUILD_TOOLS_VERSION:-34.0.0}"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"

# Release builds (REQUIRE_RELEASE_SIGNING=1, set by the CI release job
# on version tags) must fail loudly instead of silently shipping a
# debug-signed APK when signing secrets are missing.
if [ "${REQUIRE_RELEASE_SIGNING:-0}" = "1" ]; then
  missing=""
  [ -n "${KEYSTORE_BASE64:-}" ] || missing="$missing KEYSTORE_BASE64"
  [ -n "${KEYSTORE_PASSWORD:-}" ] || missing="$missing KEYSTORE_PASSWORD"
  [ -n "${KEY_ALIAS:-}" ] || missing="$missing KEY_ALIAS"
  if [ -n "$missing" ]; then
    echo "ERROR: REQUIRE_RELEASE_SIGNING=1 but missing signing secrets:$missing" >&2
    echo "Refusing to produce a debug-signed release APK." >&2
    exit 1
  fi
fi

rm -rf build && mkdir -p build/classes build/dex build/gen
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/app-unsigned.apk -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml -A assets build/res.zip --java build/gen \
  --min-sdk-version 21 --target-sdk-version 34 --version-code 15 --version-name 2.6.1

# Filter the harmless bootstrap-classpath warning but preserve the real
# javac exit code: a compile failure must fail the build.
set +e
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d build/classes $(find src build/gen -name '*.java') > build/javac.log 2>&1
javac_status=$?
set -e
grep -v 'bootstrap class path' build/javac.log || true
if [ "$javac_status" -ne 0 ]; then
  echo "ERROR: javac failed with exit code $javac_status" >&2
  exit "$javac_status"
fi

"$BT/d8" --lib "$ANDROID_JAR" --min-api 21 --output build/dex \
  $(find build/classes -name '*.class')

cd build && zip -q app-unsigned.apk -j dex/classes.dex && cd ..
"$BT/zipalign" -f 4 build/app-unsigned.apk build/app-aligned.apk

# Signing: use a real keystore from CI secrets when provided
# (KEYSTORE_BASE64 + KEYSTORE_PASSWORD + KEY_ALIAS + KEY_PASSWORD),
# otherwise fall back to a locally generated debug key.
# Passwords are passed via environment (env:), never as command-line
# arguments where other processes could read them from the process list.
if [ -n "${KEYSTORE_BASE64:-}" ]; then
  printf '%s' "$KEYSTORE_BASE64" | base64 --decode > build/release.keystore
  chmod 600 build/release.keystore
  export KEYSTORE_PASSWORD="${KEYSTORE_PASSWORD:?KEYSTORE_PASSWORD is required with KEYSTORE_BASE64}"
  KEY_ALIAS="${KEY_ALIAS:?KEY_ALIAS is required with KEYSTORE_BASE64}"
  export KEY_PASSWORD="${KEY_PASSWORD:-$KEYSTORE_PASSWORD}"
  "$BT/apksigner" sign --ks build/release.keystore \
    --ks-pass env:KEYSTORE_PASSWORD \
    --ks-key-alias "$KEY_ALIAS" --key-pass env:KEY_PASSWORD \
    --out "budsmate.apk" build/app-aligned.apk
  rm -f build/release.keystore
else
  export DEBUG_KS_PASSWORD="android"
  if [ ! -f debug.keystore ]; then
    keytool -genkeypair -keystore debug.keystore \
      -storepass:env DEBUG_KS_PASSWORD -keypass:env DEBUG_KS_PASSWORD \
      -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=Android Debug,O=Salehn,C=IR" >/dev/null 2>&1
  fi
  "$BT/apksigner" sign --ks debug.keystore \
    --ks-pass env:DEBUG_KS_PASSWORD --key-pass env:DEBUG_KS_PASSWORD \
    --out "budsmate.apk" build/app-aligned.apk
fi
"$BT/apksigner" verify --verbose "budsmate.apk" | head -3
ls -lh "budsmate.apk"
