import { FirebaseApp, getApps, initializeApp } from 'firebase/app';
import {
  Auth,
  GoogleAuthProvider,
  browserLocalPersistence,
  browserPopupRedirectResolver,
  connectAuthEmulator,
  createUserWithEmailAndPassword,
  getAuth,
  getRedirectResult,
  indexedDBLocalPersistence,
  initializeAuth,
  sendEmailVerification,
  sendPasswordResetEmail,
  signInWithEmailAndPassword,
  signInWithPopup,
  signInWithRedirect,
  signOut as firebaseSignOut,
  updateProfile
} from 'firebase/auth';
import {
  Firestore,
  connectFirestoreEmulator,
  getFirestore,
  initializeFirestore,
  persistentLocalCache,
  persistentMultipleTabManager
} from 'firebase/firestore';
import { ReCaptchaEnterpriseProvider, initializeAppCheck } from 'firebase/app-check';
import { DEFAULT_FIRESTORE_DATABASE_ID } from '../types/models';
import { isIosUserAgent, isStandaloneDisplayMode } from '../utils/ios';

export interface FirebaseWebEnv {
  apiKey: string;
  authDomain: string;
  projectId: string;
  storageBucket: string;
  messagingSenderId: string;
  appId: string;
  firestoreDatabaseId: string;
  appCheckSiteKey: string;
  useEmulator: boolean;
  authEmulatorHost: string;
  firestoreEmulatorHost: string;
}

export function isEmulatorModeEnabled(): boolean {
  return (import.meta.env.VITE_FIREBASE_USE_EMULATOR ?? '').trim().toLowerCase() === 'true';
}

export function readFirebaseWebEnv(): FirebaseWebEnv {
  const useEmulator = isEmulatorModeEnabled();
  return {
    apiKey: (import.meta.env.VITE_FIREBASE_API_KEY ?? (useEmulator ? 'demo-pawguard-api-key' : '')).trim(),
    authDomain: (
      import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ?? 'gen-lang-client-0542576536.firebaseapp.com'
    ).trim(),
    projectId: (import.meta.env.VITE_FIREBASE_PROJECT_ID ?? 'gen-lang-client-0542576536').trim(),
    storageBucket: (
      import.meta.env.VITE_FIREBASE_STORAGE_BUCKET ?? 'gen-lang-client-0542576536.firebasestorage.app'
    ).trim(),
    messagingSenderId: (
      import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID ?? (useEmulator ? '18988386840' : '')
    ).trim(),
    appId: (
      import.meta.env.VITE_FIREBASE_APP_ID ?? (useEmulator ? '1:18988386840:web:pawguard-e2e' : '')
    ).trim(),
    firestoreDatabaseId: (
      import.meta.env.VITE_FIRESTORE_DATABASE_ID ?? DEFAULT_FIRESTORE_DATABASE_ID
    ).trim(),
    appCheckSiteKey: useEmulator ? '' : (import.meta.env.VITE_FIREBASE_APP_CHECK_SITE_KEY ?? '').trim(),
    useEmulator,
    authEmulatorHost: (import.meta.env.VITE_FIREBASE_AUTH_EMULATOR_HOST ?? '127.0.0.1:9099').trim(),
    firestoreEmulatorHost: (
      import.meta.env.VITE_FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085'
    ).trim()
  };
}

export function isFirebaseConfigured(env: FirebaseWebEnv = readFirebaseWebEnv()): boolean {
  return Boolean(env.apiKey && env.projectId && env.appId);
}

export interface FirebaseBundle {
  app: FirebaseApp;
  auth: Auth;
  db: Firestore;
  env: FirebaseWebEnv;
}

let cachedBundle: FirebaseBundle | null = null;
let appCheckInitialized = false;
let authEmulatorConnected = false;
let firestoreEmulatorConnected = false;

