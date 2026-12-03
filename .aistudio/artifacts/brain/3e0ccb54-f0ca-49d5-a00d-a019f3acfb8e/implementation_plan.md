# PawGuard iPhone Companion — Progressive Web App (PWA) *(Final Hardened Plan)*

Build a mobile-first, installable **Progressive Web App (PWA)** for PawGuard so volunteers and admins on iPhone can add it to their Home Screen directly from Safari—with its own app icon, full-screen standalone layout, offline field resilience, and real-time sync with the existing Android app's Firebase Authentication and Firestore database, without needing a Mac, Xcode, or an Apple Developer membership.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> This revision incorporates **all 6 requested iOS Safari PWA safeguards, data contract guardrails, and Phase 2 adjustments**, alongside our `firestore.rules` and Spark free-tier audit fixes. Please review and click **Proceed** to begin implementation:

- **Stack & PWA Lifecycle — React + TypeScript + Vite (`vite-plugin-pwa`):**
  - `registerType: 'prompt'` with an in-app update banner (*"New version available — Tap to reload"* / localized UK equivalent) so Home Screen iPhone users receive updates cleanly without losing unsaved edits.
  - Workbox configured with `navigateFallbackDenylist: [/^\/__/]` so navigation requests to `/__/auth/handler` and `/__/firebase/*` are **never** intercepted by the cached `index.html`, preventing Google Sign-In redirect loops in iOS Home Screen standalone mode.
  - Dynamic viewport height (`100dvh` instead of `100vh`) so the fixed bottom navigation bar never jumps over form inputs when the iOS virtual keyboard opens.
- **Same-Origin Hosting & Modern CI/CD — Firebase Hosting (`$0/month`):**
  - Hosted on your existing Firebase project (`gen-lang-client-0542576536`) with a free permanent HTTPS URL (`https://gen-lang-client-0542576536.web.app`)—no paid hosting or custom domain required.
  - Automated GitHub Actions deployment via a **Firebase Service Account JSON** (with temporary PR preview URLs for testing on real iPhones before merging).
- **Single Source of Truth (`docs/schema-contract.md`) & Zero Rule Drift:**
  - Add `docs/schema-contract.md` in the repository root documenting the exact Firestore schema, validation caps, role bootstrap rules (`volunteer` default for new users, `admin` for bootstrapped email), dual photo caps (`coverPhotoBase64` `<= 60 KB` target / `< 180K` rule cap; gallery `media.dataBase64` `<= 205 KB` budget / `< 220K` rule cap), max 15 tags × 32 chars, max 50 `updateHistory` entries, and `ActivityLog` enum strings so Kotlin Android and TypeScript PWA stay locked in sync with `firestore.rules`.
- **Phased Scope:**
  - **Phase 1 (Core Rescue Companion — 100% Free Spark Tier):** Google Sign-In (iOS standalone-safe), bilingual EN/UK UI, Live Rescue Map (marker clustering + cached tiles + offline GPS/address fallback overlay), virtualized Animals List, unified Tag/Name/Location Search, Add/Edit Pet with Custom Tags & GPS & native iOS Photo Picker with progressive downscaling, Detail View with full Creation/Update Date Timeline, RBAC roles, Admin analytics, in-app Alerts feed, persistent unsynced-writes warning banner, and `docs/schema-contract.md`.
  - **Phase 2 (AI & Voice Parity):** Web Medical Card PDF/Image AI parsing and `MediaRecorder` short audio capture sent directly to multimodal Gemini using verified stable Firebase AI Logic identifiers (`gemini-2.5-flash` with `gemini-2.5-flash-lite` fallback, configurable via env) + Web reCAPTCHA Enterprise App Check, keeping an editable text fallback compatible with iPhone's native keyboard dictation mic.
- **One-Time Firebase Console Prerequisites:**
  1. Register a **Web App** inside Firebase project `gen-lang-client-0542576536` and store its public web config in GitHub Actions variables/secrets.
  2. Confirm `gen-lang-client-0542576536.web.app` is listed under **Authentication → Settings → Authorized domains**.
  3. Add a Firebase Hosting **Service Account JSON** secret in GitHub Actions for automated deploys.
  4. *(Phase 2 only)* Register a **reCAPTCHA Enterprise** site key in Firebase App Check for the web app.

