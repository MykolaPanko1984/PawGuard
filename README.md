# 🐾 PawGuard

[![Build & Test Android App (CI)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/build-apk.yml/badge.svg)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/build-apk.yml)
[![PR Quality Gate](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/pr-gate.yml/badge.svg)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/pr-gate.yml)
[![Web / PWA E2E Tests (Playwright)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/web-e2e.yml/badge.svg)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/web-e2e.yml)
[![Web / PWA E2E Tests (Cypress)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/web-cypress-e2e.yml/badge.svg)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/web-cypress-e2e.yml)
![Deploy PWA](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/deploy-pwa.yml/badge.svg)
[![Android E2E Tests (Maestro)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/android-e2e.yml/badge.svg)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/android-e2e.yml)
[![Android E2E Tests (Appium)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/android-appium-e2e.yml/badge.svg)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/android-appium-e2e.yml)
![Release](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/release.yml/badge.svg)

> **Language / Мова:** [English](#-english) · [Українська](#-українська)

---

## 🇬🇧 English

**PawGuard** is a bilingual (**English / Ukrainian**) **Android & Web PWA** platform built for animal rescue teams and volunteers to locate, document, coordinate, and rehome homeless dogs and cats in the field.

### 🎯 Key Highlights

- **Cross-Platform Field Access**: Native **Android** app (Kotlin / Jetpack Compose) + mobile-first **Web PWA** (React / TypeScript / Leaflet with iOS *Add to Home Screen* support) synced in real time.
- **Offline-First Reliability**: Create and update animal cards with zero connectivity in the field; Firestore local persistence queues changes and syncs automatically when signal returns.
- **Privacy-by-Design**: Public map pins are rounded to `0.005°` (~550 m) to protect vulnerable street animals, while exact GPS coordinates and foster/adopter contacts live in restricted subdocuments (`private/location`, `private/contacts`).
- **Multi-Team Coordination**: Organize volunteers into rescue teams, isolate sensitive cases with **Team only** privacy, and give Admins unified visibility across the entire registry.
- **Spark-Friendly Cost Engineering**: Bounded queries (`limit 50`), geohash area search with 90s TTL cache + 2.5s cooldown, single-fetch session teams directory, and client-side photo compression keep cloud usage lean.

---

### ✨ Key Features

- **Interactive Rescue Map & Geo-Area Search**:
  - OpenStreetMap / Leaflet map with color-coded status markers, pulsing urgent-adoption indicators, GPS lookup, and tap-to-pin coordinate placement.
  - Explicit **Search this area** queries powered by 6-character geohash bounds and exact Haversine radius filtering.
- **Animal Profiles, Statuses & Soft Archive**:
  - Track name, species (Dog/Cat), sex, age, sterilization status (**Sterilized**, **Not sterilized**, **Unknown**), normalized ear-tag/microchip ID, custom `#tags`, health notes, vaccinations, up to 3 photos, medical card PDFs/images, and video links.
  - Lifecycle statuses: **On the street**, **In foster care**, **In a shelter** (with shelter name), and **Placed** (with restricted adopter/foster contacts).
  - **Soft-archive & restore** duplicates or resolved cards with an instant **Undo** banner and Admin Archived view—no destructive data loss.
  - One-tap sharing & deep links (`pawguard://animal/{id}` on Android, `?animal={id}` on Web PWA) verified fresh against Firestore server rules.
- **Rescue Teams, Privacy & Moderation**:
  - Google Sign-In and Email/Password authentication with account moderation (**Pending** blind-drop submissions, **Approved**, **Blocked**) and roles (**Admin**, **Volunteer**, **Viewer**).
  - Admin Dashboard for creating/editing/deactivating rescue teams, assigning volunteers to one or multiple teams, approving/blocking accounts, restoring archived cards, and auditing activity logs.
  - **All / My team** catalog switcher, **Claim to team / Release** actions, and **Team only** private cards.
- **Optional AI Intake & Medical Card Parser**:
  - Upload a veterinary medical card photo/PDF (Android) or dictate/paste rescue notes (Web PWA) to pre-fill fields automatically. Manual entry works 100% independently.
- **Reports Export & Bilingual UI**:
  - Export filtered registries to **CSV** or **PDF** (with shelter names, statuses, and coordinates), and switch between **English** and **Українська** on the fly.

---

### 🔐 Roles & Access Matrix

| Capability | Pending (Unapproved) | Viewer (Approved) | Volunteer (No Team) | Team Member (Approved) | Admin |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **Browse public active animals** | ❌ | ✅ | ✅ | ✅ | ✅ |
| **Submit new animal card** | ✅ *(blind-drop, Unverified)* | ❌ | ✅ | ✅ | ✅ |
| **Edit public cards & change status** | ❌ | ❌ | ✅ | ✅ | ✅ |
| **View exact GPS & private contacts** | ❌ | ✅ *(public cards)* | ✅ *(public cards)* | ✅ *(public + own teams)* | ✅ *(all)* |
| **Switch `All` / `My team` & Claim/Release** | ❌ | ❌ | ❌ | ✅ *(own teams)* | ✅ *(all active teams)* |
| **View & toggle `Team only` private cards** | ❌ | ❌ | ❌ | ✅ *(own teams only)* | ✅ *(all teams)* |
| **Soft-archive / Restore / Manage Teams & Users** | ❌ | ❌ | Archive own/public | Archive own/team | ✅ *(full admin)* |

---

### 🔄 Core User Flows (How It Works)

```mermaid
flowchart LR
    A[Spot Animal in Field] --> B{Account Status}
    B -->|Pending| C[Blind-Drop Submit\nUnverified Card]
    C --> D[Admin Approves User]
    B -->|Approved| E[Create Card\nGPS Pin + Photos / AI Fill]
    E --> F[Assign Team &\nOptional Team-Only Privacy]
    F --> G[Track Lifecycle\nOn Street -> Foster/Shelter -> Placed]
    G --> H[Share Deep Link / Export CSV-PDF /\nSoft-Archive with Undo]
```

1. **Field Rescue Intake (Online or Offline)**
   - Volunteer opens **Add Animal** → taps GPS or picks a map pin → adds up to 3 photos (or scans a vet medical card / dictates notes via optional AI Fill) → saves. Offline writes queue locally and sync automatically once connected.
2. **Team Coordination & Privacy**
   - Admin creates teams in **Admin → Teams** and assigns volunteers. Volunteers with teams see **All / My team**, can claim unowned cards or create cards under their team, and can toggle **Team only** so only teammates (and Admins) can access sensitive records.
   - Admins automatically see **all active animals** (public, unassigned, and private cards across every team) and can pick **No team** or any active team in Add/Edit/Claim flows.
3. **Moderation & Lifecycle Management**
   - New sign-ups start as **Pending** and can still submit blind-drop field sightings (tagged **Unverified Submission**) without reading the registry. Once an Admin approves the account, full registry access unlocks. Duplicate or closed records can be **soft-archived** with one-tap **Undo** or restored later from the Admin panel.
4. **Area Search & Deep-Link Sharing**
   - Rescuers pan the map and tap **Search this area** to load cards inside the visible radius via 6-char geohash bounds. Sharing a card link opens directly to that profile after a fresh server permission check (preventing stale cache leaks if team access was revoked).

---

### 📱 Screens & Visual Walkthrough

| Rescue Map & Filters | Animal List | Animal Profile & Statuses | Playwright E2E & CI/CD |
| :---: | :---: | :---: | :---: |
| ![Map](docs/Screenshots/map.png) | ![List](docs/Screenshots/list.png) | ![Card](docs/Screenshots/card.png) | ![Tests](docs/Screenshots/playwright-report.png) |

---

### 🛡️ Non-Functional Requirements & Architecture Guardrails

| Category | Implementation & Guarantees |
| :--- | :--- |
| **Security & Data Privacy** | Zero-trust `firestore.rules`; `0.005°` (~550 m) public coordinate rounding; exact GPS & adopter/foster contacts isolated in `private/location` and `private/contacts`; Firebase App Check (reCAPTCHA Enterprise); server-fresh deep-link lookups (never served from list cache). |
| **Offline Resilience** | Firestore persistent local cache (Android & Web IndexedDB); live sync & pending-writes banners; automatic cache fallback on quota exhaustion (`RESOURCE_EXHAUSTED`); iOS Safari `sessionStorage` draft recovery to survive camera-tab memory eviction. |
| **Performance & Cost Control** | Server-side `limit(50)` ceilings on all list/area queries; 6-char geohash bounds + Haversine filter; 90s TTL list cache & 2.5s area-search cooldown; teams directory fetched once per session (0 per-card lookups); client-side image compression. |
| **Usability & Accessibility** | Material Design 3 + responsive mobile/desktop PWA; `48.dp` minimum touch targets; semantic labels, testTags, and tap-accessible tooltips; live **English / Ukrainian** language toggle with full key parity. |
| **Auditability & Data Integrity** | Append-only `activity_logs` for every create, edit, status change, archive/restore, role change, user approval/block, and team update; soft-archiving prevents accidental permanent record loss; atomic `WriteBatch` commits. |

---

### 📲 Download & Install (Android)

1. Open the **[Releases](../../releases)** page of this repository.
2. Expand **Assets** under the latest version (`PawGuard vX.Y.Z`).
3. Download **`pawguard-vX.Y.Z-debug.apk`** onto your Android phone (Android 7.0 / API 24+) and tap it to install.

### 🌐 Web PWA Access

- **Live Web App:** [Open PawGuard PWA](https://gen-lang-client-0542576536.web.app/) *(optimized for mobile & desktop browsers; supports iOS "Add to Home Screen")*
- **Run Locally:** `cd pwa && npm install && npm run dev`

### 🛠️ Tech Stack

- **Android App**: Kotlin, Jetpack Compose, Material Design 3, MVVM (`ViewModel`, `StateFlow`, Coroutines & Flow), OpenStreetMap tiles, Coil, Google Play Services Location, Jetpack DataStore
- **Web PWA**: React 19, TypeScript, Vite, Tailwind CSS, Leaflet, `geofire-common`, `vite-plugin-pwa`, `browser-image-compression`
- **Authentication & Cloud Database**: Firebase Authentication (Google Sign-In via Jetpack Credential Manager & Web SDK, Email/Password), Cloud Firestore with offline persistence, composite indexes & zero-trust security rules
- **AI & Security**: Firebase AI Logic (multimodal medical card parsing & intake) & Firebase App Check (reCAPTCHA Enterprise)
- **Testing & QA**: JUnit, Robolectric, Vitest + React Testing Library, Playwright, Cypress, Appium 2 (WebdriverIO + UiAutomator2), Maestro, Firebase Firestore Security Rules & backfill migration tests

---

### 📈 Engineering & Quality Metrics Snapshot

| Metric | Current Value |
| :--- | :--- |
| **Android Unit & Robolectric Tests** | **199 test cases** across 30 test files (ViewModels, Compose UI, Teams/Privacy E2E, Offline, AI, Load) |
| **Web / PWA Unit & Component Tests** | **115 test cases** across 20 Vitest suites (data layer, geohash/TTL cache, RBAC, iOS safeguards, i18n parity) |
| **Web / PWA E2E Automation** | **10 Playwright POM specs** (Pixel 7 Chromium + iPhone 14 WebKit) + **Cypress Admin Teams lifecycle suite** |
| **Android Emulator E2E Automation** | **4 Appium 2 specs** (WDIO / UiAutomator2 on API 33) + **4 Maestro smoke flows** |
| **Firestore Security & Migration Tests** | **36 Security Rules tests** + **6 v1 backfill migration tests** against Firebase Emulator |
| **CI/CD Pipelines** | **8 GitHub Actions workflows** (including path-aware PR Quality Gate + automated AI PR Review) |
| **Supported Platforms & Languages** | Android 7.0+ (API 24+) + Web/iOS PWA · **2 languages** (English & Ukrainian) |

### 🧪 QA Strategy & Test Coverage

| Layer | Tools | Scope & Key Scenarios | CI Trigger |
| :--- | :--- | :--- | :--- |
| **Web / PWA Unit & Component** | Vitest, React Testing Library | Data layer, geohash & cache TTL/cooldown, offline writes, iPhone safeguards, RBAC & filters | PR Quality Gate & Push to `main` |
| **Web / PWA E2E (Playwright)** | Playwright, TypeScript (POM) | RBAC (`Admin / Volunteer / Viewer`), moderation lifecycle, unverified filters, auth flows across mobile viewports (Chromium & WebKit) | PR Quality Gate & Push to `main` |
| **Web / PWA E2E (Cypress)** | Cypress, TypeScript, Firebase Emulators | Admin Teams full lifecycle (create, edit, deactivate/reactivate, assign users), sign-out/re-login session persistence | PR Quality Gate, Push to `main` & Manual |
| **Android E2E** | Appium 2 (WDIO/UiAutomator2), Maestro | Real API 33 Emulator flows: login, animal create/edit, filters, Admin Teams lifecycle against seeded Firebase Emulators | Manual dispatch / Scheduled |
| **Backend & Security** | Firebase Emulator, Node.js | Firestore Security Rules (team/private isolation, unauthorized read/write protection, role escalation prevention) & v1 backfill migration tests | PR Quality Gate & Push to `main` |
| **Android UI & Logic** | JUnit, Robolectric | ViewModels, Compose CRUD flows, Admin Teams & private visibility E2E, offline cache sync, AI medical card parser | PR Quality Gate & Push to `main` |
| **Performance & Capacity** | Architecture Modeling & Load Tests | Storage/RAM limits per pet, concurrent user SLAs, Spark vs. Blaze cost projections | Documented in PDF reports |

### 🚀 Versioning & CI/CD (GitHub Actions)

- **`version.properties`**: Single source of truth for Semantic Versioning (`MAJOR.MINOR.PATCH`) and Android `versionCode`.
- **PR Quality Gate (`pr-gate.yml`)**: Detects changed areas on pull requests to `main` and runs `web-tests` (PWA typecheck, Vitest, Firestore rules + backfill tests, Playwright Chromium & WebKit), `cypress-tests` (Admin Teams lifecycle against Firebase Emulators), `android-tests` (`:app:testDebugUnitTest`), and an automated **AI PR Review**.
- **Android CI (`build-apk.yml`)**: Runs independent `unit-tests` (Android JVM/Robolectric) and `firestore-rules-tests` (pinned Firebase Emulator rules suite) jobs on pushes/PRs to `main`, then uploads a versioned dev APK artifact.
- **Web / PWA E2E & Deploy (`web-e2e.yml`, `web-cypress-e2e.yml`, `deploy-pwa.yml`)**: Runs Playwright and Cypress E2E suites against local Firebase Emulators and deploys the PWA to Firebase Hosting.
- **Android E2E (`android-e2e.yml`, `android-appium-e2e.yml`)**: Runs Maestro flows and on-demand Appium 2 E2E suites on an API 33 Android Emulator (`all`, `login`, `create`, `filters`, `teams`) backed by seeded Firebase Auth & Firestore Emulators.
- **Releases (`release.yml`)**: Run manually (`patch` / `minor` / `major` or custom version) or by pushing tag `vX.Y.Z` — executes full verification, bumps `version.properties`, tags the commit, builds APK/AAB + `SHA256SUMS.txt`, and publishes a GitHub Release with auto-generated release notes.

<details>
<summary><strong>🧪 Running Tests & Builds Locally</strong></summary>

```bash
# Android unit, ViewModel, Compose CRUD, Admin Teams, offline sync, AI parsing & Robolectric tests
./gradlew :app:testDebugUnitTest

# Web / PWA typechecks & unit/component tests
npm --prefix pwa run typecheck && npm --prefix pwa run typecheck:e2e && npm --prefix pwa run typecheck:cypress
npm --prefix pwa run test

# Firestore Security Rules & v1 backfill tests (uses pinned versions in package.json)
npm install --no-package-lock
npm run test:rules
npm run test:backfill

# Web / PWA E2E tests against Firebase Auth & Firestore Emulators
npm run test:e2e:web       # Playwright
npm run test:e2e:cypress   # Cypress (Admin Teams lifecycle)

# Release notes generator unit tests
python3 -m unittest discover -s .github/scripts -p "test_*.py" -v

# Build debug APK
./gradlew assembleDebug
```

</details>

### 📊 Capacity, Scalability & Performance Reports

Detailed architecture-verified capacity estimates, per-pet storage breakdown (3 photos + full record + 1 video per 3 pets), user concurrency limits, load/stress test SLAs, monthly Firebase Blaze cost projections, and a prioritized scaling roadmap are available as PDF reports:

- **English PDF:** [PawGuard Capacity, Scalability & Load/Stress Report (`docs/PawGuard_Capacity_Performance_Report.pdf`)](docs/PawGuard_Capacity_Performance_Report.pdf)
- **Ukrainian PDF:** [Звіт про ємність, масштабованість та навантажувальне тестування (`docs/PawGuard_Capacity_Performance_Report_UK.pdf`)](docs/PawGuard_Capacity_Performance_Report_UK.pdf)

| Dimension | Spark (Free Tier) | Blaze (Current Code) | Blaze (Optimized) |
| :--- | :--- | :--- | :--- |
| **Max Pets (3 photos + 1 video / 3 pets)** | 300–500 smooth *(1,100–1,600 storage max)* | 500–800 smooth *(1,200 mobile RAM max)* | 50,000+ pets |
| **Registered Users** | 300–500 active team *(50,000 Auth MAU cap)* | 2,000–5,000 smooth *(50,000 free MAU)* | 50,000+ MAU |
| **Concurrent Active Users** | 15–30 simultaneous | 100–250 simultaneous | 2,000–10,000+ |
| **Est. Monthly Cost (1,000 pets / 200 DAU)** | Exceeds free tier | ~$8–$16 / month | ~$1–$3 / month |

---

## 🇺🇦 Українська

**PawGuard** — двомовна (**українська / англійська**) платформа (**Android-додаток + Web PWA**) для волонтерів та команд порятунку тварин, створена для пошуку, обліку, координації допомоги та прилаштування безпритульних собак і котів у польових умовах.

### 🎯 Ключові переваги

- **Кросплатформність у полі**: Нативний **Android-додаток** (Kotlin / Jetpack Compose) + мобільний **Web PWA** (React / TypeScript / Leaflet із підтримкою «На початковий екран» в iOS) із синхронізацією в реальному часі.
- **Офлайн-надійність**: Створюйте й оновлюйте картки тварин без інтернету; локальний кеш Firestore ставить зміни в чергу та автоматично синхронізує їх після відновлення зв'язку.
- **Приватність за замовчуванням**: Публічні мітки на мапі округлюються до `0.005°` (~550 м) для безпеки тварин на вулиці, а точні GPS-координати й контакти перетримки/власників зберігаються в захищених піддокументах (`private/location`, `private/contacts`).
- **Командна координація**: Об'єднуйте волонтерів у команди порятунку, захищайте чутливі випадки прапорцем **Тільки для команди**, надаючи адміністраторам повний огляд усього реєстру.
- **Оптимізація витрат під безкоштовний тариф Spark**: Обмежені запити (`limit 50`), пошук по області за geohash із 90-секундним TTL-кешем і 2.5-секундним cooldown, одноразове завантаження довідника команд за сесію та стиснення фото на клієнті.

---

### ✨ Основні можливості

- **Інтерактивна мапа порятунку та пошук по області**:
  - Мапа OpenStreetMap / Leaflet із кольоровими мітками статусів, індикатором термінового прилаштування, визначенням GPS-локації та вибором точки дотиком.
  - Явний пошук **«Шукати в цій області»** на основі 6-символьних geohash-меж і точної фільтрації за радіусом (Haversine).
- **Картки тварин, статуси та м'яке архівування**:
  - Зберігайте кличку, вид (Собака/Кіт), стать, вік, статус стерилізації (**Стерилізовано**, **Не стерилізовано**, **Невідомо**), нормалізований номер бирки/мікрочипа, власні `#теги`, стан здоров'я, щеплення, до 3 фотографій, PDF/фото медкарт і посилання на відео.
  - Статуси життєвого циклу: **На вулиці**, **На перетримці**, **У притулку** (з назвою притулку) та **Прилаштовано** (із захищеними контактами перетримки/власників).
  - **М'яке архівування та відновлення** дублікатів чи закритих карток із миттєвим банером **«Скасувати»** та розділом архіву в панелі адміністратора — без втрати даних.
  - Швидке поширення й прямі посилання (`pawguard://animal/{id}` в Android, `?animal={id}` у Web PWA) із перевіркою прав доступу напряму на сервері Firestore.
- **Команди порятунку, приватність та модерація**:
  - Вхід через Google та Email/Пароль із модерацією акаунтів (**На розгляді** — «сліпе» подання неперевірених карток, **Підтверджений**, **Заблокований**) і ролями (**Адміністратор**, **Волонтер**, **Спостерігач**).
  - Панель адміністратора для створення, редагування та деактивації команд, призначення волонтерів до однієї чи кількох команд, схвалення/блокування акаунтів, відновлення архівних карток і перегляду журналу дій.
  - Перемикач **Усі / Моя команда**, дії **Взяти під опіку / Повернути в спільний реєстр** і приватність **Тільки для команди**.
- **ШІ-розпізнавання медкарт і голосове/текстове заповнення (за бажанням)**:
  - Завантажте фото/PDF ветеринарної медкарти (Android) або продиктуйте/вставте нотатки (Web PWA) для автозаповнення полів. Ручне введення працює повністю автономно.
- **Експорт звітів і двомовний інтерфейс**:
  - Експорт відфільтрованого реєстру у **CSV** або **PDF** (із притулками, статусами та координатами) та миттєве перемикання **Українська / English**.

---

### 🔐 Матриця ролей та прав доступу

| Можливість | На розгляді (Pending) | Спостерігач (Viewer) | Волонтер (без команди) | Учасник команди | Адміністратор |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **Перегляд публічних активних тварин** | ❌ | ✅ | ✅ | ✅ | ✅ |
| **Створення нової картки тварини** | ✅ *(сліпе подання, Неперевірено)* | ❌ | ✅ | ✅ | ✅ |
| **Редагування публічних карток і статусів** | ❌ | ❌ | ✅ | ✅ | ✅ |
| **Точний GPS і приватні контакти** | ❌ | ✅ *(публічні)* | ✅ *(публічні)* | ✅ *(публічні + свої команди)* | ✅ *(усі)* |
| **Режим `Усі` / `Моя команда`, Взяти/Звільнити** | ❌ | ❌ | ❌ | ✅ *(свої команди)* | ✅ *(усі активні команди)* |
| **Перегляд і перемикач `Тільки для команди`** | ❌ | ❌ | ❌ | ✅ *(лише свої команди)* | ✅ *(усі команди)* |
| **Архівація / Відновлення / Команди й користувачі** | ❌ | ❌ | Архівація публічних | Архівація командних | ✅ *(повний доступ)* |

---

### 🔄 Основні сценарії користувача (Як це працює)

```mermaid
flowchart LR
    A[Виявлено тварину в полі] --> B{Статус акаунта}
    B -->|На розгляді| C[Сліпе подання\nНеперевірена картка]
    C --> D[Адмін підтверджує акаунт]
    B -->|Підтверджено| E[Створення картки\nGPS-мітка + Фото / ШІ]
    E --> F[Призначення команди та\nопція Тільки для команди]
    F --> G[Життєвий цикл\nВулиця -> Перетримка/Притулок -> Прилаштовано]
    G --> H[Пряме посилання / Експорт CSV-PDF /\nМ'яка архівація з Undo]
```

1. **Польовий облік (онлайн або офлайн)**
   - Волонтер відкриває **Додати тварину** → визначає GPS або ставить мітку на мапі → додає до 3 фото (або сканує медкарту / диктує нотатки через опційний ШІ) → зберігає. Офлайн-зміни зберігаються в черзі та синхронізуються автоматично.
2. **Командна робота та приватність**
   - Адміністратор створює команди у **Адмін → Команди** та призначає волонтерів. Учасники команд отримують перемикач **Усі / Моя команда**, можуть брати вільні картки під опіку та позначати чутливі картки як **Тільки для команди**.
   - Адміністратори автоматично бачать **усіх активних тварин** (публічних, без команди та приватних із будь-якої команди) і можуть обирати **Без команди** або будь-яку активну команду при створенні, редагуванні чи взятті під опіку.
3. **Модерація та життєвий цикл**
   - Нові користувачі зі статусом **На розгляді** можуть подавати польові повідомлення (позначені як **Неперевірене подання**) без доступу до перегляду бази. Після підтвердження адміністратором відкривається повний доступ. Дублікати або закриті картки можна **м'яко архівувати** з миттєвим **«Скасувати»** або відновити в панелі адміністратора.
4. **Пошук по області та прямі посилання**
   - Волонтери переміщують мапу й натискають **«Шукати в цій області»** для завантаження карток у радіусі через 6-символьні geohash-межі. Відкриття прямого посилання щоразу перевіряє права доступу на сервері, виключаючи витік даних із кешу після відкликання доступу до команди.

---

### 📱 Екрани додатку

| Мапа порятунку та фільтри | Список тварин | Картка тварини та статуси | Playwright E2E та CI/CD |
| :---: | :---: | :---: | :---: |
| ![Map](docs/Screenshots/map.png) | ![List](docs/Screenshots/list.png) | ![Card](docs/Screenshots/card.png) | ![Tests](docs/Screenshots/playwright-report.png) |

---

### 🛡️ Нефункціональні вимоги та архітектурні гарантії

| Категорія | Реалізація та гарантії |
| :--- | :--- |
| **Безпека та приватність даних** | Zero-trust правила `firestore.rules`; округлення публічних координат до `0.005°` (~550 м); ізоляція точного GPS і контактів у `private/location` та `private/contacts`; Firebase App Check (reCAPTCHA Enterprise); прямі посилання завжди перевіряються на сервері (без читання зі спискового кешу). |
| **Офлайн-стійкість** | Постійний локальний кеш Firestore (Android та Web IndexedDB); індикатори синхронізації та черги записів; автоматичний fallback на локальний кеш при вичерпанні квоти (`RESOURCE_EXHAUSTED`); збереження чернеток у `sessionStorage` на iOS Safari при поверненні з камери. |
| **Продуктивність і контроль витрат** | Серверний ліміт `limit(50)` на всі спискові та гео-запити; 6-символьний geohash + Haversine-фільтр; 90-секундний TTL-кеш і 2.5-секундний cooldown пошуку; одноразове завантаження довідника команд за сесію (0 зайвих запитів на картку); стиснення зображень на клієнті. |
| **Зручність і доступність (A11y)** | Material Design 3 + адаптивний мобільний/десктопний PWA; мінімальна зона натискання `48.dp`; семантичні описи, `testTag` та підказки по кліку; живий перемикач **Українська / English** із повним паритетом перекладів. |
| **Аудит і цілісність даних** | Журнал подій `activity_logs` для кожного створення, оновлення, зміни статусу, архівації/відновлення, зміни ролі, модерації та керування командами; м'яке архівування захищає від випадкового видалення; атомарні `WriteBatch`-транзакції. |

---

### 📲 Завантаження та встановлення (Android)

1. Відкрийте сторінку **[Releases](../../releases)** цього репозиторію.
2. Розгорніть розділ **Assets** в останній версії (`PawGuard vX.Y.Z`).
3. Завантажте **`pawguard-vX.Y.Z-debug.apk`** на свій Android-смартфон (Android 7.0 / API 24+) і відкрийте файл для встановлення.

### 🌐 Веб-доступ (PWA)

- **Веб-додаток онлайн:** [Відкрити PawGuard PWA](https://gen-lang-client-0542576536.web.app/) *(оптимізовано для мобільних і десктопних браузерів; підтримує «На початковий екран» в iOS)*
- **Локальний запуск:** `cd pwa && npm install && npm run dev`

### 🛠️ Технології

- **Android-додаток**: Kotlin, Jetpack Compose, Material Design 3, MVVM (`ViewModel`, `StateFlow`, Coroutines & Flow), OpenStreetMap, Coil, Google Play Services Location, Jetpack DataStore
- **Web PWA**: React 19, TypeScript, Vite, Tailwind CSS, Leaflet, `geofire-common`, `vite-plugin-pwa`, `browser-image-compression`
- **Авторизація та хмарна база даних**: Firebase Authentication (Google Sign-In через Jetpack Credential Manager і Web SDK, Email/Пароль), Cloud Firestore з офлайн-кешем, композитними індексами та правилами безпеки
- **ШІ та безпека**: Firebase AI Logic (аналіз фото/PDF медкарт і нотаток) і Firebase App Check (reCAPTCHA Enterprise)
- **Тестування та QA**: JUnit, Robolectric, Vitest + React Testing Library, Playwright, Cypress, Appium 2 (WebdriverIO + UiAutomator2), Maestro, тести правил безпеки Firestore та міграції (backfill)

---

### 📈 Інженерні метрики та якість

| Показник | Поточне значення |
| :--- | :--- |
| **Android Unit & Robolectric тести** | **199 тестів** у 30 тестових файлах (ViewModel, Compose UI, Команди/Приватність E2E, Офлайн, ШІ, Навантаження) |
| **Web / PWA Unit & Component тести** | **115 тестів** у 20 наборах Vitest (шар даних, geohash/TTL кеш, RBAC, iOS-перевірки, паритет i18n) |
| **Web / PWA E2E автоматизація** | **10 специфікацій Playwright POM** (Pixel 7 Chromium + iPhone 14 WebKit) + **набір Cypress для команд адміністратора** |
| **Android Emulator E2E автоматизація** | **4 специфікації Appium 2** (WDIO / UiAutomator2 на API 33) + **4 smoke-сценарії Maestro** |
| **Тести безпеки Firestore та міграцій** | **36 тестів правил безпеки Firestore** + **6 тестів міграції backfill v1** на емуляторі Firebase |
| **CI/CD пайплайни** | **8 workflow у GitHub Actions** (включно з PR Quality Gate за зміненими файлами + автоматичний AI PR Review) |
| **Платформи та локалізація** | Android 7.0+ (API 24+) + Web/iOS PWA · **2 мови** (Українська та English) |

### 🧪 QA-стратегія та тестове покриття

| Рівень | Інструменти | Покриття та ключові сценарії | Тригер CI |
| :--- | :--- | :--- | :--- |
| **Web / PWA Unit & Component** | Vitest, React Testing Library | Шар даних, geohash і TTL/cooldown кешу, офлайн-запис, iPhone-перевірки, RBAC та фільтри | PR Quality Gate та Push у `main` |
| **Web / PWA E2E (Playwright)** | Playwright, TypeScript (POM) | RBAC (`Admin / Volunteer / Viewer`), модерація, фільтри неперевірених карток, авторизація на мобільних екранах (Chromium & WebKit) | PR Quality Gate та Push у `main` |
| **Web / PWA E2E (Cypress)** | Cypress, TypeScript, Firebase Emulators | Повний життєвий цикл команд (створення, редагування, деактивація/відновлення, призначення), вихід і повторний вхід | PR Quality Gate, Push у `main` і вручну |
| **Android E2E** | Appium 2 (WDIO/UiAutomator2), Maestro | Реальні сценарії на емуляторі API 33: вхід, створення/редагування тварин, фільтри, керування командами на емуляторах Firebase | Ручний запуск / за розкладом |
| **Бекенд і безпека** | Firebase Emulator, Node.js | Правила безпеки Firestore (ізоляція команд і приватних карток, захист від несанкціонованого доступу та підвищення ролі), тести backfill | PR Quality Gate та Push у `main` |
| **Android UI та логіка** | JUnit, Robolectric | ViewModel, Compose CRUD, видимість команд і приватних карток для адміна/волонтера, офлайн-кеш, ШІ-парсер медкарт | PR Quality Gate та Push у `main` |
| **Продуктивність і ємність** | Архітектурне моделювання та навантажувальні тести | Ліміти сховища/RAM на тварину, SLA одночасних користувачів, прогноз витрат Spark vs. Blaze | Задокументовано у PDF-звітах |

### 🚀 Версіонування та CI/CD (GitHub Actions)

- **`version.properties`**: Єдине джерело версії у форматі Semantic Versioning (`MAJOR.MINOR.PATCH`) та Android `versionCode`.
- **PR Quality Gate (`pr-gate.yml`)**: Визначає змінені області у PR до `main` і запускає `web-tests` (перевірка типів PWA, Vitest, тести правил Firestore і backfill, Playwright у Chromium & WebKit), `cypress-tests` (життєвий цикл команд адміністратора на емуляторах Firebase), `android-tests` (`:app:testDebugUnitTest`) та автоматичний **AI PR Review**.
- **Android CI (`build-apk.yml`)**: При кожному push/PR у `main` запускає окремі задачі `unit-tests` (Android JVM/Robolectric) та `firestore-rules-tests`, після чого збирає тестовий APK в Artifacts.
- **Web / PWA E2E та деплой (`web-e2e.yml`, `web-cypress-e2e.yml`, `deploy-pwa.yml`)**: Запускає E2E-набори Playwright та Cypress на локальних емуляторах Firebase і розгортає PWA на Firebase Hosting.
- **Android E2E (`android-e2e.yml`, `android-appium-e2e.yml`)**: Запускає сценарії Maestro та ручні запуски Appium 2 на емуляторі Android API 33 (`all`, `login`, `create`, `filters`, `teams`) із попередньо заповненими емуляторами Firebase.
- **Релізи (`release.yml`)**: Запускається вручну (`patch` / `minor` / `major` або власна версія) чи за тегом `vX.Y.Z` — проганяє тести, оновлює `version.properties`, створює git-тег, збирає APK/AAB + `SHA256SUMS.txt` і публікує **GitHub Release** зі списком змін.

<details>
<summary><strong>🧪 Локальний запуск тестів і збірки</strong></summary>

```bash
# Android юніт-, ViewModel-, Compose CRUD-, командні, офлайн-, ШІ- та Robolectric-тести
./gradlew :app:testDebugUnitTest

# Перевірка типів та юніт-/компонентні тести Web / PWA
npm --prefix pwa run typecheck && npm --prefix pwa run typecheck:e2e && npm --prefix pwa run typecheck:cypress
npm --prefix pwa run test

# Тести правил безпеки Firestore та міграції backfill (зафіксовані версії у package.json)
npm install --no-package-lock
npm run test:rules
npm run test:backfill

# Web / PWA E2E-тести на емуляторах Firebase Auth & Firestore
npm run test:e2e:web       # Playwright
npm run test:e2e:cypress   # Cypress (життєвий цикл команд адміністратора)

# Тести скрипта автоматичних release notes
python3 -m unittest discover -s .github/scripts -p "test_*.py" -v

# Збірка debug APK
./gradlew assembleDebug
```

</details>

### 📊 Звіти про ємність, масштабованість та продуктивність

Детальні розрахунки ємності на основі вихідного коду, обсяг даних на 1 тварину (3 фото + повна картка + 1 відео на 3 тварини), ліміти одночасних користувачів, метрики й SLA для навантажувального та стрес-тестування, прогноз витрат на Firebase Blaze і пріоритетний план масштабування доступні у форматі PDF:

- **Українська версія (PDF):** [Звіт про ємність, масштабованість та навантажувальне тестування (`docs/PawGuard_Capacity_Performance_Report_UK.pdf`)](docs/PawGuard_Capacity_Performance_Report_UK.pdf)
- **Англійська версія (PDF):** [PawGuard Capacity, Scalability & Load/Stress Report (`docs/PawGuard_Capacity_Performance_Report.pdf`)](docs/PawGuard_Capacity_Performance_Report.pdf)

| Показник | Spark (Безкоштовний) | Blaze (Поточний код) | Blaze (Оптимізований) |
| :--- | :--- | :--- | :--- |
| **Макс. тварин (3 фото + 1 відео / 3 тв.)** | 300–500 плавно *(1 100–1 600 ліміт сховища)* | 500–800 плавно *(1 200 макс. RAM моб.)* | 50 000+ тварин |
| **Зареєстровані користувачі** | 300–500 активна команда *(50 000 Auth MAU)* | 2 000–5 000 плавно *(50 000 безкошт. MAU)* | 50 000+ MAU |
| **Одночасні активні користувачі** | 15–30 одночасно | 100–250 одночасно | 2 000–10 000+ |
| **Орієнт. витрати/міс. (1 000 тв. / 200 DAU)** | Перевищує безкошт. квоту | ~$8–$16 / міс. | ~$1–$3 / міс. |
