package com.example.localization

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val code: String, val nativeLabel: String) {
    EN("en", "English"),
    UK("uk", "Українська");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

/**
 * Interface-backed string table (rather than a data class constructor) so adding
 * localized strings never hits the JVM 255-parameter constructor descriptor limit.
 */
@Immutable
interface AppStrings {
    val language: AppLanguage
    val appName: String
    val tagline: String
    val authHeadline: String
    val authSubtitle: String
    val signInWithGoogle: String
    val signingIn: String
    val signInCancelledHint: String
    val featureMapBadge: String
    val featureAiBadge: String
    val featureOfflineBadge: String
    val navMap: String
    val navAnimals: String
    val navAdmin: String
    val navAlerts: String
    val statusAll: String
    val statusPlaced: String
    val statusInShelter: String
    val statusInFoster: String
    val statusOnStreet: String
    val speciesAll: String
    val speciesDog: String
    val speciesCat: String
    val sexMale: String
    val sexFemale: String
    val sexUnknown: String
    val roleAdmin: String
    val roleVolunteer: String
    val roleViewer: String
    val syncOnline: String
    val syncPending: String
    val syncOffline: String
    val offlineBannerMessage: String
    val quotaExceededBannerMessage: String
    val searchPlaceholder: String
    val urgentOnly: String
    val urgentBadge: String
    val addAnimal: String
    val editAnimal: String
    val deleteAnimal: String
    val deleteConfirmTitle: String
    val deleteConfirmBody: String
    val cancel: String
    val confirm: String
    val save: String
    val saving: String
    val shareUrgent: String
    val openInMaps: String
    val viewDetails: String
    val noAnimalsTitle: String
    val noAnimalsSubtitle: String
    val tapMapToPinHint: String
    val movePin: String
    val movePinHint: String
    val savePinLocation: String
    val pinLocationSaved: String
    val pinLocationSaveFailed: String
    val useMyLocation: String
    val locatingGps: String
    val locationPermissionDenied: String
    val fieldName: String
    val fieldSpecies: String
    val fieldStatus: String
    val fieldShelterName: String
    val shelterNamePlaceholder: String
    val shelterLabelPrefix: String
    val shelterDialogTitle: String
    val shelterDialogHint: String
    val sectionNewOwner: String
    val fieldAdopterName: String
    val adopterNamePlaceholder: String
    val fieldAdopterPhone: String
    val adopterPhonePlaceholder: String
    val fieldAdopterAddress: String
    val adopterAddressPlaceholder: String
    val adopterDialogTitle: String
    val adopterDialogHint: String
    val adopterLabelPrefix: String
    val sectionFosterContact: String
    val fieldFosterName: String
    val fosterNamePlaceholder: String
    val fieldFosterPhone: String
    val fosterPhonePlaceholder: String
    val fieldFosterAddress: String
    val fosterAddressPlaceholder: String
    val fosterDialogTitle: String
    val fosterDialogHint: String
    val fosterLabelPrefix: String
    val fieldAge: String
    val fieldSex: String
    val fieldTagNumber: String
    val fieldLocationLabel: String
    val fieldCoordinates: String
    val fieldHealthNotes: String
    val fieldVaccinations: String
    val addVaccinationHint: String
    val addBtn: String
    val fieldUrgentAdoption: String
    val fieldUrgentReason: String
    val sectionBasicInfo: String
    val sectionLocation: String
    val sectionHealthAndMedical: String
    val sectionMedia: String
    val medicalCardTitle: String
    val medicalCardSubtitle: String
    val uploadMedicalCard: String
    val removeMedicalDoc: String
    val parseWithAi: String
    val parsingMedicalCard: String
    val aiParsedSuccess: String
    val aiParseErrorPrefix: String
    val photosTitle: String
    val photosRecommendedHint: String
    val addPhotos: String
    val videosTitle: String
    val addVideo: String
    val videoLinkLabel: String
    val watchVideo: String
    val openVideoLink: String
    val videoLocalMissing: String
    val exportReport: String
    val exportCsv: String
    val exportPdf: String
    val exportSuccess: String
    val exportError: String
    val adminDashboardTitle: String
    val analyticsOverview: String
    val totalAnimals: String
    val urgentNeeds: String
    val vaccinatedRate: String
    val activeTeam: String
    val statusDistribution: String
    val speciesBreakdown: String
    val teamManagement: String
    val activityLogTitle: String
    val noActivityYet: String
    val viewerReadOnlyNotice: String
    val placedLockNotice: String
    val alertsCenterTitle: String
    val markAllRead: String
    val noAlertsYet: String
    val profileAndSettings: String
    val languageSetting: String
    val notificationsSetting: String
    val notificationsEnabled: String
    val enableNotifications: String
    val signOut: String
    val syncStatusCardTitle: String
    val createdByLabel: String
    val updatedByLabel: String
    val tagPrefix: String
    val photosCountSuffix: String
    val videosCountSuffix: String
    val nameRequiredError: String
    val savedOfflineMessage: String
    val savedSyncedMessage: String
    val saveFailedPrefix: String
    val savePermissionDeniedError: String
    val backKeepPreviousData: String
    val retry: String
    val loadingData: String
    val shareTemplateHeader: String
    val shareTemplateLocation: String
    val shareTemplateHealth: String
    val shareTemplateTag: String
    val shareTemplateStatus: String
    val shareTemplateFooter: String
    val accessLevelLabel: String
    val adminOnlyHint: String
    val yourActivityTitle: String
    val locationUnavailable: String
    val invalidVideoUrlError: String
    val noAppToOpenError: String
    val shareTemplateNote: String
    val shareTemplateMap: String
    val notifNewAnimalPrefix: String
    val notifUrgentPrefix: String
    val actionAnimalCreated: String
    val actionAnimalUpdated: String
    val actionStatusChanged: String
    val actionAnimalDeleted: String
    val actionMedicalParsed: String
    val actionMediaAdded: String
    val actionRoleUpdated: String
    val actionReportExported: String
    val photoLimitReached: String
    val viewFullSize: String
    val openOriginalPdf: String
    val shareImage: String
    val resetZoom: String
    val viewerZoomHint: String
    val pagesCountSuffix: String
    val pageLabel: String
    val voiceModeTitle: String
    val voiceModeSubtitle: String
    val voiceModeButton: String
    val voiceListening: String
    val voiceTapToSpeak: String
    val voiceTapToStop: String
    val voiceTranscriptLabel: String
    val voiceTranscriptPlaceholder: String
    val voiceFillFormButton: String
    val voiceParsing: String
    val voiceParsedSuccess: String
    val voiceParseErrorPrefix: String
    val voicePermissionDenied: String
    val voiceNotAvailable: String
    val voiceNoSpeechDetected: String
    val voiceClearTranscript: String
    val voiceLanguageLabel: String
    val voiceEmptyTranscriptError: String
    val voiceNetworkError: String
    val voiceAudioError: String
    val voiceServiceBusy: String
    val deepLinkAnimalNotFound: String
    val mapSearchPlaceholder: String
    val searchScopeAll: String
    val searchScopeTag: String
    val searchScopeName: String
    val searchScopeLocation: String
    val fieldCustomTags: String
    val customTagPlaceholder: String
    val tagSuggestionsLabel: String
    val tagDuplicateError: String
    val tagLimitError: String
    val presetTags: List<String>
    val noSearchResultsTitle: String
    val noSearchResultsSubtitle: String
    val clearFilters: String
    val mapNoMatchesLabel: String
    val recordHistoryTitle: String
    val historyCreated: String
    val historyLatestUpdate: String
    val historyPreviousUpdate: String
    val historyShowAllPrefix: String
    val historyUpdatesSuffix: String
    val historyShowLess: String
    val cardDateUpdatedPrefix: String
    val cardDateAddedPrefix: String
    val historyDatePending: String
    val aiServiceBusyTitle: String
    val aiServiceBusyMessage: String
    val aiTimeoutMessage: String
    val aiNetworkErrorMessage: String
    // RBAC, Moderation, Blind Drop & Email/Password Auth
    val accountStatusPending: String
    val accountStatusApproved: String
    val accountStatusBlocked: String
    val accountStatusLabel: String
    val pendingApprovalTitle: String
    val pendingApprovalSubtitle: String
    val pendingEmptyListTitle: String
    val pendingEmptyListSubtitle: String
    val pendingEmptyMapSubtitle: String
    val pendingSubmitPetCta: String
    val pendingDropSavedMessage: String
    val blockedAccountTitle: String
    val blockedAccountSubtitle: String
    val blockedReasonLabel: String
    val blockedContactAdminHint: String
    val unverifiedSubmissionBadge: String
    val unverifiedOnlyFilter: String
    val topBarLogoutLabel: String
    val userDirectoryTitle: String
    val searchUsersPlaceholder: String
    val filterAllUsers: String
    val filterPendingUsers: String
    val filterApprovedUsers: String
    val filterBlockedUsers: String
    val approveAction: String
    val blockAction: String
    val unblockAction: String
    val protectedAdminBadge: String
    val currentYouBadge: String
    val blockUserDialogTitle: String
    val blockUserDialogBody: String
    val blockReasonPlaceholder: String
    val statusUpdatedByPrefix: String
    val noUsersMatchFilter: String
    val selfLockoutBlockedMessage: String
    val protectedAdminLockedMessage: String
    val approveBeforePromoteMessage: String
    val blockVolunteersOnlyMessage: String
    val actionUserApproved: String
    val actionUserBlocked: String
    val actionUserUnblocked: String
    val authDividerOrEmail: String
    val authTabSignIn: String
    val authTabSignUp: String
    val authFieldFullName: String
    val authFieldEmail: String
    val authFieldPassword: String
    val authFieldConfirmPassword: String
    val authSignInEmailButton: String
    val authSignUpEmailButton: String
    val authForgotPassword: String
    val authResetPasswordSent: String
    val authPasswordMismatchError: String
    val authEmailPendingHint: String
    val authShowPassword: String
    val authHidePassword: String
    // Sterilization, Volunteer Search & Sort, Map Results Sheet
    val fieldSterilization: String
    val sterilizationAll: String
    val sterilizationSterilized: String
    val sterilizationNotSterilized: String
    val sterilizationUnknown: String
    val volunteerFilterLabel: String
    val volunteerSearchPlaceholder: String
    val allVolunteersOption: String
    val noVolunteersFound: String
    val myPetsToggle: String
    val sortLabel: String
    val sortNewest: String
    val sortOldest: String
    val sortVolunteerAsc: String
    val sortVolunteerDesc: String
    val showingResultsPrefix: String
    val showingResultsOf: String
    val mapSortedResultsLabel: String
    val mapEmptyFilterHint: String
    val resetFiltersAction: String
    val reportedByLabel: String
    val aboutAppTitle: String
    val aboutAppDescription: String
    val aboutVersionLabel: String
    val aboutAuthorLabel: String
    val aboutAuthorName: String
    val aboutLinkedInCta: String
    val aboutCloseAction: String
    val aboutIconTooltip: String
    val ageYearShort: String
    // First-signup verification modal & email status
    val welcomeVerificationTitle: String
    val welcomeVerificationBodyVerified: String
    val welcomeVerificationBodyUnverified: String
    val welcomeVerificationHelperHint: String
    val welcomeVerificationDismissCta: String
    val welcomeVerificationStatusSending: String
    val welcomeVerificationStatusSent: String
    val welcomeVerificationStatusConfirmFirst: String
    val welcomeVerificationStatusFallback: String

    // PawGuard v1 teams, geo search, privacy, archive & admin
    val filterAll: String
    val filterMyTeam: String
    val searchThisArea: String
    val mapLimitHint: String
    val teamLabel: String
    val teamNone: String
    val teamOnlyToggle: String
    val teamOnlyHintOff: String
    val teamOnlyHintOn: String
    val teamOnlyConfirmPublic: String
    val makePublicAction: String
    val privateBadgeLabel: String
    val privateBadgeTooltip: String
    val privateShareToast: String
    val copyLinkAction: String
    val privateAccessDenied: String
    val cardNotFound: String
    val cardLoadOffline: String
    val backToMapAction: String
    val cardArchivedBanner: String
    val claimTeamBtn: String
    val claimTeamTooltip: String
    val chooseTeamTitle: String
    val releaseTeamAction: String
    val markDuplicateAction: String
    val markDuplicateConfirm: String
    val moreActionsLabel: String
    val undoAction: String
    val myTeamEmpty: String
    val detailsSectionTitle: String
    val adminTeamsTitle: String
    val adminCreateTeamAction: String
    val adminTeamIdLabel: String
    val adminTeamNameLabel: String
    val adminTeamIdHelper: String
    val adminTeamIdInvalidError: String
    val adminTeamNameInvalidError: String
    val adminTeamAlreadyExistsError: String
    val adminRenameAction: String
    val adminEditTeamsAction: String
    val adminTeamsHelper: String
    val adminTeamDeactivateAction: String
    val adminTeamReactivateAction: String
    val adminTeamInactiveBadge: String
    val adminTeamsLimitWarning: String
    val adminArchivedFilter: String
    val adminRestoreAction: String
    val adminArchivedEmpty: String
    val adminEmailLookupPlaceholder: String
    val adminFindUserAction: String
    val adminShowAllUsersAction: String
    val adminSelfDemoteBlocked: String

    fun actionLabel(rawAction: String): String = when (rawAction.uppercase()) {
        "ANIMAL_CREATED" -> actionAnimalCreated
        "ANIMAL_UPDATED" -> actionAnimalUpdated
        "STATUS_CHANGED" -> actionStatusChanged
        "ANIMAL_DELETED" -> actionAnimalDeleted
        "ANIMAL_ARCHIVED" -> markDuplicateAction
        "ANIMAL_UNARCHIVED" -> adminRestoreAction
        "MEDICAL_PARSED" -> actionMedicalParsed
        "MEDIA_ADDED" -> actionMediaAdded
        "ROLE_UPDATED" -> actionRoleUpdated
        "REPORT_EXPORTED" -> actionReportExported
        "USER_APPROVED" -> actionUserApproved
        "USER_BLOCKED" -> actionUserBlocked
        "USER_UNBLOCKED" -> actionUserUnblocked
        "TEAM_CREATED" -> adminCreateTeamAction
        "TEAM_UPDATED" -> adminTeamsTitle
        "USER_TEAMS_UPDATED" -> adminEditTeamsAction
        else -> rawAction.replace('_', ' ')
    }
}

@Immutable
object EnStrings : AppStrings {
    override val language = AppLanguage.EN
    override val appName = "PawGuard"
    override val tagline = "Homeless Dog & Cat Rescue Tracker"
    override val authHeadline = "Every stray deserves a safe home"
    override val authSubtitle = "Map sightings, scan veterinary medical cards with AI, sync offline in the field, and coordinate urgent adoptions with your team."
    override val signInWithGoogle = "Sign in with Google"
    override val signingIn = "Signing in..."
    override val signInCancelledHint = "Sign-in was cancelled or blocked by Google Play services. Please select an account to try again. If you installed a release APK, ensure its signing SHA-1 is registered in Firebase."
    override val featureMapBadge = "Live Rescue Map"
    override val featureAiBadge = "AI Medical PDF/Image Parser"
    override val featureOfflineBadge = "Offline Field Sync"
    override val navMap = "Map"
    override val navAnimals = "Animals"
    override val navAdmin = "Admin"
    override val navAlerts = "Alerts"
    override val statusAll = "All"
    override val statusPlaced = "Placed"
    override val statusInShelter = "In a shelter"
    override val statusInFoster = "In foster care"
    override val statusOnStreet = "On the street"
    override val speciesAll = "All"
    override val speciesDog = "Dog"
    override val speciesCat = "Cat"
    override val sexMale = "Male"
    override val sexFemale = "Female"
    override val sexUnknown = "Unknown"
    override val roleAdmin = "Admin"
    override val roleVolunteer = "Volunteer"
    override val roleViewer = "Viewer"
    override val syncOnline = "Synced"
    override val syncPending = "Syncing..."
    override val syncOffline = "Offline"
    override val offlineBannerMessage = "Offline mode: edits are saved locally and will sync automatically when reconnected."
    override val quotaExceededBannerMessage = "Daily cloud read limit reached — showing saved local data. Quota resets daily at midnight PT."
    override val searchPlaceholder = "Search by name, #tag, street..."
    override val urgentOnly = "Urgent"
    override val urgentBadge = "URGENT ADOPTION"
    override val addAnimal = "Add Animal"
    override val editAnimal = "Edit Animal"
    override val deleteAnimal = "Delete Record"
    override val deleteConfirmTitle = "Delete animal record?"
    override val deleteConfirmBody = "This will permanently remove the animal profile and its synced media."
    override val cancel = "Cancel"
    override val confirm = "Confirm"
    override val save = "Save Record"
    override val saving = "Saving..."
    override val shareUrgent = "Share Urgent Need"
    override val openInMaps = "Open in Maps"
    override val viewDetails = "Full Profile"
    override val noAnimalsTitle = "No animals tracked yet"
    override val noAnimalsSubtitle = "Tap the + button to pin a homeless dog or cat on the rescue map or scan a veterinary medical card."
    override val tapMapToPinHint = "Tap map to set location pin"
    override val movePin = "Move Pin"
    override val movePinHint = "Drag pin or tap map to set new spot"
    override val savePinLocation = "Save Location"
    override val pinLocationSaved = "Pin location saved"
    override val pinLocationSaveFailed = "Could not save pin location"
    override val useMyLocation = "Use My GPS"
    override val locatingGps = "Locating..."
    override val locationPermissionDenied = "Location permission denied. Tap the map to place a pin manually."
    override val fieldName = "Animal Name *"
    override val fieldSpecies = "Species"
    override val fieldStatus = "Status"
    override val fieldShelterName = "Shelter name (optional)"
    override val shelterNamePlaceholder = "e.g. Sirius Shelter, Kyiv"
    override val shelterLabelPrefix = "Shelter"
    override val shelterDialogTitle = "Which shelter?"
    override val shelterDialogHint = "Optional — enter the shelter name or leave blank to save."
    override val sectionNewOwner = "New Owner Information"
    override val fieldAdopterName = "Owner Name"
    override val adopterNamePlaceholder = "e.g. Olena Kovalenko"
    override val fieldAdopterPhone = "Phone Number"
    override val adopterPhonePlaceholder = "e.g. +380 67 123 4567"
    override val fieldAdopterAddress = "Address"
    override val adopterAddressPlaceholder = "e.g. 12 Shevchenka St, Kyiv"
    override val adopterDialogTitle = "New Owner Details"
    override val adopterDialogHint = "Optional — enter the new owner's name, phone, and address or leave blank to save."
    override val adopterLabelPrefix = "New Owner"
    override val sectionFosterContact = "Foster Care Contact"
    override val fieldFosterName = "Foster Carer Name"
    override val fosterNamePlaceholder = "e.g. Iryna Melnyk"
    override val fieldFosterPhone = "Phone Number"
    override val fosterPhonePlaceholder = "e.g. +380 50 123 4567"
    override val fieldFosterAddress = "Address"
    override val fosterAddressPlaceholder = "e.g. 18 Svobody Ave, Lviv"
    override val fosterDialogTitle = "Foster Care Details"
    override val fosterDialogHint = "Optional — enter the foster carer's name, phone, and address or leave blank to save."
    override val fosterLabelPrefix = "Foster Care"
    override val fieldAge = "Estimated Age (e.g. 2 years)"
    override val fieldSex = "Sex"
    override val fieldTagNumber = "Tag / Microchip Number"
    override val fieldLocationLabel = "Location / Street / District"
    override val fieldCoordinates = "Coordinates"
    override val fieldHealthNotes = "Health Condition & Clinical Notes"
    override val fieldVaccinations = "Vaccinations"
    override val addVaccinationHint = "Add vaccine (e.g. Rabies 2026-03)"
    override val addBtn = "Add"
    override val fieldUrgentAdoption = "Urgent Adoption Needed"
    override val fieldUrgentReason = "Urgent adoption reason / foster note"
    override val sectionBasicInfo = "Identity & Placement Status"
    override val sectionLocation = "Sighting Location on Map"
    override val sectionHealthAndMedical = "Health, Vaccinations & Medical Card"
    override val sectionMedia = "Photos (up to 3) & Video"
    override val medicalCardTitle = "Veterinary Medical Card (PDF / Scan)"
    override val medicalCardSubtitle = "For vet documents only (not pet photos). Upload a PDF or scan of a vet card to parse name, age, sex, health & vaccinations with AI."
    override val uploadMedicalCard = "Upload Medical Card"
    override val removeMedicalDoc = "Remove medical document"
    override val parseWithAi = "Parse Card with AI"
    override val parsingMedicalCard = "Analyzing medical card..."
    override val aiParsedSuccess = "Medical card parsed! Review the auto-filled fields below."
    override val aiParseErrorPrefix = "AI parse failed: "
    override val photosTitle = "Photos"
    override val photosRecommendedHint = "Up to 3 pet photos allowed (tap any photo to zoom)"
    override val addPhotos = "Add Photos"
    override val videosTitle = "Video Clip"
    override val addVideo = "Pick Video"
    override val videoLinkLabel = "Optional cloud video link (Drive / YouTube)"
    override val watchVideo = "Play Video"
    override val openVideoLink = "Open Video Link"
    override val videoLocalMissing = "Video file is stored on the uploader's device. Open link if provided."
    override val exportReport = "Export Report"
    override val exportCsv = "Export CSV (Excel / Sheets)"
    override val exportPdf = "Export PDF Report"
    override val exportSuccess = "Report ready to share"
    override val exportError = "Failed to export report: "
    override val adminDashboardTitle = "Admin & Analytics"
    override val analyticsOverview = "Rescue Analytics"
    override val totalAnimals = "Total Tracked"
    override val urgentNeeds = "Urgent Needs"
    override val vaccinatedRate = "Vaccinated"
    override val activeTeam = "Team Members"
    override val statusDistribution = "Status Distribution"
    override val speciesBreakdown = "Dogs vs Cats"
    override val teamManagement = "User Access Levels"
    override val activityLogTitle = "User Activity Audit Log"
    override val noActivityYet = "No activity recorded yet."
    override val viewerReadOnlyNotice = "Viewer access: you have read-only permissions. Contact an admin to request Volunteer access."
    override val placedLockNotice = "Placed records are finalized. Only an Admin can edit finalized Placed entries."
    override val alertsCenterTitle = "Alerts & Profile"
    override val markAllRead = "Mark all read"
    override val noAlertsYet = "New animal entries and urgent adoption alerts will appear here in real time."
    override val profileAndSettings = "Account & Settings"
    override val languageSetting = "App Language"
    override val notificationsSetting = "New Entry Notifications"
    override val notificationsEnabled = "Notifications active"
    override val enableNotifications = "Enable Alerts"
    override val signOut = "Sign Out"
    override val syncStatusCardTitle = "Cloud & Offline Sync"
    override val createdByLabel = "Added by"
    override val updatedByLabel = "Updated by"
    override val tagPrefix = "Tag #"
    override val photosCountSuffix = "photos"
    override val videosCountSuffix = "video"
    override val nameRequiredError = "Please enter the animal's name."
    override val savedOfflineMessage = "Saved offline — will sync automatically when reconnected."
    override val savedSyncedMessage = "Saved and synced to cloud."
    override val saveFailedPrefix = "Could not save changes: "
    override val savePermissionDeniedError = "You don't have permission to save these changes. Go back to keep the previous data."
    override val backKeepPreviousData = "Back (keep previous data)"
    override val retry = "Retry"
    override val loadingData = "Loading rescue registry..."
    override val shareTemplateHeader = "URGENT ADOPTION NEEDED"
    override val shareTemplateLocation = "Location"
    override val shareTemplateHealth = "Health"
    override val shareTemplateTag = "Tag #"
    override val shareTemplateStatus = "Status"
    override val shareTemplateFooter = "Shared via PawGuard Rescue Tracker"
    override val accessLevelLabel = "Access Level"
    override val adminOnlyHint = "Team role management & full audit logs require Admin access."
    override val yourActivityTitle = "Your Recent Activity"
    override val locationUnavailable = "Could not determine GPS location right now. Tap the map to place a pin manually."
    override val invalidVideoUrlError = "Video link must start with http:// or https://"
    override val noAppToOpenError = "No app installed to open this link or file."
    override val shareTemplateNote = "Note"
    override val shareTemplateMap = "Map"
    override val notifNewAnimalPrefix = "New rescue entry"
    override val notifUrgentPrefix = "Urgent adoption"
    override val actionAnimalCreated = "Animal added"
    override val actionAnimalUpdated = "Profile updated"
    override val actionStatusChanged = "Status changed"
    override val actionAnimalDeleted = "Record deleted"
    override val actionMedicalParsed = "Medical card parsed"
    override val actionMediaAdded = "Media attached"
    override val actionRoleUpdated = "Role updated"
    override val actionReportExported = "Report exported"
    override val photoLimitReached = "Maximum 3 pet photos allowed. Remove a photo to add another."
    override val viewFullSize = "Open Full Size"
    override val openOriginalPdf = "Open Original PDF"
    override val shareImage = "Share"
    override val resetZoom = "Reset zoom"
    override val viewerZoomHint = "Pinch or double-tap to zoom • Swipe to switch"
    override val pagesCountSuffix = "pages"
    override val pageLabel = "Page"
    override val voiceModeTitle = "Voice Intake Mode (EN / UK)"
    override val voiceModeSubtitle = "Speak details like \"5 years dog, male, bleeding laceration and limping\" — AI fills the form for you to review."
    override val voiceModeButton = "Start Voice Mode"
    override val voiceListening = "Listening... tap Stop when finished"
    override val voiceTapToSpeak = "Tap microphone to dictate"
    override val voiceTapToStop = "Tap to stop listening"
    override val voiceTranscriptLabel = "Spoken description (editable)"
    override val voiceTranscriptPlaceholder = "e.g. 5 year old dog, male, bleeding laceration on front paw and limping..."
    override val voiceFillFormButton = "Fill Form with AI"
    override val voiceParsing = "Extracting details..."
    override val voiceParsedSuccess = "Voice details extracted! Review the auto-filled fields below and tap Save."
    override val voiceParseErrorPrefix = "Voice AI parse failed: "
    override val voicePermissionDenied = "Microphone permission denied. You can still type or paste a description below."
    override val voiceNotAvailable = "Speech recognition is unavailable on this device. Type your description below and tap Fill Form with AI."
    override val voiceNoSpeechDetected = "No speech detected. Try speaking closer to the mic or type below."
    override val voiceClearTranscript = "Clear"
    override val voiceLanguageLabel = "Dictation language"
    override val voiceEmptyTranscriptError = "Please dictate or enter a description first."
    override val voiceNetworkError = "Speech service had a connection issue. Check your internet or type below."
    override val voiceAudioError = "Could not capture microphone audio. Close other audio apps or type below."
    override val voiceServiceBusy = "Voice dictation paused. Tap the microphone to continue speaking."
    override val deepLinkAnimalNotFound = "Animal record not found or was deleted."
    override val mapSearchPlaceholder = "Search map: name, #tag, street..."
    override val searchScopeAll = "All"
    override val searchScopeTag = "Tag"
    override val searchScopeName = "Name"
    override val searchScopeLocation = "Location"
    override val fieldCustomTags = "Custom Tags"
    override val customTagPlaceholder = "Add tag (e.g. injured, friendly)"
    override val tagSuggestionsLabel = "Quick tags:"
    override val tagDuplicateError = "This tag is already added."
    override val tagLimitError = "Maximum 15 tags per pet."
    override val presetTags = listOf("sterilized", "vaccinated", "injured", "friendly", "needs-foster", "puppy/kitten")
    override val noSearchResultsTitle = "No matching pets found"
    override val noSearchResultsSubtitle = "Try another name, #tag, street, or clear active filters."
    override val clearFilters = "Clear filters"
    override val mapNoMatchesLabel = "No pets match active filters"
    override val recordHistoryTitle = "Record History"
    override val historyCreated = "Created"
    override val historyLatestUpdate = "Last updated"
    override val historyPreviousUpdate = "Previous update"
    override val historyShowAllPrefix = "Show all"
    override val historyUpdatesSuffix = "previous updates"
    override val historyShowLess = "Show less"
    override val cardDateUpdatedPrefix = "Updated"
    override val cardDateAddedPrefix = "Added"
    override val historyDatePending = "Syncing date..."
    override val aiServiceBusyTitle = "AI service is temporarily busy"
    override val aiServiceBusyMessage = "High demand right now — please wait a few seconds and tap Retry, or fill the fields manually."
    override val aiTimeoutMessage = "AI took too long to respond. Please check your connection and try again."
    override val aiNetworkErrorMessage = "Could not reach the AI service. Check your internet connection and try again."
    override val accountStatusPending = "Pending Approval"
    override val accountStatusApproved = "Approved"
    override val accountStatusBlocked = "Blocked"
    override val accountStatusLabel = "Account Status"
    override val pendingApprovalTitle = "Account Pending Admin Approval"
    override val pendingApprovalSubtitle = "You can submit new homeless pet reports right now. Full catalog and map access unlocks once an admin approves your account."
    override val pendingEmptyListTitle = "Catalog locked until approved"
    override val pendingEmptyListSubtitle = "Your submissions are safely sent to admins for verification, while existing rescue records stay private until your account is approved."
    override val pendingEmptyMapSubtitle = "Tap anywhere on the map or tap + to submit a new stray sighting. Existing rescue pins will appear once an admin approves your account."
    override val pendingSubmitPetCta = "Submit New Pet Report"
    override val pendingDropSavedMessage = "Pet submitted for review! Full catalog access unlocks after admin approval."
    override val blockedAccountTitle = "Account Access Restricted"
    override val blockedAccountSubtitle = "Your PawGuard account has been blocked by an administrator and can no longer view or submit rescue records."
    override val blockedReasonLabel = "Reason provided by administrator"
    override val blockedContactAdminHint = "If you believe this was a mistake, please contact your rescue coordinator."
    override val unverifiedSubmissionBadge = "Unverified Submission"
    override val unverifiedOnlyFilter = "Unverified"
    override val topBarLogoutLabel = "Log out"
    override val userDirectoryTitle = "User Directory & Approvals"
    override val searchUsersPlaceholder = "Search users by name or email..."
    override val filterAllUsers = "All"
    override val filterPendingUsers = "Pending"
    override val filterApprovedUsers = "Approved"
    override val filterBlockedUsers = "Blocked"
    override val approveAction = "Approve"
    override val blockAction = "Block"
    override val unblockAction = "Unblock"
    override val protectedAdminBadge = "Protected Admin"
    override val currentYouBadge = "You"
    override val blockUserDialogTitle = "Block volunteer account?"
    override val blockUserDialogBody = "This user will immediately lose access to the rescue registry and see the Blocked Account screen."
    override val blockReasonPlaceholder = "Optional reason (e.g. duplicate spam reports)"
    override val statusUpdatedByPrefix = "Moderated"
    override val noUsersMatchFilter = "No users match this filter."
    override val selfLockoutBlockedMessage = "You cannot modify or block your own account."
    override val protectedAdminLockedMessage = "Default admin accounts are permanently protected."
    override val approveBeforePromoteMessage = "Approve this user before promoting to Admin."
    override val blockVolunteersOnlyMessage = "Only volunteer accounts can be blocked. Demote an admin first."
    override val actionUserApproved = "User approved"
    override val actionUserBlocked = "User blocked"
    override val actionUserUnblocked = "User unblocked"
    override val authDividerOrEmail = "or continue with email"
    override val authTabSignIn = "Sign In"
    override val authTabSignUp = "Create Account"
    override val authFieldFullName = "Full Name"
    override val authFieldEmail = "Email Address"
    override val authFieldPassword = "Password"
    override val authFieldConfirmPassword = "Confirm Password"
    override val authSignInEmailButton = "Sign In with Email"
    override val authSignUpEmailButton = "Create Account"
    override val authForgotPassword = "Forgot password?"
    override val authResetPasswordSent = "Password reset link sent to your email."
    override val authPasswordMismatchError = "Passwords do not match."
    override val authEmailPendingHint = "New volunteer accounts start as Pending Approval until verified by an admin."
    override val authShowPassword = "Show password"
    override val authHidePassword = "Hide password"
    override val fieldSterilization = "Sterilization Status"
    override val sterilizationAll = "All"
    override val sterilizationSterilized = "Sterilized"
    override val sterilizationNotSterilized = "Not Sterilized"
    override val sterilizationUnknown = "Unknown"
    override val volunteerFilterLabel = "Volunteer"
    override val volunteerSearchPlaceholder = "Search volunteer name or email..."
    override val allVolunteersOption = "All Volunteers"
    override val noVolunteersFound = "No matching volunteers"
    override val myPetsToggle = "My Pets"
    override val sortLabel = "Sort"
    override val sortNewest = "Newest First"
    override val sortOldest = "Oldest First"
    override val sortVolunteerAsc = "Volunteer A–Z"
    override val sortVolunteerDesc = "Volunteer Z–A"
    override val showingResultsPrefix = "Showing"
    override val showingResultsOf = "of"
    override val mapSortedResultsLabel = "Sorted Results"
    override val mapEmptyFilterHint = "No pets match active filters"
    override val resetFiltersAction = "Reset Filters"
    override val reportedByLabel = "Reported by"
    override val aboutAppTitle = "About PawGuard"
    override val aboutAppDescription = "PawGuard helps rescue volunteers map homeless dogs and cats, scan veterinary cards with AI, track sterilization and care records, and coordinate urgent adoptions in real time."
    override val aboutVersionLabel = "Version"
    override val aboutAuthorLabel = "Author"
    override val aboutAuthorName = "Mykola Panko"
    override val aboutLinkedInCta = "LinkedIn Profile"
    override val aboutCloseAction = "Close"
    override val aboutIconTooltip = "About PawGuard"
    override val ageYearShort = "y"
    override val welcomeVerificationTitle = "Check your email to activate access"
    override val welcomeVerificationBodyVerified =
        "Thank you for signing up for PawGuard! A verification email with a few short questions is being sent to {email} so we can approve your account. Because the platform contains exact locations of stray animals, we grant map access only after verifying each participant to keep animals safe."
    override val welcomeVerificationBodyUnverified =
        "Thank you for signing up for PawGuard! First, please confirm {email} using the link we sent — once verified, we will automatically send a few quick questions to approve your account. Map access is granted only after verifying each participant to keep animals safe."
    override val welcomeVerificationHelperHint =
        "Please also check your Spam or Promotions folder, and reply directly to the administrator to complete verification:"
    override val welcomeVerificationDismissCta = "Got it"
    override val welcomeVerificationStatusSending = "Sending verification email..."
    override val welcomeVerificationStatusSent = "Verification email sent"
    override val welcomeVerificationStatusConfirmFirst = "Confirm your email link first"
    override val welcomeVerificationStatusFallback =
        "If the email does not arrive, write directly to the administrator below"
    override val filterAll = "All"
    override val filterMyTeam = "My team"
    override val searchThisArea = "Search this area"
    override val mapLimitHint = "Not all spots shown — zoom in"
    override val teamLabel = "Team"
    override val teamNone = "No team"
    override val teamOnlyToggle = "Team only"
    override val teamOnlyHintOff = "Visible to everyone on the map"
    override val teamOnlyHintOn = "Only {team} members can see this"
    override val teamOnlyConfirmPublic = "This card will become visible to everyone. Make it public?"
    override val makePublicAction = "Make public"
    override val privateBadgeLabel = "Team only"
    override val privateBadgeTooltip = "Team members only"
    override val privateShareToast = "Link opens for team members only"
    override val copyLinkAction = "Copy link"
    override val privateAccessDenied = "This card is available to team members only"
    override val cardNotFound = "Card not found"
    override val cardLoadOffline = "No connection. Please try again"
    override val backToMapAction = "Back to map"
    override val cardArchivedBanner = "This card was archived as a duplicate"
    override val claimTeamBtn = "Take under care"
    override val claimTeamTooltip = "Assigns this animal to your team so others know it's being handled"
    override val chooseTeamTitle = "Choose team"
    override val releaseTeamAction = "Release from team"
    override val markDuplicateAction = "Mark as duplicate"
    override val markDuplicateConfirm = "Hide this card from the map as a duplicate?"
    override val moreActionsLabel = "More actions"
    override val undoAction = "Undo"
    override val myTeamEmpty = "Animals managed by your team will appear here"
    override val detailsSectionTitle = "Details"
    override val adminTeamsTitle = "Teams"
    override val adminCreateTeamAction = "Create team"
    override val adminTeamIdLabel = "Team ID (a-z, 0-9, _)"
    override val adminTeamNameLabel = "Team name"
    override val adminTeamIdHelper = "2–40 lowercase letters, numbers, or _ (auto-filled from name)"
    override val adminTeamIdInvalidError = "Team ID must be 2–40 lowercase letters, numbers, or _ (e.g. kyiv_north)."
    override val adminTeamNameInvalidError = "Team name must be between 2 and 80 characters."
    override val adminTeamAlreadyExistsError = "A team with this ID already exists."
    override val adminRenameAction = "Rename"
    override val adminEditTeamsAction = "Edit teams"
    override val adminTeamsHelper = "Unchecking removes access to the team's private cards. Existing records stay intact."
    override val adminTeamDeactivateAction = "Deactivate"
    override val adminTeamReactivateAction = "Reactivate"
    override val adminTeamInactiveBadge = "Inactive"
    override val adminTeamsLimitWarning = "Reached the v1 limit of 50 teams. Extra entries won't load into the directory."
    override val adminArchivedFilter = "Show archived"
    override val adminRestoreAction = "Restore"
    override val adminArchivedEmpty = "No archived cards found"
    override val adminEmailLookupPlaceholder = "Find user by exact email..."
    override val adminFindUserAction = "Find"
    override val adminShowAllUsersAction = "Reset"
    override val adminSelfDemoteBlocked = "You cannot remove your own admin role."
}

@Immutable
object UkStrings : AppStrings {
    override val language = AppLanguage.UK
    override val appName = "PawGuard"
    override val tagline = "Облік безпритульних собак і котів"
    override val authHeadline = "Кожна тварина заслуговує на дім"
    override val authSubtitle = "Позначайте локації на мапі, розпізнавайте ветеринарні медкарти за допомогою ШІ, працюйте офлайн і поширюйте термінові запити на прилаштування."
    override val signInWithGoogle = "Увійти через Google"
    override val signingIn = "Вхід..."
    override val signInCancelledHint = "Вхід скасовано або заблоковано сервісами Google Play. Оберіть обліковий запис і спробуйте ще раз. Якщо встановлено release APK, переконайтеся, що його SHA-1 додано у Firebase."
    override val featureMapBadge = "Інтерактивна мапа"
    override val featureAiBadge = "ШІ-розпізнавання PDF/фото"
    override val featureOfflineBadge = "Офлайн-синхронізація"
    override val navMap = "Мапа"
    override val navAnimals = "Тварини"
    override val navAdmin = "Адмін"
    override val navAlerts = "Сповіщення"
    override val statusAll = "Усі"
    override val statusPlaced = "Прилаштовано"
    override val statusInShelter = "У притулку"
    override val statusInFoster = "На перетримці"
    override val statusOnStreet = "На вулиці"
    override val speciesAll = "Усі"
    override val speciesDog = "Собака"
    override val speciesCat = "Кіт"
    override val sexMale = "Самець"
    override val sexFemale = "Самка"
    override val sexUnknown = "Невідомо"
    override val roleAdmin = "Адмін"
    override val roleVolunteer = "Волонтер"
    override val roleViewer = "Спостерігач"
    override val syncOnline = "Синхронізовано"
    override val syncPending = "Синхронізація..."
    override val syncOffline = "Офлайн"
    override val offlineBannerMessage = "Офлайн-режим: зміни збережено локально та буде синхронізовано автоматично після підключення."
    override val quotaExceededBannerMessage = "Добовий ліміт запитів до хмари вичерпано — показано збережені локальні дані. Ліміт оновлюється щодня о 00:00 PT."
    override val searchPlaceholder = "Пошук за ім'ям, #тегом, вулицею..."
    override val urgentOnly = "Терміново"
    override val urgentBadge = "ТЕРМІНОВЕ ПРИЛАШТУВАННЯ"
    override val addAnimal = "Додати тварину"
    override val editAnimal = "Редагувати"
    override val deleteAnimal = "Видалити запис"
    override val deleteConfirmTitle = "Видалити картку тварини?"
    override val deleteConfirmBody = "Профіль тварини та всі синхронізовані медіафайли буде видалено назавжди."
    override val cancel = "Скасувати"
    override val confirm = "Підтвердити"
    override val save = "Зберегти"
    override val saving = "Збереження..."
    override val shareUrgent = "Поширити терміново"
    override val openInMaps = "Відкрити на мапі"
    override val viewDetails = "Детальніше"
    override val noAnimalsTitle = "Тварин ще не додано"
    override val noAnimalsSubtitle = "Натисніть +, щоб позначити безпритульного собаку чи кота на мапі або відсканувати медкартку."
    override val tapMapToPinHint = "Торкніться мапи, щоб поставити мітку"
    override val movePin = "Перемістити"
    override val movePinHint = "Перетягніть мітку або торкніться мапи"
    override val savePinLocation = "Зберегти локацію"
    override val pinLocationSaved = "Локацію мітки збережено"
    override val pinLocationSaveFailed = "Не вдалося зберегти локацію мітки"
    override val useMyLocation = "Моя GPS-локація"
    override val locatingGps = "Визначення..."
    override val locationPermissionDenied = "Доступ до геолокації відхилено. Поставте мітку на мапі вручну."
    override val fieldName = "Кличка / Ім'я *"
    override val fieldSpecies = "Вид"
    override val fieldStatus = "Статус"
    override val fieldShelterName = "Назва притулку (необов'язково)"
    override val shelterNamePlaceholder = "напр. Притулок Сіріус, Київ"
    override val shelterLabelPrefix = "Притулок"
    override val shelterDialogTitle = "У якому притулку?"
    override val shelterDialogHint = "Необов'язково — введіть назву притулку або залиште порожнім."
    override val sectionNewOwner = "Інформація про нового власника"
    override val fieldAdopterName = "Ім'я власника"
    override val adopterNamePlaceholder = "напр. Олена Коваленко"
    override val fieldAdopterPhone = "Номер телефону"
    override val adopterPhonePlaceholder = "напр. +380 67 123 4567"
    override val fieldAdopterAddress = "Адреса"
    override val adopterAddressPlaceholder = "напр. вул. Шевченка, 12, Київ"
    override val adopterDialogTitle = "Дані нового власника"
    override val adopterDialogHint = "Необов'язково — введіть ім'я, телефон та адресу нового власника або залиште порожнім."
    override val adopterLabelPrefix = "Новий власник"
    override val sectionFosterContact = "Контакти перетримки"
    override val fieldFosterName = "Ім'я опікуна перетримки"
    override val fosterNamePlaceholder = "напр. Ірина Мельник"
    override val fieldFosterPhone = "Номер телефону"
    override val fosterPhonePlaceholder = "напр. +380 50 123 4567"
    override val fieldFosterAddress = "Адреса"
    override val fosterAddressPlaceholder = "напр. просп. Свободи, 18, Львів"
    override val fosterDialogTitle = "Дані перетримки"
    override val fosterDialogHint = "Необов'язково — введіть ім'я, телефон та адресу перетримки або залиште порожнім."
    override val fosterLabelPrefix = "Перетримка"
    override val fieldAge = "Орієнтовний вік (напр. 2 роки)"
    override val fieldSex = "Стать"
    override val fieldTagNumber = "Номер бірки / мікрочіпа"
    override val fieldLocationLabel = "Локація / Вулиця / Район"
    override val fieldCoordinates = "Координати"
    override val fieldHealthNotes = "Стан здоров'я та клінічні нотатки"
    override val fieldVaccinations = "Вакцинації"
    override val addVaccinationHint = "Додати щеплення (напр. Сказ 2026-03)"
    override val addBtn = "Додати"
    override val fieldUrgentAdoption = "Потребує термінового прилаштування"
    override val fieldUrgentReason = "Причина терміновості / коментар"
    override val sectionBasicInfo = "Основні дані та статус"
    override val sectionLocation = "Місцезнаходження на мапі"
    override val sectionHealthAndMedical = "Здоров'я, щеплення та медкарта"
    override val sectionMedia = "Фото (до 3) та відео"
    override val medicalCardTitle = "Ветеринарна медкарта (PDF / Скан)"
    override val medicalCardSubtitle = "Лише ветеринарні документи (не фото тварини). Завантажте PDF або скан медкарти — ШІ автоматично заповнить поля."
    override val uploadMedicalCard = "Завантажити медкарту"
    override val removeMedicalDoc = "Видалити меддокумент"
    override val parseWithAi = "Розпізнати через ШІ"
    override val parsingMedicalCard = "Аналіз медкарти..."
    override val aiParsedSuccess = "Медкарту розпізнано! Перевірте заповнені поля нижче."
    override val aiParseErrorPrefix = "Помилка розпізнавання: "
    override val photosTitle = "Фотографії"
    override val photosRecommendedHint = "Максимум 3 фото тварини (торкніться для збільшення)"
    override val addPhotos = "Додати фото"
    override val videosTitle = "Відеокліп"
    override val addVideo = "Обрати відео"
    override val videoLinkLabel = "Посилання на відео (Google Drive / YouTube)"
    override val watchVideo = "Дивитись відео"
    override val openVideoLink = "Відкрити посилання"
    override val videoLocalMissing = "Відеофайл збережено на пристрої автора. Відкрийте посилання, якщо воно додане."
    override val exportReport = "Експорт звіту"
    override val exportCsv = "Експорт CSV (Excel / Таблиці)"
    override val exportPdf = "Експорт PDF-звіту"
    override val exportSuccess = "Звіт готовий до поширення"
    override val exportError = "Помилка експорту: "
    override val adminDashboardTitle = "Адмін та аналітика"
    override val analyticsOverview = "Аналітика порятунку"
    override val totalAnimals = "Усього на обліку"
    override val urgentNeeds = "Термінові"
    override val vaccinatedRate = "Вакциновані"
    override val activeTeam = "Команда"
    override val statusDistribution = "Розподіл за статусами"
    override val speciesBreakdown = "Собаки та коти"
    override val teamManagement = "Рівні доступу користувачів"
    override val activityLogTitle = "Журнал активності команди"
    override val noActivityYet = "Подій ще не зафіксовано."
    override val viewerReadOnlyNotice = "Рівень «Спостерігач»: лише перегляд. Зверніться до адміністратора для ролі Волонтера."
    override val placedLockNotice = "Записи зі статусом «Прилаштовано» зафіксовані. Редагувати їх може лише Адміністратор."
    override val alertsCenterTitle = "Сповіщення та профіль"
    override val markAllRead = "Позначити прочитаними"
    override val noAlertsYet = "Сповіщення про нових тварин та термінові потреби з'являтимуться тут у реальному часі."
    override val profileAndSettings = "Обліковий запис і налаштування"
    override val languageSetting = "Мова застосунку"
    override val notificationsSetting = "Сповіщення про нові записи"
    override val notificationsEnabled = "Сповіщення активні"
    override val enableNotifications = "Увімкнути сповіщення"
    override val signOut = "Вийти"
    override val syncStatusCardTitle = "Хмарна та офлайн-синхронізація"
    override val createdByLabel = "Додав(ла)"
    override val updatedByLabel = "Оновив(ла)"
    override val tagPrefix = "Бірка №"
    override val photosCountSuffix = "фото"
    override val videosCountSuffix = "відео"
    override val nameRequiredError = "Будь ласка, вкажіть ім'я або кличку тварини."
    override val savedOfflineMessage = "Збережено офлайн — буде синхронізовано після відновлення зв'язку."
    override val savedSyncedMessage = "Збережено та синхронізовано у хмарі."
    override val saveFailedPrefix = "Не вдалося зберегти зміни: "
    override val savePermissionDeniedError = "Немає дозволу для збереження цих змін. Поверніться назад, щоб зберегти попередні дані."
    override val backKeepPreviousData = "Назад (повернути попередні дані)"
    override val retry = "Повторити"
    override val loadingData = "Завантаження реєстру..."
    override val shareTemplateHeader = "ТЕРМІНОВЕ ПРИЛАШТУВАННЯ"
    override val shareTemplateLocation = "Локація"
    override val shareTemplateHealth = "Стан здоров'я"
    override val shareTemplateTag = "Бірка №"
    override val shareTemplateStatus = "Статус"
    override val shareTemplateFooter = "Поширено через PawGuard"
    override val accessLevelLabel = "Рівень доступу"
    override val adminOnlyHint = "Керування ролями та повний журнал доступні лише Адміністраторам."
    override val yourActivityTitle = "Ваша остання активність"
    override val locationUnavailable = "Не вдалося визначити GPS-локацію. Поставте мітку на мапі вручну."
    override val invalidVideoUrlError = "Посилання на відео має починатися з http:// або https://"
    override val noAppToOpenError = "На пристрої немає застосунку для відкриття цього посилання чи файлу."
    override val shareTemplateNote = "Примітка"
    override val shareTemplateMap = "Мапа"
    override val notifNewAnimalPrefix = "Новий запис"
    override val notifUrgentPrefix = "Термінове прилаштування"
    override val actionAnimalCreated = "Додано тварину"
    override val actionAnimalUpdated = "Оновлено профіль"
    override val actionStatusChanged = "Змінено статус"
    override val actionAnimalDeleted = "Видалено запис"
    override val actionMedicalParsed = "Розпізнано медкарту"
    override val actionMediaAdded = "Додано медіа"
    override val actionRoleUpdated = "Оновлено роль"
    override val actionReportExported = "Експортовано звіт"
    override val photoLimitReached = "Дозволено максимум 3 фото тварини. Видаліть одне фото, щоб додати нове."
    override val viewFullSize = "Відкрити повний розмір"
    override val openOriginalPdf = "Відкрити оригінал PDF"
    override val shareImage = "Поширити"
    override val resetZoom = "Скинути масштаб"
    override val viewerZoomHint = "Зводьте пальці або двічі торкніться для зуму • Гортайте сторінки"
    override val pagesCountSuffix = "стор."
    override val pageLabel = "Сторінка"
    override val voiceModeTitle = "Голосовий ввід (УКР / EN)"
    override val voiceModeSubtitle = "Продиктуйте опис, напр. «собака, 5 років, самець, кровотеча та кульгає» — ШІ заповнить форму для перевірки."
    override val voiceModeButton = "Голосовий режим"
    override val voiceListening = "Слухаю... натисніть Стоп, коли завершите"
    override val voiceTapToSpeak = "Натисніть мікрофон, щоб диктувати"
    override val voiceTapToStop = "Натисніть, щоб зупинити"
    override val voiceTranscriptLabel = "Розпізнаний текст (можна редагувати)"
    override val voiceTranscriptPlaceholder = "напр. Собака, самець, 5 років, рвана рана з кровотечею та кульгає на лапу..."
    override val voiceFillFormButton = "Заповнити форму через ШІ"
    override val voiceParsing = "Обробка опису..."
    override val voiceParsedSuccess = "Дані з голосу заповнено! Перевірте поля нижче та натисніть «Зберегти»."
    override val voiceParseErrorPrefix = "Помилка голосового ШІ: "
    override val voicePermissionDenied = "Доступ до мікрофона відхилено. Ви все одно можете ввести опис нижче вручну."
    override val voiceNotAvailable = "Розпізнавання голосу недоступне на цьому пристрої. Введіть опис нижче та натисніть «Заповнити форму через ШІ»."
    override val voiceNoSpeechDetected = "Мовлення не розпізнано. Спробуйте говорити ближче до мікрофона або введіть текст нижче."
    override val voiceClearTranscript = "Очистити"
    override val voiceLanguageLabel = "Мова диктування"
    override val voiceEmptyTranscriptError = "Спочатку продиктуйте або введіть опис тварини."
    override val voiceNetworkError = "Помилка з'єднання сервісу розпізнавання мовлення. Перевірте інтернет або введіть текст нижче."
    override val voiceAudioError = "Не вдалося отримати звук із мікрофона. Закрийте інші програми запису або введіть текст нижче."
    override val voiceServiceBusy = "Диктування призупинено. Натисніть мікрофон, щоб продовжити."
    override val deepLinkAnimalNotFound = "Запис тварини не знайдено або його видалено."
    override val mapSearchPlaceholder = "Пошук на мапі: ім'я, #тег, вулиця..."
    override val searchScopeAll = "Усе"
    override val searchScopeTag = "Тег"
    override val searchScopeName = "Ім'я"
    override val searchScopeLocation = "Локація"
    override val fieldCustomTags = "Теги"
    override val customTagPlaceholder = "Додати тег (напр. поранено, дружній)"
    override val tagSuggestionsLabel = "Швидкі теги:"
    override val tagDuplicateError = "Цей тег уже додано."
    override val tagLimitError = "Максимум 15 тегів на тварину."
    override val presetTags = listOf("стерилізовано", "вакциновано", "поранено", "дружній", "потрібна-перетримка", "цуценя/кошеня")
    override val noSearchResultsTitle = "Тварин за запитом не знайдено"
    override val noSearchResultsSubtitle = "Спробуйте інше ім'я, #тег, вулицю або скиньте активні фільтри."
    override val clearFilters = "Скинути фільтри"
    override val mapNoMatchesLabel = "Немає тварин за фільтрами"
    override val recordHistoryTitle = "Історія запису"
    override val historyCreated = "Створено"
    override val historyLatestUpdate = "Останнє оновлення"
    override val historyPreviousUpdate = "Попереднє оновлення"
    override val historyShowAllPrefix = "Показати всі"
    override val historyUpdatesSuffix = "попередніх оновлень"
    override val historyShowLess = "Згорнути"
    override val cardDateUpdatedPrefix = "Оновлено"
    override val cardDateAddedPrefix = "Додано"
    override val historyDatePending = "Синхронізація дати..."
    override val aiServiceBusyTitle = "ШІ-сервіс тимчасово перевантажений"
    override val aiServiceBusyMessage = "Зараз багато запитів — зачекайте кілька секунд і натисніть «Повторити» або заповніть поля вручну."
    override val aiTimeoutMessage = "ШІ відповідав занадто довго. Перевірте інтернет-з'єднання та спробуйте ще раз."
    override val aiNetworkErrorMessage = "Не вдалося зв'язатися з ШІ-сервісом. Перевірте підключення до інтернету та спробуйте ще раз."
    override val accountStatusPending = "Очікує схвалення"
    override val accountStatusApproved = "Схвалено"
    override val accountStatusBlocked = "Заблоковано"
    override val accountStatusLabel = "Статус акаунта"
    override val pendingApprovalTitle = "Акаунт очікує схвалення адміністратора"
    override val pendingApprovalSubtitle = "Ви вже можете додавати нові записи про безпритульних тварин. Повний доступ до каталогу та мапи відкриється після схвалення адміністратором."
    override val pendingEmptyListTitle = "Каталог відкриється після схвалення"
    override val pendingEmptyListSubtitle = "Ваші заявки надійно передаються адміністраторам на перевірку, а існуючий реєстр тварин залишається прихованим до схвалення акаунта."
    override val pendingEmptyMapSubtitle = "Торкніться мапи або натисніть +, щоб додати нову тварину. Існуючі мітки з'являться після схвалення акаунта адміністратором."
    override val pendingSubmitPetCta = "Додати звіт про тварину"
    override val pendingDropSavedMessage = "Запис надіслано на перевірку! Повний каталог відкриється після схвалення адміністратором."
    override val blockedAccountTitle = "Доступ до акаунта обмежено"
    override val blockedAccountSubtitle = "Ваш акаунт PawGuard заблоковано адміністратором. Перегляд і додавання записів недоступні."
    override val blockedReasonLabel = "Причина від адміністратора"
    override val blockedContactAdminHint = "Якщо ви вважаєте, що це помилка, зверніться до координатора волонтерів."
    override val unverifiedSubmissionBadge = "Неперевірена заявка"
    override val unverifiedOnlyFilter = "Неперевірені"
    override val topBarLogoutLabel = "Вийти"
    override val userDirectoryTitle = "Користувачі та схвалення"
    override val searchUsersPlaceholder = "Пошук за ім'ям або email..."
    override val filterAllUsers = "Усі"
    override val filterPendingUsers = "Очікують"
    override val filterApprovedUsers = "Схвалені"
    override val filterBlockedUsers = "Заблоковані"
    override val approveAction = "Схвалити"
    override val blockAction = "Заблокувати"
    override val unblockAction = "Розблокувати"
    override val protectedAdminBadge = "Захищений адмін"
    override val currentYouBadge = "Ви"
    override val blockUserDialogTitle = "Заблокувати акаунт волонтера?"
    override val blockUserDialogBody = "Користувач негайно втратить доступ до реєстру та побачить екран блокування."
    override val blockReasonPlaceholder = "Необов'язкова причина (напр. спам-записи)"
    override val statusUpdatedByPrefix = "Змінено"
    override val noUsersMatchFilter = "Користувачів за цим фільтром не знайдено."
    override val selfLockoutBlockedMessage = "Неможливо змінити або заблокувати власний акаунт."
    override val protectedAdminLockedMessage = "Акаунти основних адміністраторів захищені назавжди."
    override val approveBeforePromoteMessage = "Спочатку схваліть користувача, перш ніж призначити Адміном."
    override val blockVolunteersOnlyMessage = "Блокувати можна лише волонтерів. Спочатку зніміть роль адміна."
    override val actionUserApproved = "Користувача схвалено"
    override val actionUserBlocked = "Користувача заблоковано"
    override val actionUserUnblocked = "Користувача розблоковано"
    override val authDividerOrEmail = "або через email і пароль"
    override val authTabSignIn = "Вхід"
    override val authTabSignUp = "Реєстрація"
    override val authFieldFullName = "Повне ім'я"
    override val authFieldEmail = "Електронна пошта"
    override val authFieldPassword = "Пароль"
    override val authFieldConfirmPassword = "Підтвердіть пароль"
    override val authSignInEmailButton = "Увійти через Email"
    override val authSignUpEmailButton = "Створити акаунт"
    override val authForgotPassword = "Забули пароль?"
    override val authResetPasswordSent = "Посилання для скидання пароля надіслано на пошту."
    override val authPasswordMismatchError = "Паролі не збігаються."
    override val authEmailPendingHint = "Нові акаунти волонтерів починають зі статусом «Очікує схвалення» до підтвердження адміном."
    override val authShowPassword = "Показати пароль"
    override val authHidePassword = "Сховати пароль"
    override val fieldSterilization = "Статус стерилізації"
    override val sterilizationAll = "Усі"
    override val sterilizationSterilized = "Стерилізована"
    override val sterilizationNotSterilized = "Не стерилізована"
    override val sterilizationUnknown = "Невідомо"
    override val volunteerFilterLabel = "Волонтер"
    override val volunteerSearchPlaceholder = "Пошук за ім'ям або email волонтера..."
    override val allVolunteersOption = "Усі волонтери"
    override val noVolunteersFound = "Волонтерів не знайдено"
    override val myPetsToggle = "Мої тварини"
    override val sortLabel = "Сортування"
    override val sortNewest = "Спочатку новіші"
    override val sortOldest = "Спочатку старіші"
    override val sortVolunteerAsc = "Волонтер А–Я"
    override val sortVolunteerDesc = "Волонтер Я–А"
    override val showingResultsPrefix = "Показано"
    override val showingResultsOf = "з"
    override val mapSortedResultsLabel = "Відсортовані результати"
    override val mapEmptyFilterHint = "Немає тварин за активними фільтрами"
    override val resetFiltersAction = "Скинути фільтри"
    override val reportedByLabel = "Додав(ла)"
    override val aboutAppTitle = "Про PawGuard"
    override val aboutAppDescription = "PawGuard допомагає волонтерам позначати безпритульних собак і котів на мапі, розпізнавати ветеринарні медкарти за допомогою ШІ, вести облік стерилізації та координувати термінове прилаштування в реальному часі."
    override val aboutVersionLabel = "Версія"
    override val aboutAuthorLabel = "Автор"
    override val aboutAuthorName = "Микола Панько"
    override val aboutLinkedInCta = "Профіль LinkedIn"
    override val aboutCloseAction = "Закрити"
    override val aboutIconTooltip = "Про PawGuard"
    override val ageYearShort = "р"
    override val welcomeVerificationTitle = "Перевірте пошту для активації доступу"
    override val welcomeVerificationBodyVerified =
        "Дякуємо за реєстрацію в PawGuard! На адресу {email} буде надіслано лист із кількома запитаннями для підтвердження вашого облікового запису. Оскільки платформа містить точні геолокації безпритульних тварин, ми надаємо доступ до мапи лише після попередньої перевірки кожного учасника задля безпеки тварин."
    override val welcomeVerificationBodyUnverified =
        "Дякуємо за реєстрацію в PawGuard! Спочатку підтвердіть вашу пошту {email} за посиланням у листі, після чого ми автоматично надішлемо вам кілька запитань для схвалення акаунту. Доступ до мапи відкривається лише після попередньої перевірки кожного учасника задля безпеки тварин."
    override val welcomeVerificationHelperHint =
        "Перевірте також папку «Спам» або «Промоакції». Відповісти на лист можна напряму адміністратору:"
    override val welcomeVerificationDismissCta = "Зрозуміло"
    override val welcomeVerificationStatusSending = "Надсилаємо лист для підтвердження..."
    override val welcomeVerificationStatusSent = "Лист надіслано"
    override val welcomeVerificationStatusConfirmFirst = "Спочатку підтвердіть пошту за посиланням"
    override val welcomeVerificationStatusFallback =
        "Якщо лист не надійде, напишіть напряму адміністратору нижче"
    override val filterAll = "Усі"
    override val filterMyTeam = "Моя команда"
    override val searchThisArea = "Шукати в цій зоні"
    override val mapLimitHint = "Показано не всі точки — наблизьте карту"
    override val teamLabel = "Команда"
    override val teamNone = "Без команди"
    override val teamOnlyToggle = "Тільки для команди"
    override val teamOnlyHintOff = "Видима всім на карті"
    override val teamOnlyHintOn = "Лише для учасників «{team}»"
    override val teamOnlyConfirmPublic = "Картка стане видимою всім користувачам. Зробити публічною?"
    override val makePublicAction = "Зробити публічною"
    override val privateBadgeLabel = "Тільки для команди"
    override val privateBadgeTooltip = "Лише для учасників команди"
    override val privateShareToast = "Посилання відкриється лише учасникам команди"
    override val copyLinkAction = "Скопіювати посилання"
    override val privateAccessDenied = "Ця картка доступна лише учасникам команди"
    override val cardNotFound = "Картку не знайдено"
    override val cardLoadOffline = "Немає з’єднання. Спробуйте ще раз"
    override val backToMapAction = "Повернутися до карти"
    override val cardArchivedBanner = "Цю картку перенесено в архів як дублікат"
    override val claimTeamBtn = "Взяти під опіку"
    override val claimTeamTooltip = "Закріпить картку за вашою командою, щоб інші бачили, що ви вже займаєтесь"
    override val chooseTeamTitle = "Оберіть команду"
    override val releaseTeamAction = "Зняти опіку"
    override val markDuplicateAction = "Позначити як дублікат"
    override val markDuplicateConfirm = "Сховати цю картку з карти як повторний запис?"
    override val moreActionsLabel = "Більше дій"
    override val undoAction = "Скасувати"
    override val myTeamEmpty = "Тут з’являться тварини під опікою вашої команди"
    override val detailsSectionTitle = "Деталі"
    override val adminTeamsTitle = "Команди"
    override val adminCreateTeamAction = "Створити команду"
    override val adminTeamIdLabel = "ID команди (a-z, 0-9, _)"
    override val adminTeamNameLabel = "Назва команди"
    override val adminTeamIdHelper = "2–40 латинських літер, цифр або _ (заповнюється з назви)"
    override val adminTeamIdInvalidError = "ID команди має містити 2–40 латинських літер, цифр або _ (напр. kyiv_north)."
    override val adminTeamNameInvalidError = "Назва команди має містити від 2 до 80 символів."
    override val adminTeamAlreadyExistsError = "Команда з таким ID вже існує."
    override val adminRenameAction = "Перейменувати"
    override val adminEditTeamsAction = "Редагувати команди"
    override val adminTeamsHelper = "Зняття галочки закриє доступ до приватних карток команди. Старі записи залишаться."
    override val adminTeamDeactivateAction = "Деактивувати"
    override val adminTeamReactivateAction = "Активувати"
    override val adminTeamInactiveBadge = "Неактивна"
    override val adminTeamsLimitWarning = "Досягнуто ліміт v1 у 50 команд. Нові записи не завантажаться в довідник."
    override val adminArchivedFilter = "Показати архівні"
    override val adminRestoreAction = "Відновити"
    override val adminArchivedEmpty = "Архівних карток не знайдено"
    override val adminEmailLookupPlaceholder = "Пошук користувача за точним email..."
    override val adminFindUserAction = "Знайти"
    override val adminShowAllUsersAction = "Скинути"
    override val adminSelfDemoteBlocked = "Не можна зняти роль адміністратора з власного акаунта."
}

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.EN -> EnStrings
    AppLanguage.UK -> UkStrings
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { EnStrings }