---

## Key iOS Safari, Schema & Reliability Safeguards

| Area | Edge Case / Bottleneck | Engineered Safeguard |
| :--- | :--- | :--- |
| **Auth Redirects** | Workbox SPA fallback intercepts `/__/auth/handler` and causes infinite Google Sign-In loops in iOS standalone mode. | Explicitly set `navigateFallbackDenylist: [/^\/__/]` in `vite-plugin-pwa`, use same-origin `authDomain`, and prefer `signInWithRedirect` in iOS standalone mode (with popup + redirect fallback on desktop). |
| **Photo Picker & Memory** | `<input capture>` hides iPhone Photo Library; decoding 12–48 MP iPhone photos simultaneously crashes Safari's canvas RAM limit and reloads the tab. | Omit `capture` on `<input type="file" accept="image/*">` so iOS opens its native **Photo Library / Take Photo** action sheet; downscale sequentially via `createImageBitmap` (with `browser-image-compression` fallback) before Canvas JPEG encoding, release canvas/object URLs immediately, and auto-draft form state to `sessionStorage`. |
| **Offline Writes & Storage Eviction** | iOS Safari lacks the Background Sync API and can evict idle PWA storage after 7 days; offline map areas render blank gray tiles. | Display a persistent localized banner whenever Firestore `hasPendingWrites` is true (*"Unsynced changes — keep PawGuard open until back online"*); add a clean GPS coordinates/address fallback overlay on Leaflet when tiles fail offline plus a bounded ~250-tile Workbox cache. |
| **iOS Keyboard & Updates** | `100vh` causes fixed bottom navigation bars to jump over inputs when the iOS keyboard opens; silent SW updates can strand or disrupt iOS Home Screen users. | Use `100dvh` layout sizing and `env(safe-area-inset-*)` padding; use `vite-plugin-pwa` `registerType: 'prompt'` with an in-app *"New version available — Tap to reload"* banner. |
| **Strict Schema & Rules Parity** | `firestore.rules` rejects new users unless `role == 'volunteer'` (or bootstrapped admin), caps `coverPhotoBase64` at 180K vs. `media.dataBase64` at 220K, requires atomic `existsAfter(...)` for media, and restricts `activity_logs` / `users` lists by role. | Publish `docs/schema-contract.md` as single source of truth; bootstrap new users as `volunteer`; compress cover thumbnails to `<= 60 KB` and gallery media to `<= 205 KB`; use atomic `WriteBatch` for animal+media creation; use `persistentMultipleTabManager()`; strictly scope `activity_logs` (`actorUid == uid` for non-admins) and admin-gate `/users`. |
| **Phase 2 Voice & Models** | `webkitSpeechRecognition` drops out frequently in iOS Safari standalone PWAs; unverified preview model names risk runtime 404s. | Record short audio via `MediaRecorder` (`audio/mp4` / `audio/webm`) sent straight to multimodal Gemini using verified stable IDs (`gemini-2.5-flash` with `gemini-2.5-flash-lite` fallback), plus an editable text box for iPhone keyboard dictation. |

---

## 1. Overview & Core Concept

- **What It Does:** Delivers the PawGuard homeless dog and cat rescue workflow inside a responsive, touch-native mobile web app engineered specifically for iPhone Safari standalone mode (`Add to Home Screen`). Any sighting pinned, tag added, photo uploaded, or status changed on an iPhone syncs immediately with Android devices—and vice versa.
- **Target Audience / Persona:** Rescue volunteers, foster coordinators, and shelter admins using iPhones in the field who need quick map pinning, search by tag/name/street, status updates, and urgent adoption sharing without App Store distribution delays.
- **Key Value:** Zero Apple Developer fees, zero App Store review wait times, PR preview links for testing on real iPhones before release, and 100% shared data, roles, and security rules with the existing Android app.

---

## 2. User Experience & Visual Design

### Key User Flows

1. **First-Time iPhone Install & Update Lifecycle:**
   - User opens the PawGuard HTTPS URL in iPhone Safari.
   - A dismissible iOS install banner detects Safari mobile (when not yet standalone) and guides: **Tap Share → Add to Home Screen**.
   - Once launched from the Home Screen icon, browser chrome disappears completely, displaying PawGuard full-screen inside a `100dvh` shell with Dynamic Island and Home Indicator safe-area padding.
   - Whenever a newer version is deployed, `vite-plugin-pwa` (`registerType: 'prompt'`) shows an in-app banner: **"New version available — Tap to reload"** (localized EN/UK).
