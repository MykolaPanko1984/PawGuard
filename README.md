# 🐾 PawGuard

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

### 🛠️ Tech Stack

- **UI & Architecture**: Kotlin, Jetpack Compose, Material Design 3, MVVM (`ViewModel`, `StateFlow`, Coroutines & Flow)
- **Authentication & Cloud Database**: Firebase Authentication (Google Sign-In via Jetpack Credential Manager), Cloud Firestore with offline persistence & security rules
- **AI & Security**: Firebase AI Logic (multimodal medical card parsing) & Firebase App Check (reCAPTCHA Enterprise)
- **Maps, Media & Storage**: OpenStreetMap tiles, Coil, Google Play Services Location, Jetpack DataStore
- **Testing**: JUnit, Robolectric UI & load tests, Firebase Firestore Security Rules test suite

### 🚀 Versioning & CI/CD (GitHub Actions)

- **`version.properties`**: Single source of truth for Semantic Versioning (`MAJOR.MINOR.PATCH`) and Android `versionCode`.
- **CI (`Build Android APK (CI)`)**: Runs unit & Robolectric tests on pushes/PRs to `main` and uploads a versioned dev APK artifact.
- **Releases (`Release PawGuard`)**:
  - Run manually from **Actions → Release PawGuard → Run workflow** (`patch` / `minor` / `major` or a custom version) or push a tag `vX.Y.Z`.
  - Automatically bumps `version.properties`, tags the commit, runs tests, builds the APK (plus signed Release APK & Play Store AAB when optional release keystore secrets are configured), generates `SHA256SUMS.txt`, and publishes a GitHub Release with an auto-generated changelog.

### 🧪 Running Tests Locally

```bash
# Android unit & Robolectric UI tests
gradle :app:testDebugUnitTest

# Build debug APK
gradle assembleDebug
```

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
- **CI (`Build Android APK (CI)`)**: При кожному push/PR у гілку `main` запускає автотести та збирає тестовий APK в Artifacts.
- **Релізи (`Release PawGuard`)**:
  - Запускається вручну через **Actions → Release PawGuard → Run workflow** (`patch` / `minor` / `major` або власна версія) або автоматично при створенні тегу `vX.Y.Z`.
  - Автоматично оновлює `version.properties`, створює git-тег, запускає тести, збирає APK (а також підписаний Release APK та Play Store AAB за наявності секретів релізного keystore), формує `SHA256SUMS.txt` і публікує **GitHub Release** зі списком змін.

### 🧪 Локальний запуск тестів і збірки

```bash
# Юніт- та Robolectric UI-тести
gradle :app:testDebugUnitTest

# Збірка debug APK
gradle assembleDebug
```
