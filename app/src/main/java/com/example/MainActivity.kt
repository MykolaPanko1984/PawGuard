package com.example

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ConnectivityMonitor
import com.example.data.DeepLinkParser
import com.example.data.LanguagePreferences
import com.example.data.LanguagePreferencesContract
import com.example.data.LocationFetcher
import com.example.data.MedicalCardAiService
import com.example.data.PawGuardRepository
import com.example.firebase.FirebaseEmulatorConfig
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutGoogle
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.localization.LocalAppStrings
import com.example.localization.stringsFor
import com.example.model.AccountAccessState
import com.example.model.AnimalRecord
import com.example.model.UiState
import com.example.ui.components.AboutAppDialog
import com.example.ui.components.LanguageTogglePill
import com.example.ui.components.WelcomeVerificationModal
import com.example.ui.components.ApprovedAccountSyncStatusChip
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AlertsProfileScreen
import com.example.ui.screens.AnimalDetailScreen
import com.example.ui.screens.AnimalEditorScreen
import com.example.ui.screens.AnimalsListScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BlockedAccountScreen
import com.example.ui.screens.RescueMapScreen
import com.example.data.DirectAnimalLookupResult
import com.example.ui.components.DirectAnimalLookupStateView
import com.example.ui.components.UndoArchiveToastBar
import com.example.ui.theme.PawGuardTheme
import com.example.ui.theme.StatusShelterBg
import com.example.ui.theme.StatusShelterYellow
import com.example.viewmodel.PawGuardSubScreen
import com.example.viewmodel.PawGuardTab
import com.example.viewmodel.PawGuardViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Activity-scoped holder for the authenticated session's [ViewModelStore].
 *
 * Preserves [PawGuardViewModel] across configuration changes (e.g. screen rotation) while
 * guaranteeing complete teardown on sign-out or account switch. Without clearing the store on
 * sign-out, re-logging in with the same UID reuses a stale ViewModel whose Firestore snapshot
 * listeners terminated with PERMISSION_DENIED during sign-out, trapping the user on an infinite
 * loading spinner.
 */
internal class SessionStoreViewModel : ViewModel() {
    private var activeUid: String? = null
    private var childStore: ViewModelStore? = null

    fun storeOwnerFor(uid: String): ViewModelStoreOwner {
        if (activeUid != uid || childStore == null) {
            childStore?.clear()
            childStore = ViewModelStore()
            activeUid = uid
        }
        val store = checkNotNull(childStore)
        return object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
    }

    fun clearSession() {
        if (childStore == null && activeUid == null) return
        childStore?.clear()
        childStore = null
        activeUid = null
    }

    override fun onCleared() {
        clearSession()
        super.onCleared()
    }
}

class MainActivity : ComponentActivity() {
    private val deepLinkAnimalIdState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // STEP 1: Configure debug-only Firebase Emulators (if enabled) or App Check BEFORE UI/Firebase calls
        val usingEmulators = FirebaseEmulatorConfig.configureFirebaseEmulators(this, intent)
        if (!usingEmulators) {
            configureAppCheck(this, intent)
        }
        deepLinkAnimalIdState.value = extractDeepLinkAnimalId(intent)

