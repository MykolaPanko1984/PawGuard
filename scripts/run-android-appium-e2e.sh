#!/usr/bin/env bash
set -euo pipefail

mkdir -p appium-results/logs appium-results/junit appium-results/screenshots

export FIREBASE_PROJECT_ID="${FIREBASE_PROJECT_ID:-gen-lang-client-0542576536}"
export FIRESTORE_DATABASE_ID="${FIRESTORE_DATABASE_ID:-ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e}"
export E2E_ANDROID_EMAIL="${E2E_ANDROID_EMAIL:-e2e-android@pawguard.test}"
export E2E_ANDROID_PASSWORD="${E2E_ANDROID_PASSWORD:-PawGuardTest123!}"
export FIREBASE_EMULATOR_HOST="${FIREBASE_EMULATOR_HOST:-10.0.2.2}"

STARTED_LOCAL_EMULATORS=0
LOCAL_EMULATOR_PID=""
APPIUM_PID=""

cleanup() {
  if [ -n "$APPIUM_PID" ]; then
    kill "$APPIUM_PID" 2>/dev/null || true
  fi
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
  node scripts/seed-android-appium-animals.mjs
else
  echo "Host Firebase Emulators are healthy (Auth :9099, Firestore :8085)."
fi

# Verify Auth sign-in, users/{uid} read, and the exact PawGuard v1 public animals list query on host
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

  const baseDocs = `http://127.0.0.1:8085/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(dbId)}/documents`;
  const userRes = await fetch(`${baseDocs}/users/${encodeURIComponent(localId)}`, {
    headers: { Authorization: `Bearer ${idToken}` }
  });
  if (!userRes.ok) {
    throw new Error(`Host Firestore users/{uid} preflight failed (HTTP ${userRes.status}): ${await userRes.text()}`);
  }

  const queryRes = await fetch(`${baseDocs}:runQuery`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${idToken}`
    },
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: 'animals' }],
        where: {
          compositeFilter: {
            op: 'AND',
            filters: [
              {
                fieldFilter: {
                  field: { fieldPath: 'isArchived' },
                  op: 'EQUAL',
                  value: { booleanValue: false }
                }
              },
              {
                fieldFilter: {
                  field: { fieldPath: 'isPrivate' },
                  op: 'EQUAL',
                  value: { booleanValue: false }
                }
              }
            ]
          }
        },
        orderBy: [{ field: { fieldPath: 'updatedAt' }, direction: 'DESCENDING' }],
        limit: 50
      }
    })
  });
  if (!queryRes.ok) {
    throw new Error(`Host Firestore animals list preflight failed (HTTP ${queryRes.status}): ${await queryRes.text()}`);
  }
  const rows = await queryRes.json();
  const docIds = rows
    .filter((r) => r.document && r.document.name)
    .map((r) => r.document.name.split('/').pop());

  if (!docIds.includes('appium-seed-dog-male') || !docIds.includes('appium-seed-cat-female')) {
    throw new Error(`Seeded Appium animals missing from public list query. Returned IDs: [${docIds.join(', ')}]`);
  }
  console.log(`[preflight] Auth + Firestore rules + animals query verified for ${email} (uid=${localId}, animals=[${docIds.join(', ')}])`);
})().catch((err) => {
  console.error(err);
  process.exit(1);
});
NODE

adb wait-for-device
adb devices
adb shell "toybox nc -w 2 ${FIREBASE_EMULATOR_HOST} 9099 </dev/null >/dev/null 2>&1 && echo 'Emulator -> Auth (${FIREBASE_EMULATOR_HOST}:9099) reachable' || echo 'WARNING: Emulator cannot reach Auth (${FIREBASE_EMULATOR_HOST}:9099)'" || true
adb shell "toybox nc -w 2 ${FIREBASE_EMULATOR_HOST} 8085 </dev/null >/dev/null 2>&1 && echo 'Emulator -> Firestore (${FIREBASE_EMULATOR_HOST}:8085) reachable' || echo 'WARNING: Emulator cannot reach Firestore (${FIREBASE_EMULATOR_HOST}:8085)'" || true

# Start Appium 2 server and wait until ready on :4723
appium server --address 127.0.0.1 --port 4723 --log-timestamp > appium-results/logs/appium-server.log 2>&1 &
APPIUM_PID=$!

for attempt in $(seq 1 30); do
  if curl -sf http://127.0.0.1:4723/status >/dev/null 2>&1; then
    echo "Appium 2 server is ready."
    break
  fi
  if [ "$attempt" -eq 30 ]; then
    echo "ERROR: Appium 2 server failed to start within 30s." >&2
    cat appium-results/logs/appium-server.log >&2 || true
    exit 1
  fi
  sleep 1
done

adb logcat -c || true

set +e
npm --prefix appium test
APPIUM_EXIT=$?
set -e

adb logcat -d > appium-results/logs/logcat.txt 2>&1 || true

if [ "$APPIUM_EXIT" -ne 0 ]; then
  echo "=== Appium failed (exit $APPIUM_EXIT) — printing diagnostics ==="
  echo "--- PawGuard & Firebase Android logcat (excluding Appium server noise) ---"
  grep -E "FirebaseEmulatorConfig|PawGuardRepo|PawGuardVM|FirestoreError|FirebaseAuth|Firestore|AndroidRuntime|FATAL|com\.aistudio\.pawguard" appium-results/logs/logcat.txt | grep -v "I appium" | tail -n 150 || true
  echo "--- Current UI Hierarchy (trimmed) ---"
  adb exec-out uiautomator dump /dev/tty 2>/dev/null | tr '>' '\n' | grep -E 'resource-id="[^"]+"|text="[^"]+"' | head -n 80 || true
  if [ -f firestore-debug.log ]; then
    echo "--- firestore-debug.log (tail 120) ---"
    tail -n 120 firestore-debug.log || true
  fi
  if [ -f /tmp/firebase-emulators.log ]; then
    echo "--- /tmp/firebase-emulators.log (tail 120) ---"
    tail -n 120 /tmp/firebase-emulators.log || true
  fi
  if [ -f appium-results/logs/appium-server.log ]; then
    echo "--- appium-results/logs/appium-server.log (tail 80) ---"
    tail -n 80 appium-results/logs/appium-server.log || true
  fi
fi

exit "$APPIUM_EXIT"
