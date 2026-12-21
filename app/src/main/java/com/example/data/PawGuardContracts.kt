package com.example.data

import android.content.Context
import android.net.Uri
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
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.WriteOutcome
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import java.io.File

data class UserProfileBootstrapResult(
    val profile: UserProfile,
    val isNewUser: Boolean
)

/**
 * Minimal injectable boundary over Firestore persistence so production uses [PawGuardRepository]
 * while ViewModel and Compose journey tests can run deterministically without live Firebase calls.
 */
interface PawGuardRepositoryContract {
    suspend fun ensureUserProfile(preferredLanguage: String): Result<UserProfile>
    suspend fun ensureUserProfileWithMeta(preferredLanguage: String): Result<UserProfileBootstrapResult> =
        ensureUserProfile(preferredLanguage).map { UserProfileBootstrapResult(profile = it, isNewUser = false) }
    fun observeUserProfile(uid: String): Flow<UserProfile?>
    fun observeAllUsersForAdmin(): Flow<List<UserProfile>>
    fun observeApprovedDirectoryUsers(): Flow<List<UserProfile>>
    fun observeAnimals(includePrivate: Boolean = false): Flow<AnimalsSnapshotResult>
    fun observeAnimalMedia(animalId: String): Flow<List<AnimalMedia>>
    fun observeActivityLogs(isAdmin: Boolean, currentUid: String): Flow<List<ActivityLog>>

    suspend fun createAnimal(
        animal: AnimalRecord,
        mediaDrafts: List<PendingMediaDraft>,
        actorRole: UserRole,
        isOnline: Boolean,
        createdByApprovedUser: Boolean = true
    ): Result<Pair<String, WriteOutcome>>

    suspend fun updateAnimal(
        animal: AnimalRecord,
        newMediaDrafts: List<PendingMediaDraft>,
        totalPhotoCount: Int,
        totalVideoCount: Int,
        actorRole: UserRole,
        isOnline: Boolean,
        removedMediaIds: List<String> = emptyList(),
        removedLocalPaths: List<String> = emptyList(),
        appContext: Context? = null
    ): Result<WriteOutcome>

    suspend fun updateAnimalStatus(
        animal: AnimalRecord,
        newStatus: AnimalStatus,
        actorRole: UserRole,
        isOnline: Boolean,
        shelterName: String? = null,
        adopterName: String? = null,
        adopterPhone: String? = null,
        adopterAddress: String? = null,
        fosterName: String? = null,
        fosterPhone: String? = null,
        fosterAddress: String? = null
    ): Result<WriteOutcome>