2. **Authentication & Role Bootstrap:**
   - User taps **Sign in with Google** (English or Ukrainian toggle right on the welcome screen).
   - Same-origin `/__/auth/handler` (explicitly bypassed by Service Worker) completes authentication cleanly inside iOS Home Screen standalone mode.
   - Loads or creates `/users/{uid}` (defaulting new signups to `volunteer`, or `admin` for the bootstrapped admin email, matching `firestore.rules`) and applies saved `preferredLanguage`.
3. **Live Rescue Map, Offline Fallback & Unified Search:**
   - Full-bleed interactive Leaflet map with marker clustering, color-coded status pins (**On Street Red**, **In Shelter Yellow**, **In Foster Blue**, **Placed Green**), one-tap **My GPS** locator, and a bounded ~250-tile Workbox cache.
   - When map tiles cannot load offline, a clean **Offline Map Fallback Overlay** surfaces current GPS coordinates, active address/location label, and tappable pin cards so volunteers can still log and inspect rescues without cell signal.
   - Floating unified search bar with scope chips (`All`, `Tag`, `Name`, `Location`) and popular `#tag` chips synchronized seamlessly with the **Animals** tab.
4. **Add / Edit Pet & Native iOS Photo Capture:**
   - Volunteers/Admins tap `+` (or tap the map to place a pin) to edit species, status, shelter name, microchip/ear-tag ID, multi-value custom tags with presets, health notes, vaccinations, and urgent adoption toggle.
   - Form progress auto-saves to `sessionStorage` to protect against iOS background tab eviction.
   - Tapping **Add Photos** triggers `<input type="file" accept="image/*">` (with **no `capture` attribute**) so iOS opens its native action sheet offering **Photo Library**, **Take Photo**, or **Choose File**. Photos are progressively downscaled one-by-one via `createImageBitmap` (or `browser-image-compression` fallback) before Canvas JPEG encoding into a compact cover (`<= 60 KB`, `< 180K` rule cap) and gallery media (`<= 205 KB`, `< 220K` rule cap, max 3 photos), then saved atomically via `WriteBatch`.
5. **Animal Detail, Date Timeline & Urgent Sharing:**
   - Photo gallery with pinch/zoom lightbox, tappable `#tag` chips (jumping straight to filtered search), inline status switcher, location mini-map with deep link to **Apple Maps / Google Maps**, and collapsible **Record History** timeline showing creation date, previous update dates, and editor names.
   - **Share Urgent Need** invokes native iOS `navigator.share` (with clipboard fallback) and direct deep link (`?animal=<id>`).
6. **Offline Sync Warning, Admin & In-App Alerts:**
   - Whenever Firestore reports `hasPendingWrites === true`, a persistent localized banner warns: **"Unsynced changes — keep PawGuard open until back online"** (because iOS Safari lacks Background Sync).
   - Role-gated Admin analytics (totals, urgent count, vaccination rate, status breakdown, team role management, audit log, CSV export) plus in-app Alerts & Profile settings.

### Visual Identity & Theme

- **Aesthetic Direction:** Warm, compassionate **Editorial Field Sanctuary**—matching the Android app's cohesive visual identity while honoring iOS touch physics, crisp hairline dividers, and frosted-glass translucent bars.
- **Color Palette & Mood (Tailwind CSS Theme Tokens):**
  - **Light Mode (Warm Parchment Editorial):**
    - `--background: #FBF8F3` (Warm Parchment)
    - `--surface: #FFFFFF` / `--surface-variant: #F2ECE2` (Warm Sand)
    - `--primary: #1E4D3B` (Deep Forest Evergreen) / `--primary-container: #D7EBE2` (Mint Mist)
    - `--secondary: #D96B43` (Warm Rescue Terracotta) / `--accent: #C88A16` (Ochre Gold)
    - `--foreground: #1C231F` (Ink Charcoal) / `--muted-foreground: #56635B`
  - **Dark Mode (Deep Pine Slate — auto-follows iOS system appearance):**
    - `--background: #101915` / `--surface: #18241F` / `--surface-variant: #22332C`
    - `--primary: #8CC4AC` (Soft Sage) / `--secondary: #F19978` / `--foreground: #F3EFE8`
  - **Semantic Status Tokens (100% consistent with Android):**
    - Placed `#2E7D32`, In Shelter `#C98A00`, In Foster `#1565C0`, On Street `#C62828`.
