export interface EmulatorAccount {
  email: string;
  password: string;
  displayName?: string;
}

export interface SeededEmulatorUser {
  uid: string;
  email: string;
  idToken: string;
}

const DEFAULT_AUTH_HOST = process.env.VITE_FIREBASE_AUTH_EMULATOR_HOST ?? '127.0.0.1:9099';
const DEFAULT_FIRESTORE_HOST = process.env.VITE_FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085';
const FAKE_API_KEY = process.env.VITE_FIREBASE_API_KEY ?? 'demo-pawguard-api-key';

function normalizeOrigin(host: string): string {
  return host.startsWith('http://') || host.startsWith('https://')
    ? host.replace(/\/$/, '')
    : `http://${host.replace(/\/$/, '')}`;
}

export function getWebTestCredentials(): Required<EmulatorAccount> {
  return {
    email: (process.env.E2E_WEB_EMAIL ?? 'e2e-web@pawguard.test').trim(),
    password: process.env.E2E_WEB_PASSWORD ?? 'PawGuardWebE2E!2026',
    displayName: process.env.E2E_WEB_DISPLAY_NAME ?? 'E2E Web Volunteer'
  };
}

export async function assertEmulatorsReachable(): Promise<void> {
  const authOrigin = normalizeOrigin(DEFAULT_AUTH_HOST);
  const firestoreOrigin = normalizeOrigin(DEFAULT_FIRESTORE_HOST);

  try {
    const authRes = await fetch(`${authOrigin}/`);
    if (!authRes.ok && authRes.status >= 500) {
      throw new Error(`HTTP ${authRes.status}`);
    }
  } catch (err) {
    throw new Error(
      `Firebase Auth Emulator is not reachable at ${authOrigin}. Start emulators first with: firebase emulators:start --only auth,firestore (cause: ${String(err)})`
    );
  }

  try {
    const fsRes = await fetch(`${firestoreOrigin}/`);
    if (!fsRes.ok && fsRes.status >= 500) {
      throw new Error(`HTTP ${fsRes.status}`);
    }
  } catch (err) {
    throw new Error(
      `Firebase Firestore Emulator is not reachable at ${firestoreOrigin}. Start emulators first with: firebase emulators:start --only auth,firestore (cause: ${String(err)})`
    );
  }
}

/**
 * Idempotently ensures the isolated CI user exists in the Firebase Auth Emulator.
 */
export async function ensureEmulatorUser(
  account: EmulatorAccount
): Promise<SeededEmulatorUser> {
  const authOrigin = normalizeOrigin(DEFAULT_AUTH_HOST);
  const signUpUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=${encodeURIComponent(FAKE_API_KEY)}`;

  const signUpRes = await fetch(signUpUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      email: account.email,
      password: account.password,
      displayName: account.displayName ?? 'E2E Volunteer',
      returnSecureToken: true
    })
  });

  if (signUpRes.ok) {
    const body = (await signUpRes.json()) as {
      localId: string;
      email: string;
      idToken: string;
    };
    return {
      uid: body.localId,
      email: body.email,
      idToken: body.idToken
    };
  }

  const errBody = (await signUpRes.json().catch(() => ({}))) as {
    error?: { message?: string };
  };

  if (errBody.error?.message !== 'EMAIL_EXISTS') {
    throw new Error(
      `Failed to create Auth Emulator user ${account.email}: ${JSON.stringify(errBody)}`
    );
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
    const signInErr = await signInRes.text();
    throw new Error(`Failed to verify existing Auth Emulator user ${account.email}: ${signInErr}`);
  }

  const body = (await signInRes.json()) as {
    localId: string;
    email: string;
    idToken: string;
  };
  return {
    uid: body.localId,
    email: body.email,
    idToken: body.idToken
  };
}