function parseHostAndPort(hostPort: string, defaultPort: number): { host: string; port: number } {
  const cleaned = hostPort.replace(/^https?:\/\//, '').trim();
  const lastColon = cleaned.lastIndexOf(':');
  if (lastColon === -1) return { host: cleaned || '127.0.0.1', port: defaultPort };
  const host = cleaned.slice(0, lastColon) || '127.0.0.1';
  const port = Number.parseInt(cleaned.slice(lastColon + 1), 10) || defaultPort;
  return { host, port };
}

function initializeFirebaseFromEnv(env: FirebaseWebEnv): FirebaseBundle {
  const app =
    getApps().length > 0
      ? getApps()[0]
      : initializeApp({
          apiKey: env.apiKey,
          authDomain: env.authDomain,
          projectId: env.projectId,
          storageBucket: env.storageBucket,
          messagingSenderId: env.messagingSenderId,
          appId: env.appId
        });

  let auth: Auth;
  try {
    auth = initializeAuth(app, {
      persistence: [indexedDBLocalPersistence, browserLocalPersistence],
      popupRedirectResolver: browserPopupRedirectResolver
    });
  } catch {
    auth = getAuth(app);
  }

  let db: Firestore;
  try {
    db = initializeFirestore(
      app,
      {
        localCache: persistentLocalCache({
          tabManager: persistentMultipleTabManager()
        })
      },
      env.firestoreDatabaseId
    );
  } catch {
    db = getFirestore(app, env.firestoreDatabaseId);
  }

  if (env.useEmulator) {
    if (!authEmulatorConnected) {
      const authUrl = env.authEmulatorHost.startsWith('http')
        ? env.authEmulatorHost
        : `http://${env.authEmulatorHost}`;
      connectAuthEmulator(auth, authUrl, { disableWarnings: true });
      authEmulatorConnected = true;
    }
    if (!firestoreEmulatorConnected) {
      const { host, port } = parseHostAndPort(env.firestoreEmulatorHost, 8085);
      connectFirestoreEmulator(db, host, port);
      firestoreEmulatorConnected = true;
    }
  }

  if (
    !env.useEmulator &&
    env.appCheckSiteKey &&
    !appCheckInitialized &&
    typeof window !== 'undefined'
  ) {
    try {
      initializeAppCheck(app, {
        provider: new ReCaptchaEnterpriseProvider(env.appCheckSiteKey),
        isTokenAutoRefreshEnabled: true
      });
      appCheckInitialized = true;
    } catch (err) {
      console.warn('Web App Check initialization skipped:', err);
    }
  }

  cachedBundle = { app, auth, db, env };
  return cachedBundle;
}

export function getFirebaseBundle(): FirebaseBundle | null {
  if (cachedBundle) return cachedBundle;
  const env = readFirebaseWebEnv();
  if (!isFirebaseConfigured(env)) return null;
  return initializeFirebaseFromEnv(env);
}

/**
 * Resolves Firebase config synchronously from VITE_FIREBASE_* env vars first,
 * and falls back to Firebase Hosting's reserved `/__/firebase/init.json` endpoint
 * so deploys on `*.web.app` work automatically even without build-time secrets.
 */
export async function resolveFirebaseBundleAsync(): Promise<FirebaseBundle | null> {
  const syncBundle = getFirebaseBundle();
  if (syncBundle) return syncBundle;
  if (typeof window === 'undefined' || typeof fetch !== 'function') return null;

  try {
    const res = await fetch('/__/firebase/init.json', { cache: 'no-store' });
    if (!res.ok) return null;
    const raw = (await res.json()) as Partial<FirebaseWebEnv>;
    const baseEnv = readFirebaseWebEnv();

    const merged: FirebaseWebEnv = {
      apiKey: (raw.apiKey ?? baseEnv.apiKey ?? '').trim(),
      authDomain: (raw.authDomain ?? baseEnv.authDomain).trim(),
      projectId: (raw.projectId ?? baseEnv.projectId).trim(),
      storageBucket: (raw.storageBucket ?? baseEnv.storageBucket).trim(),
      messagingSenderId: (raw.messagingSenderId ?? baseEnv.messagingSenderId ?? '').trim(),
      appId: (raw.appId ?? baseEnv.appId ?? '').trim(),
      firestoreDatabaseId: baseEnv.firestoreDatabaseId || DEFAULT_FIRESTORE_DATABASE_ID,
      appCheckSiteKey: baseEnv.appCheckSiteKey,
      useEmulator: baseEnv.useEmulator,
      authEmulatorHost: baseEnv.authEmulatorHost,
      firestoreEmulatorHost: baseEnv.firestoreEmulatorHost
    };

    if (!isFirebaseConfigured(merged)) return null;
    return initializeFirebaseFromEnv(merged);
  } catch {
    return null;
  }
}

export async function consumePendingRedirectResult(auth: Auth): Promise<void> {
  try {
    await getRedirectResult(auth, browserPopupRedirectResolver);
  } catch (err) {
    console.warn('Google sign-in redirect check warning:', err);
  }
}

/**
 * Signs in with Google using same-origin redirect in iOS Home Screen standalone mode
 * (preventing popup/ITP failures) and popup with redirect fallback on desktop browsers.
 */
export async function signInWithGoogleSmart(auth: Auth): Promise<void> {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });

  const preferRedirect = isIosUserAgent() && isStandaloneDisplayMode();
  if (preferRedirect) {
    await signInWithRedirect(auth, provider, browserPopupRedirectResolver);
    return;
  }

  try {
    await signInWithPopup(auth, provider, browserPopupRedirectResolver);
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code ?? '';
    if (
      code === 'auth/popup-blocked' ||
      code === 'auth/operation-not-supported-in-this-environment' ||
      code === 'auth/cancelled-popup-request'
    ) {
      await signInWithRedirect(auth, provider, browserPopupRedirectResolver);
      return;
    }
    throw err;
  }
}

