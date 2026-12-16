#!/usr/bin/env bash
set -euo pipefail

# Local runner for PawGuard Android Maestro E2E tests.
#
# Usage:
#   bash scripts/run-android-maestro-local.sh
#   bash scripts/run-android-maestro-local.sh --skip-build
#   bash scripts/run-android-maestro-local.sh .maestro/flows/smoke/01-login-and-navigation.yaml
#
# Prerequisites:
#   - Running Android Emulator (AVD) or USB-connected Android device (`adb devices`)
#   - Node.js 22+, JDK 21, Android SDK (`adb`), and Maestro CLI (`curl -fsSL https://get.maestro.mobile.dev | bash`)

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

export PATH="$HOME/.maestro/bin:$PATH"

SKIP_BUILD=0
TARGET_FLOW=".maestro/flows/smoke"

for arg in "$@"; do
  case "$arg" in
    --skip-build)
      SKIP_BUILD=1
      ;;
    -h|--help)
      sed -n '3,12p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      TARGET_FLOW="$arg"
      ;;
  esac
done

require_cmd() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "ERROR: Required command '$1' not found in PATH. $2" >&2
    exit 1
  fi
}

require_cmd adb "Install Android SDK Platform-Tools and add platform-tools to PATH."
require_cmd node "Install Node.js 22+."
require_cmd npm "Install npm."
require_cmd maestro "Install Maestro CLI: curl -fsSL 'https://get.maestro.mobile.dev' | bash"

# Detect connected emulator or physical device
DEVICE_SERIAL="${ANDROID_SERIAL:-$(adb devices | awk 'NR>1 && $2=="device" {print $1; exit}')}"
if [ -z "$DEVICE_SERIAL" ]; then
  echo "ERROR: No booted Android emulator or device detected. Start an AVD in Android Studio (or connect a device) and retry." >&2
  exit 1
fi
export ANDROID_SERIAL="$DEVICE_SERIAL"
echo "Using Android target: $ANDROID_SERIAL"

if [[ "$ANDROID_SERIAL" == emulator-* ]]; then
  export FIREBASE_EMULATOR_HOST="${FIREBASE_EMULATOR_HOST:-10.0.2.2}"
else
  export FIREBASE_EMULATOR_HOST="${FIREBASE_EMULATOR_HOST:-127.0.0.1}"
  echo "Physical device detected; setting up adb reverse for ports 9099 and 8085..."
  adb -s "$ANDROID_SERIAL" reverse tcp:9099 tcp:9099
  adb -s "$ANDROID_SERIAL" reverse tcp:8085 tcp:8085
fi

# Ensure Node dependencies (pinned firebase-tools) exist
if [ ! -x "./node_modules/.bin/firebase" ]; then
  echo "Installing pinned Firebase CLI via npm ci..."
  npm ci --no-audit --no-fund
fi

# Restore debug.keystore if needed
if [ ! -f "debug.keystore" ] && [ -f "debug.keystore.base64" ]; then
  echo "Restoring debug.keystore from debug.keystore.base64..."
  base64 -d debug.keystore.base64 > debug.keystore 2>/dev/null || base64 -D -i debug.keystore.base64 -o debug.keystore
fi

# Build Debug APK in Firebase Emulator Mode
if [ "$SKIP_BUILD" -eq 0 ]; then
  echo "Building Debug APK with Firebase Emulator Mode (host=${FIREBASE_EMULATOR_HOST})..."
  if [ -x "./gradlew" ]; then
    ./gradlew :app:assembleDebug \
      -PuseFirebaseEmulator=true \
      -PfirebaseEmulatorHost="$FIREBASE_EMULATOR_HOST"
  elif command -v gradle >/dev/null 2>&1; then
    gradle :app:assembleDebug \
      -PuseFirebaseEmulator=true \
      -PfirebaseEmulatorHost="$FIREBASE_EMULATOR_HOST"
  else
    echo "ERROR: Neither ./gradlew nor gradle was found." >&2
    exit 1
  fi
fi

