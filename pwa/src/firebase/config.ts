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
import { isIosUserAgent } from '../utils/ios';
import { pawGuardV1Cache } from './v1Cache';

export interface FirebaseWebEnv {
  apiKey: string;
  authDomain: string;
  projectId: string;
  storageBucket: string;
  messagingSenderId: string;
  appId: string;
  firestoreDatabaseId: string;
  appCheckSiteKey: string;
  welcomeEmailWebhookUrl: string;
  useEmulator: boolean;
  authEmulatorHost: string;
  firestoreEmulatorHost: string;
}

export function isEmulatorModeEnabled(): boolean {
  return (import.meta.env.VITE_FIREBASE_USE_EMULATOR ?? '').trim().toLowerCase() === 'true';
}

export const GOOGLE_REDIRECT_PENDING_KEY = 'pawguard_google_redirect_pending_v1';

/**
 * Keeps `authDomain` on the authorized Firebase Auth handler domain (`*.firebaseapp.com`
 * by default) so Google OAuth never hits `redirect_uri_mismatch` on `*.web.app`.
 * When the user opens the app directly on `*.firebaseapp.com`, it naturally matches
 * same-origin as well.
 */
export function resolveSameOriginAuthDomain(
  configuredAuthDomain: string,
  useEmulator: boolean,
  currentHost: string | undefined = typeof window !== 'undefined' ? window.location.host : undefined
): string {
  const cleanConfigured = configuredAuthDomain.trim();
  if (useEmulator || !currentHost) return cleanConfigured;
  const hostname = currentHost.split(':')[0]?.toLowerCase() ?? '';
  if (hostname.endsWith('.firebaseapp.com')) {
    return currentHost;
  }
  return cleanConfigured;
}

