#!/usr/bin/env node
/**
 * Idempotently seeds the isolated Android CI account (`e2e-android@pawguard.test`)
 * into the Firebase Auth Emulator (port 9099) AND provisions its `users/{uid}`
 * volunteer profile document in the named Firestore Emulator database (port 8085)
 * using real Firebase Auth Bearer tokens so it obeys `firestore.rules`.
 */

const AUTH_HOST = process.env.FIREBASE_AUTH_EMULATOR_HOST ?? '127.0.0.1:9099';
const FIRESTORE_HOST = process.env.FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085';
const PROJECT_ID = process.env.FIREBASE_PROJECT_ID ?? 'gen-lang-client-0542576536';
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ??
  'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e';
const FAKE_API_KEY = process.env.FIREBASE_EMULATOR_API_KEY ?? 'demo-pawguard-android-key';

const EMAIL = (process.env.E2E_ANDROID_EMAIL ?? 'e2e-android@pawguard.test').trim();
const PASSWORD = process.env.E2E_ANDROID_PASSWORD ?? 'PawGuardTest123!';
const DISPLAY_NAME = process.env.E2E_ANDROID_DISPLAY_NAME ?? 'E2E Android Volunteer';
const PREFERRED_LANGUAGE = process.env.E2E_ANDROID_LANGUAGE ?? 'en';

function normalizeOrigin(host) {
  return host.startsWith('http://') || host.startsWith('https://')
    ? host.replace(/\/$/, '')
    : `http://${host.replace(/\/$/, '')}`;
}

async function waitForEmulator(name, origin, maxAttempts = 30) {
  for (let attempt = 1; attempt <= maxAttempts; attempt++) {
    try {
      const res = await fetch(`${origin}/`);
      if (res.status < 500) {
        return;
      }
    } catch {
      // Emulator still starting
    }
    await new Promise((resolve) => setTimeout(resolve, 1000));
  }
  throw new Error(`${name} Emulator did not become reachable at ${origin} within ${maxAttempts}s`);
}

async function ensureAuthUser(authOrigin) {
  const signUpUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=${encodeURIComponent(FAKE_API_KEY)}`;
  const signUpRes = await fetch(signUpUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      email: EMAIL,
      password: PASSWORD,
      displayName: DISPLAY_NAME,
      returnSecureToken: true
    })
  });

  if (signUpRes.ok) {
    const data = await signUpRes.json();
    console.log(`[seed-android] Created Auth Emulator user ${data.email} (uid=${data.localId})`);
    return { uid: data.localId, email: data.email, idToken: data.idToken };
  }

  const errBody = await signUpRes.json().catch(() => ({}));
  if (errBody?.error?.message !== 'EMAIL_EXISTS') {
    throw new Error(`Auth Emulator signUp failed: ${JSON.stringify(errBody)}`);
  }

  const signInUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${encodeURIComponent(FAKE_API_KEY)}`;
  const signInRes = await fetch(signInUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      email: EMAIL,
      password: PASSWORD,
      returnSecureToken: true
    })
  });

  if (!signInRes.ok) {
    throw new Error(`Auth Emulator signIn failed: ${await signInRes.text()}`);
  }

  const data = await signInRes.json();
  console.log(`[seed-android] Verified existing Auth Emulator user ${data.email} (uid=${data.localId})`);
  return { uid: data.localId, email: data.email, idToken: data.idToken };
}

async function ensureVolunteerProfile(firestoreOrigin, user) {
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DATABASE_ID)}/documents/users/${encodeURIComponent(user.uid)}`;

  const headers = {
    'Content-Type': 'application/json',
    Authorization: `Bearer ${user.idToken}`
  };

  const existingRes = await fetch(docUrl, { method: 'GET', headers });
  if (existingRes.ok) {
    console.log(`[seed-android] Verified existing Firestore volunteer profile users/${user.uid}`);
    return;
  }

  // Offset by 1s to guarantee `createdAt <= request.time` & `updatedAt <= request.time` in firestore.rules
  const timestampIso = new Date(Date.now() - 1000).toISOString();
  const body = {
    fields: {
      uid: { stringValue: user.uid },
      displayName: { stringValue: DISPLAY_NAME },
      email: { stringValue: user.email },
      role: { stringValue: 'volunteer' },
      preferredLanguage: { stringValue: PREFERRED_LANGUAGE },
      createdAt: { timestampValue: timestampIso },
      updatedAt: { timestampValue: timestampIso }
    }
  };

  const createRes = await fetch(`${docUrl}?currentDocument.exists=false`, {
    method: 'PATCH',
    headers,
    body: JSON.stringify(body)
  });

  if (!createRes.ok) {
    throw new Error(
      `Firestore volunteer profile creation failed (HTTP ${createRes.status}): ${await createRes.text()}`
    );
  }

  console.log(
    `[seed-android] Seeded Firestore volunteer profile users/${user.uid} in ${PROJECT_ID}/${DATABASE_ID}`
  );
}

async function main() {
  const authOrigin = normalizeOrigin(AUTH_HOST);
  const firestoreOrigin = normalizeOrigin(FIRESTORE_HOST);

  await waitForEmulator('Firebase Auth', authOrigin);
  await waitForEmulator('Firebase Firestore', firestoreOrigin);

  const user = await ensureAuthUser(authOrigin);
  await ensureVolunteerProfile(firestoreOrigin, user);

  console.log('[seed-android] Emulator seeding complete.');
}

main().catch((err) => {
  console.error('[seed-android] FATAL:', err);
  process.exit(1);
});
