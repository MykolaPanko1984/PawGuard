#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.maestro/bin:$PATH"
mkdir -p maestro-results

export FIREBASE_PROJECT_ID="${FIREBASE_PROJECT_ID:-gen-lang-client-0542576536}"
export FIRESTORE_DATABASE_ID="${FIRESTORE_DATABASE_ID:-ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e}"
export E2E_ANDROID_EMAIL="${E2E_ANDROID_EMAIL:-e2e-android@pawguard.test}"
export E2E_ANDROID_PASSWORD="${E2E_ANDROID_PASSWORD:-PawGuardTest123!}"
export E2E_ANDROID_ADMIN_EMAIL="${E2E_ANDROID_ADMIN_EMAIL:-e2e-admin@pawguard.test}"
export E2E_ANDROID_ADMIN_PASSWORD="${E2E_ANDROID_ADMIN_PASSWORD:-PawGuardAdmin123!}"
export E2E_ANDROID_BLOCKED_EMAIL="${E2E_ANDROID_BLOCKED_EMAIL:-e2e-blocked@pawguard.test}"
export E2E_ANDROID_BLOCKED_PASSWORD="${E2E_ANDROID_BLOCKED_PASSWORD:-PawGuardBlocked123!}"
export FIREBASE_EMULATOR_HOST="${FIREBASE_EMULATOR_HOST:-10.0.2.2}"

STARTED_LOCAL_EMULATORS=0
LOCAL_EMULATOR_PID=""
cleanup() {
  if [ "$STARTED_LOCAL_EMULATORS" -eq 1 ] && [ -n "$LOCAL_EMULATOR_PID" ]; then
    kill -- -"$LOCAL_EMULATOR_PID" 2>/dev/null || kill "$LOCAL_EMULATOR_PID" 2>/dev/null || true
    pkill -f "cloud-firestore-emulator" 2>/dev/null || true
  fi
}
trap cleanup EXIT

check_host_emulators() {
  curl -sS -o /dev/null --max-time 2 http://127.0.0.1:9099/ && \
    curl -sS -o /dev/null --max-time 2 http://127.0.0.1:8085/
}

if ! check_host_emulators; then
  echo "WARNING: Firebase Auth (9099) or Firestore (8085) Emulator is not responding on host; restarting inside emulator step..."
  if [ -f /tmp/firebase-emulators.log ]; then
    echo "--- Previous /tmp/firebase-emulators.log (tail) ---"
    tail -n 40 /tmp/firebase-emulators.log || true
  fi
  setsid ./node_modules/.bin/firebase --config firebase.emulator-android.json emulators:start \
    --project "$FIREBASE_PROJECT_ID" \
    --only auth,firestore \
    < /dev/null > /tmp/firebase-emulators.log 2>&1 &
  LOCAL_EMULATOR_PID=$!
  echo "$LOCAL_EMULATOR_PID" > /tmp/firebase-emulators.pid
  STARTED_LOCAL_EMULATORS=1
  node scripts/seed-android-emulator.mjs
else
  echo "Host Firebase Emulators are healthy (Auth :9099, Firestore :8085)."
fi

# Verify end-to-end Auth sign-in + Firestore rules read for seeded account on host before launching Maestro
node - <<'NODE'
(async () => {
  const projectId = process.env.FIREBASE_PROJECT_ID;
  const dbId = process.env.FIRESTORE_DATABASE_ID;
  const email = process.env.E2E_ANDROID_EMAIL;
  const password = process.env.E2E_ANDROID_PASSWORD;

  const signInRes = await fetch(
    'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=demo-pawguard-android-key',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password, returnSecureToken: true })
    }
  );
  if (!signInRes.ok) {
    throw new Error(`Host Auth Emulator preflight failed (HTTP ${signInRes.status}): ${await signInRes.text()}`);
  }
  const { localId, idToken } = await signInRes.json();
  const docUrl = `http://127.0.0.1:8085/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(dbId)}/documents/users/${encodeURIComponent(localId)}`;
  const docRes = await fetch(docUrl, {
    headers: { Authorization: `Bearer ${idToken}` }
  });
  if (!docRes.ok) {
    throw new Error(`Host Firestore Emulator preflight failed (HTTP ${docRes.status}): ${await docRes.text()}`);
  }
  console.log(`[preflight] Auth + Firestore rules verified for ${email} (uid=${localId})`);
})().catch((err) => {
  console.error(err);
  process.exit(1);
});
NODE

