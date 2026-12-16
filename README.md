# 🐾 PawGuard

[![Build & Test Android App (CI)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/build-apk.yml/badge.svg)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/build-apk.yml)
[![Web / PWA E2E Tests (Playwright)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/web-e2e.yml/badge.svg)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/web-e2e.yml)
![Deploy PWA](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/deploy-pwa.yml/badge.svg)
[![Android E2E Tests (Maestro)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/android-e2e.yml/badge.svg)](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/android-e2e.yml)
![Release](https://github.com/MykolaPanko1984/PawGuard/actions/workflows/release.yml/badge.svg)

> **Language / Мова:** [English](#-english) · [Українська](#-українська)

---

## 🇬🇧 English

**PawGuard** is a bilingual (**English / Ukrainian**) Android app built for animal rescue teams and volunteers to track, coordinate, and care for homeless dogs and cats in the field.

### ✨ Key Features

- **Interactive Rescue Map**: View animals on an OpenStreetMap-powered map with color-coded status markers, pulsing urgent-adoption indicators, GPS location lookup, and tap-to-pin location selection.
- **Animal Profiles & Status Tracking**:
  - Track dogs and cats with name, species, sex, age, microchip/ear-tag number, health notes, vaccinations, multiple photos, and video clips or links.
  - Manage statuses: **On the street**, **In foster care**, **In a shelter** (with an optional shelter name), and **Placed**.
  - Share urgent adoption cards with one tap and open records directly via deep links (`pawguard://animal/{id}`).
- **AI Veterinary Medical Card Parser (Optional)**: Upload a PDF or photo of a veterinary medical card to automatically extract the animal's details, vaccinations, and health summary. The rest of the app works completely independently if you prefer manual entry.
- **Offline-First Field Sync**: Powered by Cloud Firestore's persistent offline cache — add or update records without internet in the field and sync automatically once back online, with a live sync status indicator.
- **Team Roles & Audit Log**:
  - Google Sign-In authentication with role-based permissions (**Admin**, **Volunteer**, **Viewer**).
  - Admin dashboard with team role management, rescue statistics, and activity logs.
- **Reports Export**: Export filtered animal registries to **CSV** or **PDF** (including shelter names, statuses, and coordinates).
- **Bilingual UI**: Switch seamlessly between **English** and **Українська** at any time.

### 📲 Download & Install (Android)

1. Open the **[Releases](../../releases)** page of this repository.
2. Expand **Assets** under the latest version (`PawGuard vX.Y.Z`).
3. Download **`pawguard-vX.Y.Z-debug.apk`** onto your Android phone (Android 7.0 / API 24+) and tap it to install.

   ### 🌐 Web PWA Access
- **Live Web App:** [Open PawGuard PWA]([https://your-pwa-url.web.app](https://gen-lang-client-0542576536.web.app/)) *(optimized for mobile & desktop browsers; supports iOS "Add to Home Screen")*
- **Run Locally:** `cd pwa && npm install && npm run dev`

### 🛠️ Tech Stack

- **UI & Architecture**: Kotlin, Jetpack Compose, Material Design 3, MVVM (`ViewModel`, `StateFlow`, Coroutines & Flow)
- **Authentication & Cloud Database**: Firebase Authentication (Google Sign-In via Jetpack Credential Manager), Cloud Firestore with offline persistence & security rules
- **AI & Security**: Firebase AI Logic (multimodal medical card parsing) & Firebase App Check (reCAPTCHA Enterprise)
- **Maps, Media & Storage**: OpenStreetMap tiles, Coil, Google Play Services Location, Jetpack DataStore
- **Testing**: JUnit, Robolectric UI & load tests, Firebase Firestore Security Rules test suite

### 🚀 Versioning & CI/CD (GitHub Actions)

- **`version.properties`**: Single source of truth for Semantic Versioning (`MAJOR.MINOR.PATCH`) and Android `versionCode`.
- **CI (`Build & Test Android App (CI)`)**: Runs independent `unit-tests` (Android JVM/Robolectric) and `firestore-rules-tests` (pinned Firebase Emulator rules suite) jobs on pushes/PRs to `main`, then uploads a versioned dev APK artifact.
- **Releases (`Release PawGuard`)**:
  - Run manually from **Actions → Release PawGuard → Run workflow** (`patch` / `minor` / `major` or a custom version) or push a tag `vX.Y.Z`.
  - Runs independent Android unit/Robolectric tests, release-notes script tests, and Firestore Security Rules tests before bumping `version.properties`, tagging the commit, building the APK (plus signed Release APK & Play Store AAB when optional release keystore secrets are configured), generating `SHA256SUMS.txt`, and publishing a GitHub Release with an auto-generated changelog.

### 🧪 QA Strategy & Test Coverage

| Layer | Tools | Scope & Key Scenarios | CI Trigger |
| :--- | :--- | :--- | :--- |
| **Web / PWA E2E** | Playwright, TypeScript (POM) | RBAC (`Admin / Volunteer / Viewer`), moderation lifecycle, unverified filters, auth flows across mobile viewports (Chromium & WebKit) | Push to `main` |
| **Backend & Security** | Firebase Emulator, Node.js | Firestore Security Rules (unauthorized read/write protection, role escalation prevention) | PR & Push to `main` |
| **Android UI & Logic** | JUnit, Robolectric | ViewModels, Compose CRUD flows, offline cache sync, AI medical card parser | PR & Push to `main` |
| **Performance & Capacity** | Architecture Modeling & Load Tests | Storage/RAM limits per pet, concurrent user SLAs, Spark vs. Blaze cost projections | Documented in PDF reports |

### 🧪 Running Tests Locally

```bash
# Android unit, ViewModel, Compose CRUD, offline sync, AI parsing & Robolectric tests
gradle :app:testDebugUnitTest

# Firestore Security Rules tests (uses pinned versions in package.json)
npm install --no-package-lock
npm run test:rules

# Release notes generator unit tests
python3 -m unittest discover -s .github/scripts -p "test_*.py" -v

# Build debug APK
gradle assembleDebug
```

| Rescue Map & Filters | Animal list | Animal Profile & Statuses | Playwright E2E & CI/CD |
| :---: | :---: | :---: | :---: |
| ![Map](docs/Screenshots/map.png) |![List](docs/Screenshots/list.png)| ![Card](docs/Screenshots/card.png) | ![Tests](docs/Screenshots/playwright-report.png) |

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

**PawGuard** — двомовний (**українська / англійська**) Android-додаток для волонтерів та команд порятунку тварин, створений для обліку, координації допомоги та прилаштування безпритульних собак і котів.

### ✨ Основні можливості

- **Інтерактивна мапа порятунку**: Перегляд тварин на мапі OpenStreetMap із кольоровими мітками статусів, індикатором термінового прилаштування, визначенням GPS-локації та вибором точки дотиком на мапі.
- **Картки тварин і відстеження статусів**:
  - Зберігайте дані про собак і котів: кличка, вид, стать, вік, номер бирки/мікрочипа, стан здоров'я, щеплення, фотографії та відеокліпи або посилання на відео.
  - Підтримувані статуси: **На вулиці**, **На перетримці**, **У притулку** (із необов'язковим полем назви притулку) та **Прилаштовано**.
  - Швидке поширення термінових оголошень і прямі посилання на картку тварини (`pawguard://animal/{id}`).
- **ШІ-розпізнавання ветеринарних медкарт (за бажанням)**: Завантажте PDF або фото ветеринарної медкарти, щоб автоматично заповнити дані тварини, вакцинації та опис здоров'я. Усі інші функції додатку працюють повноцінно й без використання ШІ.
- **Офлайн-робота та синхронізація**: Локальне кешування Cloud Firestore дозволяє додавати й оновлювати записи без інтернету «в полі» з автоматичною синхронізацією після відновлення зв'язку та індикатором стану синхронізації.
- **Ролі команди та журнал дій**:
  - Вхід через Google (Jetpack Credential Manager) із розмежуванням прав доступу (**Адміністратор**, **Волонтер**, **Спостерігач**).
  - Панель адміністратора зі статистикою, керуванням ролями команди та історією змін.
- **Експорт звітів**: Експорт списку тварин у форматах **CSV** та **PDF** (включно з назвою притулку, статусами та координатами).
- **Двомовний інтерфейс**: Миттєве перемикання між **українською** та **англійською** мовами.

### 📲 Завантаження та встановлення (Android)

1. Відкрийте сторінку **[Releases](../../releases)** цього репозиторію.
2. Розгорніть розділ **Assets** в останній версії (`PawGuard vX.Y.Z`).
3. Завантажте **`pawguard-vX.Y.Z-debug.apk`** на свій Android-смартфон (Android 7.0 / API 24+) і відкрийте файл для встановлення.

### 🛠️ Технології

- **Інтерфейс та архітектура**: Kotlin, Jetpack Compose, Material Design 3, MVVM (`ViewModel`, `StateFlow`, Coroutines & Flow)
- **Авторизація та хмарна база даних**: Firebase Authentication (Google Sign-In через Jetpack Credential Manager), Cloud Firestore з офлайн-кешем і правилами безпеки
- **ШІ та безпека**: Firebase AI Logic (аналіз фото/PDF медкарт) і Firebase App Check (reCAPTCHA Enterprise)
- **Мапи, медіа та налаштування**: OpenStreetMap, Coil, Google Play Services Location, Jetpack DataStore
- **Тестування**: JUnit, Robolectric UI- та навантажувальні тести, тести правил безпеки Firestore

### 🚀 Версіонування та релізи (GitHub Actions)

- **`version.properties`**: Єдине джерело версії у форматі Semantic Versioning (`MAJOR.MINOR.PATCH`) та Android `versionCode`.
- **CI (`Build & Test Android App (CI)`)**: При кожному push/PR у гілку `main` запускає окремі задачі `unit-tests` (Android JVM/Robolectric) та `firestore-rules-tests` (тести правил безпеки Firestore із зафіксованими версіями), після чого збирає тестовий APK в Artifacts.
- **Релізи (`Release PawGuard`)**:
  - Запускається вручну через **Actions → Release PawGuard → Run workflow** (`patch` / `minor` / `major` або власна версія) або автоматично при створенні тегу `vX.Y.Z`.
  - Запускає окремі перевірки Android unit/Robolectric тестів, скрипта генерації release notes і правил безпеки Firestore, автоматично оновлює `version.properties`, створює git-тег, збирає APK (а також підписаний Release APK та Play Store AAB за наявності секретів релізного keystore), формує `SHA256SUMS.txt` і публікує **GitHub Release** зі списком змін.

### 🧪 Локальний запуск тестів і збірки

```bash
# Юніт-, ViewModel-, Compose CRUD-, офлайн-, ШІ- та Robolectric-тести
gradle :app:testDebugUnitTest

# Тести правил безпеки Firestore (зафіксовані версії у package.json)
npm install --no-package-lock
npm run test:rules

# Тести скрипта автоматичних release notes
python3 -m unittest discover -s .github/scripts -p "test_*.py" -v

# Збірка debug APK
gradle assembleDebug
```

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