export function readFirebaseWebEnv(): FirebaseWebEnv {
  const useEmulator = isEmulatorModeEnabled();
  const configuredAuthDomain = (
    import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ?? 'gen-lang-client-0542576536.firebaseapp.com'
  ).trim();
  return {
    apiKey: (import.meta.env.VITE_FIREBASE_API_KEY ?? (useEmulator ? 'demo-pawguard-api-key' : '')).trim(),
    authDomain: resolveSameOriginAuthDomain(configuredAuthDomain, useEmulator),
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
    welcomeEmailWebhookUrl: useEmulator
      ? ''
      : (
          import.meta.env.VITE_WELCOME_EMAIL_WEBHOOK_URL?.trim() ||
          'https://script.google.com/macros/s/AKfycbzTIBpq7Rab5kNK-vYwwdWRwSZO0kzD6TqPjuPCvaw4yLslmZKT1rA38bILOYVj9pnP/exec'
        ),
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
    // On iOS Safari / Home Screen PWA, backgrounding the page during an OAuth popup can
    // close IndexedDB handles. Putting browserLocalPersistence first on iOS prevents dropped sessions.
    const persistenceOrder = isIosUserAgent()
      ? [browserLocalPersistence, indexedDBLocalPersistence]
      : [indexedDBLocalPersistence, browserLocalPersistence];
    auth = initializeAuth(app, {
      persistence: persistenceOrder,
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
      authDomain: resolveSameOriginAuthDomain(
        (raw.authDomain ?? baseEnv.authDomain).trim(),
        baseEnv.useEmulator
      ),
      projectId: (raw.projectId ?? baseEnv.projectId).trim(),
      storageBucket: (raw.storageBucket ?? baseEnv.storageBucket).trim(),
      messagingSenderId: (raw.messagingSenderId ?? baseEnv.messagingSenderId ?? '').trim(),
      appId: (raw.appId ?? baseEnv.appId ?? '').trim(),
      firestoreDatabaseId: baseEnv.firestoreDatabaseId || DEFAULT_FIRESTORE_DATABASE_ID,
      appCheckSiteKey: baseEnv.appCheckSiteKey,
      welcomeEmailWebhookUrl: baseEnv.welcomeEmailWebhookUrl,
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

function markGoogleRedirectPending(): void {
  try {
    window.sessionStorage.setItem(GOOGLE_REDIRECT_PENDING_KEY, String(Date.now()));
  } catch {
    // Ignore storage restrictions in private browsing
  }
}

export function consumeGoogleRedirectPendingFlag(): boolean {
  try {
    const raw = window.sessionStorage.getItem(GOOGLE_REDIRECT_PENDING_KEY);
    if (!raw) return false;
    window.sessionStorage.removeItem(GOOGLE_REDIRECT_PENDING_KEY);
    const ts = Number.parseInt(raw, 10);
    // Treat flags older than 10 minutes as stale
    return Number.isFinite(ts) && Date.now() - ts < 10 * 60 * 1000;
  } catch {
    return false;
  }
}

export async function consumePendingRedirectResult(
  auth: Auth,
  language: 'en' | 'uk' = 'en'
): Promise<{ signedIn: boolean; error: string | null }> {
  try {
    const result = await getRedirectResult(auth, browserPopupRedirectResolver);
    return { signedIn: Boolean(result?.user || auth.currentUser), error: null };
  } catch (err) {
    console.warn('Google sign-in redirect check warning:', err);
    const code = (err as { code?: string })?.code ?? '';
    if (!code || code === 'auth/popup-closed-by-user' || code === 'auth/cancelled-popup-request') {
      return { signedIn: Boolean(auth.currentUser), error: null };
    }
    return { signedIn: Boolean(auth.currentUser), error: mapGoogleAuthError(err, language) };
  }
}

/**
 * Signs in with Google using `signInWithPopup` first across ALL browsers including iPhone
 * Safari & iOS Home Screen PWAs (Firebase's official Option 1 to bypass Safari ITP third-party
 * storage blocking on `signInWithRedirect`). Falls back to `signInWithRedirect` only if the
 * browser explicitly blocks or does not support popups.
 */
export async function signInWithGoogleSmart(auth: Auth): Promise<void> {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });

  try {
    await signInWithPopup(auth, provider, browserPopupRedirectResolver);
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code ?? '';
    if (
      code === 'auth/popup-blocked' ||
      code === 'auth/operation-not-supported-in-this-environment'
    ) {
      markGoogleRedirectPending();
      await signInWithRedirect(auth, provider, browserPopupRedirectResolver);
      return;
    }
    throw err;
  }
}

export function getIosStandaloneRedirectFallbackError(language: 'en' | 'uk' = 'en'): string {
  if (language === 'uk') {
    return 'iPhone заблокував передачу сесії Google після переадресації в режимі «На екран Додому». Спробуйте увійти ще раз, відкрийте PawGuard у звичайному Safari або скористайтеся входом через Email.';
  }
  return 'iOS blocked the Google sign-in session during redirect in Home Screen mode. Please try again, open PawGuard in Safari, or sign in with Email.';
}

export function mapGoogleAuthError(err: unknown, language: 'en' | 'uk' = 'en'): string {
  const code = (err as { code?: string })?.code ?? '';
  const isUk = language === 'uk';
  switch (code) {
    case 'auth/popup-closed-by-user':
      return isUk
        ? 'Вікно входу через Google було закрито до завершення. Спробуйте ще раз.'
        : 'Google sign-in was closed before completing. Please try again.';
    case 'auth/cancelled-popup-request':
      return isUk
        ? 'Запит на вхід через Google було скасовано. Натисніть кнопку ще раз.'
        : 'Google sign-in request was cancelled. Please tap the button again.';
    case 'auth/unauthorized-domain':
      return isUk
        ? 'Цей домен ще не додано до Authorized domains у Firebase Console.'
        : 'This domain is not authorized in Firebase Console (Authentication → Settings → Authorized domains).';
    case 'auth/network-request-failed':
      return isUk
        ? 'Помилка мережі. Перевірте інтернет-з’єднання і спробуйте ще раз.'
        : 'Network error. Please check your internet connection.';
    default:
      return (
        (err as { message?: string })?.message ??
        (isUk ? 'Не вдалося увійти через Google. Спробуйте ще раз.' : 'Sign-in failed. Please try again.')
      );
  }
}

export function mapEmailAuthError(err: unknown, language: 'en' | 'uk' = 'en'): string {
  const code = (err as { code?: string })?.code ?? '';
  const isUk = language === 'uk';
  switch (code) {
    case 'auth/invalid-email':
      return isUk
        ? 'Введіть коректну email-адресу.'
        : 'Please enter a valid email address.';
    case 'auth/invalid-credential':
    case 'auth/wrong-password':
    case 'auth/user-not-found':
      return isUk
        ? 'Невірний email або пароль. Перевірте дані і спробуйте ще раз.'
        : 'Invalid email or password. Please check your credentials and try again.';
    case 'auth/email-already-in-use':
      return isUk
        ? 'Акаунт із таким email уже існує. Спробуйте увійти на вкладці «Вхід».'
        : 'An account with this email already exists. Try signing in instead.';
    case 'auth/weak-password':
      return isUk
        ? 'Пароль надто слабкий. Використайте щонайменше 6 символів.'
        : 'Password is too weak. Use at least 6 characters.';
    case 'auth/too-many-requests':
      return isUk
        ? 'Забагато спроб. Зачекайте кілька хвилин і спробуйте ще раз.'
        : 'Too many attempts. Please wait a few minutes and try again.';
    case 'auth/operation-not-allowed':
      return isUk
        ? 'Реєстрація через email і пароль ще не увімкнена у Firebase Console (Authentication → Sign-in method). Скористайтеся кнопкою «Увійти через Google» вище або увімкніть Email/Password у Firebase Console.'
        : 'Email/Password sign-in is not yet enabled in Firebase Console (Authentication → Sign-in method). Use "Sign in with Google" above, or enable Email/Password in Firebase Console.';
    case 'auth/network-request-failed':
      return isUk
        ? 'Помилка мережі. Перевірте інтернет-з’єднання і спробуйте ще раз.'
        : 'Network error. Please check your internet connection.';
    default:
      return (
        (err as { message?: string })?.message ??
        (isUk ? 'Помилка авторизації. Спробуйте ще раз.' : 'Authentication failed. Please try again.')
      );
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
  pawGuardV1Cache.syncSession(null);
  await firebaseSignOut(auth);
}
