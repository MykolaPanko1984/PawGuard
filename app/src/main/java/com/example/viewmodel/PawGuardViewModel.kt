package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuthIdentityProvider
import com.example.data.ConnectivitySource
import com.example.data.DeepLinkParser
import com.example.data.DefaultReportExportContract
import com.example.data.DirectAnimalLookupResult
import com.example.data.FirebaseAuthIdentityProvider
import com.example.data.LanguagePreferencesContract
import com.example.data.MediaProcessor
import com.example.data.MedicalCardAiContract
import com.example.data.NotificationHelper
import com.example.data.HttpWelcomeEmailGateway
import com.example.data.PawGuardRepositoryContract
import com.example.data.ReportExportContract
import com.example.data.TeamBadgeInfo
import com.example.data.WelcomeEmailDispatchStatus
import com.example.data.WelcomeEmailGateway
import com.example.data.WelcomeVerificationModalState
import com.example.firebase.isQuotaExceededError
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.localization.stringsFor
import java.util.Locale
import com.example.model.AccountAccessState
import com.example.model.ActivityAction
import com.example.model.ActivityLog
import com.example.model.AnimalMedia
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSortOption
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.InAppNotification
import com.example.model.MAX_PET_PHOTOS
import com.example.model.MAX_TEAMS_LIMIT
import com.example.model.MediaType
import com.example.model.ParsedMedicalCard
import com.example.model.ParsedVoiceIntake
import com.example.model.PendingMediaDraft
import com.example.model.SterilizationStatus
import com.example.model.SyncBadgeState
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.model.VolunteerOption
import com.example.model.WriteOutcome
import com.example.model.formatVolunteerDisplay
import com.example.model.isBootstrappedAdminEmail
import com.example.model.isPermanentAdminEmail
import com.example.model.isValidTeamId
import com.example.model.normalizeTeamIdForSubmit
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class PawGuardTab { MAP, ANIMALS, ADMIN, ALERTS }

enum class CatalogMode { ALL, MY_TEAM }

data class UndoArchiveBanner(
    val animalId: String,
    val animalName: String,
    val message: String
)

sealed interface PawGuardSubScreen {
    data object None : PawGuardSubScreen
    data class Detail(val animalId: String) : PawGuardSubScreen
    data class Editor(val animalId: String?, val lat: Double, val lon: Double) : PawGuardSubScreen
}

enum class SearchScope {
    ALL,
    TAG,
    NAME,
    LOCATION;

    fun label(s: AppStrings): String = when (this) {
        ALL -> s.searchScopeAll
        TAG -> s.searchScopeTag
        NAME -> s.searchScopeName
        LOCATION -> s.searchScopeLocation
    }
}

data class AnimalFilters(
    val status: AnimalStatus? = null,
    val species: AnimalSpecies? = null,
    val sex: AnimalSex? = null,
    val urgentOnly: Boolean = false,
    val unverifiedOnly: Boolean = false,
    val searchQuery: String = "",
    val searchScope: SearchScope = SearchScope.ALL,
    val selectedTag: String? = null,
    val selectedVolunteerUid: String? = null,
    val volunteerQuery: String = "",
    val myPetsOnly: Boolean = false,
    val sterilizationStatus: SterilizationStatus? = null,
    val sortBy: AnimalSortOption = AnimalSortOption.NEWEST
) {
    fun hasActiveFilters(): Boolean =
        activeFilterCount() > 0 || sortBy != AnimalSortOption.NEWEST

    fun activeFilterCount(): Int {
        var count = 0
        if (status != null) count++
        if (species != null) count++
        if (sex != null) count++
        if (urgentOnly) count++
        if (unverifiedOnly) count++
        if (searchQuery.isNotBlank()) count++
        if (!selectedTag.isNullOrBlank()) count++
        if (!selectedVolunteerUid.isNullOrBlank()) count++
        if (volunteerQuery.isNotBlank()) count++
        if (myPetsOnly) count++
        if (sterilizationStatus != null) count++
        return count
    }
}

sealed interface AiParseState {
    data object Idle : AiParseState
    data object Parsing : AiParseState
    data class Success(val result: ParsedMedicalCard) : AiParseState
    data class Error(val message: String) : AiParseState
}

sealed interface VoiceParseState {
    data object Idle : VoiceParseState
    data object Parsing : VoiceParseState
    data class Success(val result: ParsedVoiceIntake) : VoiceParseState
    data class Error(val message: String) : VoiceParseState
}

