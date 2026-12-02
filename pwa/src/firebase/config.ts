import { FirebaseApp, getApps, initializeApp } from 'firebase/app';
import {
  Auth,
  GoogleAuthProvider,
  browserLocalPersistence,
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

export function getFirebaseBundle(): FirebaseBundle | null {
  if (cachedBundle) return cachedBundle;
  const env = readFirebaseWebEnv();
  if (!isFirebaseConfigured(env)) return null;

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
      persistence: [indexedDBLocalPersistence, browserLocalPersistence]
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

export async function consumePendingRedirectResult(auth: Auth): Promise<void> {
  try {
    await getRedirectResult(auth);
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
    await signInWithRedirect(auth, provider);
    return;
  }

  try {
    await signInWithPopup(auth, provider);
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code ?? '';
    if (
      code === 'auth/popup-blocked' ||
      code === 'auth/operation-not-supported-in-this-environment' ||
      code === 'auth/cancelled-popup-request'
    ) {
      await signInWithRedirect(auth, provider);
      return;
    }
    throw err;
  }
}

export async function signOutUser(auth: Auth): Promise<void> {
  await firebaseSignOut(auth);
}
