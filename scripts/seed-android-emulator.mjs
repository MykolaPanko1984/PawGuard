#!/usr/bin/env node
/**
 * Idempotently seeds isolated Android CI accounts into the Firebase Auth Emulator (port 9099)
 * AND provisions their `users/{uid}` profiles in the named Firestore Emulator database (port 8085):
 *   1. `e2e-android@pawguard.test`  -> role: volunteer, status: approved (core smoke flows)
 *   2. `e2e-admin@pawguard.test`    -> role: admin,     status: approved (Admin Directory flow)
 *   3. `e2e-blocked@pawguard.test`  -> role: volunteer, status: blocked  (Blocked Account lockout flow)
 */

const AUTH_HOST = process.env.FIREBASE_AUTH_EMULATOR_HOST ?? '127.0.0.1:9099';
const FIRESTORE_HOST = process.env.FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085';
const PROJECT_ID = process.env.FIREBASE_PROJECT_ID ?? 'gen-lang-client-0542576536';
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ??
  'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e';
const FAKE_API_KEY = process.env.FIREBASE_EMULATOR_API_KEY ?? 'demo-pawguard-android-key';

const VOLUNTEER_EMAIL = (process.env.E2E_ANDROID_EMAIL ?? 'e2e-android@pawguard.test').trim();
const VOLUNTEER_PASSWORD = process.env.E2E_ANDROID_PASSWORD ?? 'PawGuardTest123!';
const VOLUNTEER_DISPLAY_NAME = process.env.E2E_ANDROID_DISPLAY_NAME ?? 'E2E Android Volunteer';
const PREFERRED_LANGUAGE = process.env.E2E_ANDROID_LANGUAGE ?? 'en';

const SEED_ACCOUNTS = [
  {
    email: VOLUNTEER_EMAIL,
    password: VOLUNTEER_PASSWORD,
    displayName: VOLUNTEER_DISPLAY_NAME,
    role: 'volunteer',
    status: 'approved',
    blockReason: '',
    emailVerified: true
  },
  {
    email: (process.env.E2E_ANDROID_ADMIN_EMAIL ?? 'e2e-admin@pawguard.test').trim(),
    password: process.env.E2E_ANDROID_ADMIN_PASSWORD ?? 'PawGuardAdmin123!',
    displayName: 'E2E Android Admin',
    role: 'admin',
    status: 'approved',
    blockReason: '',
    emailVerified: true
  },
  {
    email: (process.env.E2E_ANDROID_BLOCKED_EMAIL ?? 'e2e-blocked@pawguard.test').trim(),
    password: process.env.E2E_ANDROID_BLOCKED_PASSWORD ?? 'PawGuardBlocked123!',
    displayName: 'E2E Blocked Volunteer',
    role: 'volunteer',
    status: 'blocked',
    blockReason: 'Account suspended for CI verification',
    emailVerified: true
  }
];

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

async function ensureAuthUser(authOrigin, account) {
  const signUpUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=${encodeURIComponent(FAKE_API_KEY)}`;
  const signUpRes = await fetch(signUpUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      email: account.email,
      password: account.password,
      displayName: account.displayName,
      returnSecureToken: true
    })
  });

  let user;
  if (signUpRes.ok) {
    const data = await signUpRes.json();
    console.log(`[seed-android] Created Auth Emulator user ${data.email} (uid=${data.localId})`);
    user = { uid: data.localId, email: data.email, idToken: data.idToken };
  } else {
    const errBody = await signUpRes.json().catch(() => ({}));
    if (errBody?.error?.message !== 'EMAIL_EXISTS') {
      throw new Error(`Auth Emulator signUp failed for ${account.email}: ${JSON.stringify(errBody)}`);
    }

    const signInUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${encodeURIComponent(FAKE_API_KEY)}`;
    const signInRes = await fetch(signInUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: account.email,
        password: account.password,
        returnSecureToken: true
      })
    });

    if (!signInRes.ok) {
      throw new Error(`Auth Emulator signIn failed for ${account.email}: ${await signInRes.text()}`);
    }

    const data = await signInRes.json();
    console.log(`[seed-android] Verified existing Auth Emulator user ${data.email} (uid=${data.localId})`);
    user = { uid: data.localId, email: data.email, idToken: data.idToken };
  }

  if (account.emailVerified) {
    const updateUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/projects/${encodeURIComponent(PROJECT_ID)}/accounts:update`;
    const updateRes = await fetch(updateUrl, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer owner'
      },
      body: JSON.stringify({
        localId: user.uid,
        emailVerified: true
      })
    });
    if (!updateRes.ok) {
      throw new Error(
        `Failed to mark emailVerified for ${account.email} (HTTP ${updateRes.status}): ${await updateRes.text()}`
      );
    }
  }

  return user;
}

async function ensureUserProfile(firestoreOrigin, user, account) {
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DATABASE_ID)}/documents/users/${encodeURIComponent(user.uid)}`;

  // Use the local Firestore Emulator admin bypass so CI accounts start with exact RBAC role & status
  const headers = {
    'Content-Type': 'application/json',
    Authorization: 'Bearer owner'
  };

  // Offset by 1s to guarantee `createdAt <= request.time` & `updatedAt <= request.time` in firestore.rules
  const timestampIso = new Date(Date.now() - 1000).toISOString();
  const body = {
    fields: {
      uid: { stringValue: user.uid },
      displayName: { stringValue: account.displayName },
      email: { stringValue: user.email },
      role: { stringValue: account.role },
      status: { stringValue: account.status },
      teamIds: { arrayValue: { values: [] } },
      statusUpdatedBy: { stringValue: 'e2e_emulator_seed' },
      statusUpdatedAt: { timestampValue: timestampIso },
      blockReason: { stringValue: account.blockReason ?? '' },
      preferredLanguage: { stringValue: PREFERRED_LANGUAGE },
      createdAt: { timestampValue: timestampIso },
      updatedAt: { timestampValue: timestampIso }
    }
  };

  const upsertRes = await fetch(docUrl, {
    method: 'PATCH',
    headers,
    body: JSON.stringify(body)
  });

  if (!upsertRes.ok) {
    throw new Error(
      `Firestore profile upsert failed for ${account.email} (HTTP ${upsertRes.status}): ${await upsertRes.text()}`
    );
  }

  console.log(
    `[seed-android] Seeded ${account.role}/${account.status} profile users/${user.uid} (${account.email})`
  );
}

async function main() {
  const authOrigin = normalizeOrigin(AUTH_HOST);
  const firestoreOrigin = normalizeOrigin(FIRESTORE_HOST);

  await waitForEmulator('Firebase Auth', authOrigin);
  await waitForEmulator('Firebase Firestore', firestoreOrigin);

  for (const account of SEED_ACCOUNTS) {
    const user = await ensureAuthUser(authOrigin, account);
    await ensureUserProfile(firestoreOrigin, user, account);
  }

  console.log('[seed-android] Emulator seeding complete.');
}

main().catch((err) => {
  console.error('[seed-android] FATAL:', err);
  process.exit(1);
});