- **Typography & Hierarchy:**
  - **Display / Headings:** `Montserrat` (SemiBold/Bold, tight tracking) for titles, animal names, and KPIs.
  - **Body / Controls:** `Inter` (Regular/Medium/SemiBold) with a strict `>= 16px` font size on all form inputs to prevent iOS Safari auto-zoom on focus.
- **Component Styling & Adaptive Layout:**
  - `min-h-[100dvh]` / `h-[100dvh]` viewport container so the bottom navigation bar (`Map`, `Animals`, `Admin`, `Alerts`) stays anchored cleanly without jumping over inputs when the iOS virtual keyboard opens; side navigation rail on tablets/desktops (`max-w-xl mx-auto` content width).
  - Minimum `48px × 48px` tap targets on all interactive buttons, chips, and map clusters.
- **Interactive Feedback & Motion:**
  - Smooth bottom-sheet drawers for map pin previews, skeleton loading cards, header **Synced / Syncing / Offline** status pill, persistent **Unsynced Changes** banner when `hasPendingWrites` is true, **Update Available** prompt banner, one-tap **Clear filters**, and localized EN/UK error banners with inline **Retry**.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Frontend Stack & PWA Update Strategy**
  - *Chosen Approach:* **React + TypeScript + Vite + Tailwind CSS** with `vite-plugin-pwa` configured with `registerType: 'prompt'` and `navigateFallbackDenylist: [/^\/__/]`.
  - *Why:* Sub-second load on cellular networks, official modular Firebase JS SDK support, explicit protection for `/__/auth/handler`, and reliable user-triggered updates on iOS Home Screen installs.
  - *Alternatives Considered:* **Compose Multiplatform for Web** (large Wasm payload, weaker iOS IME/camera support, no official Firebase Wasm SDK); `autoUpdate` service workers (can unexpectedly reload mid-form in the field).

- **Decision 2: Same-Origin Firebase Hosting + Service Account CI/CD**
  - *Chosen Approach:* Host on **Firebase Hosting** (`gen-lang-client-0542576536.web.app`) deployed via GitHub Actions with a Firebase Service Account JSON and PR preview channels.
  - *Why:* Same-origin `/__/auth/handler` avoids iOS ITP storage partitioning failures, replaces deprecated `firebase login:ci` tokens, and enables real-iPhone testing on PR preview URLs at $0 cost.
  - *Alternatives Considered:* **GitHub Pages / Vercel** (cross-origin auth redirects frequently break in iOS standalone mode).

- **Decision 3: Single Source of Truth Schema Contract (`docs/schema-contract.md`)**
  - *Chosen Approach:* Maintain a repository-root `docs/schema-contract.md` documenting every Firestore collection, field constraint, role bootstrap rule, photo byte/char cap, and enum value shared across Android (Kotlin) and PWA (TypeScript).
  - *Why:* Prevents subtle schema drift (such as mismatched default roles, photo size limits, or `ActivityLog` action strings) that would cause `PERMISSION_DENIED` failures under `firestore.rules`.

- **Decision 4: Native iOS Photo Picker + Progressive Memory-Safe Compression**
  - *Chosen Approach:* Omit `capture` on `<input type="file" accept="image/*">` and sequentially downscale photos using `createImageBitmap` (or `browser-image-compression` fallback) before Canvas JPEG encoding (`<= 60 KB` cover / `<= 205 KB` gallery).
  - *Why:* Gives volunteers both Camera and Photo Library choices in one native iOS sheet, eliminates 48 MP iPhone WebKit tab crashes, respects both the `180K` cover and `220K` media security-rule caps, and reduces Firestore egress by ~4×.

