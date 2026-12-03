import { AnimalSex, AnimalSpecies, AnimalStatus, AppLanguage, SearchScope, UserRole } from '../types/models';

export interface PwaStrings {
  appName: string;
  tagline: string;
  signInWithGoogle: string;
  signingIn: string;
  signOut: string;
  configMissingTitle: string;
  configMissingBody: string;
  tabMap: string;
  tabAnimals: string;
  tabAdmin: string;
  tabAlerts: string;
  syncSynced: string;
  syncSyncing: string;
  syncOffline: string;
  pendingWritesWarningTitle: string;
  pendingWritesWarningBody: string;
  offlineWriteFailed: string;
  updateAvailableTitle: string;
  updateAvailableAction: string;
  iosInstallTitle: string;
  iosInstallStep1: string;
  iosInstallStep2: string;
  dismiss: string;
  searchPlaceholder: string;
  scopeAll: string;
  scopeTag: string;
  scopeName: string;
  scopeLocation: string;
  clearFilters: string;
  filterAll: string;
  urgentOnly: string;
  urgentBadge: string;
  addAnimal: string;
  editAnimal: string;
  deleteAnimal: string;
  confirmDelete: string;
  save: string;
  saving: string;
  cancel: string;
  retry: string;
  back: string;
  shareUrgent: string;
  copiedToClipboard: string;
  myGps: string;
  gpsLocating: string;
  gpsError: string;
  tapMapToPin: string;
  openInMaps: string;
  offlineMapTitle: string;
  offlineMapSubtitle: string;
  coordinatesLabel: string;
  noAnimalsFound: string;
  noAnimalsSub: string;
  loadMore: string;
  nameLabel: string;
  nameRequired: string;
  speciesLabel: string;
  statusLabel: string;
  shelterNameLabel: string;
  shelterNamePlaceholder: string;
  ageLabel: string;
  sexLabel: string;
  idTagLabel: string;
  customTagsLabel: string;
  customTagsPlaceholder: string;
  addTagButton: string;
  presetTagsLabel: string;
  locationLabel: string;
  locationPlaceholder: string;
  healthNotesLabel: string;
  vaccinationsLabel: string;
  vaccinationsPlaceholder: string;
  urgentAdoptionLabel: string;
  urgentReasonLabel: string;
  photosLabel: string;
  addPhotosButton: string;
  photosHelper: string;
  compressingPhotos: string;
  maxPhotosReached: string;
  draftRestored: string;
  placedLockedHint: string;
  viewerReadOnlyHint: string;
  recordHistoryTitle: string;
  latestUpdateLabel: string;
  previousUpdatesLabel: string;
  showOlderUpdates: string;
  hideOlderUpdates: string;
  createdLabel: string;
  byLabel: string;
  noPhotos: string;
  adminAnalyticsTitle: string;
  totalAnimals: string;
  urgentCount: string;
  vaccinatedRate: string;
  statusBreakdown: string;
  teamRolesTitle: string;
  activityLogTitle: string;
  exportCsv: string;
  alertsTitle: string;
  urgentRescuesTitle: string;
  noUrgentRescues: string;
  myActivityTitle: string;
  noActivityYet: string;
  profileTitle: string;
  languageLabel: string;
  roleLabel: string;
  voiceAiButton: string;
  voiceAiTitle: string;
  voiceAiStartRecord: string;
  voiceAiStopRecord: string;
  voiceAiProcessing: string;
  voiceAiApply: string;
  voiceAiTextPlaceholder: string;
  voiceAiNotConfigured: string;
  aiBusyError: string;
  speciesLabels: Record<AnimalSpecies, string>;
  statusLabels: Record<AnimalStatus, string>;
  sexLabels: Record<AnimalSex, string>;
  roleLabels: Record<UserRole, string>;
  scopeLabels: Record<SearchScope, string>;
  presetTagLabels: Record<string, string>;
}

