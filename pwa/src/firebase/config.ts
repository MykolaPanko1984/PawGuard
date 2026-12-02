import { FirebaseApp, getApps, initializeApp } from 'firebase/app';
import {
  Auth,
  GoogleAuthProvider,
  browserLocalPersistence,
  browserPopupRedirectResolver,
  getAuth,
  getRedirectResult,
  indexedDBLocalPersistence,
  initializeAuth,
  signInWithPopup,
  signInWithRedirect,
  signOut as firebaseSignOut
} from 'firebase/auth';
import {
  Firestore,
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
}

export function readFirebaseWebEnv(): FirebaseWebEnv {
  return {
    apiKey: (import.meta.env.VITE_FIREBASE_API_KEY ?? '').trim(),
    authDomain: (
      import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ?? 'gen-lang-client-0542576536.web.app'
    ).trim(),
    projectId: (import.meta.env.VITE_FIREBASE_PROJECT_ID ?? 'gen-lang-client-0542576536').trim(),
    storageBucket: (
      import.meta.env.VITE_FIREBASE_STORAGE_BUCKET ?? 'gen-lang-client-0542576536.firebasestorage.app'
    ).trim(),
    messagingSenderId: (import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID ?? '').trim(),
    appId: (import.meta.env.VITE_FIREBASE_APP_ID ?? '').trim(),
    firestoreDatabaseId: (
      import.meta.env.VITE_FIRESTORE_DATABASE_ID ?? DEFAULT_FIRESTORE_DATABASE_ID
    ).trim(),
    appCheckSiteKey: (import.meta.env.VITE_FIREBASE_APP_CHECK_SITE_KEY ?? '').trim()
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

  if (env.appCheckSiteKey && !appCheckInitialized && typeof window !== 'undefined') {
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
    const isFirebaseHost =
      window.location.hostname.endsWith('.web.app') ||
      window.location.hostname.endsWith('.firebaseapp.com');

    const merged: FirebaseWebEnv = {
      apiKey: (raw.apiKey ?? baseEnv.apiKey ?? '').trim(),
      authDomain: isFirebaseHost
        ? window.location.host
        : (raw.authDomain ?? baseEnv.authDomain).trim(),
      projectId: (raw.projectId ?? baseEnv.projectId).trim(),
      storageBucket: (raw.storageBucket ?? baseEnv.storageBucket).trim(),
      messagingSenderId: (raw.messagingSenderId ?? baseEnv.messagingSenderId ?? '').trim(),
      appId: (raw.appId ?? baseEnv.appId ?? '').trim(),
      firestoreDatabaseId: baseEnv.firestoreDatabaseId || DEFAULT_FIRESTORE_DATABASE_ID,
      appCheckSiteKey: baseEnv.appCheckSiteKey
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

export async function signOutUser(auth: Auth): Promise<void> {
  await firebaseSignOut(auth);
}
