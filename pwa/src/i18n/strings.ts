import {
  AnimalSex,
  AnimalSortOption,
  AnimalSpecies,
  AnimalStatus,
  AppLanguage,
  SearchScope,
  SterilizationFilter,
  SterilizationStatus,
  UserRole
} from '../types/models';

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
  quotaExceededBanner: string;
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
  movePin: string;
  movePinHint: string;
  savePinLocation: string;
  pinLocationSaved: string;
  pinLocationSaveFailed: string;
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
  newOwnerSectionTitle: string;
  adopterNameLabel: string;
  adopterNamePlaceholder: string;
  adopterPhoneLabel: string;
  adopterPhonePlaceholder: string;
  adopterAddressLabel: string;
  adopterAddressPlaceholder: string;
  adopterPromptHint: string;
  fosterSectionTitle: string;
  fosterNameLabel: string;
  fosterNamePlaceholder: string;
  fosterPhoneLabel: string;
  fosterPhonePlaceholder: string;
  fosterAddressLabel: string;
  fosterAddressPlaceholder: string;
  fosterPromptHint: string;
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
  medicalCardTitle: string;
  addMedicalCardImagesButton: string;
  medicalCardHelper: string;
  maxMedicalDocsReached: string;
  removeMedicalDoc: string;
  removePhoto: string;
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
  // RBAC, Moderation, Blind Drop & Email/Password Auth
  accountStatusPending: string;
  accountStatusApproved: string;
  accountStatusBlocked: string;
  accountStatusLabel: string;
  pendingApprovalTitle: string;
  pendingApprovalSubtitle: string;
  pendingEmptyListTitle: string;
  pendingEmptyListSubtitle: string;
  pendingEmptyMapSubtitle: string;
  pendingSubmitPetCta: string;
  pendingDropSavedMessage: string;
  blockedAccountTitle: string;
  blockedAccountSubtitle: string;
  blockedReasonLabel: string;
  blockedContactAdminHint: string;
  unverifiedSubmissionBadge: string;
  unverifiedOnlyFilter: string;
  topBarLogoutLabel: string;
  userDirectoryTitle: string;
  searchUsersPlaceholder: string;
  filterAllUsers: string;
  filterPendingUsers: string;
  filterApprovedUsers: string;
  filterBlockedUsers: string;
  approveAction: string;
  blockAction: string;
  unblockAction: string;
  protectedAdminBadge: string;
  currentYouBadge: string;
  blockUserDialogTitle: string;
  blockUserDialogBody: string;
  blockReasonPlaceholder: string;
  statusUpdatedByPrefix: string;
  noUsersMatchFilter: string;
  authDividerOrEmail: string;
  authTabSignIn: string;
  authTabSignUp: string;
  authFieldFullName: string;
  authFieldEmail: string;
  authFieldPassword: string;
  authFieldConfirmPassword: string;
  authSignInEmailButton: string;
  authSignUpEmailButton: string;
  authForgotPassword: string;
  authResetPasswordSent: string;
  authPasswordMismatchError: string;
  authEmailPendingHint: string;
  // Sterilization, Volunteer Search & Sort, Map Results Sheet
  sterilizationLabel: string;
  sterilizationLabels: Record<SterilizationStatus, string>;
  sterilizationFilterLabels: Record<SterilizationFilter, string>;
  volunteerFilterLabel: string;
  volunteerSearchPlaceholder: string;
  allVolunteersOption: string;
  noVolunteersFound: string;
  myPetsToggle: string;
  sortLabel: string;
  sortLabels: Record<AnimalSortOption, string>;
  showingResultsPrefix: string;
  showingResultsOf: string;
  mapSortedResultsLabel: string;
  mapEmptyFilterHint: string;
  resetFiltersAction: string;
  reportedByLabel: string;
  aboutAppTitle: string;
  aboutAppDescription: string;
  aboutVersionLabel: string;
  aboutAuthorLabel: string;
  aboutAuthorName: string;
  aboutLinkedInCta: string;
  aboutCloseAction: string;
  aboutIconTooltip: string;
  toggleFiltersLabel: string;
  savedSyncedMessage: string;
  savedOfflineMessage: string;
  saveFailedPrefix: string;
  savePermissionDeniedError: string;
  backKeepPreviousData: string;
  ageYearShort: string;
  // First-signup verification modal & email status
  welcomeVerificationTitle: string;
  welcomeVerificationBodyVerified: string;
  welcomeVerificationBodyUnverified: string;
  welcomeVerificationHelperHint: string;
  welcomeVerificationDismissCta: string;
  welcomeVerificationStatusSending: string;
  welcomeVerificationStatusSent: string;
  welcomeVerificationStatusConfirmFirst: string;
  welcomeVerificationStatusFallback: string;
  // PawGuard v1 teams, geo search, privacy, archive & admin (exact spec keys + supporting labels)
  filter_all: string;
  filter_my_team: string;
  search_this_area: string;
  map_limit_hint: string;
  team_none: string;
  team_only_toggle: string;
  team_only_hint_off: string;
  team_only_hint_on: string;
  team_only_confirm_public: string;
  private_badge_label: string;
  private_badge_tooltip: string;
  private_share_toast: string;
  private_access_denied: string;
  card_not_found: string;
  card_load_offline: string;
  card_archived_banner: string;
  claim_team_btn: string;
  claim_team_tooltip: string;
  release_team_action: string;
  mark_duplicate_action: string;
  mark_duplicate_confirm: string;
  undo_action: string;
  my_team_empty: string;
  admin_teams_helper: string;
  admin_team_deactivate_action: string;
  admin_team_reactivate_action: string;
  admin_team_inactive_badge: string;
  admin_teams_limit_warning: string;
  admin_archived_filter: string;
  admin_restore_action: string;
  // Supporting UI labels (UK/EN, zero hardcoded text)
  teamLabel: string;
  makePublicAction: string;
  copyLinkAction: string;
  backToMapAction: string;
  chooseTeamTitle: string;
  moreActionsLabel: string;
  detailsSectionTitle: string;
  adminTeamsTitle: string;
  adminCreateTeamAction: string;
  adminTeamIdLabel: string;
  adminTeamNameLabel: string;
  adminRenameAction: string;
  adminEditTeamsAction: string;
  adminArchivedEmpty: string;
  adminEmailLookupPlaceholder: string;
  adminFindUserAction: string;
  adminShowAllUsersAction: string;
  adminSelfDemoteBlocked: string;
  retryAction: string;
  confirmAction: string;
  earTagIdLabel: string;
  earTagIdPlaceholder: string;
  teamClaimedSuccess: string;
  teamReleasedSuccess: string;
  duplicateArchivedToast: string;
  cardRestoredToast: string;
  adminTeamIdInvalidError: string;
  adminTeamNameInvalidError: string;
  adminNoTeamsYet: string;
  adminUserNotFoundByEmail: string;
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
  quotaExceededBanner:
    'Daily cloud read limit reached — showing saved local data. Quota resets daily at midnight PT.',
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
  movePin: 'Move Pin',
  movePinHint: 'Drag pin or tap map to set new spot',
  savePinLocation: 'Save Location',
  pinLocationSaved: 'Pin location saved',
  pinLocationSaveFailed: 'Could not save pin location',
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
  newOwnerSectionTitle: 'New Owner Information',
  adopterNameLabel: 'Owner Name',
  adopterNamePlaceholder: 'e.g. Olena Kovalenko',
  adopterPhoneLabel: 'Phone Number',
  adopterPhonePlaceholder: 'e.g. +380 67 123 4567',
  adopterAddressLabel: 'Address',
  adopterAddressPlaceholder: 'e.g. 12 Shevchenka St, Kyiv',
  adopterPromptHint: 'Optional — enter the new owner’s name, phone, and address or leave blank to save.',
  fosterSectionTitle: 'Foster Care Contact',
  fosterNameLabel: 'Foster Carer Name',
  fosterNamePlaceholder: 'e.g. Iryna Melnyk',
  fosterPhoneLabel: 'Phone Number',
  fosterPhonePlaceholder: 'e.g. +380 50 123 4567',
  fosterAddressLabel: 'Address',
  fosterAddressPlaceholder: 'e.g. 18 Svobody Ave, Lviv',
  fosterPromptHint: 'Optional — enter the foster carer’s name, phone, and address or leave blank to save.',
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
  medicalCardTitle: 'Veterinary Medical Card',
  addMedicalCardImagesButton: 'Add Medical Card Photo',
  medicalCardHelper:
    'Vet documents, vaccination cards, or clinic notes (up to 5 images, compressed automatically).',
  maxMedicalDocsReached: 'Maximum 5 medical card images reached.',
  removeMedicalDoc: 'Remove medical document',
  removePhoto: 'Remove photo',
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
  },
  accountStatusPending: 'Pending Approval',
  accountStatusApproved: 'Approved',
  accountStatusBlocked: 'Blocked',
  accountStatusLabel: 'Account Status',
  pendingApprovalTitle: 'Account Pending Admin Approval',
  pendingApprovalSubtitle:
    'You can submit new homeless pet reports right now. Full catalog and map access unlocks once an admin approves your account.',
  pendingEmptyListTitle: 'Catalog locked until approved',
  pendingEmptyListSubtitle:
    'Your submissions are safely sent to admins for verification, while existing rescue records stay private until your account is approved.',
  pendingEmptyMapSubtitle:
    'Tap the pin button or + to submit a new stray sighting. Existing rescue pins will appear once an admin approves your account.',
  pendingSubmitPetCta: 'Submit New Pet Report',
  pendingDropSavedMessage:
    'Pet submitted for review! Full catalog access unlocks after admin approval.',
  blockedAccountTitle: 'Account Access Restricted',
  blockedAccountSubtitle:
    'Your PawGuard account has been blocked by an administrator and can no longer view or submit rescue records.',
  blockedReasonLabel: 'Reason provided by administrator',
  blockedContactAdminHint:
    'If you believe this was a mistake, please contact your rescue coordinator.',
  unverifiedSubmissionBadge: 'Unverified Submission',
  unverifiedOnlyFilter: 'Unverified',
  topBarLogoutLabel: 'Log out',
  userDirectoryTitle: 'User Directory & Approvals',
  searchUsersPlaceholder: 'Search users by name or email…',
  filterAllUsers: 'All',
  filterPendingUsers: 'Pending',
  filterApprovedUsers: 'Approved',
  filterBlockedUsers: 'Blocked',
  approveAction: 'Approve',
  blockAction: 'Block',
  unblockAction: 'Unblock',
  protectedAdminBadge: 'Protected Admin',
  currentYouBadge: 'You',
  blockUserDialogTitle: 'Block volunteer account?',
  blockUserDialogBody:
    'This user will immediately lose access to the rescue registry and see the Blocked Account screen.',
  blockReasonPlaceholder: 'Optional reason (e.g. duplicate spam reports)',
  statusUpdatedByPrefix: 'Moderated',
  noUsersMatchFilter: 'No users match this filter.',
  authDividerOrEmail: 'or continue with email',
  authTabSignIn: 'Sign In',
  authTabSignUp: 'Create Account',
  authFieldFullName: 'Full Name',
  authFieldEmail: 'Email Address',
  authFieldPassword: 'Password',
  authFieldConfirmPassword: 'Confirm Password',
  authSignInEmailButton: 'Sign In with Email',
  authSignUpEmailButton: 'Create Account',
  authForgotPassword: 'Forgot password?',
  authResetPasswordSent: 'Password reset link sent to your email.',
  authPasswordMismatchError: 'Passwords do not match.',
  authEmailPendingHint:
    'New volunteer accounts start as Pending Approval until verified by an admin.',
  sterilizationLabel: 'Sterilization Status',
  sterilizationLabels: {
    sterilized: 'Sterilized',
    not_sterilized: 'Not Sterilized',
    unknown: 'Unknown'
  },
  sterilizationFilterLabels: {
    ALL: 'All',
    sterilized: 'Sterilized',
    not_sterilized: 'Not Sterilized',
    unknown: 'Unknown'
  },
  volunteerFilterLabel: 'Volunteer',
  volunteerSearchPlaceholder: 'Search volunteer name or email…',
  allVolunteersOption: 'All Volunteers',
  noVolunteersFound: 'No matching volunteers',
  myPetsToggle: 'My Pets',
  sortLabel: 'Sort',
  sortLabels: {
    newest: 'Newest First',
    oldest: 'Oldest First',
    volunteer_asc: 'Volunteer A–Z',
    volunteer_desc: 'Volunteer Z–A'
  },
  showingResultsPrefix: 'Showing',
  showingResultsOf: 'of',
  mapSortedResultsLabel: 'Sorted Results',
  mapEmptyFilterHint: 'No pets match active filters',
  resetFiltersAction: 'Reset Filters',
  reportedByLabel: 'Reported by',
  aboutAppTitle: 'About PawGuard',
  aboutAppDescription:
    'PawGuard helps rescue volunteers map homeless dogs and cats, track medical and sterilization records, work offline in the field, and coordinate urgent adoptions in real time.',
  aboutVersionLabel: 'Version',
  aboutAuthorLabel: 'Author',
  aboutAuthorName: 'Mykola Panko',
  aboutLinkedInCta: 'LinkedIn Profile',
  aboutCloseAction: 'Close',
  aboutIconTooltip: 'About PawGuard',
  toggleFiltersLabel: 'Toggle filters',
  savedSyncedMessage: 'Saved successfully!',
  savedOfflineMessage: 'Saved locally — will sync when online.',
  saveFailedPrefix: 'Could not save changes',
  savePermissionDeniedError:
    'Permission denied: you do not have access to save these changes. Previous data was kept.',
  backKeepPreviousData: 'Back (keep previous data)',
  ageYearShort: 'y',
  welcomeVerificationTitle: 'Check your email to activate access',
  welcomeVerificationBodyVerified:
    'Thank you for signing up for PawGuard! A verification email with a few short questions is being sent to {email} so we can approve your account. Because the platform contains exact locations of stray animals, we grant map access only after verifying each participant to keep animals safe.',
  welcomeVerificationBodyUnverified:
    'Thank you for signing up for PawGuard! First, please confirm {email} using the link we sent — once verified, we will automatically send a few quick questions to approve your account. Map access is granted only after verifying each participant to keep animals safe.',
  welcomeVerificationHelperHint:
    'Please also check your Spam or Promotions folder, and reply directly to the administrator to complete verification:',
  welcomeVerificationDismissCta: 'Got it',
  welcomeVerificationStatusSending: 'Sending verification email…',
  welcomeVerificationStatusSent: 'Verification email sent',
  welcomeVerificationStatusConfirmFirst: 'Confirm your email link first',
  welcomeVerificationStatusFallback:
    'If the email does not arrive, write directly to the administrator below',
  filter_all: 'All',
  filter_my_team: 'My team',
  search_this_area: 'Search this area',
  map_limit_hint: 'Not all spots shown — zoom in',
  team_none: 'No team',
  team_only_toggle: 'Team only',
  team_only_hint_off: 'Visible to everyone on the map',
  team_only_hint_on: 'Only {team} members can see this',
  team_only_confirm_public: 'This card will become visible to everyone. Make it public?',
  private_badge_label: 'Team only',
  private_badge_tooltip: 'Team members only',
  private_share_toast: 'Link opens for team members only',
  private_access_denied: 'This card is available to team members only',
  card_not_found: 'Card not found',
  card_load_offline: 'No connection. Please try again',
  card_archived_banner: 'This card was archived as a duplicate',
  claim_team_btn: 'Take under care',
  claim_team_tooltip: "Assigns this animal to your team so others know it's being handled",
  release_team_action: 'Release from team',
  mark_duplicate_action: 'Mark as duplicate',
  mark_duplicate_confirm: 'Hide this card from the map as a duplicate?',
  undo_action: 'Undo',
  my_team_empty: 'Animals managed by your team will appear here',
  admin_teams_helper: "Unchecking removes access to the team's private cards. Existing records stay intact.",
  admin_team_deactivate_action: 'Deactivate',
  admin_team_reactivate_action: 'Reactivate',
  admin_team_inactive_badge: 'Inactive',
  admin_teams_limit_warning: "Reached the v1 limit of 50 teams. Extra entries won't load into the directory.",
  admin_archived_filter: 'Show archived',
  admin_restore_action: 'Restore',
  teamLabel: 'Team',
  makePublicAction: 'Make public',
  copyLinkAction: 'Copy link',
  backToMapAction: 'Back to map',
  chooseTeamTitle: 'Choose team',
  moreActionsLabel: 'More actions',
  detailsSectionTitle: 'Details',
  adminTeamsTitle: 'Teams',
  adminCreateTeamAction: 'Create team',
  adminTeamIdLabel: 'Team ID (a-z, 0-9, _)',
  adminTeamNameLabel: 'Team name',
  adminRenameAction: 'Rename',
  adminEditTeamsAction: 'Edit teams',
  adminArchivedEmpty: 'No archived cards found',
  adminEmailLookupPlaceholder: 'Find user by exact email…',
  adminFindUserAction: 'Find',
  adminShowAllUsersAction: 'Reset',
  adminSelfDemoteBlocked: 'You cannot remove your own admin role.',
  retryAction: 'Retry',
  confirmAction: 'Confirm',
  earTagIdLabel: 'Ear tag / microchip',
  earTagIdPlaceholder: 'e.g. UA-00142',
  teamClaimedSuccess: 'Card assigned to team',
  teamReleasedSuccess: 'Card released from team',
  duplicateArchivedToast: 'Card archived as a duplicate',
  cardRestoredToast: 'Card restored to catalog',
  adminTeamIdInvalidError: 'Team ID must be 2–40 lowercase letters, digits, or _',
  adminTeamNameInvalidError: 'Team name must be 2–80 characters',
  adminNoTeamsYet: 'No teams created yet.',
  adminUserNotFoundByEmail: 'No user found with that exact email.'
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
  syncSyncing: 'Синхронізація...',
  syncOffline: 'Офлайн',
  pendingWritesWarningTitle: 'Є несинхронізовані зміни',
  pendingWritesWarningBody:
    'Не закривайте PawGuard до відновлення інтернету, щоб iPhone Safari встиг зберегти ваші зміни.',
  offlineWriteFailed:
    'Не вдалося зберегти офлайн-зміну. Перевірте її та повторіть спробу.',
  quotaExceededBanner:
    'Добовий ліміт запитів до хмари вичерпано — показано збережені локальні дані. Ліміт оновлюється щодня о 00:00 PT.',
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
  movePin: 'Перемістити',
  movePinHint: 'Перетягніть мітку або торкніться мапи',
  savePinLocation: 'Зберегти локацію',
  pinLocationSaved: 'Локацію мітки збережено',
  pinLocationSaveFailed: 'Не вдалося зберегти локацію мітки',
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
  newOwnerSectionTitle: 'Інформація про нового власника',
  adopterNameLabel: 'Ім’я власника',
  adopterNamePlaceholder: 'напр. Олена Коваленко',
  adopterPhoneLabel: 'Номер телефону',
  adopterPhonePlaceholder: 'напр. +380 67 123 4567',
  adopterAddressLabel: 'Адреса',
  adopterAddressPlaceholder: 'напр. вул. Шевченка, 12, Київ',
  adopterPromptHint: 'Необов’язково — введіть ім’я, телефон та адресу нового власника або залиште порожнім.',
  fosterSectionTitle: 'Контакти перетримки',
  fosterNameLabel: 'Ім’я опікуна перетримки',
  fosterNamePlaceholder: 'напр. Ірина Мельник',
  fosterPhoneLabel: 'Номер телефону',
  fosterPhonePlaceholder: 'напр. +380 50 123 4567',
  fosterAddressLabel: 'Адреса',
  fosterAddressPlaceholder: 'напр. просп. Свободи, 18, Львів',
  fosterPromptHint: 'Необов’язково — введіть ім’я, телефон та адресу перетримки або залиште порожнім.',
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
  medicalCardTitle: 'Ветеринарна медкарта',
  addMedicalCardImagesButton: 'Додати фото медкарти',
  medicalCardHelper:
    'Ветеринарні документи, паспорт щеплень або виписки (до 5 зображень, автоматичне стиснення).',
  maxMedicalDocsReached: 'Досягнуто максимум 5 зображень медкарти.',
  removeMedicalDoc: 'Видалити меддокумент',
  removePhoto: 'Видалити фото',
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
  },
  accountStatusPending: 'Очікує схвалення',
  accountStatusApproved: 'Схвалено',
  accountStatusBlocked: 'Заблоковано',
  accountStatusLabel: 'Статус акаунта',
  pendingApprovalTitle: 'Акаунт очікує схвалення адміністратора',
  pendingApprovalSubtitle:
    'Ви вже можете додавати нові записи про безпритульних тварин. Повний доступ до каталогу та мапи відкриється після схвалення адміністратором.',
  pendingEmptyListTitle: 'Каталог відкриється після схвалення',
  pendingEmptyListSubtitle:
    'Ваші заявки надійно передаються адміністраторам на перевірку, а існуючий реєстр тварин залишається прихованим до схвалення акаунта.',
  pendingEmptyMapSubtitle:
    'Натисніть кнопку піну або +, щоб додати нову тварину. Існуючі мітки з’являться після схвалення акаунта адміністратором.',
  pendingSubmitPetCta: 'Додати звіт про тварину',
  pendingDropSavedMessage:
    'Запис надіслано на перевірку! Повний каталог відкриється після схвалення адміністратором.',
  blockedAccountTitle: 'Доступ до акаунта обмежено',
  blockedAccountSubtitle:
    'Ваш акаунт PawGuard заблоковано адміністратором. Перегляд і додавання записів недоступні.',
  blockedReasonLabel: 'Причина від адміністратора',
  blockedContactAdminHint:
    'Якщо ви вважаєте, що це помилка, зверніться до координатора волонтерів.',
  unverifiedSubmissionBadge: 'Неперевірена заявка',
  unverifiedOnlyFilter: 'Неперевірені',
  topBarLogoutLabel: 'Вийти',
  userDirectoryTitle: 'Користувачі та схвалення',
  searchUsersPlaceholder: 'Пошук за ім’ям або email…',
  filterAllUsers: 'Усі',
  filterPendingUsers: 'Очікують',
  filterApprovedUsers: 'Схвалені',
  filterBlockedUsers: 'Заблоковані',
  approveAction: 'Схвалити',
  blockAction: 'Заблокувати',
  unblockAction: 'Розблокувати',
  protectedAdminBadge: 'Захищений адмін',
  currentYouBadge: 'Ви',
  blockUserDialogTitle: 'Заблокувати акаунт волонтера?',
  blockUserDialogBody:
    'Користувач негайно втратить доступ до реєстру та побачить екран блокування.',
  blockReasonPlaceholder: 'Необов’язкова причина (напр. спам-записи)',
  statusUpdatedByPrefix: 'Змінено',
  noUsersMatchFilter: 'Користувачів за цим фільтром не знайдено.',
  authDividerOrEmail: 'або через email і пароль',
  authTabSignIn: 'Вхід',
  authTabSignUp: 'Реєстрація',
  authFieldFullName: 'Повне ім’я',
  authFieldEmail: 'Електронна пошта',
  authFieldPassword: 'Пароль',
  authFieldConfirmPassword: 'Підтвердіть пароль',
  authSignInEmailButton: 'Увійти через Email',
  authSignUpEmailButton: 'Створити акаунт',
  authForgotPassword: 'Забули пароль?',
  authResetPasswordSent: 'Посилання для скидання пароля надіслано на пошту.',
  authPasswordMismatchError: 'Паролі не збігаються.',
  authEmailPendingHint:
    'Нові акаунти волонтерів починають зі статусу «Очікує схвалення» до перевірки адміністратором.',
  sterilizationLabel: 'Статус стерилізації',
  sterilizationLabels: {
    sterilized: 'Стерилізована',
    not_sterilized: 'Не стерилізована',
    unknown: 'Невідомо'
  },
  sterilizationFilterLabels: {
    ALL: 'Усі',
    sterilized: 'Стерилізована',
    not_sterilized: 'Не стерилізована',
    unknown: 'Невідомо'
  },
  volunteerFilterLabel: 'Волонтер',
  volunteerSearchPlaceholder: 'Пошук за ім’ям або email волонтера…',
  allVolunteersOption: 'Усі волонтери',
  noVolunteersFound: 'Волонтерів не знайдено',
  myPetsToggle: 'Мої тварини',
  sortLabel: 'Сортування',
  sortLabels: {
    newest: 'Спочатку новіші',
    oldest: 'Спочатку старіші',
    volunteer_asc: 'Волонтер А–Я',
    volunteer_desc: 'Волонтер Я–А'
  },
  showingResultsPrefix: 'Показано',
  showingResultsOf: 'з',
  mapSortedResultsLabel: 'Відсортовані результати',
  mapEmptyFilterHint: 'Немає тварин за активними фільтрами',
  resetFiltersAction: 'Скинути фільтри',
  reportedByLabel: 'Додав(ла)',
  aboutAppTitle: 'Про PawGuard',
  aboutAppDescription:
    'PawGuard допомагає волонтерам позначати безпритульних собак і котів на мапі, вести медичні картки та облік стерилізації, працювати офлайн і координувати термінове прилаштування в реальному часі.',
  aboutVersionLabel: 'Версія',
  aboutAuthorLabel: 'Автор',
  aboutAuthorName: 'Микола Панько',
  aboutLinkedInCta: 'Профіль LinkedIn',
  aboutCloseAction: 'Закрити',
  aboutIconTooltip: 'Про PawGuard',
  toggleFiltersLabel: 'Показати або сховати фільтри',
  savedSyncedMessage: 'Зміни успішно збережено!',
  savedOfflineMessage: 'Збережено локально — синхронізується онлайн.',
  saveFailedPrefix: 'Не вдалося зберегти зміни',
  savePermissionDeniedError:
    'Немає дозволу на збереження цих змін. Попередні дані збережено без змін.',
  backKeepPreviousData: 'Назад (залишити попередні дані)',
  ageYearShort: 'р',
  welcomeVerificationTitle: 'Перевірте пошту для активації доступу',
  welcomeVerificationBodyVerified:
    'Дякуємо за реєстрацію в PawGuard! На адресу {email} буде надіслано лист із кількома запитаннями для підтвердження вашого облікового запису. Оскільки платформа містить точні геолокації безпритульних тварин, ми надаємо доступ до мапи лише після попередньої перевірки кожного учасника задля безпеки тварин.',
  welcomeVerificationBodyUnverified:
    'Дякуємо за реєстрацію в PawGuard! Спочатку підтвердіть вашу пошту {email} за посиланням у листі, після чого ми автоматично надішлемо вам кілька запитань для схвалення акаунту. Доступ до мапи відкривається лише після попередньої перевірки кожного учасника задля безпеки тварин.',
  welcomeVerificationHelperHint:
    'Перевірте також папку «Спам» або «Промоакції». Відповісти на лист можна напряму адміністратору:',
  welcomeVerificationDismissCta: 'Зрозуміло',
  welcomeVerificationStatusSending: 'Надсилаємо лист для підтвердження…',
  welcomeVerificationStatusSent: 'Лист надіслано',
  welcomeVerificationStatusConfirmFirst: 'Спочатку підтвердіть пошту за посиланням',
  welcomeVerificationStatusFallback:
    'Якщо лист не надійде, напишіть напряму адміністратору нижче',
  filter_all: 'Усі',
  filter_my_team: 'Моя команда',
  search_this_area: 'Шукати в цій зоні',
  map_limit_hint: 'Показано не всі точки — наблизьте карту',
  team_none: 'Без команди',
  team_only_toggle: 'Тільки для команди',
  team_only_hint_off: 'Видима всім на карті',
  team_only_hint_on: 'Лише для учасників «{team}»',
  team_only_confirm_public: 'Картка стане видимою всім користувачам. Зробити публічною?',
  private_badge_label: 'Тільки для команди',
  private_badge_tooltip: 'Лише для учасників команди',
  private_share_toast: 'Посилання відкриється лише учасникам команди',
  private_access_denied: 'Ця картка доступна лише учасникам команди',
  card_not_found: 'Картку не знайдено',
  card_load_offline: 'Немає з’єднання. Спробуйте ще раз',
  card_archived_banner: 'Цю картку перенесено в архів як дублікат',
  claim_team_btn: 'Взяти під опіку',
  claim_team_tooltip: 'Закріпить картку за вашою командою, щоб інші бачили, що ви вже займаєтесь',
  release_team_action: 'Зняти опіку',
  mark_duplicate_action: 'Позначити як дублікат',
  mark_duplicate_confirm: 'Сховати цю картку з карти як повторний запис?',
  undo_action: 'Скасувати',
  my_team_empty: 'Тут з’являться тварини під опікою вашої команди',
  admin_teams_helper: 'Зняття галочки закриє доступ до приватних карток команди. Старі записи залишаться.',
  admin_team_deactivate_action: 'Деактивувати',
  admin_team_reactivate_action: 'Активувати',
  admin_team_inactive_badge: 'Неактивна',
  admin_teams_limit_warning: 'Досягнуто ліміт v1 у 50 команд. Нові записи не завантажаться в довідник.',
  admin_archived_filter: 'Показати архівні',
  admin_restore_action: 'Відновити',
  teamLabel: 'Команда',
  makePublicAction: 'Зробити публічною',
  copyLinkAction: 'Скопіювати посилання',
  backToMapAction: 'Повернутися до карти',
  chooseTeamTitle: 'Оберіть команду',
  moreActionsLabel: 'Більше дій',
  detailsSectionTitle: 'Деталі',
  adminTeamsTitle: 'Команди',
  adminCreateTeamAction: 'Створити команду',
  adminTeamIdLabel: 'ID команди (a-z, 0-9, _)',
  adminTeamNameLabel: 'Назва команди',
  adminRenameAction: 'Перейменувати',
  adminEditTeamsAction: 'Редагувати команди',
  adminArchivedEmpty: 'Архівних карток не знайдено',
  adminEmailLookupPlaceholder: 'Пошук користувача за точним email…',
  adminFindUserAction: 'Знайти',
  adminShowAllUsersAction: 'Скинути',
  adminSelfDemoteBlocked: 'Не можна зняти роль адміністратора з власного акаунта.',
  retryAction: 'Повторити',
  confirmAction: 'Підтвердити',
  earTagIdLabel: 'Бірка / мікрочіп',
  earTagIdPlaceholder: 'напр. UA-00142',
  teamClaimedSuccess: 'Картку закріплено за командою',
  teamReleasedSuccess: 'Картку знято з опіки команди',
  duplicateArchivedToast: 'Картку заархівовано як дублікат',
  cardRestoredToast: 'Картку відновлено в каталозі',
  adminTeamIdInvalidError: 'ID команди має містити 2–40 малих латинських літер, цифр або _',
  adminTeamNameInvalidError: 'Назва команди має містити 2–80 символів',
  adminNoTeamsYet: 'Команд ще не створено.',
  adminUserNotFoundByEmail: 'Користувача з таким email не знайдено.'
};

export function getStrings(lang: AppLanguage): PwaStrings {
  return lang === 'uk' ? UK_STRINGS : EN_STRINGS;
}