    suspend fun updateAnimalLocation(
        animal: AnimalRecord,
        latitude: Double,
        longitude: Double,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = updateAnimal(
        animal = animal.copy(latitude = latitude, longitude = longitude),
        newMediaDrafts = emptyList(),
        totalPhotoCount = animal.photoCount.toInt(),
        totalVideoCount = animal.videoCount.toInt(),
        actorRole = actorRole,
        isOnline = isOnline
    )

    suspend fun deleteAnimal(
        animal: AnimalRecord,
        actorRole: UserRole,
        isOnline: Boolean,
        appContext: Context? = null
    ): Result<WriteOutcome>

    suspend fun updateUserRole(
        targetUser: UserProfile,
        newRole: UserRole,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome>

    suspend fun approveUser(
        targetUser: UserProfile,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome>

    suspend fun blockUser(
        targetUser: UserProfile,
        reason: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome>

    suspend fun unblockUser(
        targetUser: UserProfile,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome>

    suspend fun updateOwnPreferredLanguage(langCode: String, isOnline: Boolean): Result<Unit>

    suspend fun recordCustomActivity(
        action: ActivityAction,
        targetId: String,
        targetName: String,
        details: String,
        actorRole: UserRole,
        isOnline: Boolean
    )

    suspend fun flushPendingWrites() {}

    fun syncV1Session(uid: String?, teamIds: List<String>? = null): Boolean = false

    fun clearV1Caches() {}

    suspend fun loadTeamsDirectory(
        userTeamIds: List<String>? = null,
        forceRefresh: Boolean = false
    ): Result<Map<String, TeamBadgeInfo>> = Result.success(emptyMap())

    suspend fun fetchPublicAnimalsInArea(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMeters: Double,
        userTeamIds: List<String>? = null,
        forceRefresh: Boolean = false,
        respectCooldown: Boolean = true,
        includePrivate: Boolean = false
    ): Result<V1AnimalsQueryResult> = Result.success(
        V1AnimalsQueryResult(animals = emptyList(), isTruncated = false, fromCache = false)
    )

    suspend fun fetchMyTeamAnimals(
        userTeamIds: List<String>,
        forceRefresh: Boolean = false
    ): Result<V1AnimalsQueryResult> = Result.success(
        V1AnimalsQueryResult(animals = emptyList(), isTruncated = false, fromCache = false)
    )

    suspend fun getAnimalById(animalId: String): DirectAnimalLookupResult =
        DirectAnimalLookupResult.NotFound("Not implemented in fake")

    suspend fun claimAnimalToTeam(
        animalId: String,
        teamId: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = Result.success(WriteOutcome.SYNCED_CLOUD)

    suspend fun releaseAnimalFromTeam(
        animalId: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = Result.success(WriteOutcome.SYNCED_CLOUD)

    suspend fun markDuplicate(
        animalId: String,
        animalName: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = Result.success(WriteOutcome.SYNCED_CLOUD)

    suspend fun restoreAnimal(
        animalId: String,
        animalName: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = Result.success(WriteOutcome.SYNCED_CLOUD)

    suspend fun updateUserTeams(
        targetUser: UserProfile,
        teamIds: List<String>,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = Result.success(WriteOutcome.SYNCED_CLOUD)

    suspend fun createTeam(
        teamId: String,
        name: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = Result.success(WriteOutcome.SYNCED_CLOUD)

    suspend fun updateTeam(
        teamId: String,
        name: String,
        isActive: Boolean,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = Result.success(WriteOutcome.SYNCED_CLOUD)

    suspend fun listArchivedAnimalsForAdmin(
        pageLimit: Long = MAP_QUERY_PAGE_LIMIT.toLong()
    ): Result<List<AnimalRecord>> = Result.success(emptyList())

    suspend fun findUserByExactEmailForAdmin(email: String): Result<UserProfile?> =
        Result.success(null)

    suspend fun listUsersForAdminBounded(
        pageLimit: Long = ADMIN_BOUNDED_PAGE_LIMIT
    ): Result<List<UserProfile>> = Result.success(emptyList())

    suspend fun migrateLegacyV0AnimalsForAdmin(
        maxPages: Int = 20
    ): Result<LegacyMigrationReport> = Result.success(LegacyMigrationReport())
}

/**
 * Injectable boundary for Gemini medical-card and voice-intake parsing.
 */
interface MedicalCardAiContract {
    suspend fun parseMedicalCard(
        context: Context,
        uri: Uri,
        mimeType: String,
        outputLanguage: AppLanguage
    ): Result<ParsedMedicalCard>

    suspend fun parseVoiceIntake(
        transcript: String,
        outputLanguage: AppLanguage
    ): Result<ParsedVoiceIntake>
}

/**
 * Injectable boundary for connectivity state monitoring.
 */
interface ConnectivitySource {
    val isOnline: StateFlow<Boolean>
    fun unregister()
}

/**
 * Injectable boundary for persisted UI language preferences.
 */
interface LanguagePreferencesContract {
    val languageFlow: Flow<AppLanguage>
    suspend fun setLanguage(language: AppLanguage)
}

/**
 * Snapshot of authenticated Firebase user identity used for role bootstrapping without
 * coupling ViewModel logic directly to [Firebase.auth].
 */
data class AuthUserIdentity(
    val uid: String,
    val displayName: String? = null,
    val email: String? = null,
    val isEmailVerified: Boolean = false
)

interface AuthIdentityProvider {
    fun currentUser(): AuthUserIdentity?
    suspend fun fetchIdToken(): String? = null
}

class FirebaseAuthIdentityProvider : AuthIdentityProvider {
    override fun currentUser(): AuthUserIdentity? {
        val user = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        } ?: return null
        return AuthUserIdentity(
            uid = user.uid,
            displayName = user.displayName,
            email = user.email,
            isEmailVerified = user.isEmailVerified
        )
    }

    override suspend fun fetchIdToken(): String? {
        return try {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Injectable boundary for CSV/PDF report generation and system share dispatch.
 */
interface ReportExportContract {
    suspend fun exportCsvFile(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ): Result<File>

    suspend fun exportPdfFile(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ): Result<File>

    fun shareExportedFile(
        context: Context,
        file: File,
        mimeType: String,
        title: String
    ): Boolean
}

object DefaultReportExportContract : ReportExportContract {
    override suspend fun exportCsvFile(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ): Result<File> = ReportExporter.exportCsvFile(context, animals, strings)

    override suspend fun exportPdfFile(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ): Result<File> = ReportExporter.exportPdfFile(context, animals, strings)

    override fun shareExportedFile(
        context: Context,
        file: File,
        mimeType: String,
        title: String
    ): Boolean = ReportExporter.shareExportedFile(context, file, mimeType, title)
}

/**
 * Injectable boundary for fetching current GPS coordinates in map screens.
 */
fun interface LocationFetcher {
    fun fetchCurrentLocation(
        onSuccess: (latitude: Double, longitude: Double) -> Unit,
        onUnavailable: () -> Unit
    )
}
