package com.example.fakes

import android.content.Context
import android.net.Uri
import com.example.data.AnimalsSnapshotResult
import com.example.data.AuthIdentityProvider
import com.example.data.AuthUserIdentity
import com.example.data.ConnectivitySource
import com.example.data.LanguagePreferencesContract
import com.example.data.MedicalCardAiContract
import com.example.data.DirectAnimalLookupResult
import com.example.data.GeoQueryMergeResult
import com.example.data.LegacyMigrationReport
import com.example.data.PawGuardRepositoryContract
import com.example.data.ReportExportContract
import com.example.data.TeamBadgeInfo
import com.example.data.V1AnimalsQueryResult
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.model.ActivityAction
import com.example.model.ActivityLog
import com.example.model.AnimalMedia
import com.example.model.AnimalRecord
import com.example.model.AnimalStatus
import com.example.model.ParsedMedicalCard
import com.example.model.ParsedVoiceIntake
import com.example.model.PendingMediaDraft
import com.example.model.Team
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.model.WriteOutcome
import com.example.model.buildNextUpdateHistory
import com.example.model.sanitizeAnimalTags
import com.example.model.syncSterilizationTags
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class FakeConnectivitySource(initialOnline: Boolean = true) : ConnectivitySource {
    private val _isOnline = MutableStateFlow(initialOnline)
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    var unregistered: Boolean = false
        private set

    fun setOnline(online: Boolean) {
        _isOnline.value = online
    }

    override fun unregister() {
        unregistered = true
    }
}

class FakeLanguagePreferences(initial: AppLanguage = AppLanguage.EN) : LanguagePreferencesContract {
    private val _languageFlow = MutableStateFlow(initial)
    override val languageFlow: Flow<AppLanguage> = _languageFlow.asStateFlow()

    var currentLanguage: AppLanguage
        get() = _languageFlow.value
        set(value) {
            _languageFlow.value = value
        }

    override suspend fun setLanguage(language: AppLanguage) {
        _languageFlow.value = language
    }
}

class FakeAuthIdentityProvider(
    var identity: AuthUserIdentity? = null
) : AuthIdentityProvider {
    override fun currentUser(): AuthUserIdentity? = identity
}

class FakeMedicalCardAiService : MedicalCardAiContract {
    data class MedicalCardCall(val uri: Uri, val mimeType: String, val language: AppLanguage)
    data class VoiceCall(val transcript: String, val language: AppLanguage)

    val medicalCardCalls = mutableListOf<MedicalCardCall>()
    val voiceCalls = mutableListOf<VoiceCall>()

    var onParseMedicalCard: suspend (Uri, String, AppLanguage) -> Result<ParsedMedicalCard> = { _, _, _ ->
        Result.failure(IllegalStateException("No fake medical-card AI response configured"))
    }

    var onParseVoiceIntake: suspend (String, AppLanguage) -> Result<ParsedVoiceIntake> = { _, _ ->
        Result.failure(IllegalStateException("No fake voice AI response configured"))
    }

    override suspend fun parseMedicalCard(
        context: Context,
        uri: Uri,
        mimeType: String,
        outputLanguage: AppLanguage
    ): Result<ParsedMedicalCard> {
        medicalCardCalls.add(MedicalCardCall(uri, mimeType, outputLanguage))
        return onParseMedicalCard(uri, mimeType, outputLanguage)
    }

    override suspend fun parseVoiceIntake(
        transcript: String,
        outputLanguage: AppLanguage
    ): Result<ParsedVoiceIntake> {
        voiceCalls.add(VoiceCall(transcript, outputLanguage))
        return onParseVoiceIntake(transcript, outputLanguage)
    }
}

class FakeReportExportContract : ReportExportContract {
    data class ShareCall(val file: File, val mimeType: String, val title: String)

    val exportedCsvCounts = mutableListOf<Int>()
    val exportedPdfCounts = mutableListOf<Int>()
    val shareCalls = mutableListOf<ShareCall>()

    var csvResultProvider: (Context, List<AnimalRecord>, AppStrings) -> Result<File> = { ctx, _, _ ->
        val file = File(ctx.cacheDir, "fake_report.csv").apply { writeText("Name\n") }
        Result.success(file)
    }