export const EN_STRINGS: PwaStrings = {
  appName: 'PawGuard',
  tagline: 'Homeless dog & cat rescue companion synced live with Android',
  signInWithGoogle: 'Sign in with Google',
  signingIn: 'Signing in…',
  signOut: 'Sign out',
  configMissingTitle: 'Firebase Web Config Required',
  configMissingBody:
    'Register a Web App in Firebase project gen-lang-client-0542576536 and provide VITE_FIREBASE_* environment variables (or GitHub Actions secrets) to connect.',
  tabMap: 'Map',
  tabAnimals: 'Animals',
  tabAdmin: 'Admin',
  tabAlerts: 'Alerts',
  syncSynced: 'Synced',
  syncSyncing: 'Syncing',
  syncOffline: 'Offline',
  pendingWritesWarningTitle: 'Unsynced changes pending',
  pendingWritesWarningBody:
    'Keep PawGuard open until you are back online so iPhone Safari can finish syncing your edits.',
  offlineWriteFailed:
    'An offline change could not be saved. Review it and retry.',
  updateAvailableTitle: 'New version available',
  updateAvailableAction: 'Tap to reload',
  iosInstallTitle: 'Install PawGuard on iPhone',
  iosInstallStep1: 'Tap the Share button in Safari',
  iosInstallStep2: 'Choose "Add to Home Screen"',
  dismiss: 'Dismiss',
  searchPlaceholder: 'Search tag, name, or location…',
  scopeAll: 'All',
  scopeTag: 'Tag',
  scopeName: 'Name',
  scopeLocation: 'Location',
  clearFilters: 'Clear filters',
  filterAll: 'All',
  urgentOnly: 'Urgent',
  urgentBadge: 'Urgent',
  addAnimal: 'Add Animal',
  editAnimal: 'Edit Animal',
  deleteAnimal: 'Delete Record',
  confirmDelete: 'Delete this animal record permanently?',
  save: 'Save Record',
  saving: 'Saving…',
  cancel: 'Cancel',
  retry: 'Retry',
  back: 'Back',
  shareUrgent: 'Share Urgent Need',
  copiedToClipboard: 'Rescue summary copied to clipboard',
  myGps: 'My GPS',
  gpsLocating: 'Locating…',
  gpsError: 'Unable to read GPS location. Check Safari Location permissions.',
  tapMapToPin: 'Tap map to pin',
  openInMaps: 'Open in Maps',
  offlineMapTitle: 'Offline map mode',
  offlineMapSubtitle:
    'Map tiles could not load offline. GPS coordinates and rescue pins remain active below.',
  coordinatesLabel: 'GPS Coordinates',
  noAnimalsFound: 'No matching animals found',
  noAnimalsSub: 'Try clearing filters or switching search scope.',
  loadMore: 'Show more animals',
  nameLabel: 'Name',
  nameRequired: 'Animal name is required',
  speciesLabel: 'Species',
  statusLabel: 'Status',
  shelterNameLabel: 'Shelter name',
  shelterNamePlaceholder: 'e.g. Happy Paw Shelter',
  ageLabel: 'Approximate age',
  sexLabel: 'Sex',
  idTagLabel: 'Microchip / Ear tag ID',
  customTagsLabel: 'Custom tags (max 15)',
  customTagsPlaceholder: 'Type #tag or comma-separated tags',
  addTagButton: 'Add',
  presetTagsLabel: 'Quick presets',
  locationLabel: 'Location / Street address',
  locationPlaceholder: 'e.g. Khreshchatyk St, near metro',
  healthNotesLabel: 'Health & behavior notes',
  vaccinationsLabel: 'Vaccinations (comma separated)',
  vaccinationsPlaceholder: 'Rabies, DHPP, dewormed',
  urgentAdoptionLabel: 'Urgent adoption / medical help needed',
  urgentReasonLabel: 'Urgent reason',
  photosLabel: 'Photos (up to 3)',
  addPhotosButton: 'Add Photos (Library or Camera)',
  photosHelper: 'Compressed automatically for fast field sync (cover ≤ 60 KB, gallery ≤ 205 KB).',
  compressingPhotos: 'Compressing photo…',
  maxPhotosReached: 'Maximum 3 photos per animal reached.',
  draftRestored: 'Restored unsaved form draft',
  placedLockedHint: 'Placed records can only be edited by an Admin.',
  viewerReadOnlyHint: 'Your Viewer role is read-only. Ask an Admin for Volunteer access.',
  recordHistoryTitle: 'Record History',
  latestUpdateLabel: 'Last updated',
  previousUpdatesLabel: 'Previous updates',
  showOlderUpdates: 'Show previous updates',
  hideOlderUpdates: 'Hide previous updates',
  createdLabel: 'Created',
  byLabel: 'by',
  noPhotos: 'No photos attached yet',
  adminAnalyticsTitle: 'Rescue Analytics',
  totalAnimals: 'Total Animals',
  urgentCount: 'Urgent Cases',
  vaccinatedRate: 'Vaccinated',
  statusBreakdown: 'Status Breakdown',
  teamRolesTitle: 'Team Roles',
  activityLogTitle: 'Audit Activity Log',
  exportCsv: 'Export CSV',
  alertsTitle: 'Alerts & Profile',
  urgentRescuesTitle: 'Urgent Rescue Feed',
  noUrgentRescues: 'No urgent rescue alerts right now.',
  myActivityTitle: 'Your Recent Activity',
  noActivityYet: 'No recorded activity yet.',
  profileTitle: 'Account & Preferences',
  languageLabel: 'Language',
  roleLabel: 'Role',
  voiceAiButton: 'Voice / AI Fill (Beta)',
  voiceAiTitle: 'Voice & Text AI Intake',
  voiceAiStartRecord: 'Record Voice Note',
  voiceAiStopRecord: 'Stop & Parse with AI',
  voiceAiProcessing: 'Analyzing with Gemini AI…',
  voiceAiApply: 'Fill Form',
  voiceAiTextPlaceholder:
    'Or use iPhone keyboard dictation / type notes here (e.g. "Dog Reya, female, 4 years, injured left paw")…',
  voiceAiNotConfigured:
    'Phase 2 Web AI requires VITE_FIREBASE_APP_CHECK_SITE_KEY (reCAPTCHA Enterprise) in Firebase Hosting.',
  aiBusyError: 'AI service is temporarily busy. Please try again in a moment.',
  speciesLabels: {
    DOG: 'Dog',
    CAT: 'Cat'
  },
  statusLabels: {
    ON_STREET: 'On Street',
    IN_SHELTER: 'In Shelter',
    IN_FOSTER: 'In Foster',
    PLACED: 'Placed'
  },
  sexLabels: {
    MALE: 'Male',
    FEMALE: 'Female',
    UNKNOWN: 'Unknown'
  },
  roleLabels: {
    admin: 'Admin',
    volunteer: 'Volunteer',
    viewer: 'Viewer'
  },
  scopeLabels: {
    ALL: 'All',
    TAG: 'Tag',
    NAME: 'Name',
    LOCATION: 'Location'
  },
  presetTagLabels: {
    friendly: 'friendly',
    shy: 'shy',
    'needs vet': 'needs vet',
    sterilized: 'sterilized',
    vaccinated: 'vaccinated',
    'puppy/kitten': 'puppy/kitten',
    injured: 'injured',
    collar: 'collar'
  }
};