- **Decision 5: Phase 2 Verified Model IDs & Multimodal Audio Capture**
  - *Chosen Approach:* Use verified stable Firebase AI Logic model identifiers (`gemini-2.5-flash` with `gemini-2.5-flash-lite` fallback, env-configurable) and capture short voice notes via `MediaRecorder` (`audio/mp4` / `audio/webm`) sent straight to multimodal Gemini alongside an editable text fallback.
  - *Why:* Avoids preview-model breakage and replaces unreliable iOS Safari `webkitSpeechRecognition` with higher-accuracy Ukrainian/English audio understanding.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌─────────────────────────────────────────────────────────────────────────┐
│               iPhone Safari / Home Screen PWA (100dvh)                  │
│  ┌───────────────────────────────────────────────────────────────────┐  │
│  │  PWA Shell (Manifest + 180px Apple Icon + Prompt-Update SW)       │  │
│  │  • Workbox navigateFallbackDenylist: [/^\/__/]                    │  │
│  │  • Update Banner ("New version available — Tap to reload")        │  │
│  │  • Safe-Area Chrome + Dismissible iOS "Add to Home Screen" Guide  │  │
│  │  • Bounded Map Tile Cache (~250 tiles, 7d TTL)                    │  │
│  └───────────────────────────────┬───────────────────────────────────┘  │
│                                  ▼                                      │
│  ┌───────────────────────────────────────────────────────────────────┐  │
│  │  App State & Real-Time Stores (Multi-Tab IndexedDB Persistence)   │  │
│  │  • Auth & Role Store (Same-Origin Redirect / Popup, RBAC, EN/UK)  │  │
│  │  • Shared Filter Store (Query, Scope, Tag, Status, Species)       │  │
│  │  • Registry & Sync Store (Estimated Timestamps + Pending Warning) │  │
│  │  • Editor Draft Store (sessionStorage crash recovery)             │  │
│  └──────────┬────────────────────┬───────────────────┬───────────────┘  │
│             ▼                    ▼                   ▼                  │
│  ┌──────────────────┐ ┌──────────────────┐ ┌─────────────────────────┐  │
│  │ Rescue Map View  │ │ Animals List     │ │ Detail / Editor / Admin │  │
│  │ • Leaflet +      │ │ • Virtualized    │ │ • Custom Tags & Presets │  │
│  │   Clustering     │ │   Cards + Blob   │ │ • Native Picker +       │  │
│  │ • Offline GPS /  │ │   Thumbnails     │ │   Progressive Downscale │  │
│  │   Address Overlay│ │ • Unified Search │ │ • Atomic WriteBatch     │  │
│  └──────────────────┘ └──────────────────┘ │ • Date History Timeline │  │
│                                            │ • Phase 2: MediaRecorder│  │
│                                            │   → gemini-2.5-flash    │  │
│                                            └─────────────────────────┘  │
└──────────────────────────────────┬──────────────────────────────────────┘
                                   │ Same-Origin HTTPS (Firebase Hosting)
                                   ▼
