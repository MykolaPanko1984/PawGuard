# PawGuard Bilingual Verification Email Setup Guide ($0)

This guide explains how to activate the **$0 / free-tier** automated Ukrainian & English verification email for new volunteers across both **Android** and **Web/iPhone PWA** using **Google Apps Script + Gmail (`punkfranuk@gmail.com`)**.

No credit card, no Firebase Blaze upgrade, and no custom domain are required.

---

## Step 1 — Copy Your Firebase Web API Key

1. Open [Firebase Console](https://console.firebase.google.com) and open your **PawGuard** project (`gen-lang-client-0542576536`).
2. Click the **Gear icon** (top-left, next to *Project Overview*) → **Project settings**.
3. On the **General** tab, copy your **Web API Key** (starts with `AIza...`). *(This is the same value already stored in your GitHub Secret `VITE_FIREBASE_API_KEY`.)*

---

## Step 2 — Create the Google Apps Script Project

1. Open [https://script.google.com](https://script.google.com).
2. Confirm in the **top-right profile avatar** that you are signed in as **`punkfranuk@gmail.com`** (whichever Google account deploys the script sends the emails).
3. Click **+ New project** (top-left).
4. Rename **Untitled project** to **`PawGuard Verification Mailer`**.
5. Replace everything in `Code.gs` with the full contents of:
   - `scripts/google-apps-script/pawguard-verification-mailer.gs`
6. Press **Ctrl+S** (or click the **Save** icon).

---

## Step 3 — Configure Server-Side Script Properties

1. In Google Apps Script's left sidebar, click the **Gear icon (Project Settings)**.
2. Scroll down to **Script Properties** → click **Add script property**.
3. Add these **3 required properties** (exact names, case-sensitive):

| Property | Value |
| :--- | :--- |
| `FIREBASE_WEB_API_KEY` | Your `AIza...` Web API Key from Step 1 |
| `FIREBASE_PROJECT_ID` | `gen-lang-client-0542576536` |
| `FIRESTORE_DATABASE_ID` | `ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e` |

4. *(Optional — these safe defaults are already built into the script)*:

| Optional Property | Built-in Default | Purpose |
| :--- | :--- | :--- |
| `ADMIN_EMAIL` | `punkfranuk@gmail.com` | Reply-To & daily burst-alert address |
| `MAX_EMAILS_PER_HOUR` | `8` | Hourly burst circuit breaker |
| `MAX_EMAILS_PER_DAY` | `25` | Daily PawGuard cap |
| `MIN_GMAIL_QUOTA_RESERVE` | `20` | Always keep ≥20 emails/day free for your personal Gmail |
| `REQUIRE_EMAIL_VERIFIED` | `true` | Only send after Firebase verifies the email address |

5. Click **Save script properties**.

---

## Step 4 — Deploy as a Web App & Authorize Gmail Once

1. Click **Deploy** (top-right) → **New deployment**.
2. Click the **Gear icon** next to *Select type* → choose **Web app**.
3. Set:
   - **Description:** `PawGuard Verification Mailer v1`
   - **Execute as:** **`Me (punkfranuk@gmail.com)`**
   - **Who has access:** **`Anyone`** *(Protected server-side by Firebase Auth ID token verification.)*
4. Click **Deploy**.
5. Click **Authorize access** → select **`punkfranuk@gmail.com`** → click **Advanced** → **Go to PawGuard Verification Mailer (unsafe)** → **Allow**.
6. Copy the **Web app URL** ending in `/exec` (example: `https://script.google.com/macros/s/AKfycb.../exec`).

> **Tip for future edits:** If you ever update `Code.gs` later, click **Deploy → Manage deployments → Pencil (Edit) → Version: New version → Deploy** so your `/exec` URL never changes and neither Android nor Web needs a rebuild.

---

## Step 5 — Save the Webhook URL in GitHub Actions Variables

1. Open your **PawGuard** repository on GitHub.
2. Go to **Settings → Secrets and variables → Actions → Variables** tab.
3. Click **New repository variable**:
   - **Name:** `WELCOME_EMAIL_WEBHOOK_URL`
   - **Value:** paste your `https://script.google.com/macros/s/.../exec` URL.
4. Click **Add variable**.

Both **Release PawGuard** (Android APK + Web PWA) and **Deploy PWA** automatically pick up `WELCOME_EMAIL_WEBHOOK_URL`.

---

## Step 6 — End-to-End Verification Checklist

1. Trigger a standard release build so both the Web PWA and signed Android APK embed the new `WELCOME_EMAIL_WEBHOOK_URL`.
2. **Ukrainian Google Sign-In Test:** Switch language to **Українська**, sign in with a fresh test Google account, confirm the Ukrainian modal opens and transitions to *Лист надіслано*, and verify the Ukrainian email arrived with Reply-To `punkfranuk@gmail.com`.
3. **No-Duplicate Test:** Sign out and sign back in with that same test account — no second modal and no second email should be sent.
4. **English Test:** Repeat with a fresh test account in **English** to verify the English modal and full English email.

### Resetting a Test Account
To re-test with the same email address:
1. Delete the test user in Firebase Console (**Authentication** and **Firestore `/users/{uid}`**).
2. In Apps Script **Project Settings → Script Properties**, clear `SENT_UIDS` and `SENT_EMAILS` (or run `resetSentHistoryForTesting('test@example.com', 'uid')`).