adb wait-for-device
adb install -r -g app/build/outputs/apk/debug/app-debug.apk

# Verify Android emulator TCP reachability to host Firebase Emulators via 10.0.2.2
adb shell "toybox nc -w 2 ${FIREBASE_EMULATOR_HOST} 9099 </dev/null >/dev/null 2>&1 && echo 'Emulator -> Auth (${FIREBASE_EMULATOR_HOST}:9099) reachable' || echo 'WARNING: Emulator cannot reach Auth (${FIREBASE_EMULATOR_HOST}:9099)'" || true
adb shell "toybox nc -w 2 ${FIREBASE_EMULATOR_HOST} 8085 </dev/null >/dev/null 2>&1 && echo 'Emulator -> Firestore (${FIREBASE_EMULATOR_HOST}:8085) reachable' || echo 'WARNING: Emulator cannot reach Firestore (${FIREBASE_EMULATOR_HOST}:8085)'" || true

if [ ! -d ".maestro/flows/smoke" ]; then
  echo "ERROR: Maestro smoke flows directory '.maestro/flows/smoke' does not exist." >&2
  exit 1
fi

adb logcat -c || true

set +e
maestro test \
  --format junit \
  --output maestro-results/junit.xml \
  -e E2E_ANDROID_EMAIL="$E2E_ANDROID_EMAIL" \
  -e E2E_ANDROID_PASSWORD="$E2E_ANDROID_PASSWORD" \
  -e E2E_ANDROID_ADMIN_EMAIL="$E2E_ANDROID_ADMIN_EMAIL" \
  -e E2E_ANDROID_ADMIN_PASSWORD="$E2E_ANDROID_ADMIN_PASSWORD" \
  -e E2E_ANDROID_BLOCKED_EMAIL="$E2E_ANDROID_BLOCKED_EMAIL" \
  -e E2E_ANDROID_BLOCKED_PASSWORD="$E2E_ANDROID_BLOCKED_PASSWORD" \
  -e FIREBASE_EMULATOR_HOST="$FIREBASE_EMULATOR_HOST" \
  .maestro/flows/smoke
MAESTRO_EXIT=$?
set -e

adb logcat -d > maestro-results/logcat.txt 2>&1 || true

if [ "$MAESTRO_EXIT" -ne 0 ]; then
  echo "=== Maestro failed (exit $MAESTRO_EXIT) — printing diagnostics ==="
  if [ -f maestro-results/junit.xml ]; then
    echo "--- maestro-results/junit.xml ---"
    cat maestro-results/junit.xml || true
  fi
  echo "--- Filtered Android logcat ---"
  grep -E "FirebaseEmulatorConfig|PawGuardRepo|PawGuardVM|FirebaseAuth|Firestore|Auth|AndroidRuntime|FATAL|Exception|com\.aistudio\.pawguard" maestro-results/logcat.txt | tail -n 150 || true
  echo "--- Current UI Hierarchy (trimmed) ---"
  adb exec-out uiautomator dump /dev/tty 2>/dev/null | tr '>' '\n' | grep -E 'resource-id="[^"]+"|text="[^"]+"' | head -n 80 || true
  if [ -f /tmp/firebase-emulators.log ]; then
    echo "--- /tmp/firebase-emulators.log (tail 120) ---"
    tail -n 120 /tmp/firebase-emulators.log || true
  fi
fi

exit "$MAESTRO_EXIT"
