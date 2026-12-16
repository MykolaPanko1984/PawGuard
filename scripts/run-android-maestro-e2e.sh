#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.maestro/bin:$PATH"
mkdir -p maestro-results

adb wait-for-device
adb install -r -g app/build/outputs/apk/debug/app-debug.apk

# Verify emulator reaches host Firebase Auth (9099) & Firestore (8085) via 10.0.2.2
adb shell "command -v curl >/dev/null && curl -sS -o /dev/null -w 'Auth HTTP %{http_code}\n' http://10.0.2.2:9099/ || true"

if [ ! -d ".maestro/flows/smoke" ]; then
  echo "ERROR: Maestro smoke flows directory '.maestro/flows/smoke' does not exist." >&2
  exit 1
fi

maestro test \
  --format junit \
  --output maestro-results/junit.xml \
  -e E2E_ANDROID_EMAIL="${E2E_ANDROID_EMAIL:-e2e-android@pawguard.test}" \
  -e E2E_ANDROID_PASSWORD="${E2E_ANDROID_PASSWORD:-PawGuardTest123!}" \
  -e E2E_ANDROID_ADMIN_EMAIL="${E2E_ANDROID_ADMIN_EMAIL:-e2e-admin@pawguard.test}" \
  -e E2E_ANDROID_ADMIN_PASSWORD="${E2E_ANDROID_ADMIN_PASSWORD:-PawGuardAdmin123!}" \
  -e E2E_ANDROID_BLOCKED_EMAIL="${E2E_ANDROID_BLOCKED_EMAIL:-e2e-blocked@pawguard.test}" \
  -e E2E_ANDROID_BLOCKED_PASSWORD="${E2E_ANDROID_BLOCKED_PASSWORD:-PawGuardBlocked123!}" \
  -e FIREBASE_EMULATOR_HOST="${FIREBASE_EMULATOR_HOST:-10.0.2.2}" \
  .maestro/flows/smoke