@OptIn(ExperimentalCoroutinesApi::class)
class PawGuardViewModel(
    private val repository: PawGuardRepositoryContract,
    private val aiService: MedicalCardAiContract,
    private val connectivityMonitor: ConnectivitySource,
    private val languagePreferences: LanguagePreferencesContract,
    private val currentUserId: String,
    private val appContext: Context,
    private val authIdentityProvider: AuthIdentityProvider = FirebaseAuthIdentityProvider(),
    private val reportExporter: ReportExportContract = DefaultReportExportContract,
    private val welcomeEmailGateway: WelcomeEmailGateway = HttpWelcomeEmailGateway(appContext)
) : ViewModel() {

    // Navigation & editor draft state survive configuration changes / screen rotation
    private val _currentTab = MutableStateFlow(PawGuardTab.MAP)
    val currentTab: StateFlow<PawGuardTab> = _currentTab.asStateFlow()

    private val _subScreen = MutableStateFlow<PawGuardSubScreen>(PawGuardSubScreen.None)
    val subScreen: StateFlow<PawGuardSubScreen> = _subScreen.asStateFlow()

    private val _lastPinLat = MutableStateFlow(50.4501)
    val lastPinLat: StateFlow<Double> = _lastPinLat.asStateFlow()

    private val _lastPinLon = MutableStateFlow(30.5234)
    val lastPinLon: StateFlow<Double> = _lastPinLon.asStateFlow()

    private var hasExplicitMapCenter = false

    private val _editorMediaDrafts = MutableStateFlow<List<PendingMediaDraft>>(emptyList())
    val editorMediaDrafts: StateFlow<List<PendingMediaDraft>> = _editorMediaDrafts.asStateFlow()

    private val _pendingDeepLinkAnimalId = MutableStateFlow<String?>(null)
    internal val pendingDeepLinkAnimalId: StateFlow<String?> = _pendingDeepLinkAnimalId.asStateFlow()

    private val _retryTrigger = MutableStateFlow(0)

    private val _filters = MutableStateFlow(AnimalFilters())
    val filters: StateFlow<AnimalFilters> = _filters.asStateFlow()

    private val _selectedAnimalId = MutableStateFlow<String?>(null)
    val selectedAnimalId: StateFlow<String?> = _selectedAnimalId.asStateFlow()

    private val _aiParseState = MutableStateFlow<AiParseState>(AiParseState.Idle)
    val aiParseState: StateFlow<AiParseState> = _aiParseState.asStateFlow()

    private val _voiceParseState = MutableStateFlow<VoiceParseState>(VoiceParseState.Idle)
    val voiceParseState: StateFlow<VoiceParseState> = _voiceParseState.asStateFlow()

    private val _welcomeModalState = MutableStateFlow(WelcomeVerificationModalState())
    val welcomeModalState: StateFlow<WelcomeVerificationModalState> = _welcomeModalState.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _editorSaveError = MutableStateFlow<String?>(null)
    val editorSaveError: StateFlow<String?> = _editorSaveError.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _notifications = MutableStateFlow<List<InAppNotification>>(emptyList())
    val notifications: StateFlow<List<InAppNotification>> = _notifications.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val isOnline: StateFlow<Boolean> = connectivityMonitor.isOnline

    val language: StateFlow<AppLanguage> = languagePreferences.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AppLanguage.EN)

    @Volatile
    private var userProfileObserverFailed = false

    val userProfile: StateFlow<UserProfile?> = _retryTrigger
        .flatMapLatest {
            userProfileObserverFailed = false
            repository.observeUserProfile(currentUserId)
                .onEach { userProfileObserverFailed = false }
                .retryWhen { error, attempt ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) return@retryWhen false
                    val stillSameSession = authIdentityProvider.currentUser()?.uid == currentUserId
                    val shouldRetry = stillSameSession && attempt < 4
                    if (shouldRetry) {
                        Log.w(
                            TAG,
                            "Transient error observing user profile (attempt ${attempt + 1}), retrying",
                            firestoreError ?: error
                        )
                        delay(400L * (attempt + 1))
                    }
                    shouldRetry
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    userProfileObserverFailed = true
                    Log.w(TAG, "Error observing user profile", firestoreError ?: error)
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    // Least-privilege default: VIEWER until profile loads (unless verified bootstrapped admin)
    val currentUserRole: StateFlow<UserRole> = userProfile
        .map { profile ->
            val authUser = authIdentityProvider.currentUser()
            resolveSafeUserRole(
                profile = profile,
                authEmail = authUser?.email,
                isEmailVerified = authUser?.isEmailVerified == true
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            run {
                val authUser = authIdentityProvider.currentUser()
                resolveSafeUserRole(
                    profile = null,
                    authEmail = authUser?.email,
                    isEmailVerified = authUser?.isEmailVerified == true
                )
            }
        )

    val accountStatus: StateFlow<AccountAccessState> = userProfile
        .map { profile ->
            val authUser = authIdentityProvider.currentUser()
            resolveAccountAccessState(
                profile = profile,
                authEmail = authUser?.email,
                isEmailVerified = authUser?.isEmailVerified == true
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            run {
                val authUser = authIdentityProvider.currentUser()
                resolveAccountAccessState(
                    profile = null,
                    authEmail = authUser?.email,
                    isEmailVerified = authUser?.isEmailVerified == true
                )
            }
        )

    val isActiveAdmin: StateFlow<Boolean> = combine(
        currentUserRole,
        accountStatus
    ) { role, status ->
        role == UserRole.ADMIN && status == AccountAccessState.APPROVED
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        currentUserRole.value == UserRole.ADMIN && accountStatus.value == AccountAccessState.APPROVED
    )

    private fun hasActiveAdminAccess(): Boolean =
        currentUserRole.value == UserRole.ADMIN && accountStatus.value == AccountAccessState.APPROVED

    private val _hasPendingWrites = MutableStateFlow(false)
    private val _isFromCache = MutableStateFlow(false)
    private val _quotaExceeded = MutableStateFlow(false)
    val quotaExceeded: StateFlow<Boolean> = _quotaExceeded.asStateFlow()
    private val _activityLogsRequested = MutableStateFlow(false)
    private var lastKnownAnimals: List<AnimalRecord> = emptyList()
    private val knownAnimalIds = mutableSetOf<String>()
    private var initialSnapshotLoaded = false
    private val _initialSnapshotLoaded = MutableStateFlow(false)

    val syncBadgeState: StateFlow<SyncBadgeState> = combine(
        isOnline,
        _hasPendingWrites,
        _isFromCache,
        _initialSnapshotLoaded,
        accountStatus
    ) { online, pending, fromCache, snapshotLoaded, status ->
        when {
            status != AccountAccessState.APPROVED -> SyncBadgeState.SYNCING_PENDING
            !snapshotLoaded -> SyncBadgeState.SYNCING_PENDING
            !online -> SyncBadgeState.OFFLINE_QUEUED
            pending -> SyncBadgeState.SYNCING_PENDING
            fromCache -> SyncBadgeState.SYNCING_PENDING
            else -> SyncBadgeState.ONLINE_SYNCED
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), SyncBadgeState.SYNCING_PENDING)

    // Blind-drop & lockout enforcement: only subscribe to /animals when accountStatus == APPROVED.
    // SharingStarted.Lazily prevents detaching & re-reading the entire registry on every brief app switch.
    val animalsState: StateFlow<UiState<List<AnimalRecord>>> = combine(
        _retryTrigger,
        accountStatus,
        isActiveAdmin
    ) { _, status, activeAdmin -> status to activeAdmin }
        .flatMapLatest { (status, activeAdmin) ->
            when (status) {
                AccountAccessState.LOADING -> {
                    _hasPendingWrites.value = false
                    _isFromCache.value = false
                    _initialSnapshotLoaded.value = false
                    flowOf(UiState.Loading)
                }
                AccountAccessState.PENDING, AccountAccessState.BLOCKED -> {
                    _hasPendingWrites.value = false
                    _isFromCache.value = false
                    _initialSnapshotLoaded.value = false
                    _quotaExceeded.value = false
                    flowOf(UiState.Success(emptyList()))
                }
                AccountAccessState.APPROVED -> repository.observeAnimals(includePrivate = activeAdmin)
                    .map<com.example.data.AnimalsSnapshotResult, UiState<List<AnimalRecord>>> { snap ->
                        _hasPendingWrites.value = snap.hasPendingWrites
                        _isFromCache.value = snap.isFromCache
                        _initialSnapshotLoaded.value = true
                        _quotaExceeded.value = snap.quotaExceeded
                        val resolvedAnimals = if (snap.quotaExceeded && snap.animals.isEmpty() && lastKnownAnimals.isNotEmpty()) {
                            lastKnownAnimals
                        } else {
                            if (snap.animals.isNotEmpty()) {
                                lastKnownAnimals = snap.animals
                            }
                            snap.animals
                        }
                        detectNewEntriesForNotifications(resolvedAnimals)
                        resolvePendingDeepLink(resolvedAnimals)
                        UiState.Success(resolvedAnimals)
                    }
                    .retryWhen { error, attempt ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) return@retryWhen false
                        val isPermissionDenied =
                            firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                                (error.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true)
                        val stillSameSession = authIdentityProvider.currentUser()?.uid == currentUserId
                        val shouldRetry = isPermissionDenied && stillSameSession && attempt < 3
                        if (shouldRetry) {
                            Log.w(
                                TAG,
                                "Transient PERMISSION_DENIED observing animals (attempt ${attempt + 1}), retrying",
                                firestoreError ?: error
                            )
                            delay(500L * (attempt + 1))
                        }
                        shouldRetry
                    }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing animals", root)
                        if (isQuotaExceededError(root)) {
                            _quotaExceeded.value = true
                            _isFromCache.value = true
                            emit(UiState.Success(lastKnownAnimals))
                        } else {
                            emit(UiState.Error(root.message ?: "Failed to load animal registry"))
                        }
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, UiState.Loading)

    val teamUsers: StateFlow<List<UserProfile>> = isActiveAdmin
        .flatMapLatest { activeAdmin ->
            if (activeAdmin) {
                repository.observeAllUsersForAdmin().catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing team users", firestoreError ?: error)
                    emit(emptyList())
                }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Strictly RBAC-gated: pending/blocked/loading accounts never query /users
    private val approvedDirectoryUsers: StateFlow<List<UserProfile>> = combine(
        accountStatus,
        isActiveAdmin
    ) { status, activeAdmin -> status to activeAdmin }
        .flatMapLatest { (status, activeAdmin) ->
            when {
                status != AccountAccessState.APPROVED -> flowOf(emptyList())
                activeAdmin -> teamUsers
                else -> repository.observeApprovedDirectoryUsers().catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing approved volunteer directory", firestoreError ?: error)
                    emit(emptyList())
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Strictly RBAC-gated: pending/blocked/loading accounts never receive volunteer identities
    val availableVolunteers: StateFlow<List<VolunteerOption>> = combine(
        animalsState,
        accountStatus,
        userProfile,
        approvedDirectoryUsers
    ) { state, status, profile, directoryUsers ->
        if (status != AccountAccessState.APPROVED) {
            emptyList()
        } else {
            val all = (state as? UiState.Success)?.data ?: emptyList()
            extractVolunteerOptions(all, profile, directoryUsers)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    // PawGuard v1 teams, catalog mode, explicit area search, fresh direct lookup & admin states
    private val _teamsMap = MutableStateFlow<Map<String, TeamBadgeInfo>>(emptyMap())
    val teamsMap: StateFlow<Map<String, TeamBadgeInfo>> = _teamsMap.asStateFlow()

    val teamsList: StateFlow<List<TeamBadgeInfo>> = _teamsMap
        .map { map -> map.values.sortedBy { it.name.lowercase(Locale.ROOT) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val activeTeams: StateFlow<List<TeamBadgeInfo>> = teamsList
        .map { list -> list.filter { it.isActive } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val userTeamIds: StateFlow<List<String>> = userProfile
        .map { profile -> profile?.teamIds.orEmpty().filter { isValidTeamId(it) }.distinct() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val userActiveTeams: StateFlow<List<TeamBadgeInfo>> = combine(
        userTeamIds,
        teamsMap
    ) { ids, map ->
        ids.mapNotNull { id -> map[id]?.takeIf { it.isActive } }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _catalogMode = MutableStateFlow(CatalogMode.ALL)
    val catalogMode: StateFlow<CatalogMode> = _catalogMode.asStateFlow()

    private val _myTeamAnimals = MutableStateFlow<List<AnimalRecord>>(emptyList())
    val myTeamAnimals: StateFlow<List<AnimalRecord>> = _myTeamAnimals.asStateFlow()

    private val _myTeamLoading = MutableStateFlow(false)
    val myTeamLoading: StateFlow<Boolean> = _myTeamLoading.asStateFlow()

    private val _areaAnimals = MutableStateFlow<List<AnimalRecord>?>(null)
    val areaAnimals: StateFlow<List<AnimalRecord>?> = _areaAnimals.asStateFlow()

    private val _isAreaTruncated = MutableStateFlow(false)
    val isAreaTruncated: StateFlow<Boolean> = _isAreaTruncated.asStateFlow()

    private val _areaSearchLoading = MutableStateFlow(false)
    val areaSearchLoading: StateFlow<Boolean> = _areaSearchLoading.asStateFlow()

    private val _areaSearchCooldownUntilMs = MutableStateFlow(0L)
    val areaSearchCooldownUntilMs: StateFlow<Long> = _areaSearchCooldownUntilMs.asStateFlow()

    private val _directAnimalState = MutableStateFlow<DirectAnimalLookupResult?>(null)
    val directAnimalState: StateFlow<DirectAnimalLookupResult?> = _directAnimalState.asStateFlow()

    private val _directAnimalLoading = MutableStateFlow(false)
    val directAnimalLoading: StateFlow<Boolean> = _directAnimalLoading.asStateFlow()

    private val _archivedAnimalsForAdmin = MutableStateFlow<List<AnimalRecord>>(emptyList())
    val archivedAnimalsForAdmin: StateFlow<List<AnimalRecord>> = _archivedAnimalsForAdmin.asStateFlow()

    private val _archivedLoading = MutableStateFlow(false)
    val archivedLoading: StateFlow<Boolean> = _archivedLoading.asStateFlow()

    private val _showArchivedInAdmin = MutableStateFlow(false)
    val showArchivedInAdmin: StateFlow<Boolean> = _showArchivedInAdmin.asStateFlow()

    private val _adminEmailLookupResult = MutableStateFlow<UserProfile?>(null)
    val adminEmailLookupResult: StateFlow<UserProfile?> = _adminEmailLookupResult.asStateFlow()

    private val _adminEmailLookupPerformed = MutableStateFlow(false)
    val adminEmailLookupPerformed: StateFlow<Boolean> = _adminEmailLookupPerformed.asStateFlow()

    private val _undoArchiveBanner = MutableStateFlow<UndoArchiveBanner?>(null)
    val undoArchiveBanner: StateFlow<UndoArchiveBanner?> = _undoArchiveBanner.asStateFlow()

    val displayedBaseAnimals: StateFlow<List<AnimalRecord>> = combine(
        animalsState,
        catalogMode,
        myTeamAnimals,
        areaAnimals
    ) { state, mode, teamList, areaList ->
        when (mode) {
            CatalogMode.MY_TEAM -> teamList
            CatalogMode.ALL -> areaList ?: ((state as? UiState.Success)?.data ?: emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val filteredAnimals: StateFlow<List<AnimalRecord>> = combine(
        displayedBaseAnimals,
        filters,
        availableVolunteers
    ) { base, filter, volunteers ->
        val volunteerLookup = volunteers.associateBy { it.uid }
        filterAndSortAnimals(base, filter, currentUserId, volunteerLookup)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val availableTags: StateFlow<List<String>> = animalsState
        .map { state ->
            val all = (state as? UiState.Success)?.data ?: emptyList()
            collectPopularTags(all)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val selectedAnimalMedia: StateFlow<List<AnimalMedia>> = combine(
        _selectedAnimalId,
        accountStatus
    ) { id, status -> id to status }
        .flatMapLatest { (id, status) ->
            if (status != AccountAccessState.APPROVED || id.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                repository.observeAnimalMedia(id).catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing media for $id", firestoreError ?: error)
                    emit(emptyList())
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    // Lazy-loaded only after visiting Admin or Alerts tab to save daily Firestore read quota
    val activityLogs: StateFlow<List<ActivityLog>> = combine(
        currentUserRole,
        accountStatus,
        _activityLogsRequested
    ) { role, status, requested -> Triple(role, status, requested) }
        .flatMapLatest { (role, status, requested) ->
            if (!requested || status == AccountAccessState.BLOCKED || status == AccountAccessState.LOADING) {
                flowOf(emptyList())
            } else {
                repository.observeActivityLogs(
                    isAdmin = role == UserRole.ADMIN && status == AccountAccessState.APPROVED,
                    currentUid = currentUserId
                ).catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing activity logs", firestoreError ?: error)
                    emit(emptyList())
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        NotificationHelper.ensureChannel(appContext)
        viewModelScope.launch {
            val bootstrap = repository.ensureUserProfileWithMeta(language.value.code).getOrNull()
            if (bootstrap != null) {
                if (userProfileObserverFailed) {
                    _retryTrigger.value += 1
                }
                handlePostProfileBootstrap(
                    profile = bootstrap.profile,
                    isNewUser = bootstrap.isNewUser
                )
            }
        }
        viewModelScope.launch {
            accountStatus.collect { status ->
                if (status == AccountAccessState.BLOCKED) {
                    clearSessionState()
                } else if (status == AccountAccessState.APPROVED) {
                    refreshTeamsDirectory(forceRefresh = false)
                }
            }
        }
        viewModelScope.launch {
            combine(accountStatus, userTeamIds) { status, teams -> status to teams }
                .collect { (status, teams) ->
                    if (status == AccountAccessState.APPROVED) {
                        val cleared = repository.syncV1Session(currentUserId, teams)
                        if (teams.isEmpty()) {
                            _catalogMode.value = CatalogMode.ALL
                            _myTeamAnimals.value = emptyList()
                        } else {
                            val missingTeamMeta = teams.any { it !in _teamsMap.value }
                            if (cleared || _teamsMap.value.isEmpty() || missingTeamMeta) {
                                refreshTeamsDirectory(forceRefresh = true)
                            }
                            if (cleared && _catalogMode.value == CatalogMode.MY_TEAM) {
                                refreshMyTeamAnimals(forceRefresh = true)
                            }
                        }
                    }
                }
        }
        viewModelScope.launch {
            isActiveAdmin.collect { activeAdmin ->
                if (activeAdmin) {
                    runLegacyAnimalsMigrationIfNeeded()
                }
            }
        }
    }

    private var legacyMigrationCheckedThisSession = false

    private suspend fun runLegacyAnimalsMigrationIfNeeded() {
        if (legacyMigrationCheckedThisSession) return
        val prefs = appContext.getSharedPreferences(MIGRATION_PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_V1_LEGACY_ANIMALS_MIGRATED, false)) {
            legacyMigrationCheckedThisSession = true
            return
        }
        legacyMigrationCheckedThisSession = true
        repository.migrateLegacyV0AnimalsForAdmin()
            .onSuccess { report ->
                if (report.failedCount == 0 && (report.scannedCount > 0 || report.migratedCount > 0)) {
                    prefs.edit().putBoolean(KEY_V1_LEGACY_ANIMALS_MIGRATED, true).apply()
                }
                if (report.migratedCount > 0) {
                    _retryTrigger.value += 1
                }
            }
            .onFailure { err ->
                legacyMigrationCheckedThisSession = false
                Log.w(TAG, "Legacy v0 animals migration check failed", err)
            }
    }

    private suspend fun handlePostProfileBootstrap(
        profile: UserProfile,
        isNewUser: Boolean
    ) {
        if (!profile.status.equals(UserStatus.PENDING.wireValue, ignoreCase = true)) return
        val identity = authIdentityProvider.currentUser()
        val recipientEmail = profile.email.ifBlank { identity?.email.orEmpty() }
        val isEmailVerified = identity?.isEmailVerified == true
        val effectiveLanguage = profile.preferredLanguage.ifBlank { language.value.code }
        val canCallWebhook = welcomeEmailGateway.isConfigured()

        if (isNewUser) {
            if (isEmailVerified) {
                _welcomeModalState.value = WelcomeVerificationModalState(
                    visible = true,
                    recipientEmail = recipientEmail,
                    requiresEmailConfirmation = false,
                    dispatchStatus = if (canCallWebhook) {
                        WelcomeEmailDispatchStatus.SENDING
                    } else {
                        WelcomeEmailDispatchStatus.FALLBACK
                    }
                )
                if (canCallWebhook) {
                    val idToken = authIdentityProvider.fetchIdToken()
                    val status = if (!idToken.isNullOrBlank()) {
                        welcomeEmailGateway.sendVerificationEmail(idToken, effectiveLanguage)
                    } else {
                        WelcomeEmailDispatchStatus.FALLBACK
                    }
                    if (status == WelcomeEmailDispatchStatus.SENT) {
                        welcomeEmailGateway.markRequestCompleted(currentUserId)
                    }
                    _welcomeModalState.value = _welcomeModalState.value.copy(
                        dispatchStatus = status,
                        requiresEmailConfirmation =
                            status == WelcomeEmailDispatchStatus.AWAITING_EMAIL_CONFIRMATION
                    )
                }
            } else {
                _welcomeModalState.value = WelcomeVerificationModalState(
                    visible = true,
                    recipientEmail = recipientEmail,
                    requiresEmailConfirmation = true,
                    dispatchStatus = WelcomeEmailDispatchStatus.AWAITING_EMAIL_CONFIRMATION
                )
            }
        } else if (
            isEmailVerified &&
            canCallWebhook &&
            !welcomeEmailGateway.hasCompletedRequest(currentUserId)
        ) {
            val idToken = authIdentityProvider.fetchIdToken()
            if (!idToken.isNullOrBlank()) {
                val status = welcomeEmailGateway.sendVerificationEmail(idToken, effectiveLanguage)
                if (status == WelcomeEmailDispatchStatus.SENT) {
                    welcomeEmailGateway.markRequestCompleted(currentUserId)
                }
            }
        }
    }

    fun dismissWelcomeVerificationModal() {
        _welcomeModalState.value = _welcomeModalState.value.copy(visible = false)
    }

    fun clearSessionState() {
        clearEditorDrafts(deleteUnusedLocalFiles = true)
        resetAiParseState()
        resetVoiceParseState()
        _welcomeModalState.value = WelcomeVerificationModalState()
        _selectedAnimalId.value = null
        _subScreen.value = PawGuardSubScreen.None
        _filters.value = AnimalFilters()
        _notifications.value = emptyList()
        _pendingDeepLinkAnimalId.value = null
        _quotaExceeded.value = false
        _activityLogsRequested.value = false
        _teamsMap.value = emptyMap()
        _catalogMode.value = CatalogMode.ALL
        _myTeamAnimals.value = emptyList()
        _myTeamLoading.value = false
        _areaAnimals.value = null
        _isAreaTruncated.value = false
        _areaSearchLoading.value = false
        _areaSearchCooldownUntilMs.value = 0L
        _directAnimalState.value = null
        _directAnimalLoading.value = false
        _archivedAnimalsForAdmin.value = emptyList()
        _archivedLoading.value = false
        _showArchivedInAdmin.value = false
        _adminEmailLookupResult.value = null
        _adminEmailLookupPerformed.value = false
        _undoArchiveBanner.value = null
        repository.clearV1Caches()
        lastKnownAnimals = emptyList()
        knownAnimalIds.clear()
        initialSnapshotLoaded = false
        _initialSnapshotLoaded.value = false
        legacyMigrationCheckedThisSession = false
    }

    fun selectTab(tab: PawGuardTab) {
        _currentTab.value = tab
        if (tab == PawGuardTab.ADMIN || tab == PawGuardTab.ALERTS) {
            _activityLogsRequested.value = true
        }
        if (tab == PawGuardTab.ADMIN && hasActiveAdminAccess()) {
            refreshTeamsDirectory(forceRefresh = true)
        }
    }

    fun openDetail(animalId: String) {
        _editorSaveError.value = null
        _selectedAnimalId.value = animalId
        _subScreen.value = PawGuardSubScreen.Detail(animalId)
        if (accountStatus.value == AccountAccessState.APPROVED &&
            (_teamsMap.value.isEmpty() || userTeamIds.value.any { it !in _teamsMap.value })
        ) {
            refreshTeamsDirectory(forceRefresh = true)
        }
        fetchDirectAnimal(animalId)
    }

    fun fetchDirectAnimal(animalId: String) {
        val cleanId = animalId.trim()
        if (cleanId.isEmpty() || accountStatus.value != AccountAccessState.APPROVED) return
        viewModelScope.launch {
            _directAnimalLoading.value = true
            try {
                val result = repository.getAnimalById(cleanId)
                if ((_subScreen.value as? PawGuardSubScreen.Detail)?.animalId == cleanId) {
                    _directAnimalState.value = result
                }
            } finally {
                _directAnimalLoading.value = false
            }
        }
    }

    fun retryDirectAnimalLookup() {
        val currentDetail = _subScreen.value as? PawGuardSubScreen.Detail ?: return
        fetchDirectAnimal(currentDetail.animalId)
    }

    fun setCatalogMode(mode: CatalogMode) {
        if (mode == CatalogMode.MY_TEAM && userTeamIds.value.isEmpty()) {
            _catalogMode.value = CatalogMode.ALL
            return
        }
        _catalogMode.value = mode
        if (mode == CatalogMode.MY_TEAM) {
            refreshMyTeamAnimals(forceRefresh = false)
        }
    }

    fun refreshTeamsDirectory(forceRefresh: Boolean = false) {
        if (accountStatus.value != AccountAccessState.APPROVED) return
        viewModelScope.launch {
            var attempt = 0
            while (attempt < 3 && accountStatus.value == AccountAccessState.APPROVED) {
                val result = repository.loadTeamsDirectory(
                    userTeamIds = userTeamIds.value,
                    forceRefresh = forceRefresh || attempt > 0
                )
                if (result.isSuccess) {
                    _teamsMap.value = result.getOrDefault(emptyMap())
                    return@launch
                }
                val err = result.exceptionOrNull()
                attempt += 1
                Log.w(TAG, "Failed to load teams directory (attempt $attempt/3)", err)
                if (attempt < 3) {
                    kotlinx.coroutines.delay(500L * attempt)
                }
            }
        }
    }

    fun refreshMyTeamAnimals(forceRefresh: Boolean = false) {
        val ids = userTeamIds.value
        if (accountStatus.value != AccountAccessState.APPROVED || ids.isEmpty()) {
            _myTeamAnimals.value = emptyList()
            return
        }
        viewModelScope.launch {
            _myTeamLoading.value = true
            try {
                repository.fetchMyTeamAnimals(ids, forceRefresh = forceRefresh)
                    .onSuccess { result ->
                        _myTeamAnimals.value = result.animals
                    }
                    .onFailure { err ->
                        Log.w(TAG, "Failed to load My Team animals", err)
                    }
            } finally {
                _myTeamLoading.value = false
            }
        }
    }

    fun searchPublicArea(centerLat: Double, centerLng: Double, radiusMeters: Double) {
        if (accountStatus.value != AccountAccessState.APPROVED) return
        viewModelScope.launch {
            _areaSearchLoading.value = true
            try {
                repository.fetchPublicAnimalsInArea(
                    centerLatitude = centerLat,
                    centerLongitude = centerLng,
                    radiusMeters = radiusMeters,
                    userTeamIds = userTeamIds.value,
                    forceRefresh = false,
                    respectCooldown = true,
                    includePrivate = hasActiveAdminAccess()
                ).onSuccess { res ->
                    if (res.throttled) {
                        _areaSearchCooldownUntilMs.value = System.currentTimeMillis() + res.retryAfterMs
                    } else {
                        _areaAnimals.value = res.animals
                        _isAreaTruncated.value = res.isTruncated
                        if (!res.fromCache) {
                            _areaSearchCooldownUntilMs.value = System.currentTimeMillis() + 2_500L
                        }
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Area search failed", err)
                }
            } finally {
                _areaSearchLoading.value = false
            }
        }
    }

    fun clearAreaSearch() {
        _areaAnimals.value = null
        _isAreaTruncated.value = false
    }

    fun claimAnimalToTeam(animalId: String, teamId: String) {
        val strings = stringsFor(language.value)
        if (accountStatus.value != AccountAccessState.APPROVED || !currentUserRole.value.canWrite()) {
            _snackbarMessages.tryEmit(strings.viewerReadOnlyNotice)
            return
        }
        viewModelScope.launch {
            repository.claimAnimalToTeam(
                animalId = animalId,
                teamId = teamId,
                actorRole = currentUserRole.value,
                isOnline = isOnline.value
            ).fold(
                onSuccess = { outcome ->
                    _snackbarMessages.tryEmit(
                        if (outcome == WriteOutcome.QUEUED_OFFLINE) strings.savedOfflineMessage else strings.savedSyncedMessage
                    )
                    fetchDirectAnimal(animalId)
                    if (_catalogMode.value == CatalogMode.MY_TEAM) refreshMyTeamAnimals(forceRefresh = true)
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(formatSaveError(e, strings))
                }
            )
        }
    }

    fun releaseAnimalFromTeam(animalId: String) {
        val strings = stringsFor(language.value)
        if (accountStatus.value != AccountAccessState.APPROVED || !currentUserRole.value.canWrite()) {
            _snackbarMessages.tryEmit(strings.viewerReadOnlyNotice)
            return
        }
        viewModelScope.launch {
            repository.releaseAnimalFromTeam(
                animalId = animalId,
                actorRole = currentUserRole.value,
                isOnline = isOnline.value
            ).fold(
                onSuccess = { outcome ->
                    _snackbarMessages.tryEmit(
                        if (outcome == WriteOutcome.QUEUED_OFFLINE) strings.savedOfflineMessage else strings.savedSyncedMessage
                    )
                    fetchDirectAnimal(animalId)
                    if (_catalogMode.value == CatalogMode.MY_TEAM) refreshMyTeamAnimals(forceRefresh = true)
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(formatSaveError(e, strings))
                }
            )
        }
    }

    fun markAnimalAsDuplicate(animal: AnimalRecord, onArchived: () -> Unit = {}) {
        val strings = stringsFor(language.value)
        if (accountStatus.value != AccountAccessState.APPROVED || !currentUserRole.value.canWrite()) {
            _snackbarMessages.tryEmit(strings.viewerReadOnlyNotice)
            return
        }
        viewModelScope.launch {
            repository.markDuplicate(
                animalId = animal.id,
                animalName = animal.name,
                actorRole = currentUserRole.value,
                isOnline = isOnline.value
            ).fold(
                onSuccess = {
                    _undoArchiveBanner.value = UndoArchiveBanner(
                        animalId = animal.id,
                        animalName = animal.name,
                        message = strings.cardArchivedBanner
                    )
                    if (_catalogMode.value == CatalogMode.MY_TEAM) refreshMyTeamAnimals(forceRefresh = true)
                    if (_areaAnimals.value != null) {
                        _areaAnimals.value = _areaAnimals.value?.filterNot { it.id == animal.id }
                    }
                    onArchived()
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(formatSaveError(e, strings))
                }
            )
        }
    }

    fun undoMarkDuplicate() {
        val banner = _undoArchiveBanner.value ?: return
        _undoArchiveBanner.value = null
        val strings = stringsFor(language.value)
        viewModelScope.launch {
            repository.restoreAnimal(
                animalId = banner.animalId,
                animalName = banner.animalName,
                actorRole = currentUserRole.value,
                isOnline = isOnline.value
            ).fold(
                onSuccess = {
                    _snackbarMessages.tryEmit(strings.savedSyncedMessage)
                    if (_catalogMode.value == CatalogMode.MY_TEAM) refreshMyTeamAnimals(forceRefresh = true)
                    if (_showArchivedInAdmin.value) loadArchivedAnimalsForAdmin()
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(formatSaveError(e, strings))
                }
            )
        }
    }

    fun dismissUndoArchiveBanner() {
        _undoArchiveBanner.value = null
    }

    fun emitSnackbarMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    fun createTeam(teamId: String, name: String, onResult: (Boolean) -> Unit = {}) {
        val strings = stringsFor(language.value)
        if (!hasActiveAdminAccess()) {
            _snackbarMessages.tryEmit(strings.viewerReadOnlyNotice)
            onResult(false)
            return
        }
        if (teamsList.value.size >= MAX_TEAMS_LIMIT) {
            _snackbarMessages.tryEmit(strings.adminTeamsLimitWarning)
            onResult(false)
            return
        }
        val cleanName = name.trim()
        if (cleanName.length !in 2..80) {
            _snackbarMessages.tryEmit(strings.adminTeamNameInvalidError)
            onResult(false)
            return
        }
        val cleanId = normalizeTeamIdForSubmit(teamId.ifBlank { cleanName })
        if (!isValidTeamId(cleanId)) {
            _snackbarMessages.tryEmit(strings.adminTeamIdInvalidError)
            onResult(false)
            return
        }
        if (_teamsMap.value.containsKey(cleanId)) {
            _snackbarMessages.tryEmit(strings.adminTeamAlreadyExistsError)
            onResult(false)
            return
        }
        viewModelScope.launch {
            repository.createTeam(
                teamId = cleanId,
                name = cleanName,
                actorRole = currentUserRole.value,
                isOnline = isOnline.value
            ).fold(
                onSuccess = { outcome ->
                    _teamsMap.value = _teamsMap.value + (
                        cleanId to TeamBadgeInfo(id = cleanId, name = cleanName, isActive = true)
                    )
                    val msg = if (outcome == WriteOutcome.QUEUED_OFFLINE) {
                        strings.savedOfflineMessage
                    } else {
                        strings.savedSyncedMessage
                    }
                    _snackbarMessages.tryEmit(msg)
                    refreshTeamsDirectory(forceRefresh = true)
                    onResult(true)
                },
                onFailure = { e ->
                    Log.w(TAG, "Failed to create team $cleanId", e)
                    _snackbarMessages.tryEmit(formatSaveError(e, strings))
                    onResult(false)
                }
            )
        }
    }

    fun updateTeam(teamId: String, name: String, isActive: Boolean, onResult: (Boolean) -> Unit = {}) {
        val strings = stringsFor(language.value)
        if (!hasActiveAdminAccess()) {
            _snackbarMessages.tryEmit(strings.viewerReadOnlyNotice)
            onResult(false)
            return
        }
        val cleanName = name.trim()
        if (!isValidTeamId(teamId)) {
            _snackbarMessages.tryEmit(strings.adminTeamIdInvalidError)
            onResult(false)
            return
        }
        if (cleanName.length !in 2..80) {
            _snackbarMessages.tryEmit(strings.adminTeamNameInvalidError)
            onResult(false)
            return
        }
        viewModelScope.launch {
            repository.updateTeam(
                teamId = teamId,
                name = cleanName,
                isActive = isActive,
                actorRole = currentUserRole.value,
                isOnline = isOnline.value
            ).fold(
                onSuccess = { outcome ->
                    _teamsMap.value = _teamsMap.value + (
                        teamId to TeamBadgeInfo(id = teamId, name = cleanName, isActive = isActive)
                    )
                    val msg = if (outcome == WriteOutcome.QUEUED_OFFLINE) {
                        strings.savedOfflineMessage
                    } else {
                        strings.savedSyncedMessage
                    }
                    _snackbarMessages.tryEmit(msg)
                    refreshTeamsDirectory(forceRefresh = true)
                    onResult(true)
                },
                onFailure = { e ->
                    Log.w(TAG, "Failed to update team $teamId", e)
                    _snackbarMessages.tryEmit(formatSaveError(e, strings))
                    onResult(false)
                }
            )
        }
    }

    fun updateUserTeams(targetUser: UserProfile, teamIds: List<String>, onResult: (Boolean) -> Unit = {}) {
        if (!hasActiveAdminAccess()) {
            onResult(false)
            return
        }
        val strings = stringsFor(language.value)
        viewModelScope.launch {
            repository.updateUserTeams(
                targetUser = targetUser,
                teamIds = teamIds,
                actorRole = currentUserRole.value,
                isOnline = isOnline.value
            ).fold(
                onSuccess = {
                    _snackbarMessages.tryEmit(strings.savedSyncedMessage)
                    onResult(true)
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(formatSaveError(e, strings))
                    onResult(false)
                }
            )
        }
    }

    fun toggleAdminArchivedView() {
        if (!hasActiveAdminAccess()) return
        val next = !_showArchivedInAdmin.value
        _showArchivedInAdmin.value = next
        if (next) {
            loadArchivedAnimalsForAdmin()
        }
    }

    fun loadArchivedAnimalsForAdmin() {
        if (!hasActiveAdminAccess()) return
        viewModelScope.launch {
            _archivedLoading.value = true
            try {
                repository.listArchivedAnimalsForAdmin()
                    .onSuccess { _archivedAnimalsForAdmin.value = it }
                    .onFailure { Log.w(TAG, "Failed to load archived animals", it) }
            } finally {
                _archivedLoading.value = false
            }
        }
    }

    fun restoreArchivedAnimal(animal: AnimalRecord) {
        if (!hasActiveAdminAccess()) return
        val strings = stringsFor(language.value)
        viewModelScope.launch {
            repository.restoreAnimal(
                animalId = animal.id,
                animalName = animal.name,
                actorRole = currentUserRole.value,
                isOnline = isOnline.value
            ).fold(
                onSuccess = {
                    _archivedAnimalsForAdmin.value = _archivedAnimalsForAdmin.value.filterNot { it.id == animal.id }
                    _snackbarMessages.tryEmit(strings.savedSyncedMessage)
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(formatSaveError(e, strings))
                }
            )
        }
    }

    fun lookupUserByExactEmail(email: String) {
        if (!hasActiveAdminAccess()) return
        val clean = email.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) {
            clearAdminEmailLookup()
            return
        }
        viewModelScope.launch {
            repository.findUserByExactEmailForAdmin(clean)
                .onSuccess { found ->
                    _adminEmailLookupResult.value = found
                    _adminEmailLookupPerformed.value = true
                }
                .onFailure {
                    _adminEmailLookupResult.value = null
                    _adminEmailLookupPerformed.value = true
                }
        }
    }

    fun clearAdminEmailLookup() {
        _adminEmailLookupResult.value = null
        _adminEmailLookupPerformed.value = false
    }

    fun clearEditorSaveError() {
        _editorSaveError.value = null
    }

    fun updateLastMapCenter(lat: Double, lon: Double) {
        if (!lat.isFinite() || !lon.isFinite()) return
        if (lat !in -85.0..85.0 || lon !in -180.0..180.0) return
        _lastPinLat.value = lat
        _lastPinLon.value = lon
        hasExplicitMapCenter = true
    }

    suspend fun flushPendingWrites() {
        repository.flushPendingWrites()
    }

    private fun readPersistedMapCenter(): Pair<Double, Double>? {
        val prefs = appContext.getSharedPreferences("map_center_preferences", Context.MODE_PRIVATE)
        val lat = prefs.getString("last_latitude", null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString("last_longitude", null)?.toDoubleOrNull() ?: return null
        return if (lat.isFinite() && lat in -85.0..85.0 && lon.isFinite() && lon in -180.0..180.0) {
            lat to lon
        } else {
            null
        }
    }

    fun openEditor(animalId: String?, lat: Double? = null, lon: Double? = null) {
        val resolvedLat: Double
        val resolvedLon: Double
        if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
            _lastPinLat.value = lat
            _lastPinLon.value = lon
            hasExplicitMapCenter = true
            resolvedLat = lat
            resolvedLon = lon
        } else if (!hasExplicitMapCenter) {
            val saved = readPersistedMapCenter()
            resolvedLat = saved?.first ?: _lastPinLat.value
            resolvedLon = saved?.second ?: _lastPinLon.value
        } else {
            resolvedLat = _lastPinLat.value
            resolvedLon = _lastPinLon.value
        }
        _editorSaveError.value = null
        clearEditorDrafts(deleteUnusedLocalFiles = true)
        resetAiParseState()
        resetVoiceParseState()
        _selectedAnimalId.value = animalId
        if (accountStatus.value == AccountAccessState.APPROVED &&
            (_teamsMap.value.isEmpty() || userTeamIds.value.any { it !in _teamsMap.value })
        ) {
            refreshTeamsDirectory(forceRefresh = true)
        }
        _subScreen.value = PawGuardSubScreen.Editor(
            animalId = animalId,
            lat = resolvedLat,
            lon = resolvedLon
        )
    }

    fun closeSubScreen(returnToDetailId: String? = null) {
        _editorSaveError.value = null
        clearEditorDrafts(deleteUnusedLocalFiles = true)
        resetAiParseState()
        resetVoiceParseState()
        if (returnToDetailId != null) {
            _selectedAnimalId.value = returnToDetailId
            _subScreen.value = PawGuardSubScreen.Detail(returnToDetailId)
            fetchDirectAnimal(returnToDetailId)
        } else {
            _selectedAnimalId.value = null
            _directAnimalState.value = null
            _subScreen.value = PawGuardSubScreen.None
        }
    }

    fun addEditorDraft(draft: PendingMediaDraft, existingPhotosCount: Int): Boolean {
        val current = _editorMediaDrafts.value
        return if (draft.mediaType == MediaType.PHOTO) {
            val totalPhotos = existingPhotosCount + current.count { it.mediaType == MediaType.PHOTO }
            if (totalPhotos >= MAX_PET_PHOTOS) {
                val strings = stringsFor(language.value)
                _snackbarMessages.tryEmit(strings.photoLimitReached)
                false
            } else {
                _editorMediaDrafts.value = current + draft
                true
            }
        } else if (draft.mediaType == MediaType.MEDICAL_CARD) {
            replaceEditorMedicalCardDrafts(listOf(draft))
            true
        } else {
            _editorMediaDrafts.value = current + draft
            true
        }
    }

    fun replaceEditorMedicalCardDrafts(newPages: List<PendingMediaDraft>) {
        val current = _editorMediaDrafts.value
        val newLocalPaths = newPages.mapNotNull { it.localUri }.toSet()
        current
            .filter { it.mediaType == MediaType.MEDICAL_CARD }
            .mapNotNull { it.localUri }
            .distinct()
            .filterNot { it in newLocalPaths }
            .forEach { MediaProcessor.deleteLocalMedicalDocIfManaged(appContext, it) }
        _editorMediaDrafts.value = current.filterNot { it.mediaType == MediaType.MEDICAL_CARD } + newPages
    }

    fun removeEditorDraft(draft: PendingMediaDraft) {
        val updated = _editorMediaDrafts.value.filterNot { it.id == draft.id }
        _editorMediaDrafts.value = updated
        if (draft.mediaType == MediaType.VIDEO) {
            MediaProcessor.deleteLocalVideoIfManaged(appContext, draft.localUri)
        } else if (draft.mediaType == MediaType.MEDICAL_CARD) {
            val stillReferenced = updated.any { it.localUri == draft.localUri }
            if (!stillReferenced) {
                MediaProcessor.deleteLocalMedicalDocIfManaged(appContext, draft.localUri)
            }
        }
    }

    private fun clearEditorDrafts(deleteUnusedLocalFiles: Boolean) {
        if (deleteUnusedLocalFiles) {
            _editorMediaDrafts.value
                .filter { it.mediaType == MediaType.VIDEO }
                .forEach { MediaProcessor.deleteLocalVideoIfManaged(appContext, it.localUri) }
            _editorMediaDrafts.value
                .filter { it.mediaType == MediaType.MEDICAL_CARD }
                .mapNotNull { it.localUri }
                .distinct()
                .forEach { MediaProcessor.deleteLocalMedicalDocIfManaged(appContext, it) }
        }
        _editorMediaDrafts.value = emptyList()
    }

    fun handleDeepLinkAnimalId(animalId: String?) {
        val cleanId = animalId?.trim()?.takeIf { DeepLinkParser.isValidAnimalId(it) } ?: return
        val currentState = animalsState.value
        if (currentState is UiState.Success) {
            _pendingDeepLinkAnimalId.value = null
            if (currentState.data.any { it.id == cleanId }) {
                openDetail(cleanId)
            } else {
                resolveDeepLinkViaFreshServerLookup(cleanId)
            }
        } else {
            _pendingDeepLinkAnimalId.value = cleanId
        }
    }

    private fun resolvePendingDeepLink(animals: List<AnimalRecord>) {
        val pending = _pendingDeepLinkAnimalId.value ?: return
        _pendingDeepLinkAnimalId.value = null
        if (animals.any { it.id == pending }) {
            openDetail(pending)
        } else {
            resolveDeepLinkViaFreshServerLookup(pending)
        }
    }

    private fun resolveDeepLinkViaFreshServerLookup(cleanId: String) {
        viewModelScope.launch {
            _directAnimalLoading.value = true
            try {
                when (val result = repository.getAnimalById(cleanId)) {
                    is DirectAnimalLookupResult.Ok,
                    is DirectAnimalLookupResult.PermissionDenied,
                    is DirectAnimalLookupResult.Unavailable -> {
                        _selectedAnimalId.value = cleanId
                        _directAnimalState.value = result
                        _subScreen.value = PawGuardSubScreen.Detail(cleanId)
                    }
                    is DirectAnimalLookupResult.NotFound -> {
                        _snackbarMessages.tryEmit(stringsFor(language.value).deepLinkAnimalNotFound)
                    }
                }
            } finally {
                _directAnimalLoading.value = false
            }
        }
    }

    fun retryLoadAnimals() {
        _quotaExceeded.value = false
        viewModelScope.launch {
            repository.ensureUserProfile(language.value.code)
        }
        _retryTrigger.value = _retryTrigger.value + 1
    }

    private fun detectNewEntriesForNotifications(animals: List<AnimalRecord>) {
        if (!initialSnapshotLoaded) {
            knownAnimalIds.addAll(animals.map { it.id })
            initialSnapshotLoaded = true
            val initialAlerts = animals
                .filter { it.urgentAdoption }
                .take(5)
                .map { animal ->
                    val strings = stringsFor(language.value)
                    InAppNotification(
                        id = "init_${animal.id}",
                        animalId = animal.id,
                        animalName = animal.name,
                        urgent = true,
                        message = "${strings.urgentBadge}: ${animal.name} — ${animal.locationLabel.ifBlank { animal.resolvedStatus().label(strings) }}",
                        timestampMillis = (animal.updatedAt?.seconds ?: animal.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L)) * 1000L,
                        read = true
                    )
                }
            if (initialAlerts.isNotEmpty()) {
                _notifications.value = initialAlerts
            }
            return
        }

        val newlyAdded = animals.filter { it.id.isNotBlank() && !knownAnimalIds.contains(it.id) }
        if (newlyAdded.isNotEmpty()) {
            knownAnimalIds.addAll(newlyAdded.map { it.id })
            val strings = stringsFor(language.value)
            val remoteEntries = newlyAdded.filter { it.createdByUid != currentUserId }
            if (remoteEntries.size > 3) {
                NotificationHelper.postBurstSummaryNotification(appContext, remoteEntries, strings)
            } else {
                remoteEntries.forEach { animal ->
                    val statusLabel = animal.resolvedStatus().label(strings)
                    NotificationHelper.postNewAnimalNotification(appContext, animal, statusLabel, strings)
                }
            }
            val newItems = newlyAdded.map { animal ->
                val statusLabel = animal.resolvedStatus().label(strings)
                InAppNotification(
                    id = "new_${animal.id}_${System.currentTimeMillis()}",
                    animalId = animal.id,
                    animalName = animal.name,
                    urgent = animal.urgentAdoption,
                    message = if (animal.urgentAdoption) {
                        "${strings.urgentBadge}: ${animal.name} ($statusLabel)"
                    } else {
                        "${animal.name} • $statusLabel • ${animal.locationLabel.ifBlank { animal.createdByName }}"
                    },
                    timestampMillis = System.currentTimeMillis(),
                    read = false
                )
            }
            _notifications.value = (newItems + _notifications.value).take(40)
        }
    }

    fun selectAnimal(animalId: String?) {
        _selectedAnimalId.value = animalId
    }

    fun setStatusFilter(status: AnimalStatus?) {
        _filters.value = _filters.value.copy(status = status)
    }

    fun setSpeciesFilter(species: AnimalSpecies?) {
        _filters.value = _filters.value.copy(species = species)
    }

    fun toggleUrgentOnly() {
        _filters.value = _filters.value.copy(urgentOnly = !_filters.value.urgentOnly)
    }

    fun toggleUnverifiedOnly() {
        _filters.value = _filters.value.copy(unverifiedOnly = !_filters.value.unverifiedOnly)
    }

    fun setSearchQuery(query: String) {
        _filters.value = _filters.value.copy(searchQuery = query)
    }

    fun setSearchScope(scope: SearchScope) {
        _filters.value = _filters.value.copy(searchScope = scope)
    }

    fun setSelectedTag(tag: String?) {
        val clean = tag?.trim()?.trimStart('#')?.takeIf { it.isNotEmpty() }
        val current = _filters.value.selectedTag
        val next = if (clean != null && clean.equals(current, ignoreCase = true)) null else clean
        _filters.value = _filters.value.copy(selectedTag = next)
    }

    fun selectVolunteer(uid: String?) {
        val cleanUid = uid?.trim()?.takeIf { it.isNotEmpty() }
        _filters.value = _filters.value.copy(
            selectedVolunteerUid = cleanUid,
            volunteerQuery = if (cleanUid != null) "" else _filters.value.volunteerQuery,
            myPetsOnly = if (cleanUid != null) false else _filters.value.myPetsOnly
        )
    }

    fun setVolunteerQuery(query: String) {
        _filters.value = _filters.value.copy(
            volunteerQuery = query,
            selectedVolunteerUid = if (query.isNotBlank()) null else _filters.value.selectedVolunteerUid,
            myPetsOnly = if (query.isNotBlank()) false else _filters.value.myPetsOnly
        )
    }

    fun toggleMyPetsOnly() {
        val next = !_filters.value.myPetsOnly
        _filters.value = _filters.value.copy(
            myPetsOnly = next,
            selectedVolunteerUid = if (next) null else _filters.value.selectedVolunteerUid,
            volunteerQuery = if (next) "" else _filters.value.volunteerQuery
        )
    }

    fun setSterilizationFilter(status: SterilizationStatus?) {
        _filters.value = _filters.value.copy(sterilizationStatus = status)
    }

    fun setSexFilter(sex: AnimalSex?) {
        _filters.value = _filters.value.copy(sex = sex)
    }

    fun setSortOption(sort: AnimalSortOption) {
        _filters.value = _filters.value.copy(sortBy = sort)
    }

    fun clearAllFilters() {
        _filters.value = AnimalFilters()
    }

    fun openAnimalsFilteredByTag(tag: String) {
        val clean = tag.trim().trimStart('#').takeIf { it.isNotEmpty() } ?: return
        _filters.value = _filters.value.copy(
            searchQuery = "",
            searchScope = SearchScope.ALL,
            selectedTag = clean
        )
        closeSubScreen()
        selectTab(PawGuardTab.ANIMALS)
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            languagePreferences.setLanguage(lang)
            repository.updateOwnPreferredLanguage(lang.code, isOnline.value)
        }
    }

    fun markAllNotificationsRead() {
        _notifications.value = _notifications.value.map { it.copy(read = true) }
    }

    fun markNotificationRead(id: String) {
        _notifications.value = _notifications.value.map {
            if (it.id == id) it.copy(read = true) else it
        }
    }

    fun resetAiParseState() {
        _aiParseState.value = AiParseState.Idle
    }

    fun resetVoiceParseState() {
        _voiceParseState.value = VoiceParseState.Idle
    }

    fun parseVoiceIntakeWithAi(transcript: String) {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) {
            _voiceParseState.value = VoiceParseState.Error(
                stringsFor(language.value).voiceEmptyTranscriptError
            )
            return
        }
        viewModelScope.launch {
            _voiceParseState.value = VoiceParseState.Parsing
            try {
                val result = aiService.parseVoiceIntake(cleaned, language.value)
                result.fold(
                    onSuccess = { parsed ->
                        _voiceParseState.value = VoiceParseState.Success(parsed)
                    },
                    onFailure = { err ->
                        _voiceParseState.value = VoiceParseState.Error(
                            err.localizedMessage ?: "Failed to parse voice input"
                        )
                    }
                )
            } catch (e: TimeoutCancellationException) {
                _voiceParseState.value = VoiceParseState.Error(
                    e.localizedMessage ?: "Voice AI parsing timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun parseMedicalCardWithAi(uri: Uri, mimeType: String, fileName: String) {
        viewModelScope.launch {
            _aiParseState.value = AiParseState.Parsing
            try {
                val result = aiService.parseMedicalCard(appContext, uri, mimeType, language.value)
                result.fold(
                    onSuccess = { parsed ->
                        _aiParseState.value = AiParseState.Success(parsed)
                        repository.recordCustomActivity(
                            action = ActivityAction.MEDICAL_PARSED,
                            targetId = fileName.take(80),
                            targetName = parsed.name.ifBlank { fileName },
                            details = "AI parsed medical card ($mimeType)",
                            actorRole = currentUserRole.value,
                            isOnline = isOnline.value
                        )
                    },
                    onFailure = { err ->
                        _aiParseState.value = AiParseState.Error(
                            err.localizedMessage ?: "Failed to parse medical card"
                        )
                    }
                )
            } catch (e: TimeoutCancellationException) {
                _aiParseState.value = AiParseState.Error(
                    e.localizedMessage ?: "AI parsing timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun saveAnimal(
        existingAnimal: AnimalRecord?,
        updatedRecord: AnimalRecord,
        newMediaDrafts: List<PendingMediaDraft>,
        existingPhotoCount: Int,
        existingVideoCount: Int,
        removedMediaIds: List<String> = emptyList(),
        removedLocalPaths: List<String> = emptyList(),
        onComplete: (String) -> Unit
    ) {
        val strings = stringsFor(language.value)
        val role = currentUserRole.value
        val status = accountStatus.value
        if (status == AccountAccessState.BLOCKED) {
            _editorSaveError.value = strings.blockedAccountTitle
            _snackbarMessages.tryEmit(strings.blockedAccountTitle)
            return
        }
        if (!role.canWrite()) {
            _editorSaveError.value = strings.viewerReadOnlyNotice
            _snackbarMessages.tryEmit(strings.viewerReadOnlyNotice)
            return
        }
        if (status == AccountAccessState.PENDING && existingAnimal != null) {
            _editorSaveError.value = strings.pendingApprovalSubtitle
            _snackbarMessages.tryEmit(strings.pendingApprovalSubtitle)
            return
        }
        if (existingAnimal != null &&
            existingAnimal.resolvedStatus() == AnimalStatus.PLACED &&
            role != UserRole.ADMIN
        ) {
            _editorSaveError.value = strings.placedLockNotice
            _snackbarMessages.tryEmit(strings.placedLockNotice)
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            _editorSaveError.value = null
            try {
                if (userProfile.value == null) {
                    repository.ensureUserProfile(language.value.code)
                }
                val isApprovedSubmitter = accountStatus.value == AccountAccessState.APPROVED
                if (existingAnimal == null) {
                    val cappedDrafts = enforcePhotoDraftCap(newMediaDrafts, 0)
                    val res = repository.createAnimal(
                        animal = updatedRecord,
                        mediaDrafts = cappedDrafts,
                        actorRole = currentUserRole.value,
                        isOnline = isOnline.value,
                        createdByApprovedUser = isApprovedSubmitter
                    )
                    res.fold(
                        onSuccess = { (id, outcome) ->
                            _editorSaveError.value = null
                            clearEditorDrafts(deleteUnusedLocalFiles = false)
                            val msg = when {
                                !isApprovedSubmitter && outcome == WriteOutcome.QUEUED_OFFLINE ->
                                    strings.savedOfflineMessage
                                !isApprovedSubmitter ->
                                    strings.pendingDropSavedMessage
                                outcome == WriteOutcome.QUEUED_OFFLINE ->
                                    strings.savedOfflineMessage
                                else ->
                                    strings.savedSyncedMessage
                            }
                            _snackbarMessages.tryEmit(msg)
                            if (_catalogMode.value == CatalogMode.MY_TEAM) {
                                refreshMyTeamAnimals(forceRefresh = true)
                            }
                            onComplete(id)
                        },
                        onFailure = { e ->
                            val friendlyError = formatSaveError(e, strings)
                            _editorSaveError.value = friendlyError
                            _snackbarMessages.tryEmit(friendlyError)
                        }
                    )
                } else {
                    val cappedDrafts = enforcePhotoDraftCap(newMediaDrafts, existingPhotoCount)
                    val addedPhotos = cappedDrafts.count { it.mediaType == MediaType.PHOTO }
                    val addedVideos = cappedDrafts.count { it.mediaType == MediaType.VIDEO }
                    val res = repository.updateAnimal(
                        animal = updatedRecord.copy(
                            id = existingAnimal.id,
                            createdByUid = existingAnimal.createdByUid,
                            createdByName = existingAnimal.createdByName,
                            createdByEmail = existingAnimal.createdByEmail,
                            updatedByUid = existingAnimal.updatedByUid,
                            updatedByName = existingAnimal.updatedByName,
                            createdAt = existingAnimal.createdAt,
                            updatedAt = existingAnimal.updatedAt,
                            updateHistory = existingAnimal.updateHistory
                        ),
                        newMediaDrafts = cappedDrafts,
                        totalPhotoCount = existingPhotoCount + addedPhotos,
                        totalVideoCount = existingVideoCount + addedVideos,
                        actorRole = currentUserRole.value,
                        isOnline = isOnline.value,
                        removedMediaIds = removedMediaIds,
                        removedLocalPaths = removedLocalPaths,
                        appContext = appContext
                    )
                    res.fold(
                        onSuccess = { outcome ->
                            _editorSaveError.value = null
                            clearEditorDrafts(deleteUnusedLocalFiles = false)
                            val msg = if (outcome == WriteOutcome.QUEUED_OFFLINE) {
                                strings.savedOfflineMessage
                            } else {
                                strings.savedSyncedMessage
                            }
                            _snackbarMessages.tryEmit(msg)
                            if (_catalogMode.value == CatalogMode.MY_TEAM) {
                                refreshMyTeamAnimals(forceRefresh = true)
                            }
                            onComplete(existingAnimal.id)
                        },
                        onFailure = { e ->
                            val friendlyError = formatSaveError(e, strings)
                            _editorSaveError.value = friendlyError
                            _snackbarMessages.tryEmit(friendlyError)
                        }
                    )
                }
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun formatSaveError(error: Throwable, strings: AppStrings): String {
        val firestoreErr = unwrapFirestoreError(error)
        val rawMessage = (firestoreErr?.message ?: error.localizedMessage ?: error.message).orEmpty().trim()
        val isPermissionDenied =
            firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                rawMessage.contains("PERMISSION_DENIED", ignoreCase = true) ||
                rawMessage.contains("Missing or insufficient permissions", ignoreCase = true)
        return if (isPermissionDenied) {
            strings.savePermissionDeniedError
        } else {
            rawMessage.ifBlank { "${strings.saveFailedPrefix}Unknown error" }
        }
    }

    private fun enforcePhotoDraftCap(
        drafts: List<PendingMediaDraft>,
        remainingExistingPhotos: Int
    ): List<PendingMediaDraft> {
        val allowedNewPhotos = (MAX_PET_PHOTOS - remainingExistingPhotos).coerceAtLeast(0)
        var keptPhotos = 0
        return drafts.filter { draft ->
            if (draft.mediaType == MediaType.PHOTO) {
                if (keptPhotos < allowedNewPhotos) {
                    keptPhotos += 1
                    true
                } else {
                    false
                }
            } else {
                true
            }
        }
    }

    fun updateStatus(
        animal: AnimalRecord,
        newStatus: AnimalStatus,
        shelterName: String? = null,
        adopterName: String? = null,
        adopterPhone: String? = null,
        adopterAddress: String? = null,
        fosterName: String? = null,
        fosterPhone: String? = null,
        fosterAddress: String? = null
    ) {
        val strings = stringsFor(language.value)
        if (accountStatus.value != AccountAccessState.APPROVED) {
            _snackbarMessages.tryEmit(strings.pendingApprovalSubtitle)
            return
        }
        val role = currentUserRole.value
        if (!role.canWrite()) {
            _snackbarMessages.tryEmit(strings.viewerReadOnlyNotice)
            return
        }
        if (animal.resolvedStatus() == AnimalStatus.PLACED && role != UserRole.ADMIN) {
            _snackbarMessages.tryEmit(strings.placedLockNotice)
            return
        }
        val normalizedShelter = shelterName?.trim()
        val normalizedAdopterName = adopterName?.trim()
        val normalizedAdopterPhone = adopterPhone?.trim()
        val normalizedAdopterAddress = adopterAddress?.trim()
        val normalizedFosterName = fosterName?.trim()
        val normalizedFosterPhone = fosterPhone?.trim()
        val normalizedFosterAddress = fosterAddress?.trim()
        val shelterChanged = newStatus == AnimalStatus.IN_SHELTER &&
            normalizedShelter != null &&
            normalizedShelter != animal.shelterName.trim()
        val adopterChanged = newStatus == AnimalStatus.PLACED && (
            (normalizedAdopterName != null && normalizedAdopterName != animal.adopterName.trim()) ||
                (normalizedAdopterPhone != null && normalizedAdopterPhone != animal.adopterPhone.trim()) ||
                (normalizedAdopterAddress != null && normalizedAdopterAddress != animal.adopterAddress.trim())
            )
        val fosterChanged = newStatus == AnimalStatus.IN_FOSTER && (
            (normalizedFosterName != null && normalizedFosterName != animal.fosterName.trim()) ||
                (normalizedFosterPhone != null && normalizedFosterPhone != animal.fosterPhone.trim()) ||
                (normalizedFosterAddress != null && normalizedFosterAddress != animal.fosterAddress.trim())
            )
        if (animal.resolvedStatus() == newStatus && !shelterChanged && !adopterChanged && !fosterChanged) return

        viewModelScope.launch {
            val result = repository.updateAnimalStatus(
                animal = animal,
                newStatus = newStatus,
                actorRole = role,
                isOnline = isOnline.value,
                shelterName = normalizedShelter,
                adopterName = normalizedAdopterName,
                adopterPhone = normalizedAdopterPhone,
                adopterAddress = normalizedAdopterAddress,
                fosterName = normalizedFosterName,
                fosterPhone = normalizedFosterPhone,
                fosterAddress = normalizedFosterAddress
            )
            result.fold(
                onSuccess = { outcome ->
                    val effectiveShelter = if (newStatus == AnimalStatus.IN_SHELTER) {
                        (normalizedShelter ?: animal.shelterName).trim()
                    } else {
                        ""
                    }
                    val effectiveAdopter = if (newStatus == AnimalStatus.PLACED) {
                        (normalizedAdopterName ?: animal.adopterName).trim()
                    } else {
                        ""
                    }
                    val effectiveFoster = if (newStatus == AnimalStatus.IN_FOSTER) {
                        (normalizedFosterName ?: animal.fosterName).trim()
                    } else {
                        ""
                    }
                    val statusSuffix = when {
                        effectiveShelter.isNotEmpty() -> "${newStatus.label(strings)} ($effectiveShelter)"
                        effectiveAdopter.isNotEmpty() -> "${newStatus.label(strings)} ($effectiveAdopter)"
                        effectiveFoster.isNotEmpty() -> "${newStatus.label(strings)} ($effectiveFoster)"
                        else -> newStatus.label(strings)
                    }
                    val msg = if (outcome == WriteOutcome.QUEUED_OFFLINE) {
                        strings.savedOfflineMessage
                    } else {
                        "${animal.name}: $statusSuffix"
                    }
                    _snackbarMessages.tryEmit(msg)
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.localizedMessage ?: "Status update failed")
                }
            )
        }
    }

    fun updateAnimalLocation(
        animal: AnimalRecord,
        latitude: Double,
        longitude: Double,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val strings = stringsFor(language.value)
        if (accountStatus.value != AccountAccessState.APPROVED) {
            _snackbarMessages.tryEmit(strings.pendingApprovalSubtitle)
            onComplete(false)
            return
        }
        val role = currentUserRole.value
        if (!role.canWrite()) {
            _snackbarMessages.tryEmit(strings.viewerReadOnlyNotice)
            onComplete(false)
            return
        }
        if (animal.resolvedStatus() == AnimalStatus.PLACED && role != UserRole.ADMIN) {
            _snackbarMessages.tryEmit(strings.placedLockNotice)
            onComplete(false)
            return
        }
        if (!latitude.isFinite() || !longitude.isFinite()) {
            _snackbarMessages.tryEmit(strings.pinLocationSaveFailed)
            onComplete(false)
            return
        }
        val safeLat = latitude.coerceIn(-85.0, 85.0)
        val safeLon = longitude.coerceIn(-180.0, 180.0)

        viewModelScope.launch {
            val result = repository.updateAnimalLocation(
                animal = animal,
                latitude = safeLat,
                longitude = safeLon,
                actorRole = role,
                isOnline = isOnline.value
            )
            result.fold(
                onSuccess = { outcome ->
                    val msg = if (outcome == WriteOutcome.QUEUED_OFFLINE) {
                        strings.savedOfflineMessage
                    } else {
                        strings.pinLocationSaved
                    }
                    _snackbarMessages.tryEmit(msg)
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(
                        e.localizedMessage?.takeIf { it.isNotBlank() } ?: strings.pinLocationSaveFailed
                    )
                    onComplete(false)
                }
            )
        }
    }

    fun deleteAnimal(animal: AnimalRecord, onDeleted: () -> Unit) {
        val strings = stringsFor(language.value)
        if (accountStatus.value != AccountAccessState.APPROVED) {
            _snackbarMessages.tryEmit(strings.pendingApprovalSubtitle)
            return
        }
        val role = currentUserRole.value
        if (role != UserRole.ADMIN) {
            _snackbarMessages.tryEmit(strings.viewerReadOnlyNotice)
            return
        }
        viewModelScope.launch {
            val res = repository.deleteAnimal(animal, role, isOnline.value, appContext)
            res.fold(
                onSuccess = {
                    onDeleted()
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.localizedMessage ?: "Delete failed")
                }
            )
        }
    }

    fun updateUserRole(targetUser: UserProfile, newRole: UserRole) {
        if (!hasActiveAdminAccess()) return
        val strings = stringsFor(language.value)
        if (targetUser.uid == currentUserId) {
            _snackbarMessages.tryEmit(strings.selfLockoutBlockedMessage)
            return
        }
        if (targetUser.isProtectedAdmin()) {
            _snackbarMessages.tryEmit(strings.protectedAdminLockedMessage)
            return
        }
        if (newRole == UserRole.ADMIN && targetUser.resolvedStatus() != UserStatus.APPROVED) {
            _snackbarMessages.tryEmit(strings.approveBeforePromoteMessage)
            return
        }
        viewModelScope.launch {
            val res = repository.updateUserRole(targetUser, newRole, currentUserRole.value, isOnline.value)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("${targetUser.displayName}: ${newRole.label(strings)}")
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.localizedMessage ?: "Role update failed")
                }
            )
        }
    }

    fun approveUser(targetUser: UserProfile) {
        if (!hasActiveAdminAccess()) return
        val strings = stringsFor(language.value)
        if (targetUser.uid == currentUserId) {
            _snackbarMessages.tryEmit(strings.selfLockoutBlockedMessage)
            return
        }
        viewModelScope.launch {
            val res = repository.approveUser(targetUser, currentUserRole.value, isOnline.value)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("${targetUser.displayName.ifBlank { targetUser.email }}: ${strings.accountStatusApproved}")
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.localizedMessage ?: "Approve failed")
                }
            )
        }
    }

    fun blockUser(targetUser: UserProfile, reason: String) {
        if (!hasActiveAdminAccess()) return
        val strings = stringsFor(language.value)
        if (targetUser.uid == currentUserId) {
            _snackbarMessages.tryEmit(strings.selfLockoutBlockedMessage)
            return
        }
        if (targetUser.isProtectedAdmin()) {
            _snackbarMessages.tryEmit(strings.protectedAdminLockedMessage)
            return
        }
        if (targetUser.resolvedRole() != UserRole.VOLUNTEER) {
            _snackbarMessages.tryEmit(strings.blockVolunteersOnlyMessage)
            return
        }
        viewModelScope.launch {
            val res = repository.blockUser(targetUser, reason, currentUserRole.value, isOnline.value)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("${targetUser.displayName.ifBlank { targetUser.email }}: ${strings.accountStatusBlocked}")
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.localizedMessage ?: "Block failed")
                }
            )
        }
    }

    fun unblockUser(targetUser: UserProfile) {
        if (!hasActiveAdminAccess()) return
        val strings = stringsFor(language.value)
        if (targetUser.uid == currentUserId) {
            _snackbarMessages.tryEmit(strings.selfLockoutBlockedMessage)
            return
        }
        viewModelScope.launch {
            val res = repository.unblockUser(targetUser, currentUserRole.value, isOnline.value)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("${targetUser.displayName.ifBlank { targetUser.email }}: ${strings.accountStatusApproved}")
                },
                onFailure = { e ->
                    _snackbarMessages.tryEmit(e.localizedMessage ?: "Unblock failed")
                }
            )
        }
    }

    fun exportCsv(activityContext: Context, animals: List<AnimalRecord>) {
        val strings = stringsFor(language.value)
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val res = reportExporter.exportCsvFile(appContext, animals, strings)
                res.fold(
                    onSuccess = { file ->
                        val launched = reportExporter.shareExportedFile(
                            activityContext,
                            file,
                            "text/csv",
                            strings.exportCsv
                        )
                        repository.recordCustomActivity(
                            action = ActivityAction.REPORT_EXPORTED,
                            targetId = file.name,
                            targetName = "CSV Report",
                            details = "Exported ${animals.size} records to CSV",
                            actorRole = currentUserRole.value,
                            isOnline = isOnline.value
                        )
                        _snackbarMessages.tryEmit(if (launched) strings.exportSuccess else strings.noAppToOpenError)
                    },
                    onFailure = { e ->
                        _snackbarMessages.tryEmit("${strings.exportError}${e.localizedMessage ?: ""}")
                    }
                )
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportPdf(activityContext: Context, animals: List<AnimalRecord>) {
        val strings = stringsFor(language.value)
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val res = reportExporter.exportPdfFile(appContext, animals, strings)
                res.fold(
                    onSuccess = { file ->
                        val launched = reportExporter.shareExportedFile(
                            activityContext,
                            file,
                            "application/pdf",
                            strings.exportPdf
                        )
                        repository.recordCustomActivity(
                            action = ActivityAction.REPORT_EXPORTED,
                            targetId = file.name,
                            targetName = "PDF Report",
                            details = "Exported ${animals.size} records to PDF",
                            actorRole = currentUserRole.value,
                            isOnline = isOnline.value
                        )
                        _snackbarMessages.tryEmit(if (launched) strings.exportSuccess else strings.noAppToOpenError)
                    },
                    onFailure = { e ->
                        _snackbarMessages.tryEmit("${strings.exportError}${e.localizedMessage ?: ""}")
                    }
                )
            } finally {
                _isExporting.value = false
            }
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    override fun onCleared() {
        super.onCleared()
        connectivityMonitor.unregister()
    }

    companion object {
        private const val TAG = "PawGuardVM"
        internal const val MIGRATION_PREFS_NAME = "pawguard_v1_migration_prefs"
        internal const val KEY_V1_LEGACY_ANIMALS_MIGRATED = "v1_legacy_animals_migrated"

        internal fun collectPopularTags(allAnimals: List<AnimalRecord>, limit: Int = 20): List<String> {
            val counts = linkedMapOf<String, Int>()
            val displayByKey = linkedMapOf<String, String>()
            for (animal in allAnimals) {
                for (raw in animal.tags) {
                    val clean = raw.trim().trimStart('#')
                    if (clean.isEmpty()) continue
                    val key = clean.lowercase()
                    counts[key] = (counts[key] ?: 0) + 1
                    displayByKey.putIfAbsent(key, clean)
                }
            }
            return counts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(limit)
                .mapNotNull { displayByKey[it.key] }
        }

        internal fun extractVolunteerOptions(
            allAnimals: List<AnimalRecord>,
            currentProfile: UserProfile? = null,
            directoryUsers: List<UserProfile> = emptyList()
        ): List<VolunteerOption> {
            data class Acc(
                val uid: String,
                var displayName: String,
                var email: String,
                var petCount: Int,
                var latestSec: Long,
                var fromDirectory: Boolean
            )

            val map = linkedMapOf<String, Acc>()

            fun seedDirectoryProfile(profile: UserProfile) {
                if (!profile.isApprovedVolunteerOrAdmin()) return
                val uid = profile.uid.ifBlank { profile.id }.trim()
                if (uid.isEmpty()) return
                val existing = map[uid]
                if (existing == null) {
                    map[uid] = Acc(
                        uid = uid,
                        displayName = profile.displayName.trim(),
                        email = profile.email.trim(),
                        petCount = 0,
                        latestSec = 0L,
                        fromDirectory = true
                    )
                } else {
                    if (profile.displayName.isNotBlank()) existing.displayName = profile.displayName.trim()
                    if (profile.email.isNotBlank()) existing.email = profile.email.trim()
                    existing.fromDirectory = true
                }
            }

            // 1. Seed all approved volunteers AND admins (every admin also holds volunteer role)
            for (member in directoryUsers) {
                seedDirectoryProfile(member)
            }
            if (currentProfile != null) {
                seedDirectoryProfile(currentProfile)
            }

            // 2. Tally pet counts and retain historical authors from existing animal records
            for (animal in allAnimals) {
                val uid = animal.createdByUid.trim()
                if (uid.isEmpty()) continue
                val sec = animal.updatedAt?.seconds ?: animal.createdAt?.seconds ?: 0L
                val existing = map[uid]
                if (existing == null) {
                    map[uid] = Acc(
                        uid = uid,
                        displayName = animal.createdByName.trim(),
                        email = animal.createdByEmail.trim(),
                        petCount = 1,
                        latestSec = sec,
                        fromDirectory = false
                    )
                } else {
                    existing.petCount += 1
                    if (!existing.fromDirectory) {
                        if (sec >= existing.latestSec) {
                            if (animal.createdByName.isNotBlank()) existing.displayName = animal.createdByName.trim()
                            if (animal.createdByEmail.isNotBlank()) existing.email = animal.createdByEmail.trim()
                            existing.latestSec = sec
                        } else {
                            if (existing.displayName.isBlank() && animal.createdByName.isNotBlank()) {
                                existing.displayName = animal.createdByName.trim()
                            }
                            if (existing.email.isBlank() && animal.createdByEmail.isNotBlank()) {
                                existing.email = animal.createdByEmail.trim()
                            }
                        }
                    } else {
                        if (existing.displayName.isBlank() && animal.createdByName.isNotBlank()) {
                            existing.displayName = animal.createdByName.trim()
                        }
                        if (existing.email.isBlank() && animal.createdByEmail.isNotBlank()) {
                            existing.email = animal.createdByEmail.trim()
                        }
                    }
                }
            }

            return map.values
                .map {
                    VolunteerOption(
                        uid = it.uid,
                        displayName = it.displayName,
                        email = it.email,
                        petCount = it.petCount
                    )
                }
                .sortedWith(
                    compareBy<VolunteerOption>(
                        { it.formattedLabel.lowercase(Locale.ROOT) },
                        { it.uid }
                    )
                )
        }

        internal fun filterAnimals(
            allAnimals: List<AnimalRecord>,
            filter: AnimalFilters,
            currentUserId: String? = null,
            volunteerLookup: Map<String, VolunteerOption> = emptyMap()
        ): List<AnimalRecord> {
            val selectedTagClean = filter.selectedTag?.trim()?.trimStart('#')?.lowercase().orEmpty()
            val selectedVolUid = filter.selectedVolunteerUid?.trim().orEmpty()
            val volQueryClean = filter.volunteerQuery.trim().lowercase(Locale.ROOT)
            val tokens = filter.searchQuery
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }

            return allAnimals.filter { animal ->
                val matchesStatus = filter.status == null || animal.resolvedStatus() == filter.status
                val matchesSpecies = filter.species == null || animal.resolvedSpecies() == filter.species
                val matchesSex = filter.sex == null || animal.resolvedSex() == filter.sex
                val matchesUrgent = !filter.urgentOnly || animal.urgentAdoption
                val matchesUnverified = !filter.unverifiedOnly || !animal.createdByApprovedUser
                val matchesSelectedTag = selectedTagClean.isEmpty() ||
                    animal.tags.any { it.trim().trimStart('#').equals(selectedTagClean, ignoreCase = true) }
                val matchesSterilization = filter.sterilizationStatus == null ||
                    animal.resolvedSterilizationStatus() == filter.sterilizationStatus

                val matchesMyPets = !filter.myPetsOnly ||
                    (!currentUserId.isNullOrBlank() && animal.createdByUid == currentUserId)
                val matchesSelectedVolunteer = selectedVolUid.isEmpty() ||
                    animal.createdByUid == selectedVolUid
                val matchesVolunteerQuery = volQueryClean.isEmpty() || run {
                    val resolvedVol = volunteerLookup[animal.createdByUid]
                    val effectiveName = animal.createdByName.ifBlank { resolvedVol?.displayName.orEmpty() }
                    val effectiveEmail = animal.createdByEmail.ifBlank { resolvedVol?.email.orEmpty() }
                    val label = formatVolunteerDisplay(effectiveName, effectiveEmail).lowercase(Locale.ROOT)
                    effectiveName.lowercase(Locale.ROOT).contains(volQueryClean) ||
                        effectiveEmail.lowercase(Locale.ROOT).contains(volQueryClean) ||
                        label.contains(volQueryClean)
                }

                val matchesQuery = tokens.isEmpty() || tokens.all { rawToken ->
                    val token = rawToken.lowercase()
                    val tagToken = token.trimStart('#')
                    val matchesName = animal.name.lowercase().contains(token)
                    val matchesTag = if (tagToken.isEmpty() && token.startsWith("#")) {
                        animal.tags.isNotEmpty() || animal.tagNumber.isNotBlank()
                    } else {
                        tagToken.isNotEmpty() && (
                            animal.tags.any { it.lowercase().contains(tagToken) } ||
                                animal.tagNumber.lowercase().contains(tagToken)
                            )
                    }
                    val formattedCoords = String.format(
                        Locale.US,
                        "%.4f, %.4f",
                        animal.safeLatitude(),
                        animal.safeLongitude()
                    )
                    val matchesLocation = animal.locationLabel.lowercase().contains(token) ||
                        animal.shelterName.lowercase().contains(token) ||
                        animal.adopterAddress.lowercase().contains(token) ||
                        animal.fosterAddress.lowercase().contains(token) ||
                        formattedCoords.contains(token)
                    val matchesNotes = animal.healthNotes.lowercase().contains(token)
                    val matchesAdopter = animal.adopterName.lowercase().contains(token) ||
                        animal.adopterPhone.lowercase().contains(token) ||
                        animal.adopterAddress.lowercase().contains(token) ||
                        animal.fosterName.lowercase().contains(token) ||
                        animal.fosterPhone.lowercase().contains(token) ||
                        animal.fosterAddress.lowercase().contains(token)

                    when (filter.searchScope) {
                        SearchScope.NAME -> matchesName
                        SearchScope.TAG -> matchesTag
                        SearchScope.LOCATION -> matchesLocation
                        SearchScope.ALL -> matchesName || matchesTag || matchesLocation || matchesNotes || matchesAdopter
                    }
                }
                !animal.isArchived &&
                    matchesStatus &&
                    matchesSpecies &&
                    matchesSex &&
                    matchesUrgent &&
                    matchesUnverified &&
                    matchesSelectedTag &&
                    matchesSterilization &&
                    matchesMyPets &&
                    matchesSelectedVolunteer &&
                    matchesVolunteerQuery &&
                    matchesQuery
            }
        }

        private fun animalRecencySec(animal: AnimalRecord): Long =
            animal.updatedAt?.seconds ?: animal.createdAt?.seconds ?: 0L

        internal fun sortAnimals(
            animals: List<AnimalRecord>,
            sortBy: AnimalSortOption
        ): List<AnimalRecord> {
            return when (sortBy) {
                AnimalSortOption.NEWEST -> animals.sortedWith(
                    compareByDescending<AnimalRecord> { animalRecencySec(it) }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                        .thenBy { it.id }
                )
                AnimalSortOption.OLDEST -> animals.sortedWith(
                    compareBy<AnimalRecord> { animalRecencySec(it) }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                        .thenBy { it.id }
                )
                AnimalSortOption.VOLUNTEER_ASC -> animals.sortedWith(
                    Comparator { a, b ->
                        val labelA = a.formattedVolunteerLabel().trim().lowercase(Locale.ROOT)
                        val labelB = b.formattedVolunteerLabel().trim().lowercase(Locale.ROOT)
                        val emptyCmp = labelA.isEmpty().compareTo(labelB.isEmpty())
                        if (emptyCmp != 0) return@Comparator emptyCmp
                        val volCmp = labelA.compareTo(labelB)
                        if (volCmp != 0) return@Comparator volCmp
                        val timeCmp = animalRecencySec(b).compareTo(animalRecencySec(a))
                        if (timeCmp != 0) return@Comparator timeCmp
                        val nameCmp = a.name.lowercase(Locale.ROOT).compareTo(b.name.lowercase(Locale.ROOT))
                        if (nameCmp != 0) return@Comparator nameCmp
                        a.id.compareTo(b.id)
                    }
                )
                AnimalSortOption.VOLUNTEER_DESC -> animals.sortedWith(
                    Comparator { a, b ->
                        val labelA = a.formattedVolunteerLabel().trim().lowercase(Locale.ROOT)
                        val labelB = b.formattedVolunteerLabel().trim().lowercase(Locale.ROOT)
                        val emptyCmp = labelA.isEmpty().compareTo(labelB.isEmpty())
                        if (emptyCmp != 0) return@Comparator emptyCmp
                        val volCmp = labelB.compareTo(labelA)
                        if (volCmp != 0) return@Comparator volCmp
                        val timeCmp = animalRecencySec(b).compareTo(animalRecencySec(a))
                        if (timeCmp != 0) return@Comparator timeCmp
                        val nameCmp = a.name.lowercase(Locale.ROOT).compareTo(b.name.lowercase(Locale.ROOT))
                        if (nameCmp != 0) return@Comparator nameCmp
                        a.id.compareTo(b.id)
                    }
                )
            }
        }

        internal fun filterAndSortAnimals(
            allAnimals: List<AnimalRecord>,
            filter: AnimalFilters,
            currentUserId: String? = null,
            volunteerLookup: Map<String, VolunteerOption> = emptyMap()
        ): List<AnimalRecord> = sortAnimals(
            filterAnimals(allAnimals, filter, currentUserId, volunteerLookup),
            filter.sortBy
        )

        internal fun canEditAnimal(role: UserRole, currentUserId: String, animal: AnimalRecord): Boolean =
            role == UserRole.ADMIN || (
                role == UserRole.VOLUNTEER &&
                    animal.resolvedStatus() != AnimalStatus.PLACED &&
                    (animal.createdByUid == currentUserId || animal.createdByUid.isBlank())
                )

        internal fun canDeleteAnimal(role: UserRole, currentUserId: String, animal: AnimalRecord): Boolean =
            role == UserRole.ADMIN

        internal fun canChangeStatus(role: UserRole, animal: AnimalRecord): Boolean =
            role.canWrite() && (animal.resolvedStatus() != AnimalStatus.PLACED || role == UserRole.ADMIN)

        internal fun resolveSafeUserRole(
            profile: UserProfile?,
            authEmail: String?,
            isEmailVerified: Boolean
        ): UserRole = when {
            isEmailVerified && isPermanentAdminEmail(authEmail) -> UserRole.ADMIN
            profile != null -> profile.resolvedRole()
            isEmailVerified && isBootstrappedAdminEmail(authEmail) -> UserRole.ADMIN
            else -> UserRole.VIEWER
        }

        internal fun resolveAccountAccessState(
            profile: UserProfile?,
            authEmail: String?,
            isEmailVerified: Boolean
        ): AccountAccessState = when {
            isEmailVerified && isBootstrappedAdminEmail(authEmail) -> AccountAccessState.APPROVED
            profile == null -> AccountAccessState.LOADING
            else -> when (profile.resolvedStatus()) {
                UserStatus.APPROVED -> AccountAccessState.APPROVED
                UserStatus.PENDING -> AccountAccessState.PENDING
                UserStatus.BLOCKED -> AccountAccessState.BLOCKED
            }
        }
    }
}