export const UK_STRINGS: PwaStrings = {
  appName: 'PawGuard',
  tagline: 'Порятунок безпритульних собак і котів із миттєвою синхронізацією з Android',
  signInWithGoogle: 'Увійти через Google',
  signingIn: 'Виконується вхід…',
  signOut: 'Вийти',
  configMissingTitle: 'Потрібна веб-конфігурація Firebase',
  configMissingBody:
    'Зареєструйте Web App у Firebase-проєкті gen-lang-client-0542576536 та додайте змінні VITE_FIREBASE_* (або GitHub Actions secrets).',
  tabMap: 'Мапа',
  tabAnimals: 'Тварини',
  tabAdmin: 'Адмін',
  tabAlerts: 'Сповіщення',
  syncSynced: 'Синхронізовано',
  syncSyncing: 'Синхронізація',
  syncOffline: 'Офлайн',
  pendingWritesWarningTitle: 'Є несинхронізовані зміни',
  pendingWritesWarningBody:
    'Не закривайте PawGuard до відновлення інтернету, щоб iPhone Safari встиг зберегти ваші зміни.',
  offlineWriteFailed:
    'Не вдалося зберегти офлайн-зміну. Перевірте її та повторіть спробу.',
  updateAvailableTitle: 'Доступна нова версія',
  updateAvailableAction: 'Натисніть, щоб оновити',
  iosInstallTitle: 'Встановіть PawGuard на iPhone',
  iosInstallStep1: 'Натисніть кнопку «Поділитися» в Safari',
  iosInstallStep2: 'Оберіть «На початковий екран»',
  dismiss: 'Приховати',
  searchPlaceholder: 'Пошук за тегом, ім’ям або локацією…',
  scopeAll: 'Усе',
  scopeTag: 'Тег',
  scopeName: 'Ім’я',
  scopeLocation: 'Локація',
  clearFilters: 'Скинути фільтри',
  filterAll: 'Усі',
  urgentOnly: 'Терміново',
  urgentBadge: 'Терміново',
  addAnimal: 'Додати тварину',
  editAnimal: 'Редагувати тварину',
  deleteAnimal: 'Видалити запис',
  confirmDelete: 'Видалити цей запис тварини назавжди?',
  save: 'Зберегти запис',
  saving: 'Збереження…',
  cancel: 'Скасувати',
  retry: 'Повторити',
  back: 'Назад',
  shareUrgent: 'Поділитися терміново',
  copiedToClipboard: 'Опис порятунку скопійовано в буфер',
  myGps: 'Мій GPS',
  gpsLocating: 'Визначення…',
  gpsError: 'Не вдалося визначити GPS. Перевірте доступ Safari до геолокації.',
  tapMapToPin: 'Натисніть на мапу для піну',
  openInMaps: 'Відкрити в Картах',
  offlineMapTitle: 'Офлайн-режим мапи',
  offlineMapSubtitle:
    'Тайли мапи недоступні без інтернету. GPS-координати та картки тварин працюють нижче.',
  coordinatesLabel: 'GPS-координати',
  noAnimalsFound: 'Тварин за запитом не знайдено',
  noAnimalsSub: 'Спробуйте скинути фільтри або змінити область пошуку.',
  loadMore: 'Показати ще тварин',
  nameLabel: 'Ім’я / кличка',
  nameRequired: 'Введіть ім’я тварини',
  speciesLabel: 'Вид',
  statusLabel: 'Статус',
  shelterNameLabel: 'Назва притулку',
  shelterNamePlaceholder: 'напр. Притулок Сіріус',
  ageLabel: 'Приблизний вік',
  sexLabel: 'Стать',
  idTagLabel: 'Мікрочіп / бирка ID',
  customTagsLabel: 'Теги (до 15)',
  customTagsPlaceholder: 'Введіть #тег або теги через кому',
  addTagButton: 'Додати',
  presetTagsLabel: 'Швидкі теги',
  locationLabel: 'Локація / вулиця',
  locationPlaceholder: 'напр. вул. Хрещатик, біля метро',
  healthNotesLabel: 'Нотатки щодо здоров’я та поведінки',
  vaccinationsLabel: 'Щеплення (через кому)',
  vaccinationsPlaceholder: 'Сказ, комплексне, обробка від паразитів',
  urgentAdoptionLabel: 'Терміново потрібен дім або допомога',
  urgentReasonLabel: 'Причина терміновості',
  photosLabel: 'Фото (до 3)',
  addPhotosButton: 'Додати фото (Галерея або Камера)',
  photosHelper: 'Автоматичне стиснення для швидкої синхронізації (обкладинка ≤ 60 КБ, фото ≤ 205 КБ).',
  compressingPhotos: 'Стиснення фото…',
  maxPhotosReached: 'Досягнуто максимум 3 фото на тварину.',
  draftRestored: 'Відновлено незбережену чернетку',
  placedLockedHint: 'Записи зі статусом «Прилаштовано» може редагувати лише Адмін.',
  viewerReadOnlyHint: 'Роль «Глядач» лише для перегляду. Зверніться до Адміна за роллю Волонтера.',
  recordHistoryTitle: 'Історія запису',
  latestUpdateLabel: 'Останнє оновлення',
  previousUpdatesLabel: 'Попередні оновлення',
  showOlderUpdates: 'Показати попередні оновлення',
  hideOlderUpdates: 'Сховати попередні оновлення',
  createdLabel: 'Створено',
  byLabel: '—',
  noPhotos: 'Фото ще не додано',
  adminAnalyticsTitle: 'Аналітика порятунку',
  totalAnimals: 'Усього тварин',
  urgentCount: 'Термінові випадки',
  vaccinatedRate: 'Вакциновані',
  statusBreakdown: 'Розподіл за статусом',
  teamRolesTitle: 'Ролі команди',
  activityLogTitle: 'Журнал активності',
  exportCsv: 'Експорт CSV',
  alertsTitle: 'Сповіщення та профіль',
  urgentRescuesTitle: 'Термінові випадки',
  noUrgentRescues: 'Наразі термінових сповіщень немає.',
  myActivityTitle: 'Ваша остання активність',
  noActivityYet: 'Активності ще немає.',
  profileTitle: 'Акаунт і налаштування',
  languageLabel: 'Мова',
  roleLabel: 'Роль',
  voiceAiButton: 'Голос / ШІ заповнення (Бета)',
  voiceAiTitle: 'Голосовий та текстовий ШІ-ввід',
  voiceAiStartRecord: 'Записати голос',
  voiceAiStopRecord: 'Зупинити й розпізнати ШІ',
  voiceAiProcessing: 'Аналіз через Gemini ШІ…',
  voiceAiApply: 'Заповнити форму',
  voiceAiTextPlaceholder:
    'Або використайте диктування клавіатури iPhone / введіть текст (напр. «Собака Рея, самка, 4 роки, хвора ліва лапка»)…',
  voiceAiNotConfigured:
    'Для веб-ШІ (Фаза 2) потрібен ключ VITE_FIREBASE_APP_CHECK_SITE_KEY (reCAPTCHA Enterprise).',
  aiBusyError: 'Сервіс ШІ тимчасово перевантажений. Спробуйте ще раз за хвилину.',
  speciesLabels: {
    DOG: 'Собака',
    CAT: 'Кіт / Кішка'
  },
  statusLabels: {
    ON_STREET: 'На вулиці',
    IN_SHELTER: 'У притулку',
    IN_FOSTER: 'На перетримці',
    PLACED: 'Прилаштовано'
  },
  sexLabels: {
    MALE: 'Самець',
    FEMALE: 'Самка',
    UNKNOWN: 'Невідомо'
  },
  roleLabels: {
    admin: 'Адмін',
    volunteer: 'Волонтер',
    viewer: 'Глядач'
  },
  scopeLabels: {
    ALL: 'Усе',
    TAG: 'Тег',
    NAME: 'Ім’я',
    LOCATION: 'Локація'
  },
  presetTagLabels: {
    friendly: 'дружній',
    shy: 'сором’язливий',
    'needs vet': 'потрібен вет',
    sterilized: 'стерилізований',
    vaccinated: 'вакцинований',
    'puppy/kitten': 'цуценя/кошеня',
    injured: 'травмований',
    collar: 'в нашийнику'
  }
};

export function getStrings(lang: AppLanguage): PwaStrings {
  return lang === 'uk' ? UK_STRINGS : EN_STRINGS;
}
