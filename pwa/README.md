# PawGuard iPhone Companion (PWA)

Installable mobile-first Progressive Web App for PawGuard synced in real time with the Android app's Firebase Authentication and named Firestore database (`ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e`).

## One-Time Firebase & GitHub Setup ($0 Free Spark Tier)

1. **Register a Web App in Firebase Console:**
   - Open Firebase Console → Project `gen-lang-client-0542576536` → **Project settings** → **Your apps** → **Add app → Web**.
   - Copy `apiKey`, `messagingSenderId`, and `appId`.
2. **Verify Authorized Domain:**
   - In Firebase Console → **Authentication → Settings → Authorized domains**, verify `gen-lang-client-0542576536.web.app` is listed.
3. **Add GitHub Repository Secrets (Settings → Secrets and variables → Actions):**
   - `FIREBASE_SERVICE_ACCOUNT_GEN_LANG_CLIENT_0542576536` *(required for automated deploy: Firebase Console → Project settings → Service accounts → Generate new private key)*
   - `VITE_FIREBASE_API_KEY`, `VITE_FIREBASE_MESSAGING_SENDER_ID`, `VITE_FIREBASE_APP_ID` *(can be placed in either Secrets or Variables; when hosted on Firebase Hosting `*.web.app`, the app also automatically falls back to `/__/firebase/init.json`)*
   - *(Optional Phase 2 Web AI)* `VITE_FIREBASE_APP_CHECK_SITE_KEY` *(reCAPTCHA Enterprise site key)*
4. **Push to `main`:**
   - `.github/workflows/deploy-pwa.yml` automatically typechecks, tests, builds, verifies that `sw.js` excludes `/__/auth/*`, and deploys to `https://gen-lang-client-0542576536.firebaseapp.com` (and `.web.app`).
   - Pull requests automatically deploy temporary preview URLs for iPhone testing before merging.

## Installing on iPhone

1. Open `https://gen-lang-client-0542576536.firebaseapp.com` in **Safari** on iPhone *(same-origin with Google OAuth's pre-authorized `/__/auth/handler`)*
2. Tap the **Share** button → **Add to Home Screen**.
3. Open **PawGuard** from the Home Screen icon and sign in with Google.

## Local Development

```bash
cp pwa/.env.example pwa/.env.local
# Fill in VITE_FIREBASE_API_KEY, VITE_FIREBASE_MESSAGING_SENDER_ID, VITE_FIREBASE_APP_ID
npm --prefix pwa install
npm --prefix pwa run dev
```

## Verification Commands

```bash
npm --prefix pwa run typecheck
npm --prefix pwa run typecheck:e2e
npm --prefix pwa test
npm --prefix pwa run build

# One-time browser install for Playwright E2E (Pixel 7 Chromium + iPhone 14 WebKit)
npm --prefix pwa run e2e:install

# Run Playwright E2E against local Firebase Auth (9099) + Firestore (8085) Emulators
npm run test:e2e:web
```