        setContent {
            PawGuardTheme {
                PawGuardAppRoot(
                    deepLinkAnimalId = deepLinkAnimalIdState.value,
                    onDeepLinkConsumed = { deepLinkAnimalIdState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLinkAnimalId(intent)?.let { targetId ->
            deepLinkAnimalIdState.value = targetId
        }
    }

    companion object {
        fun extractDeepLinkAnimalId(intent: Intent?): String? =
            DeepLinkParser.extractAnimalId(intent)
    }
}

@Composable
private fun PawGuardAppRoot(
    deepLinkAnimalId: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val languagePreferences = remember(context) { LanguagePreferences(context.applicationContext) }
    val language by languagePreferences.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.EN)
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    PawGuardSessionGate(
        currentUserId = currentUser?.uid,
        language = language,
        languagePreferences = languagePreferences,
        deepLinkAnimalId = deepLinkAnimalId,
        onDeepLinkConsumed = onDeepLinkConsumed,
        onLanguageChange = { lang ->
            scope.launch { languagePreferences.setLanguage(lang) }
        },
        onAuthSuccess = { currentUser = Firebase.auth.currentUser }
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PawGuardSessionGate(
    currentUserId: String?,
    language: AppLanguage,
    languagePreferences: LanguagePreferencesContract,
    deepLinkAnimalId: String?,
    onDeepLinkConsumed: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onAuthSuccess: () -> Unit,
    authContentOverride: (@Composable () -> Unit)? = null,
    viewModelProvider: ((String) -> PawGuardViewModel)? = null,
    onShareAnimal: ((AnimalRecord, AppStrings) -> Boolean)? = null,
    locationFetcher: LocationFetcher? = null,
    onSignOutOverride: (() -> Unit)? = null
) {
    val sessionStoreViewModel: SessionStoreViewModel = viewModel()
    val sessionScope = rememberCoroutineScope()

    CompositionLocalProvider(LocalAppStrings provides stringsFor(language)) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .semantics { testTagsAsResourceId = true }
        ) {
            if (currentUserId == null) {
                SideEffect {
                    sessionStoreViewModel.clearSession()
                }
                if (authContentOverride != null) {
                    authContentOverride()
                } else {
                    AuthScreen(
                        currentLanguage = language,
                        onLanguageChange = onLanguageChange,
                        onAuthSuccess = onAuthSuccess
                    )
                }
            } else {
                // Scope composition and ViewModel to a per-session ViewModelStore so sign-out or
                // account switches always destroy stale Firestore listeners and start fresh on re-login.
                val sessionStoreOwner = remember(currentUserId, sessionStoreViewModel) {
                    sessionStoreViewModel.storeOwnerFor(currentUserId)
                }
                val sessionViewModelOverride = remember(currentUserId, sessionStoreOwner, viewModelProvider) {
                    viewModelProvider?.invoke(currentUserId)
                }
                key(currentUserId, sessionStoreOwner) {
                    PawGuardAuthenticatedShell(
                        currentUserId = currentUserId,
                        languagePreferences = languagePreferences,
                        deepLinkAnimalId = deepLinkAnimalId,
                        onDeepLinkConsumed = onDeepLinkConsumed,
                        sessionStoreOwner = sessionStoreOwner,
                        sessionScope = sessionScope,
                        onSessionCleared = { sessionStoreViewModel.clearSession() },
                        viewModelOverride = sessionViewModelOverride,
                        onShareAnimal = onShareAnimal,
                        locationFetcher = locationFetcher,
                        onSignOutOverride = onSignOutOverride
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun PawGuardAuthenticatedShell(
    currentUserId: String,
    languagePreferences: LanguagePreferencesContract,
    deepLinkAnimalId: String?,
    onDeepLinkConsumed: () -> Unit,
    sessionStoreOwner: ViewModelStoreOwner? = null,
    sessionScope: CoroutineScope? = null,
    onSessionCleared: () -> Unit = {},
    viewModelOverride: PawGuardViewModel? = null,
    onShareAnimal: ((AnimalRecord, AppStrings) -> Boolean)? = null,
    locationFetcher: LocationFetcher? = null,
    onSignOutOverride: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = sessionScope ?: rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val hostOwner = checkNotNull(LocalViewModelStoreOwner.current) {
        "No ViewModelStoreOwner provided"
    }
    val defaultExtras = (hostOwner as? HasDefaultViewModelProviderFactory)
        ?.defaultViewModelCreationExtras ?: CreationExtras.Empty
    val targetOwner = sessionStoreOwner ?: hostOwner

    val viewModel: PawGuardViewModel = viewModelOverride ?: viewModel(
        viewModelStoreOwner = targetOwner,
        key = currentUserId,
        extras = defaultExtras,
        factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]
                    ?: (context.applicationContext as Application)
                PawGuardViewModel(
                    repository = PawGuardRepository(app),
                    aiService = MedicalCardAiService(),
                    connectivityMonitor = ConnectivityMonitor(app),
                    languagePreferences = languagePreferences,
                    currentUserId = currentUserId,
                    appContext = app
                )
            }
        }
    )

    val animalsState by viewModel.animalsState.collectAsStateWithLifecycle()
    val filteredAnimals by viewModel.filteredAnimals.collectAsStateWithLifecycle()
    val availableTags by viewModel.availableTags.collectAsStateWithLifecycle()
    val availableVolunteers by viewModel.availableVolunteers.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val selectedMedia by viewModel.selectedAnimalMedia.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val userRole by viewModel.currentUserRole.collectAsStateWithLifecycle()
    val accountStatus by viewModel.accountStatus.collectAsStateWithLifecycle()
    val teamUsers by viewModel.teamUsers.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activityLogs.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val syncState by viewModel.syncBadgeState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val quotaExceeded by viewModel.quotaExceeded.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val aiParseState by viewModel.aiParseState.collectAsStateWithLifecycle()
    val voiceParseState by viewModel.voiceParseState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val welcomeModalState by viewModel.welcomeModalState.collectAsStateWithLifecycle()

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val subScreen by viewModel.subScreen.collectAsStateWithLifecycle()
    val editorMediaDrafts by viewModel.editorMediaDrafts.collectAsStateWithLifecycle()

    // PawGuard v1 states
    val teamsMap by viewModel.teamsMap.collectAsStateWithLifecycle()
    val teamsList by viewModel.teamsList.collectAsStateWithLifecycle()
    val userTeamIds by viewModel.userTeamIds.collectAsStateWithLifecycle()
    val catalogMode by viewModel.catalogMode.collectAsStateWithLifecycle()
    val myTeamAnimals by viewModel.myTeamAnimals.collectAsStateWithLifecycle()
    val myTeamLoading by viewModel.myTeamLoading.collectAsStateWithLifecycle()
    val isAreaTruncated by viewModel.isAreaTruncated.collectAsStateWithLifecycle()
    val areaSearchLoading by viewModel.areaSearchLoading.collectAsStateWithLifecycle()
    val areaSearchCooldownUntilMs by viewModel.areaSearchCooldownUntilMs.collectAsStateWithLifecycle()
    val directAnimalState by viewModel.directAnimalState.collectAsStateWithLifecycle()
    val directAnimalLoading by viewModel.directAnimalLoading.collectAsStateWithLifecycle()
    val archivedAnimalsForAdmin by viewModel.archivedAnimalsForAdmin.collectAsStateWithLifecycle()
    val archivedLoading by viewModel.archivedLoading.collectAsStateWithLifecycle()
    val showArchivedInAdmin by viewModel.showArchivedInAdmin.collectAsStateWithLifecycle()
    val adminEmailLookupResult by viewModel.adminEmailLookupResult.collectAsStateWithLifecycle()
    val adminEmailLookupPerformed by viewModel.adminEmailLookupPerformed.collectAsStateWithLifecycle()
    val undoArchiveBanner by viewModel.undoArchiveBanner.collectAsStateWithLifecycle()
    val displayedBaseAnimals by viewModel.displayedBaseAnimals.collectAsStateWithLifecycle()

    val performSignOut: () -> Unit = {
        viewModel.clearSessionState()
        if (onSignOutOverride != null) {
            onSessionCleared()
            onSignOutOverride()
        } else {
            scope.launch {
                viewModel.flushPendingWrites()
                signOutGoogle(
                    credentialManager = credentialManager,
                    scope = scope,
                    onBeforeSignOut = {
                        viewModel.clearSessionState()
                        onSessionCleared()
                    },
                    onSignOutComplete = {
                        onSessionCleared()
                    }
                )
            }
        }
    }

    // Immediate lockout: render dedicated Blocked Account screen with zero app chrome or data
    if (accountStatus == AccountAccessState.BLOCKED) {
        BlockedAccountScreen(
            userProfile = userProfile,
            currentLanguage = language,
            onLanguageChange = { viewModel.setLanguage(it) },
            onSignOut = performSignOut
        )
        return
    }

    if (accountStatus == AccountAccessState.LOADING) {
        var showLoadingFallback by remember { mutableStateOf(false) }
        LaunchedEffect(currentUserId) {
            delay(8_000L)
            showLoadingFallback = true
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .testTag("account_loading_state")
        ) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text(strings.loadingData, style = MaterialTheme.typography.bodyMedium)
            if (showLoadingFallback) {
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            showLoadingFallback = false
                            viewModel.retryLoadAnimals()
                        },
                        modifier = Modifier.testTag("account_loading_retry_button")
                    ) {
                        Text(strings.retry)
                    }
                    TextButton(
                        onClick = performSignOut,
                        modifier = Modifier.testTag("account_loading_sign_out_button")
                    ) {
                        Text(strings.signOut)
                    }
                }
            }
        }
        return
    }

    val isPendingUser = accountStatus == AccountAccessState.PENDING

    LaunchedEffect(isPendingUser, currentTab) {
        if (isPendingUser && currentTab == PawGuardTab.ADMIN) {
            viewModel.selectTab(PawGuardTab.ANIMALS)
        }
    }

    LaunchedEffect(deepLinkAnimalId, isPendingUser) {
        if (!deepLinkAnimalId.isNullOrBlank() && !isPendingUser) {
            viewModel.handleDeepLinkAnimalId(deepLinkAnimalId)
            onDeepLinkConsumed()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val editorSaveError by viewModel.editorSaveError.collectAsStateWithLifecycle()
    LaunchedEffect(subScreen) {
        if (subScreen is PawGuardSubScreen.Editor) {
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { msg ->
            val onEditorWithInlineError =
                viewModel.subScreen.value is PawGuardSubScreen.Editor &&
                    viewModel.editorSaveError.value == msg
            if (!onEditorWithInlineError) {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    val allAnimals = (animalsState as? UiState.Success)?.data ?: emptyList()
    val unreadAlerts = notifications.count { !it.read }

    // Sub-screens (Full-screen Detail & Editor with BackHandler)
    when (val screen = subScreen) {
        is PawGuardSubScreen.Detail -> {
            when (val direct = directAnimalState) {
                is DirectAnimalLookupResult.PermissionDenied,
                is DirectAnimalLookupResult.NotFound,
                is DirectAnimalLookupResult.Unavailable -> {
                    DirectAnimalLookupStateView(
                        result = direct,
                        isLoading = directAnimalLoading,
                        onBackToMap = {
                            viewModel.closeSubScreen()
                            viewModel.selectTab(PawGuardTab.MAP)
                        },
                        onRetry = { viewModel.retryDirectAnimalLookup() }
                    )
                    return
                }
                is DirectAnimalLookupResult.Ok -> {
                    val liveMatch = if (direct.animal.isArchived) {
                        null
                    } else {
                        allAnimals.firstOrNull { it.id == direct.animal.id }
                            ?: myTeamAnimals.firstOrNull { it.id == direct.animal.id }
                    }
                    val target = liveMatch ?: direct.animal
                    LaunchedEffect(target.id) { viewModel.selectAnimal(target.id) }
                    AnimalDetailScreen(
                        animal = target,
                        mediaItems = selectedMedia,
                        userRole = userRole,
                        currentUserId = currentUserId,
                        onBack = { viewModel.closeSubScreen() },
                        onEdit = {
                            viewModel.openEditor(target.id, target.latitude, target.longitude)
                        },
                        onDelete = {
                            viewModel.deleteAnimal(target) {
                                viewModel.closeSubScreen()
                            }
                        },
                        onStatusChange = { newStatus ->
                            viewModel.updateStatus(target, newStatus)
                        },
                        onShowMessage = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        onStatusWithShelterChange = { newStatus, shelter ->
                            viewModel.updateStatus(target, newStatus, shelter)
                        },
                        onStatusWithAdopterChange = { newStatus, name, phone, address ->
                            viewModel.updateStatus(
                                animal = target,
                                newStatus = newStatus,
                                adopterName = name,
                                adopterPhone = phone,
                                adopterAddress = address
                            )
                        },
                        onStatusWithFosterChange = { newStatus, name, phone, address ->
                            viewModel.updateStatus(
                                animal = target,
                                newStatus = newStatus,
                                fosterName = name,
                                fosterPhone = phone,
                                fosterAddress = address
                            )
                        },
                        onShareAnimal = onShareAnimal,
                        onTagClick = { tag -> viewModel.openAnimalsFilteredByTag(tag) },
                        snackbarHostState = snackbarHostState,
                        userTeamIds = userTeamIds,
                        teamsMap = teamsMap,
                        onClaimToTeam = { teamId -> viewModel.claimAnimalToTeam(target.id, teamId) },
                        onReleaseFromTeam = { viewModel.releaseAnimalFromTeam(target.id) },
                        onMarkDuplicate = {
                            viewModel.markAnimalAsDuplicate(target) {
                                viewModel.closeSubScreen()
                            }
                        }
                    )
                    return
                }
                null -> {
                    if (directAnimalLoading) {
                        DirectAnimalLookupStateView(
                            result = null,
                            isLoading = true,
                            onBackToMap = {
                                viewModel.closeSubScreen()
                                viewModel.selectTab(PawGuardTab.MAP)
                            },
                            onRetry = { viewModel.retryDirectAnimalLookup() }
                        )
                        return
                    }
                    val target = allAnimals.firstOrNull { it.id == screen.animalId }
                        ?: myTeamAnimals.firstOrNull { it.id == screen.animalId }
                    if (target != null) {
                        LaunchedEffect(target.id) { viewModel.selectAnimal(target.id) }
                        AnimalDetailScreen(
                            animal = target,
                            mediaItems = selectedMedia,
                            userRole = userRole,
                            currentUserId = currentUserId,
                            onBack = { viewModel.closeSubScreen() },
                            onEdit = {
                                viewModel.openEditor(target.id, target.latitude, target.longitude)
                            },
                            onDelete = {
                                viewModel.deleteAnimal(target) {
                                    viewModel.closeSubScreen()
                                }
                            },
                            onStatusChange = { newStatus ->
                                viewModel.updateStatus(target, newStatus)
                            },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            onStatusWithShelterChange = { newStatus, shelter ->
                                viewModel.updateStatus(target, newStatus, shelter)
                            },
                            onStatusWithAdopterChange = { newStatus, name, phone, address ->
                                viewModel.updateStatus(
                                    animal = target,
                                    newStatus = newStatus,
                                    adopterName = name,
                                    adopterPhone = phone,
                                    adopterAddress = address
                                )
                            },
                            onStatusWithFosterChange = { newStatus, name, phone, address ->
                                viewModel.updateStatus(
                                    animal = target,
                                    newStatus = newStatus,
                                    fosterName = name,
                                    fosterPhone = phone,
                                    fosterAddress = address
                                )
                            },
                            onShareAnimal = onShareAnimal,
                            onTagClick = { tag -> viewModel.openAnimalsFilteredByTag(tag) },
                            snackbarHostState = snackbarHostState,
                            userTeamIds = userTeamIds,
                            teamsMap = teamsMap,
                            onClaimToTeam = { teamId -> viewModel.claimAnimalToTeam(target.id, teamId) },
                            onReleaseFromTeam = { viewModel.releaseAnimalFromTeam(target.id) },
                            onMarkDuplicate = {
                                viewModel.markAnimalAsDuplicate(target) {
                                    viewModel.closeSubScreen()
                                }
                            }
                        )
                        return
                    } else if (animalsState is UiState.Success) {
                        LaunchedEffect(screen.animalId) { viewModel.closeSubScreen() }
                    }
                }
            }
        }
        is PawGuardSubScreen.Editor -> {
            val existing = screen.animalId?.let { id ->
                (directAnimalState as? DirectAnimalLookupResult.Ok)?.animal?.takeIf { it.id == id }
                    ?: allAnimals.firstOrNull { it.id == id }
                    ?: myTeamAnimals.firstOrNull { it.id == id }
            }
            LaunchedEffect(screen.animalId) { viewModel.selectAnimal(screen.animalId) }
            key(screen.animalId ?: "new-animal") {
                val editorSnackbarHostState = remember { SnackbarHostState() }
                AnimalEditorScreen(
                    existingAnimal = existing,
                    existingMedia = if (existing != null) selectedMedia else emptyList(),
                    initialLat = screen.lat,
                    initialLon = screen.lon,
                    aiParseState = aiParseState,
                    isSaving = isSaving,
                onParseMedicalCard = { uri, mime, fileName ->
                    viewModel.parseMedicalCardWithAi(uri, mime, fileName)
                },
                onResetAiState = { viewModel.resetAiParseState() },
                onSave = { updatedRecord, drafts, existingPhotos, existingVideos ->
                    viewModel.saveAnimal(
                        existingAnimal = existing,
                        updatedRecord = updatedRecord,
                        newMediaDrafts = drafts,
                        existingPhotoCount = existingPhotos,
                        existingVideoCount = existingVideos
                    ) { savedId ->
                        viewModel.resetAiParseState()
                        viewModel.resetVoiceParseState()
                        if (isPendingUser) {
                            viewModel.closeSubScreen()
                        } else {
                            viewModel.openDetail(savedId)
                        }
                    }
                },
                onBack = {
                    viewModel.closeSubScreen(returnToDetailId = existing?.id)
                },
                draftMedia = editorMediaDrafts,
                onAddDraftMedia = { draft, existingPhotosCount ->
                    viewModel.addEditorDraft(draft, existingPhotosCount)
                },
                onRemoveDraftMedia = { draft ->
                    viewModel.removeEditorDraft(draft)
                },
                onShowMessage = { msg ->
                    scope.launch { editorSnackbarHostState.showSnackbar(msg) }
                },
                voiceParseState = voiceParseState,
                onParseVoiceTranscript = { transcript ->
                    viewModel.parseVoiceIntakeWithAi(transcript)
                },
                onResetVoiceState = { viewModel.resetVoiceParseState() },
                onReplaceMedicalCardDrafts = { pages ->
                    viewModel.replaceEditorMedicalCardDrafts(pages)
                },
                onSaveWithRemovals = { updatedRecord, drafts, existingPhotos, existingVideos, removedIds, removedPaths ->
                    viewModel.saveAnimal(
                        existingAnimal = existing,
                        updatedRecord = updatedRecord,
                        newMediaDrafts = drafts,
                        existingPhotoCount = existingPhotos,
                        existingVideoCount = existingVideos,
                        removedMediaIds = removedIds,
                        removedLocalPaths = removedPaths
                    ) { savedId ->
                        viewModel.resetAiParseState()
                        viewModel.resetVoiceParseState()
                        if (isPendingUser) {
                            viewModel.closeSubScreen()
                        } else {
                            viewModel.openDetail(savedId)
                        }
                    }
                },
                    userRole = userRole,
                    currentUserId = currentUserId,
                    saveError = editorSaveError,
                    snackbarHostState = editorSnackbarHostState,
                    isPendingUser = isPendingUser,
                    userTeamIds = userTeamIds,
                    teamsMap = teamsMap
                )
            }
            return
        }
        PawGuardSubScreen.None -> Unit
    }

    val navItems = buildList {
        add(NavTabItem(PawGuardTab.MAP, strings.navMap, Icons.Filled.Map, Icons.Outlined.Map, 0))
        add(NavTabItem(PawGuardTab.ANIMALS, strings.navAnimals, Icons.Filled.Pets, Icons.Outlined.Pets, 0))
        if (!isPendingUser) {
            add(NavTabItem(PawGuardTab.ADMIN, strings.navAdmin, Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, 0))
        }
        add(NavTabItem(PawGuardTab.ALERTS, strings.navAlerts, Icons.Filled.Notifications, Icons.Outlined.Notifications, unreadAlerts))
    }

    var showAboutDialog by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showAboutDialog = true }
                                    .minimumInteractiveComponentSize()
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                                    .testTag("topbar_about_app_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Pets,
                                    contentDescription = strings.aboutIconTooltip,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = strings.appName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("topbar_app_title")
                                )
                            }
                        },
                        actions = {
                            ApprovedAccountSyncStatusChip(
                                accountStatus = accountStatus,
                                syncState = syncState,
                                compact = true
                            )
                            Spacer(Modifier.width(4.dp))
                            LanguageTogglePill(
                                currentLanguage = language,
                                onLanguageChange = { viewModel.setLanguage(it) }
                            )
                            IconButton(
                                onClick = performSignOut,
                                modifier = Modifier.testTag("topbar_logout_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = strings.topBarLogoutLabel,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                    if (accountStatus == AccountAccessState.APPROVED && !isOnline) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StatusShelterBg)
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("offline_mode_banner")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = StatusShelterYellow,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.offlineBannerMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusShelterYellow,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (quotaExceeded) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StatusShelterBg)
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("quota_exceeded_banner")
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = StatusShelterYellow,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.quotaExceededBannerMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusShelterYellow,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { viewModel.retryLoadAnimals() },
                                modifier = Modifier.testTag("quota_retry_button")
                            ) {
                                Text(
                                    text = strings.retry,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    if (item.badgeCount > 0) {
                                        BadgedBox(badge = { Badge { Text(item.badgeCount.toString()) } }) {
                                            Icon(
                                                if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    }
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("nav_tab_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    if (item.badgeCount > 0) {
                                        BadgedBox(badge = { Badge { Text(item.badgeCount.toString()) } }) {
                                            Icon(
                                                if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    }
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("rail_tab_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (val state = animalsState) {
                        UiState.Loading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                CircularProgressIndicator()
                                Spacer(Modifier.size(12.dp))
                                Text(strings.loadingData, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is UiState.Error -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp)
                            ) {
                                Text(
                                    text = state.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyLarge,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(
                                    onClick = { viewModel.retryLoadAnimals() },
                                    modifier = Modifier.testTag("error_retry_btn")
                                ) {
                                    Text(strings.retry)
                                }
                            }
                        }
                        is UiState.Success -> {
                            when (currentTab) {
                                PawGuardTab.MAP -> RescueMapScreen(
                                    animals = filteredAnimals,
                                    filters = filters,
                                    userRole = userRole,
                                    onStatusFilterChange = { viewModel.setStatusFilter(it) },
                                    onToggleUrgentOnly = { viewModel.toggleUrgentOnly() },
                                    onUpdateAnimalStatus = { animal, st -> viewModel.updateStatus(animal, st) },
                                    onOpenAnimalDetail = { animal -> viewModel.openDetail(animal.id) },
                                    onAddAnimalAtLocation = { lat, lon ->
                                        viewModel.openEditor(null, lat, lon)
                                    },
                                    onShowMessage = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    onUpdateAnimalStatusWithShelter = { animal, st, shelter ->
                                        viewModel.updateStatus(animal, st, shelter)
                                    },
                                    onShareAnimal = onShareAnimal,
                                    locationFetcher = locationFetcher,
                                    totalAnimalsCount = allAnimals.size,
                                    availableTags = availableTags,
                                    onSearchChange = { viewModel.setSearchQuery(it) },
                                    onSearchScopeChange = { viewModel.setSearchScope(it) },
                                    onSelectedTagChange = { viewModel.setSelectedTag(it) },
                                    onClearFilters = { viewModel.clearAllFilters() },
                                    isPendingUser = isPendingUser,
                                    onToggleUnverifiedOnly = { viewModel.toggleUnverifiedOnly() },
                                    availableVolunteers = availableVolunteers,
                                    onSelectVolunteer = { viewModel.selectVolunteer(it) },
                                    onVolunteerQueryChange = { viewModel.setVolunteerQuery(it) },
                                    onToggleMyPetsOnly = { viewModel.toggleMyPetsOnly() },
                                    onSterilizationFilterChange = { viewModel.setSterilizationFilter(it) },
                                    onSexFilterChange = { viewModel.setSexFilter(it) },
                                    onSortChange = { viewModel.setSortOption(it) },
                                    onUpdateAnimalStatusWithAdopter = { animal, st, name, phone, address ->
                                        viewModel.updateStatus(
                                            animal = animal,
                                            newStatus = st,
                                            adopterName = name,
                                            adopterPhone = phone,
                                            adopterAddress = address
                                        )
                                    },
                                    onUpdateAnimalStatusWithFoster = { animal, st, name, phone, address ->
                                        viewModel.updateStatus(
                                            animal = animal,
                                            newStatus = st,
                                            fosterName = name,
                                            fosterPhone = phone,
                                            fosterAddress = address
                                        )
                                    },
                                    onUpdateAnimalLocation = { animal, lat, lon, onComplete ->
                                        viewModel.updateAnimalLocation(animal, lat, lon, onComplete)
                                    },
                                    onMapCenterUpdated = { lat, lon ->
                                        viewModel.updateLastMapCenter(lat, lon)
                                    },
                                    userTeamIds = userTeamIds,
                                    teamsMap = teamsMap,
                                    catalogMode = catalogMode,
                                    onCatalogModeChange = { viewModel.setCatalogMode(it) },
                                    isAreaTruncated = isAreaTruncated,
                                    areaSearchLoading = areaSearchLoading,
                                    areaSearchCooldownUntilMs = areaSearchCooldownUntilMs,
                                    onSearchPublicArea = { lat, lon, radius ->
                                        viewModel.searchPublicArea(lat, lon, radius)
                                    },
                                    myTeamLoading = myTeamLoading
                                )
                                PawGuardTab.ANIMALS -> AnimalsListScreen(
                                    animals = filteredAnimals,
                                    totalAnimalsCount = displayedBaseAnimals.size,
                                    filters = filters,
                                    userRole = userRole,
                                    isExporting = isExporting,
                                    onSearchChange = { viewModel.setSearchQuery(it) },
                                    onStatusFilterChange = { viewModel.setStatusFilter(it) },
                                    onSpeciesFilterChange = { viewModel.setSpeciesFilter(it) },
                                    onToggleUrgentOnly = { viewModel.toggleUrgentOnly() },
                                    onUpdateAnimalStatus = { animal, st -> viewModel.updateStatus(animal, st) },
                                    onOpenAnimalDetail = { animal -> viewModel.openDetail(animal.id) },
                                    onAddAnimal = {
                                        viewModel.openEditor(null)
                                    },
                                    onExportCsv = { viewModel.exportCsv(context, filteredAnimals) },
                                    onExportPdf = { viewModel.exportPdf(context, filteredAnimals) },
                                    onUpdateAnimalStatusWithShelter = { animal, st, shelter ->
                                        viewModel.updateStatus(animal, st, shelter)
                                    },
                                    onShareAnimal = onShareAnimal,
                                    availableTags = availableTags,
                                    onSearchScopeChange = { viewModel.setSearchScope(it) },
                                    onSelectedTagChange = { viewModel.setSelectedTag(it) },
                                    onClearFilters = { viewModel.clearAllFilters() },
                                    isPendingUser = isPendingUser,
                                    onToggleUnverifiedOnly = { viewModel.toggleUnverifiedOnly() },
                                    availableVolunteers = availableVolunteers,
                                    onSelectVolunteer = { viewModel.selectVolunteer(it) },
                                    onVolunteerQueryChange = { viewModel.setVolunteerQuery(it) },
                                    onToggleMyPetsOnly = { viewModel.toggleMyPetsOnly() },
                                    onSterilizationFilterChange = { viewModel.setSterilizationFilter(it) },
                                    onSexFilterChange = { viewModel.setSexFilter(it) },
                                    onSortChange = { viewModel.setSortOption(it) },
                                    onUpdateAnimalStatusWithAdopter = { animal, st, name, phone, address ->
                                        viewModel.updateStatus(
                                            animal = animal,
                                            newStatus = st,
                                            adopterName = name,
                                            adopterPhone = phone,
                                            adopterAddress = address
                                        )
                                    },
                                    onUpdateAnimalStatusWithFoster = { animal, st, name, phone, address ->
                                        viewModel.updateStatus(
                                            animal = animal,
                                            newStatus = st,
                                            fosterName = name,
                                            fosterPhone = phone,
                                            fosterAddress = address
                                        )
                                    },
                                    userTeamIds = userTeamIds,
                                    teamsMap = teamsMap,
                                    catalogMode = catalogMode,
                                    onCatalogModeChange = { viewModel.setCatalogMode(it) },
                                    myTeamLoading = myTeamLoading
                                )
                                PawGuardTab.ADMIN -> AdminDashboardScreen(
                                    animals = allAnimals,
                                    users = teamUsers,
                                    activityLogs = activityLogs,
                                    currentUserRole = userRole,
                                    currentUserId = currentUserId,
                                    isExporting = isExporting,
                                    onUpdateUserRole = { target, newRole ->
                                        viewModel.updateUserRole(target, newRole)
                                    },
                                    onExportPdf = { viewModel.exportPdf(context, allAnimals) },
                                    onExportCsv = { viewModel.exportCsv(context, allAnimals) },
                                    onApproveUser = { target -> viewModel.approveUser(target) },
                                    onBlockUser = { target, reason -> viewModel.blockUser(target, reason) },
                                    onUnblockUser = { target -> viewModel.unblockUser(target) },
                                    teams = teamsList,
                                    archivedAnimals = archivedAnimalsForAdmin,
                                    archivedLoading = archivedLoading,
                                    showArchived = showArchivedInAdmin,
                                    emailLookupResult = adminEmailLookupResult,
                                    emailLookupPerformed = adminEmailLookupPerformed,
                                    onCreateTeam = { id, name -> viewModel.createTeam(id, name) },
                                    onCreateTeamWithResult = { id, name, onResult ->
                                        viewModel.createTeam(id, name, onResult)
                                    },
                                    onUpdateTeam = { id, name, active -> viewModel.updateTeam(id, name, active) },
                                    onUpdateUserTeams = { target, ids -> viewModel.updateUserTeams(target, ids) },
                                    onToggleShowArchived = { viewModel.toggleAdminArchivedView() },
                                    onRestoreArchivedAnimal = { animal -> viewModel.restoreArchivedAnimal(animal) },
                                    onLookupUserByEmail = { email -> viewModel.lookupUserByExactEmail(email) },
                                    onClearEmailLookup = { viewModel.clearAdminEmailLookup() }
                                )
                                PawGuardTab.ALERTS -> AlertsProfileScreen(
                                    userProfile = userProfile,
                                    userRole = userRole,
                                    currentLanguage = language,
                                    syncState = syncState,
                                    notifications = notifications,
                                    onLanguageChange = { viewModel.setLanguage(it) },
                                    onMarkAllRead = { viewModel.markAllNotificationsRead() },
                                    onNotificationClick = { alert ->
                                        viewModel.markNotificationRead(alert.id)
                                        if (allAnimals.any { it.id == alert.animalId }) {
                                            viewModel.openDetail(alert.animalId)
                                        }
                                    },
                                    onSignOut = performSignOut,
                                    isPendingUser = isPendingUser
                                )
                            }
                        }
                    }

                    undoArchiveBanner?.let { banner ->
                        UndoArchiveToastBar(
                            banner = banner,
                            onUndo = { viewModel.undoMarkDuplicate() },
                            onDismiss = { viewModel.dismissUndoArchiveBanner() },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }

    if (showAboutDialog) {
        AboutAppDialog(onDismiss = { showAboutDialog = false })
    }

    if (welcomeModalState.visible) {
        WelcomeVerificationModal(
            state = welcomeModalState,
            onDismiss = { viewModel.dismissWelcomeVerificationModal() }
        )
    }
}

private data class NavTabItem(
    val tab: PawGuardTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int
)