export FIREBASE_PROJECT_ID="${FIREBASE_PROJECT_ID:-gen-lang-client-0542576536}"
export FIRESTORE_DATABASE_ID="${FIRESTORE_DATABASE_ID:-ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e}"
export E2E_ANDROID_EMAIL="${E2E_ANDROID_EMAIL:-e2e-android@pawguard.test}"
export E2E_ANDROID_PASSWORD="${E2E_ANDROID_PASSWORD:-PawGuardTest123!}"
export E2E_ANDROID_ADMIN_EMAIL="${E2E_ANDROID_ADMIN_EMAIL:-e2e-admin@pawguard.test}"
export E2E_ANDROID_ADMIN_PASSWORD="${E2E_ANDROID_ADMIN_PASSWORD:-PawGuardAdmin123!}"
export E2E_ANDROID_BLOCKED_EMAIL="${E2E_ANDROID_BLOCKED_EMAIL:-e2e-blocked@pawguard.test}"
export E2E_ANDROID_BLOCKED_PASSWORD="${E2E_ANDROID_BLOCKED_PASSWORD:-PawGuardBlocked123!}"

STARTED_EMULATORS=0
EMULATOR_PID=""
cleanup() {
  if [ "$STARTED_EMULATORS" -eq 1 ] && [ -n "$EMULATOR_PID" ]; then
    echo "Stopping local Firebase Emulators..."
    kill -- -"$EMULATOR_PID" 2>/dev/null || kill "$EMULATOR_PID" 2>/dev/null || true
    pkill -f "cloud-firestore-emulator" 2>/dev/null || true
  fi
}
trap cleanup EXIT

emulators_ready() {
  curl -sS -o /dev/null --max-time 2 http://127.0.0.1:9099/ && \
    curl -sS -o /dev/null --max-time 2 http://127.0.0.1:8085/
}

if ! emulators_ready; then
  echo "Starting Firebase Auth (9099) & Firestore (8085) Emulators..."
  if command -v setsid >/dev/null 2>&1; then
    setsid ./node_modules/.bin/firebase --config firebase.emulator-android.json emulators:start \
      --project "$FIREBASE_PROJECT_ID" \
      --only auth,firestore \
      < /dev/null > /tmp/firebase-emulators-local.log 2>&1 &
  else
    ./node_modules/.bin/firebase --config firebase.emulator-android.json emulators:start \
      --project "$FIREBASE_PROJECT_ID" \
      --only auth,firestore \
      < /dev/null > /tmp/firebase-emulators-local.log 2>&1 &
  fi
  EMULATOR_PID=$!
  STARTED_EMULATORS=1
else
  echo "Reusing already-running local Firebase Emulators (Auth :9099, Firestore :8085)."
fi

echo "Seeding Android E2E accounts into Firebase Emulators..."
node scripts/seed-android-emulator.mjs

mkdir -p maestro-results

echo "Installing Debug APK on $ANDROID_SERIAL..."
adb -s "$ANDROID_SERIAL" install -r -g app/build/outputs/apk/debug/app-debug.apk
adb -s "$ANDROID_SERIAL" logcat -c || true

echo "Running Maestro tests: $TARGET_FLOW"
set +e
MAESTRO_CLI_NO_ANALYTICS=1 maestro --device "$ANDROID_SERIAL" test \
  --format junit \
  --output maestro-results/junit.xml \
  -e E2E_ANDROID_EMAIL="$E2E_ANDROID_EMAIL" \
  -e E2E_ANDROID_PASSWORD="$E2E_ANDROID_PASSWORD" \
  -e E2E_ANDROID_ADMIN_EMAIL="$E2E_ANDROID_ADMIN_EMAIL" \
  -e E2E_ANDROID_ADMIN_PASSWORD="$E2E_ANDROID_ADMIN_PASSWORD" \
  -e E2E_ANDROID_BLOCKED_EMAIL="$E2E_ANDROID_BLOCKED_EMAIL" \
  -e E2E_ANDROID_BLOCKED_PASSWORD="$E2E_ANDROID_BLOCKED_PASSWORD" \
  -e FIREBASE_EMULATOR_HOST="$FIREBASE_EMULATOR_HOST" \
  "$TARGET_FLOW"
MAESTRO_EXIT=$?
set -e

adb -s "$ANDROID_SERIAL" logcat -d > maestro-results/logcat.txt 2>&1 || true

if [ "$MAESTRO_EXIT" -ne 0 ]; then
  echo "=== Maestro failed (exit $MAESTRO_EXIT) ==="
  echo "Saved full logcat to: maestro-results/logcat.txt"
  echo "Emulator log: /tmp/firebase-emulators-local.log"
  echo "--- Filtered Android logcat ---"
  grep -E "FirebaseEmulatorConfig|PawGuardRepo|PawGuardVM|FirebaseAuth|Firestore|Auth|AndroidRuntime|FATAL|Exception|com\.aistudio\.pawguard" maestro-results/logcat.txt | tail -n 100 || true
fi

exit "$MAESTRO_EXIT"