┌─────────────────────────────────────────────────────────────────────────┐
│          Shared Firebase Project (gen-lang-client-0542576536)           │
│                                                                         │
│  ┌────────────────────┐  ┌───────────────────────────────────────────┐  │
│  │ Firebase Auth      │  │ Named Firestore DB                        │  │
│  │ • Google Provider  │  │ ai-studio-android-pawguard-3e0ccb54-...   │  │
│  │ • /__/auth/handler │  │ • Governed by docs/schema-contract.md     │  │
│  └────────────────────┘  │ • /users/{uid} (admin-gated list)         │  │
│                          │ • /animals/{id}  (+ /media/{mediaId})     │  │
│  ┌────────────────────┐  │ • /activity_logs/{logId} (role-scoped)    │  │
│  │ Firebase AI Logic  │  │ • Existing Zero-Trust firestore.rules     │  │
│  │ (Phase 2 Web AI)   │  └─────────────────────┬─────────────────────┘  │
│  │ • reCAPTCHA Ent.   │                        │ Real-Time Sync         │
│  │ • gemini-2.5-flash │                        ▼                        │
│  │   / 2.5-flash-lite │           ┌─────────────────────────┐           │
│  └────────────────────┘           │ Existing PawGuard       │           │
│                                   │ Android App (Kotlin)    │           │
│                                   └─────────────────────────┘           │
└─────────────────────────────────────────────────────────────────────────┘
```

### Shared Schema Contract (`docs/schema-contract.md`) & Rules Alignment

- **`docs/schema-contract.md`** (repository root) acts as the single source of truth shared between Android and PWA:
  - **`UserProfile` (`/users/{uid}`):** `{ uid, displayName, email, role, preferredLanguage, createdAt, updatedAt }`; new accounts bootstrap with `role: "volunteer"` (or `"admin"` for the bootstrapped admin email) and `serverTimestamp()`. Only admins query the full `/users` collection.
  - **`AnimalRecord` (`/animals/{animalId}`):** Includes `registryScope: "public_rescue"`, bounded `tags` (max 15, trimmed/deduplicated, ≤ 32 chars), `vaccinations` (max 30), `coverPhotoBase64` (`<= 60 KB` target, strictly `< 180,000` chars rule cap), `updateHistory` (max 50 entries preserving prior Firestore `Timestamp` + editor info with clock-skew-safe clamping), and immutable `createdAt`, `createdByUid`, `createdByName`.
  - **`AnimalMedia` (`/animals/{animalId}/media/{mediaId}`):** Progressive downscaled JPEG (`<= 205 KB` base64 budget, strictly `< 220,000` chars rule cap, max 3 photos/animal), committed atomically in the same `WriteBatch` as animal creation so `existsAfter(...)` always passes.
  - **`ActivityLog` (`/activity_logs/{logId}`):** Exact enum strings (`ANIMAL_CREATED`, `ANIMAL_UPDATED`, `STATUS_CHANGED`, `ANIMAL_DELETED`, `MEDICAL_PARSED`, `MEDIA_ADDED`, `ROLE_UPDATED`, `REPORT_EXPORTED`). Non-admins strictly filter by `where("actorUid", "==", currentUser.uid)`.

### Interactive Component & State Mapping

- **Auth & Role Gate:** Detects iOS standalone mode for same-origin `signInWithRedirect` vs. desktop `signInWithPopup` (with redirect fallback), relies on `navigateFallbackDenylist: [/^\/__/]` to prevent SW redirect loops, resolves `/users/{uid}`, and enforces RBAC.
- **PWA Update & Pending-Writes Banners:** Subscribes to `vite-plugin-pwa` `needRefresh` state for the reload prompt banner, and subscribes to Firestore snapshot `metadata.hasPendingWrites` + `navigator.onLine` to display the persistent **"Unsynced changes — keep PawGuard open until back online"** warning until queued writes commit.
- **Unified Search & Filter Bar (Map ↔ List Sync):** Mutates one shared filter store (`searchQuery`, `searchScope`, `selectedTag`, `status`, `species`, `urgentOnly`). Tapping a `#tag` on Detail opens the filtered list; **Clear filters** resets everything in one tap.
- **Rescue Map & Offline Fallback Overlay:** Renders clustered pins on Leaflet; listens for tile errors / offline state to reveal a clean GPS coordinates + address label fallback overlay while keeping pin selection and GPS tagging usable.
- **Crash-Safe Animal Editor & Progressive Image Pipeline:** Auto-drafts to `sessionStorage`, opens native iOS Photo Library/Camera sheet (`<input type="file" accept="image/*">`, no `capture`), downscales sequentially via `createImageBitmap` / `browser-image-compression` + Canvas cleanup, validates custom tags, and writes animal + media + audit log atomically.
- **Detail Screen & Collapsible Timeline:** Displays reverse-chronological date history (`Last updated` → collapsible `Previous updates` → `Created`) with editor names, zoom gallery, inline status switcher, Apple/Google Maps deep link, and native `navigator.share` / clipboard fallback.

### Key Sequences & Deployment Workflow

```text
1. One-Time Setup (Firebase Console & GitHub)
   Register Web App in Firebase Project ─▶ Confirm *.web.app in Auth Authorized Domains
                                        ─▶ Add Web Config & Service Account JSON to GitHub Secrets

2. Automated CI/CD (GitHub Actions)
   Pull Request ─▶ Build + Typecheck + Unit Tests ─▶ Deploy Temporary iPhone Preview URL
   Push to main ─▶ Build + Typecheck + Unit Tests ─▶ Generate Icons, Manifest & Prompt-Update SW
                                                  ─▶ Deploy Live to Firebase Hosting (HTTPS)

3. iPhone Installation & Daily Use
   Open HTTPS URL in Safari ─▶ Tap Share ─▶ "Add to Home Screen"
                            ─▶ Launch Full-Screen PawGuard Icon (100dvh)
                            ─▶ Same-Origin Google Sign-In ─▶ Live Two-Way Sync with Android
```