export function mapEmailAuthError(err: unknown): string {
  const code = (err as { code?: string })?.code ?? '';
  switch (code) {
    case 'auth/invalid-email':
      return 'Please enter a valid email address.';
    case 'auth/invalid-credential':
    case 'auth/wrong-password':
    case 'auth/user-not-found':
      return 'Invalid email or password. Please check your credentials and try again.';
    case 'auth/email-already-in-use':
      return 'An account with this email already exists. Try signing in instead.';
    case 'auth/weak-password':
      return 'Password is too weak. Use at least 6 characters.';
    case 'auth/too-many-requests':
      return 'Too many attempts. Please wait a few minutes and try again.';
    case 'auth/operation-not-allowed':
      return 'Email/Password sign-in is not yet enabled in Firebase Console (Authentication → Sign-in method).';
    case 'auth/network-request-failed':
      return 'Network error. Please check your internet connection.';
    default:
      return (err as { message?: string })?.message ?? 'Authentication failed. Please try again.';
  }
}

export async function signInWithEmailPassword(
  auth: Auth,
  email: string,
  password: string
): Promise<void> {
  const cleanEmail = email.trim();
  if (!cleanEmail || !password) {
    throw new Error('Please enter both email and password.');
  }
  await signInWithEmailAndPassword(auth, cleanEmail, password);
}

export async function signUpWithEmailPassword(
  auth: Auth,
  displayName: string,
  email: string,
  password: string
): Promise<void> {
  const cleanName = displayName.trim();
  const cleanEmail = email.trim();
  if (!cleanName) throw new Error('Please enter your name.');
  if (!cleanEmail) throw new Error('Please enter a valid email address.');
  if (password.length < 6) throw new Error('Password must be at least 6 characters.');

  const cred = await createUserWithEmailAndPassword(auth, cleanEmail, password);
  await updateProfile(cred.user, { displayName: cleanName.slice(0, 80) });
  try {
    await sendEmailVerification(cred.user);
  } catch {
    // Non-fatal if verification email cannot be sent immediately
  }
}

export async function sendPasswordResetForEmail(auth: Auth, email: string): Promise<void> {
  const cleanEmail = email.trim();
  if (!cleanEmail) throw new Error('Please enter your email address first.');
  await sendPasswordResetEmail(auth, cleanEmail);
}

/**
 * Strictly emulator-gated Email/Password sign-in for automated Playwright CI runs.
 * Production builds never expose or invoke this path.
 */
export async function signInWithEmulatorEmailPassword(
  auth: Auth,
  email: string,
  password: string
): Promise<void> {
  if (!isEmulatorModeEnabled()) {
    throw new Error('Emulator sign-in is disabled outside emulator mode.');
  }
  await signInWithEmailAndPassword(auth, email.trim(), password);
}

export async function signOutUser(auth: Auth): Promise<void> {
  await firebaseSignOut(auth);
}