    var pdfResultProvider: (Context, List<AnimalRecord>, AppStrings) -> Result<File> = { ctx, _, _ ->
        val file = File(ctx.cacheDir, "fake_report.pdf").apply { writeText("%PDF-1.4\n%%EOF\n") }
        Result.success(file)
    }

    var shareReturnValue: Boolean = true

    override suspend fun exportCsvFile(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ): Result<File> {
        exportedCsvCounts.add(animals.size)
        return csvResultProvider(context, animals, strings)
    }

    override suspend fun exportPdfFile(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ): Result<File> {
        exportedPdfCounts.add(animals.size)
        return pdfResultProvider(context, animals, strings)
    }

    override fun shareExportedFile(
        context: Context,
        file: File,
        mimeType: String,
        title: String
    ): Boolean {
        shareCalls.add(ShareCall(file, mimeType, title))
        return shareReturnValue
    }
}

/**
 * Deterministic in-memory repository fake supporting:
 * - controlled initial loading, errors, and retries;
 * - offline-queued mutations with pending-write metadata transitions;
 * - server reconnect flushing and explicit write/sync error injection.
 */
class FakePawGuardRepository(
    private val actorUid: String = "vol_1",
    private val actorName: String = "Olena Volunteer",
    initialProfile: UserProfile? = UserProfile(
        id = actorUid,
        uid = actorUid,
        displayName = actorName,
        email = "olena@example.com",
        role = UserRole.VOLUNTEER.wireValue,
        preferredLanguage = "en"
    ),
    initialAnimals: List<AnimalRecord>? = emptyList(),
    isFromCache: Boolean = false,
    hasPendingWrites: Boolean = false,
    initialUsers: List<UserProfile> = listOfNotNull(initialProfile)
) : PawGuardRepositoryContract {

    private val idCounter = AtomicInteger(1)
    private val logicalClockSeconds = AtomicLong(1_760_000_000L)
    var nowProvider: () -> Timestamp = { Timestamp(logicalClockSeconds.addAndGet(60L), 0) }
    private val _profiles = MutableStateFlow<Map<String, UserProfile>>(
        initialUsers.associateBy { it.uid }
    )
    private val _animalsSnapshot = MutableStateFlow<AnimalsSnapshotResult?>(
        initialAnimals?.let {
            AnimalsSnapshotResult(
                animals = it,
                isFromCache = isFromCache,
                hasPendingWrites = hasPendingWrites
            )
        }
    )
    private val _mediaByAnimal = MutableStateFlow<Map<String, List<AnimalMedia>>>(emptyMap())
    private val _activityLogs = MutableStateFlow<List<ActivityLog>>(emptyList())
    private val _teams = MutableStateFlow<Map<String, TeamBadgeInfo>>(emptyMap())

    var animalsLoadError: Throwable? = null
    var nextCreateFailure: Throwable? = null
    var nextUpdateFailure: Throwable? = null
    var nextStatusFailure: Throwable? = null
    var nextDeleteFailure: Throwable? = null
    var nextRoleFailure: Throwable? = null
    var directLookupOverride: ((String) -> DirectAnimalLookupResult?)? = null
    var areaSearchIsTruncatedOverride: Boolean = false

    var ensureUserProfileCalls: Int = 0
        private set
    var observeAnimalsSubscriptions: Int = 0
        private set
    var areaSearchCalls: Int = 0
        private set
    val recordedActions = mutableListOf<ActivityAction>()

    private val queuedMutationIds = mutableSetOf<String>()

    fun currentAnimals(): List<AnimalRecord> = _animalsSnapshot.value?.animals ?: emptyList()
    fun pendingMutationCount(): Int = queuedMutationIds.size
    fun setTeams(teams: List<TeamBadgeInfo>) {
        _teams.value = teams.associateBy { it.id }
    }

    fun emitAnimals(
        animals: List<AnimalRecord>,
        isFromCache: Boolean = false,
        hasPendingWrites: Boolean = queuedMutationIds.isNotEmpty()
    ) {
        _animalsSnapshot.value = AnimalsSnapshotResult(
            animals = animals,
            isFromCache = isFromCache,
            hasPendingWrites = hasPendingWrites
        )
    }

    fun setUserProfile(profile: UserProfile) {
        _profiles.value = _profiles.value + (profile.uid to profile)
    }

    fun setMedia(animalId: String, media: List<AnimalMedia>) {
        _mediaByAnimal.value = _mediaByAnimal.value + (animalId to media)
    }

    /**
     * Simulates Firestore background sync completing after connectivity returns.
     */
    fun flushPendingOfflineWrites() {
        queuedMutationIds.clear()
        val current = _animalsSnapshot.value ?: return
        _animalsSnapshot.value = current.copy(isFromCache = false, hasPendingWrites = false)
    }

    override suspend fun ensureUserProfile(preferredLanguage: String): Result<UserProfile> {
        ensureUserProfileCalls++
        val existing = _profiles.value[actorUid]
        if (existing != null) return Result.success(existing)
        val created = UserProfile(
            id = actorUid,
            uid = actorUid,
            displayName = actorName,
            email = "$actorUid@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            preferredLanguage = preferredLanguage
        )
        _profiles.value = _profiles.value + (actorUid to created)
        return Result.success(created)
    }

    override fun observeUserProfile(uid: String): Flow<UserProfile?> =
        _profiles.map { it[uid] }

    override fun observeAllUsersForAdmin(): Flow<List<UserProfile>> =
        _profiles.map { it.values.toList() }

    override fun observeApprovedDirectoryUsers(): Flow<List<UserProfile>> =
        _profiles.map { map ->
            map.values
                .filter { it.isApprovedVolunteerOrAdmin() }
                .sortedBy { it.displayName.lowercase() }
        }

    override fun observeAnimals(includePrivate: Boolean): Flow<AnimalsSnapshotResult> = flow {
        observeAnimalsSubscriptions++
        val error = animalsLoadError
        if (error != null) {
            throw error
        }
        _animalsSnapshot.collect { snap ->
            if (snap != null) {
                emit(
                    snap.copy(
                        animals = snap.animals.filter { !it.isArchived && (includePrivate || !it.isPrivate) }
                    )
                )
            }
        }
    }

    override fun observeAnimalMedia(animalId: String): Flow<List<AnimalMedia>> =
        _mediaByAnimal.map { it[animalId].orEmpty() }

    override fun observeActivityLogs(isAdmin: Boolean, currentUid: String): Flow<List<ActivityLog>> =
        _activityLogs.map { logs ->
            if (isAdmin) logs else logs.filter { it.actorUid == currentUid }
        }

    override suspend fun createAnimal(
        animal: AnimalRecord,
        mediaDrafts: List<PendingMediaDraft>,
        actorRole: UserRole,
        isOnline: Boolean,
        createdByApprovedUser: Boolean
    ): Result<Pair<String, WriteOutcome>> {
        nextCreateFailure?.let { failure ->
            nextCreateFailure = null
            return Result.failure(failure)
        }
        val cleanName = animal.name.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Animal name is required"))
        }
        val docId = animal.id.takeIf { it.isNotBlank() } ?: "anm_fake_${idCounter.getAndIncrement()}"
        val photoCount = mediaDrafts.count { it.mediaType.name == "PHOTO" }
        val videoCount = mediaDrafts.count { it.mediaType.name == "VIDEO" }
        val normalizedShelter = if (animal.resolvedStatus() == AnimalStatus.IN_SHELTER) {
            animal.shelterName.trim().take(150)
        } else {
            ""
        }
        val nowTs = nowProvider()
        val resolvedSteril = animal.resolvedSterilizationStatus()
        val actorEmail = _profiles.value[actorUid]?.email.orEmpty()
        val stored = animal.copy(
            id = docId,
            name = cleanName,
            shelterName = normalizedShelter,
            sterilizationStatus = resolvedSteril.wireValue,
            tags = syncSterilizationTags(animal.tags, resolvedSteril),
            photoCount = photoCount.toLong(),
            videoCount = videoCount.toLong(),
            createdByApprovedUser = createdByApprovedUser,
            createdByUid = actorUid,
            createdByName = actorName,
            createdByEmail = animal.createdByEmail.ifBlank { actorEmail },
            updatedByUid = actorUid,
            updatedByName = actorName,
            createdAt = animal.createdAt ?: nowTs,
            updatedAt = animal.updatedAt ?: nowTs,
            updateHistory = emptyList()
        )
        val outcome = if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE
        if (!isOnline) queuedMutationIds.add(docId)
        val updatedList = listOf(stored) + currentAnimals().filterNot { it.id == docId }
        _animalsSnapshot.value = AnimalsSnapshotResult(
            animals = updatedList,
            isFromCache = !isOnline,
            hasPendingWrites = queuedMutationIds.isNotEmpty()
        )
        if (mediaDrafts.isNotEmpty()) {
            val savedMedia = mediaDrafts.map { draft ->
                AnimalMedia(
                    id = draft.id,
                    animalId = docId,
                    mediaType = draft.mediaType.name,
                    fileName = draft.fileName,
                    mimeType = draft.mimeType,
                    dataBase64 = draft.dataBase64,
                    externalUrl = draft.externalUrl,
                    localUri = draft.localUri,
                    durationSec = draft.durationSec,
                    uploadedByUid = actorUid
                )
            }
            _mediaByAnimal.value = _mediaByAnimal.value + (docId to savedMedia)
        }
        appendLog(ActivityAction.ANIMAL_CREATED, docId, cleanName, stored.status, actorRole)
        return Result.success(docId to outcome)
    }

    override suspend fun updateAnimal(
        animal: AnimalRecord,
        newMediaDrafts: List<PendingMediaDraft>,
        totalPhotoCount: Int,
        totalVideoCount: Int,
        actorRole: UserRole,
        isOnline: Boolean,
        removedMediaIds: List<String>,
        removedLocalPaths: List<String>,
        appContext: Context?
    ): Result<WriteOutcome> {
        nextUpdateFailure?.let { failure ->
            nextUpdateFailure = null
            return Result.failure(failure)
        }
        val existing = currentAnimals().firstOrNull { it.id == animal.id }
            ?: return Result.failure(IllegalArgumentException("Animal ${animal.id} not found"))
        val normalizedShelter = if (animal.resolvedStatus() == AnimalStatus.IN_SHELTER) {
            animal.shelterName.trim().take(150)
        } else {
            ""
        }
        val nowTs = nowProvider()
        val nextHistory = buildNextUpdateHistory(
            existing = existing,
            fallbackActorUid = actorUid,
            fallbackActorName = actorName,
            nowFallback = nowTs
        )
        val resolvedSteril = animal.resolvedSterilizationStatus()
        val actorEmail = _profiles.value[actorUid]?.email.orEmpty()
        val preservedEmail = existing.createdByEmail.ifBlank {
            if (existing.createdByUid == actorUid) actorEmail else ""
        }
        val stored = animal.copy(
            name = animal.name.trim(),
            shelterName = normalizedShelter,
            sterilizationStatus = resolvedSteril.wireValue,
            tags = syncSterilizationTags(animal.tags, resolvedSteril),
            photoCount = totalPhotoCount.toLong(),
            videoCount = totalVideoCount.toLong(),
            createdByUid = existing.createdByUid,
            createdByName = existing.createdByName,
            createdByEmail = preservedEmail,
            updatedByUid = actorUid,
            updatedByName = actorName,
            createdAt = existing.createdAt ?: nowTs,
            updatedAt = nowTs,
            updateHistory = nextHistory
        )
        val outcome = if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE
        if (!isOnline) queuedMutationIds.add(animal.id)
        val updatedList = currentAnimals().map { if (it.id == animal.id) stored else it }
        _animalsSnapshot.value = AnimalsSnapshotResult(
            animals = updatedList,
            isFromCache = !isOnline,
            hasPendingWrites = queuedMutationIds.isNotEmpty()
        )
        val remainingMedia = _mediaByAnimal.value[animal.id].orEmpty()
            .filterNot { it.id in removedMediaIds }
        val addedMedia = newMediaDrafts.map { draft ->
            AnimalMedia(
                id = draft.id,
                animalId = animal.id,
                mediaType = draft.mediaType.name,
                fileName = draft.fileName,
                mimeType = draft.mimeType,
                dataBase64 = draft.dataBase64,
                externalUrl = draft.externalUrl,
                localUri = draft.localUri,
                durationSec = draft.durationSec,
                uploadedByUid = actorUid
            )
        }
        _mediaByAnimal.value = _mediaByAnimal.value + (animal.id to (remainingMedia + addedMedia))
        appendLog(ActivityAction.ANIMAL_UPDATED, animal.id, stored.name, stored.status, actorRole)
        return Result.success(outcome)
    }

    override suspend fun updateAnimalStatus(
        animal: AnimalRecord,
        newStatus: AnimalStatus,
        actorRole: UserRole,
        isOnline: Boolean,
        shelterName: String?,
        adopterName: String?,
        adopterPhone: String?,
        adopterAddress: String?,
        fosterName: String?,
        fosterPhone: String?,
        fosterAddress: String?
    ): Result<WriteOutcome> {
        nextStatusFailure?.let { failure ->
            nextStatusFailure = null
            return Result.failure(failure)
        }
        val resolvedShelter = if (newStatus == AnimalStatus.IN_SHELTER) {
            (shelterName ?: animal.shelterName).trim().take(150)
        } else {
            ""
        }
        val resolvedAdopterName = if (newStatus == AnimalStatus.PLACED) {
            (adopterName ?: animal.adopterName).trim().take(120)
        } else {
            ""
        }
        val resolvedAdopterPhone = if (newStatus == AnimalStatus.PLACED) {
            (adopterPhone ?: animal.adopterPhone).trim().take(40)
        } else {
            ""
        }
        val resolvedAdopterAddress = if (newStatus == AnimalStatus.PLACED) {
            (adopterAddress ?: animal.adopterAddress).trim().take(250)
        } else {
            ""
        }
        val resolvedFosterName = if (newStatus == AnimalStatus.IN_FOSTER) {
            (fosterName ?: animal.fosterName).trim().take(120)
        } else {
            ""
        }
        val resolvedFosterPhone = if (newStatus == AnimalStatus.IN_FOSTER) {
            (fosterPhone ?: animal.fosterPhone).trim().take(40)
        } else {
            ""
        }
        val resolvedFosterAddress = if (newStatus == AnimalStatus.IN_FOSTER) {
            (fosterAddress ?: animal.fosterAddress).trim().take(250)
        } else {
            ""
        }
        val outcome = if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE
        if (!isOnline) queuedMutationIds.add(animal.id)
        val nowTs = nowProvider()
        val updatedList = currentAnimals().map {
            if (it.id == animal.id) {
                val nextHistory = buildNextUpdateHistory(
                    existing = it,
                    fallbackActorUid = actorUid,
                    fallbackActorName = actorName,
                    nowFallback = nowTs
                )
                it.copy(
                    status = newStatus.name,
                    shelterName = resolvedShelter,
                    adopterName = resolvedAdopterName,
                    adopterPhone = resolvedAdopterPhone,
                    adopterAddress = resolvedAdopterAddress,
                    fosterName = resolvedFosterName,
                    fosterPhone = resolvedFosterPhone,
                    fosterAddress = resolvedFosterAddress,
                    updatedByUid = actorUid,
                    updatedByName = actorName,
                    createdAt = it.createdAt ?: nowTs,
                    updatedAt = nowTs,
                    updateHistory = nextHistory
                )
            } else {
                it
            }
        }
        _animalsSnapshot.value = AnimalsSnapshotResult(
            animals = updatedList,
            isFromCache = !isOnline,
            hasPendingWrites = queuedMutationIds.isNotEmpty()
        )
        appendLog(ActivityAction.STATUS_CHANGED, animal.id, animal.name, "${animal.status} -> ${newStatus.name}", actorRole)
        return Result.success(outcome)
    }

    override suspend fun deleteAnimal(
        animal: AnimalRecord,
        actorRole: UserRole,
        isOnline: Boolean,
        appContext: Context?
    ): Result<WriteOutcome> {
        nextDeleteFailure?.let { failure ->
            nextDeleteFailure = null
            return Result.failure(failure)
        }
        val outcome = if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE
        if (!isOnline) queuedMutationIds.add(animal.id)
        val updatedList = currentAnimals().filterNot { it.id == animal.id }
        _animalsSnapshot.value = AnimalsSnapshotResult(
            animals = updatedList,
            isFromCache = !isOnline,
            hasPendingWrites = queuedMutationIds.isNotEmpty()
        )
        _mediaByAnimal.value = _mediaByAnimal.value - animal.id
        appendLog(ActivityAction.ANIMAL_DELETED, animal.id, animal.name, "Deleted", actorRole)
        return Result.success(outcome)
    }

    override suspend fun updateUserRole(
        targetUser: UserProfile,
        newRole: UserRole,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        nextRoleFailure?.let { failure ->
            nextRoleFailure = null
            return Result.failure(failure)
        }
        val updated = targetUser.copy(role = newRole.wireValue)
        _profiles.value = _profiles.value + (targetUser.uid to updated)
        appendLog(ActivityAction.ROLE_UPDATED, targetUser.uid, targetUser.displayName, newRole.wireValue, actorRole)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun approveUser(
        targetUser: UserProfile,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val nowTs = nowProvider()
        val updated = targetUser.copy(
            status = UserStatus.APPROVED.wireValue,
            statusUpdatedBy = actorUid,
            statusUpdatedAt = nowTs,
            blockReason = ""
        )
        _profiles.value = _profiles.value + (targetUser.uid to updated)
        appendLog(ActivityAction.USER_APPROVED, targetUser.uid, targetUser.displayName, "approved", actorRole)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun blockUser(
        targetUser: UserProfile,
        reason: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val nowTs = nowProvider()
        val cleanReason = reason.trim().take(300)
        val updated = targetUser.copy(
            status = UserStatus.BLOCKED.wireValue,
            statusUpdatedBy = actorUid,
            statusUpdatedAt = nowTs,
            blockReason = cleanReason
        )
        _profiles.value = _profiles.value + (targetUser.uid to updated)
        appendLog(ActivityAction.USER_BLOCKED, targetUser.uid, targetUser.displayName, cleanReason, actorRole)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun unblockUser(
        targetUser: UserProfile,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val nowTs = nowProvider()
        val updated = targetUser.copy(
            status = UserStatus.APPROVED.wireValue,
            statusUpdatedBy = actorUid,
            statusUpdatedAt = nowTs,
            blockReason = ""
        )
        _profiles.value = _profiles.value + (targetUser.uid to updated)
        appendLog(ActivityAction.USER_UNBLOCKED, targetUser.uid, targetUser.displayName, "approved", actorRole)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun updateOwnPreferredLanguage(langCode: String, isOnline: Boolean): Result<Unit> {
        _profiles.value[actorUid]?.let { existing ->
            _profiles.value = _profiles.value + (actorUid to existing.copy(preferredLanguage = langCode))
        }
        return Result.success(Unit)
    }

    override suspend fun recordCustomActivity(
        action: ActivityAction,
        targetId: String,
        targetName: String,
        details: String,
        actorRole: UserRole,
        isOnline: Boolean
    ) {
        appendLog(action, targetId, targetName, details, actorRole)
    }

    override suspend fun loadTeamsDirectory(
        userTeamIds: List<String>?,
        forceRefresh: Boolean
    ): Result<Map<String, TeamBadgeInfo>> = Result.success(_teams.value)

    override suspend fun fetchPublicAnimalsInArea(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMeters: Double,
        userTeamIds: List<String>?,
        forceRefresh: Boolean,
        respectCooldown: Boolean,
        includePrivate: Boolean
    ): Result<V1AnimalsQueryResult> {
        areaSearchCalls++
        val list = currentAnimals().filter { !it.isArchived && (includePrivate || !it.isPrivate) }
        return Result.success(
            V1AnimalsQueryResult(
                animals = list,
                isTruncated = areaSearchIsTruncatedOverride,
                fromCache = false
            )
        )
    }

    override suspend fun fetchMyTeamAnimals(
        userTeamIds: List<String>,
        forceRefresh: Boolean
    ): Result<V1AnimalsQueryResult> {
        val teamSet = userTeamIds.toSet()
        val list = currentAnimals().filter { !it.isArchived && it.teamId != null && it.teamId in teamSet }
        return Result.success(
            V1AnimalsQueryResult(
                animals = list,
                isTruncated = false,
                fromCache = false
            )
        )
    }

    override suspend fun getAnimalById(animalId: String): DirectAnimalLookupResult {
        directLookupOverride?.invoke(animalId)?.let { return it }
        val match = currentAnimals().firstOrNull { it.id == animalId }
        return if (match != null) {
            DirectAnimalLookupResult.Ok(match)
        } else {
            DirectAnimalLookupResult.NotFound("Not found in fake")
        }
    }

    override suspend fun claimAnimalToTeam(
        animalId: String,
        teamId: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val animal = currentAnimals().firstOrNull { it.id == animalId }
            ?: return Result.failure(IllegalArgumentException("Not found: $animalId"))
        val updated = animal.copy(teamId = teamId, updatedAt = nowProvider())
        replaceAnimalInFake(updated)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun releaseAnimalFromTeam(
        animalId: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val animal = currentAnimals().firstOrNull { it.id == animalId }
            ?: return Result.failure(IllegalArgumentException("Not found: $animalId"))
        val updated = animal.copy(teamId = null, isPrivate = false, updatedAt = nowProvider())
        replaceAnimalInFake(updated)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun markDuplicate(
        animalId: String,
        animalName: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val animal = currentAnimals().firstOrNull { it.id == animalId }
            ?: return Result.failure(IllegalArgumentException("Not found: $animalId"))
        val updated = animal.copy(isArchived = true, updatedAt = nowProvider())
        replaceAnimalInFake(updated)
        appendLog(ActivityAction.ANIMAL_ARCHIVED, animalId, animalName, "duplicate", actorRole)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun restoreAnimal(
        animalId: String,
        animalName: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val animal = currentAnimals().firstOrNull { it.id == animalId }
            ?: return Result.failure(IllegalArgumentException("Not found: $animalId"))
        val updated = animal.copy(isArchived = false, updatedAt = nowProvider())
        replaceAnimalInFake(updated)
        appendLog(ActivityAction.ANIMAL_UNARCHIVED, animalId, animalName, "restored", actorRole)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun updateUserTeams(
        targetUser: UserProfile,
        teamIds: List<String>,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val updated = targetUser.copy(teamIds = teamIds)
        _profiles.value = _profiles.value + (targetUser.uid to updated)
        appendLog(ActivityAction.USER_TEAMS_UPDATED, targetUser.uid, targetUser.displayName, teamIds.joinToString(","), actorRole)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun createTeam(
        teamId: String,
        name: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val info = TeamBadgeInfo(id = teamId, name = name, isActive = true)
        _teams.value = _teams.value + (teamId to info)
        appendLog(ActivityAction.TEAM_CREATED, teamId, name, "created", actorRole)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun updateTeam(
        teamId: String,
        name: String,
        isActive: Boolean,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val info = TeamBadgeInfo(id = teamId, name = name, isActive = isActive)
        _teams.value = _teams.value + (teamId to info)
        appendLog(ActivityAction.TEAM_UPDATED, teamId, name, if (isActive) "active" else "inactive", actorRole)
        return Result.success(if (isOnline) WriteOutcome.SYNCED_CLOUD else WriteOutcome.QUEUED_OFFLINE)
    }

    override suspend fun listArchivedAnimalsForAdmin(pageLimit: Long): Result<List<AnimalRecord>> =
        Result.success(currentAnimals().filter { it.isArchived }.take(pageLimit.toInt()))

    override suspend fun findUserByExactEmailForAdmin(email: String): Result<UserProfile?> =
        Result.success(_profiles.value.values.firstOrNull { it.email.equals(email.trim(), ignoreCase = true) })

    override suspend fun listUsersForAdminBounded(pageLimit: Long): Result<List<UserProfile>> =
        Result.success(_profiles.value.values.take(pageLimit.toInt()))

    var legacyMigrationCalls: Int = 0
    var legacyMigrationHandler: suspend () -> Result<LegacyMigrationReport> = {
        Result.success(LegacyMigrationReport())
    }

    override suspend fun migrateLegacyV0AnimalsForAdmin(maxPages: Int): Result<LegacyMigrationReport> {
        legacyMigrationCalls++
        return legacyMigrationHandler()
    }

    private fun replaceAnimalInFake(updated: AnimalRecord) {
        val current = _animalsSnapshot.value ?: return
        val next = current.animals.map { if (it.id == updated.id) updated else it }
        _animalsSnapshot.value = current.copy(animals = next)
    }

    private fun appendLog(
        action: ActivityAction,
        targetId: String,
        targetName: String,
        details: String,
        actorRole: UserRole
    ) {
        recordedActions.add(action)
        val entry = ActivityLog(
            id = "log_${idCounter.getAndIncrement()}",
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole.wireValue,
            action = action.name,
            targetId = targetId,
            targetName = targetName,
            details = details
        )
        _activityLogs.value = listOf(entry) + _activityLogs.value
    }
}