### Verification Plan (When Approved for Execution)

- Automated unit and component tests covering: `docs/schema-contract.md` / `firestore.rules` payload compliance (`volunteer` bootstrap role, `< 180K` cover cap, `< 220K` media cap, 15×32 tags, 50 `updateHistory` entries, role-scoped queries), progressive image downscaling & canvas cleanup, pending-writes warning banner, offline map fallback overlay, `vite-plugin-pwa` update prompt hook, RBAC gating, and iOS standalone/install-prompt detection.
- Production build verification (`tsc` typecheck + Vite PWA build + verifying generated Workbox config contains `navigateFallbackDenylist: [/^\/__/]` and `registerType: 'prompt'`, plus confirming Android `compile_applet` remains green).
- Real-device iPhone Safari validation checklist: PR preview URL test, Home Screen icon & `100dvh` keyboard behavior, Google Sign-In persistence without redirect loops, native Photo Library + Take Photo selection with 48 MP photos, airplane-mode pending-writes banner + offline map overlay, in-app update prompt reload, and live Android ↔ iPhone sync.

---

## 5. Resource Budget, Free-Tier Quotas & Hosting Costs

> [!NOTE]
> **Short answer:** **Phase 1 runs 100% free ($0/month)** on Firebase's Spark (free) tier—**no VPS, no paid hosting, and no purchased domain are required.**

### Hosting & Domain

- **No Custom Domain Needed:** Your existing Firebase project (`gen-lang-client-0542576536`) includes a permanent, free HTTPS URL (`https://gen-lang-client-0542576536.web.app`) with automatic SSL. Once added to an iPhone Home Screen, the URL bar is hidden completely anyway. Buying a custom domain (~$10–15/year) is purely optional.
- **No Server / Compute Costs:** Static ~1–2 MB frontend served from Firebase Hosting CDN directly to Firebase Auth and Firestore.

### Free-Tier Resource & Quota Analysis (Shared With Android)

| Service / Resource | Free Tier Limit (Spark Plan) | PawGuard Expected Usage | Real Capacity / First Limit You'd Hit |
| :--- | :--- | :--- | :--- |
| **Firebase Hosting** | 10 GB storage, 360 MB/day transfer | ~1–2 MB static app (cached locally by Service Worker) | **Hundreds of volunteers** — negligible quota impact. |
| **Firebase Auth (Google)** | 50,000 Monthly Active Users | Rescue volunteers & admins | Effectively unlimited for shelter/rescue scale. |
| **Firestore Storage** | 1 GiB total | ~0.5 MB per animal (≤ 60 KB cover + up to 3 gallery photos) | **~1,500–2,000 animals** with photos before hitting 1 GiB. |
| **Firestore Reads** | 50,000 reads/day | IndexedDB cache means repeat opens only sync changed docs | Comfortably supports **20–50 active daily users** with 200–300 animals. |
| **Firestore Writes** | 20,000 writes/day | ~50–500 animal/status/log writes/day | < 3% of daily free limit. |
| **Firestore Egress** *(watch closely)* | **10 GiB/month** | ~9 MB per cold load for 200 animals (with ≤ 50–60 KB covers) | **First quota to watch** — ~1,100 fresh cold loads/month (returning users near 0 via cache). Consider Firebase Storage migration if active animals exceed ~250–300. |
| **Map Tiles (OSM / Carto)** | Free non-commercial tiers | Reduced by bounded ~250-tile Workbox cache + offline overlay | Free for community rescue traffic. |
| **GitHub Actions CI/CD** | Unlimited (public) / 2,000 min/mo (private) | ~1–2 min per build & deploy | Hundreds of deploys/month at $0. |
| **Phase 2 AI & Web App Check** | Gemini free tier + reCAPTCHA Enterprise (10k free assessments/mo) | Voice/PDF parsing requests | Free under quota, **though enabling reCAPTCHA Enterprise in GCP typically requires a billing card on file** ($0 under 10k/mo). **Phase 1 needs no billing card at all.** |
