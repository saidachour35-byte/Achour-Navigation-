#!/usr/bin/env bash
set -euo pipefail

# Builds Achour Navigation (or unmodified OsmAnd r5.5 baseline) APK
# directly from the prepared osmand-r55/ workspace.
# Requires JDK 17 + Android SDK 36 + Build-Tools 36.0.0 + Android NDK r27.

WORKSPACE_DIR="${1:-./osmand-r55}"
GRADLE_TASK="${2:-:OsmAnd:assembleAchourOpenglArmonlyDebug}"

for d in "${WORKSPACE_DIR}/android" "${WORKSPACE_DIR}/resources" "${WORKSPACE_DIR}/core-legacy" "${WORKSPACE_DIR}/build"; do
  if [ ! -d "$d" ]; then
    echo "ERROR: Missing required directory: $d"
    exit 1
  fi
done

if [ ! -f "${WORKSPACE_DIR}/build/utils/functions.sh" ]; then
  echo "ERROR: Missing ${WORKSPACE_DIR}/build/utils/functions.sh (required by core-legacy/externals/*/configure.sh)"
  exit 1
fi

command -v java >/dev/null 2>&1 || { echo "ERROR: JDK 17 (java) is required."; exit 1; }

if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ]; then
  echo "ERROR: ANDROID_HOME or ANDROID_SDK_ROOT is not set (requires Android SDK 36 + Build-Tools 36.0.0)."
  exit 1
fi

export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME}}"
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT}}"

if [ -z "${ANDROID_NDK_ROOT:-}" ] && [ -z "${ANDROID_NDK:-}" ]; then
  if [ -d "${ANDROID_HOME}/ndk/27.2.12479018" ]; then
    export ANDROID_NDK_ROOT="${ANDROID_HOME}/ndk/27.2.12479018"
    export ANDROID_NDK="${ANDROID_NDK_ROOT}"
  else
    echo "ERROR: ANDROID_NDK_ROOT or ANDROID_NDK is not set (required by OsmAnd/old-ndk-build.sh)."
    echo "Install NDK r27 (e.g., sdkmanager 'ndk;27.2.12479018') and export ANDROID_NDK_ROOT."
    exit 1
  fi
fi

export ANDROID_NDK_ROOT="${ANDROID_NDK_ROOT:-${ANDROID_NDK}}"
export ANDROID_NDK="${ANDROID_NDK:-${ANDROID_NDK_ROOT}}"

echo "=== Building OsmAnd r5.5 APK ==="
echo "Workspace:   ${WORKSPACE_DIR}"
echo "Gradle task: ${GRADLE_TASK}"
echo "ANDROID_HOME=${ANDROID_HOME}"
echo "ANDROID_NDK=${ANDROID_NDK_ROOT}"

KEYSTORE_PATH="${WORKSPACE_DIR}/android/keystores/debug.keystore"
if [ ! -f "${KEYSTORE_PATH}" ]; then
  echo "-> Generating debug keystore at ${KEYSTORE_PATH}"
  mkdir -p "$(dirname "${KEYSTORE_PATH}")"
  keytool -genkeypair -v \
    -keystore "${KEYSTORE_PATH}" \
    -storepass android \
    -alias androiddebugkey \
    -keypass android \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US"
fi

chmod +x "${WORKSPACE_DIR}/android/gradlew"
chmod +x "${WORKSPACE_DIR}/android/OsmAnd/old-ndk-build.sh"
chmod +x "${WORKSPACE_DIR}/core-legacy/externals/configure.sh"
chmod +x "${WORKSPACE_DIR}/core-legacy/externals/"*/configure.sh || true
chmod +x "${WORKSPACE_DIR}/build/utils/functions.sh"

(
  cd "${WORKSPACE_DIR}/android"
  ./gradlew "${GRADLE_TASK}" --no-daemon --stacktrace
)

echo ""
echo "=== Build Finished ==="
find "${WORKSPACE_DIR}/android/OsmAnd/build/outputs/apk" -name "*.apk" -exec ls -lh {} \;
