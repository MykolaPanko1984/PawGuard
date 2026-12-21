package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.firebase.isQuotaExceededError
import com.example.model.ActivityAction
import com.example.model.ActivityLog
import com.example.model.AnimalMedia
import com.example.model.AnimalRecord
import com.example.model.AnimalStatus
import com.example.model.PendingMediaDraft
import com.example.model.REGISTRY_SCOPE_PUBLIC
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.model.WriteOutcome
import com.example.model.buildNextUpdateHistory
import com.example.model.isBootstrappedAdminEmail
import com.example.model.isValidTeamId
import com.example.model.normalizeEarTagId
import com.example.model.sanitizeAnimalTags
import com.example.model.syncSterilizationTags
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

data class AnimalsSnapshotResult(
    val animals: List<AnimalRecord>,
    val isFromCache: Boolean,
    val hasPendingWrites: Boolean,
    val quotaExceeded: Boolean = false
)

class PawGuardRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    val v1Cache: PawGuardV1Cache = PawGuardV1Cache()
) : PawGuardRepositoryContract {
    constructor(context: Context) : this(createConfiguredFirestore(context))

    val v1DataSource: PawGuardV1DataSource = PawGuardV1DataSource(db = db, auth = auth, cache = v1Cache)

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        v1Cache.onAuthUidChanged(firebaseAuth.currentUser?.uid)
    }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    override fun syncV1Session(uid: String?, teamIds: List<String>?): Boolean =
        v1Cache.syncSession(uid, teamIds)

    override fun clearV1Caches() {
        v1Cache.clearAll()
    }

    override suspend fun loadTeamsDirectory(
        userTeamIds: List<String>?,
        forceRefresh: Boolean
    ): Result<Map<String, TeamBadgeInfo>> =
        v1DataSource.loadTeamsDirectory(userTeamIds = userTeamIds, forceRefresh = forceRefresh)

    override suspend fun fetchPublicAnimalsInArea(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMeters: Double,
        userTeamIds: List<String>?,
        forceRefresh: Boolean,
        respectCooldown: Boolean,
        includePrivate: Boolean
    ): Result<V1AnimalsQueryResult> = v1DataSource.fetchPublicAnimalsInArea(
        centerLatitude = centerLatitude,
        centerLongitude = centerLongitude,
        radiusMeters = radiusMeters,
        userTeamIds = userTeamIds,
        forceRefresh = forceRefresh,
        respectCooldown = respectCooldown,
        includePrivate = includePrivate
    )

    override suspend fun fetchMyTeamAnimals(
        userTeamIds: List<String>,
        forceRefresh: Boolean
    ): Result<V1AnimalsQueryResult> =
        v1DataSource.fetchMyTeamAnimals(userTeamIds = userTeamIds, forceRefresh = forceRefresh)

    override suspend fun getAnimalById(animalId: String): DirectAnimalLookupResult =
        v1DataSource.getAnimalById(animalId)

    override suspend fun claimAnimalToTeam(
        animalId: String,
        teamId: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> =
        v1DataSource.claimAnimalToTeam(animalId, teamId, actorRole, isOnline)

    override suspend fun releaseAnimalFromTeam(
        animalId: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> =
        v1DataSource.releaseAnimalFromTeam(animalId, actorRole, isOnline)

    override suspend fun markDuplicate(
        animalId: String,
        animalName: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> =
        v1DataSource.markDuplicate(animalId, animalName, actorRole, isOnline)

    override suspend fun restoreAnimal(
        animalId: String,
        animalName: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> =
        v1DataSource.restoreAnimal(animalId, animalName, actorRole, isOnline)

    override suspend fun updateUserTeams(
        targetUser: UserProfile,
        teamIds: List<String>,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> =
        v1DataSource.updateUserTeams(targetUser, teamIds, actorRole, isOnline)

    override suspend fun createTeam(
        teamId: String,
        name: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> =
        v1DataSource.createTeam(teamId, name, actorRole, isOnline)

    override suspend fun updateTeam(
        teamId: String,
        name: String,
        isActive: Boolean,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> =
        v1DataSource.updateTeam(teamId, name, isActive, actorRole, isOnline)

    override suspend fun listArchivedAnimalsForAdmin(
        pageLimit: Long
    ): Result<List<AnimalRecord>> =
        v1DataSource.listArchivedAnimalsForAdmin(pageLimit)

    override suspend fun findUserByExactEmailForAdmin(email: String): Result<UserProfile?> =
        v1DataSource.findUserByExactEmailForAdmin(email)

    override suspend fun listUsersForAdminBounded(
        pageLimit: Long
    ): Result<List<UserProfile>> =
        v1DataSource.listUsersForAdminBounded(pageLimit)

    override suspend fun migrateLegacyV0AnimalsForAdmin(
        maxPages: Int
    ): Result<LegacyMigrationReport> =
        v1DataSource.migrateLegacyV0AnimalsForAdmin(maxPages)

    companion object {
        private const val TAG = "PawGuardRepo"
        private const val ONLINE_WRITE_TIMEOUT_MS = 6_000L
        private const val MAX_ANIMALS_QUERY_LIMIT = 50L
        private const val MAX_ACTIVITY_LOGS_QUERY_LIMIT = 60L

        fun createConfiguredFirestore(context: Context): FirebaseFirestore {
            val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
            val instance = FirebaseFirestore.getInstance(databaseId)
            val usingEmulator = com.example.firebase.FirebaseEmulatorConfig
                .isFirestoreEmulatorConfigured()
            if (!usingEmulator) {
                try {
                    val settings = FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(
                            PersistentCacheSettings.newBuilder()
                                .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                                .build()
                        )
                        .build()
                    instance.firestoreSettings = settings
                } catch (_: IllegalStateException) {
                    // Settings already configured on this process instance
                }
            }
            return instance
        }
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun currentDisplayName(): String {
        val user = auth.currentUser
        return user?.displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: user?.email?.substringBefore("@")?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Rescuer"
    }

    private fun isCurrentBootstrappedAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && isBootstrappedAdminEmail(user.email)
    }

    override suspend fun ensureUserProfile(preferredLanguage: String): Result<UserProfile> =
        ensureUserProfileWithMeta(preferredLanguage).map { it.profile }

    override suspend fun ensureUserProfileWithMeta(
        preferredLanguage: String
    ): Result<UserProfileBootstrapResult> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val bootstrappedAdmin = isCurrentBootstrappedAdmin()

            // Try local Firestore cache first to save daily read quota and keep app usable if quota is exhausted.
            // observeUserProfile() keeps the profile synchronized in real time when online.
            val cachedSnapshot = try {
                docRef.get(Source.CACHE).await()
            } catch (_: Exception) {
                null
            }
            if (cachedSnapshot != null && cachedSnapshot.exists()) {
                val existing = cachedSnapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(uid = uid, displayName = currentDisplayName())
                val rawStatus = cachedSnapshot.getString("status")
                val normalizedExisting = if (rawStatus.isNullOrBlank()) {
                    existing.copy(status = UserStatus.APPROVED.wireValue)
                } else {
                    existing
                }
                val needsAdminHeal = bootstrappedAdmin &&
                    (normalizedExisting.role != UserRole.ADMIN.wireValue ||
                        normalizedExisting.status != UserStatus.APPROVED.wireValue)
                if (!needsAdminHeal) {
                    return Result.success(
                        UserProfileBootstrapResult(profile = normalizedExisting, isNewUser = false)
                    )
                }
            }

            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val existing = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(uid = uid, displayName = currentDisplayName())
                val rawStatus = snapshot.getString("status")
                // Grandfather legacy user docs without a `status` field as approved
                val normalizedExisting = if (rawStatus.isNullOrBlank()) {
                    existing.copy(status = UserStatus.APPROVED.wireValue)
                } else {
                    existing
                }
                // Auto-heal verified default admin accounts if a legacy doc had lower role/status
                if (bootstrappedAdmin &&
                    (normalizedExisting.role != UserRole.ADMIN.wireValue ||
                        normalizedExisting.status != UserStatus.APPROVED.wireValue)
                ) {
                    val healUpdates = mapOf(
                        "role" to UserRole.ADMIN.wireValue,
                        "status" to UserStatus.APPROVED.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    try {
                        docRef.update(healUpdates).await()
                    } catch (healErr: Exception) {
                        Log.w(TAG, "Non-fatal bootstrapped admin self-heal failed: ${healErr.message}")
                    }
                    Result.success(
                        UserProfileBootstrapResult(
                            profile = normalizedExisting.copy(
                                role = UserRole.ADMIN.wireValue,
                                status = UserStatus.APPROVED.wireValue
                            ),
                            isNewUser = false
                        )
                    )
                } else {
                    Result.success(
                        UserProfileBootstrapResult(profile = normalizedExisting, isNewUser = false)
                    )
                }
            } else {
                val initialRole = if (bootstrappedAdmin) {
                    UserRole.ADMIN.wireValue
                } else {
                    UserRole.VOLUNTEER.wireValue
                }
                val initialStatus = if (bootstrappedAdmin) {
                    UserStatus.APPROVED.wireValue
                } else {
                    UserStatus.PENDING.wireValue
                }
                val displayName = currentDisplayName().take(80)
                val email = (auth.currentUser?.email ?: "").take(150)
                val lang = if (preferredLanguage == "uk") "uk" else "en"
                val payload = mapOf(
                    "uid" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "role" to initialRole,
                    "status" to initialStatus,
                    "teamIds" to emptyList<String>(),
                    "preferredLanguage" to lang,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                v1Cache.syncSession(uid, emptyList())
                Result.success(
                    UserProfileBootstrapResult(
                        profile = UserProfile(
                            id = uid,
                            uid = uid,
                            displayName = displayName,
                            email = email,
                            role = initialRole,
                            status = initialStatus,
                            teamIds = emptyList(),
                            preferredLanguage = lang
                        ),
                        isNewUser = true
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$uid"
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    val parsed = if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                    v1Cache.syncSession(uid, parsed?.teamIds ?: emptyList())
                    parsed
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    if (isQuotaExceededError(error)) {
                        val cached = try {
                            docRef.get(Source.CACHE).await()
                        } catch (_: Exception) {
                            null
                        }
                        if (cached != null && cached.exists()) {
                            emit(
                                cached.toObject(
                                    UserProfile::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                )
                            )
                            return@catch
                        }
                    }
                    throw error
                }
        )
    }

    override fun observeAllUsersForAdmin(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        val query = db.collection("users").limit(200)
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    if (isQuotaExceededError(error)) {
                        val cached = try {
                            query.get(Source.CACHE).await().toObjects(
                                UserProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            ).sortedBy { it.displayName.lowercase() }
                        } catch (_: Exception) {
                            emptyList()
                        }
                        emit(cached)
                        return@catch
                    }
                    throw error
                }
        )
    }

    override fun observeApprovedDirectoryUsers(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        val query = db.collection("users")
            .whereEqualTo("status", UserStatus.APPROVED.wireValue)
            .limit(200)
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .filter { it.isApprovedVolunteerOrAdmin() }
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    if (isQuotaExceededError(error)) {
                        val cached = try {
                            query.get(Source.CACHE).await().toObjects(
                                UserProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                                .filter { it.isApprovedVolunteerOrAdmin() }
                                .sortedBy { it.displayName.lowercase() }
                        } catch (_: Exception) {
                            emptyList()
                        }
                        emit(cached)
                        return@catch
                    }
                    throw error
                }
        )
    }

    override fun observeAnimals(includePrivate: Boolean): Flow<AnimalsSnapshotResult> = flow {
        val uid = requireUserId()
        // Ensure Firebase Auth has a minted ID token ready for Firestore's credentials provider
        // before opening the real-time Listen stream (prevents post-login PERMISSION_DENIED races).
        try {
            auth.currentUser?.getIdToken(false)?.await()
        } catch (_: Exception) {
            // Proceed and let Firestore report any genuine auth/network failure
        }
        val path = "animals"
        val publicQuery = db.collection("animals")
            .whereEqualTo("isArchived", false)
            .whereEqualTo("isPrivate", false)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(MAX_ANIMALS_QUERY_LIMIT)

        // Reuse the already-deployed (isArchived, isPrivate, updatedAt) composite index for both
        // public and private streams so admins see all active animals immediately with zero new indexes.
        val sourceFlow: Flow<AnimalsSnapshotResult> = if (!includePrivate) {
            publicQuery.snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val list = snapshot.documents
                        .mapNotNull { it.toSafeAnimalRecord() }
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                    AnimalsSnapshotResult(
                        animals = list,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                        quotaExceeded = false
                    )
                }
        } else {
            val privateQuery = db.collection("animals")
                .whereEqualTo("isArchived", false)
                .whereEqualTo("isPrivate", true)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(MAX_ANIMALS_QUERY_LIMIT)
            combine(
                publicQuery.snapshots(MetadataChanges.INCLUDE),
                privateQuery.snapshots(MetadataChanges.INCLUDE)
            ) { publicSnap, privateSnap ->
                val mergedById = linkedMapOf<String, AnimalRecord>()
                for (doc in publicSnap.documents) {
                    doc.toSafeAnimalRecord()?.let { mergedById[it.id] = it }
                }
                for (doc in privateSnap.documents) {
                    doc.toSafeAnimalRecord()?.let { mergedById[it.id] = it }
                }
                val list = mergedById.values
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                AnimalsSnapshotResult(
                    animals = list,
                    isFromCache = publicSnap.metadata.isFromCache && privateSnap.metadata.isFromCache,
                    hasPendingWrites = publicSnap.metadata.hasPendingWrites() || privateSnap.metadata.hasPendingWrites(),
                    quotaExceeded = false
                )
            }
        }

        emitAll(
            sourceFlow
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    if (isQuotaExceededError(error)) {
                        val cached = try {
                            val merged = linkedMapOf<String, AnimalRecord>()
                            publicQuery.get(Source.CACHE).await().documents
                                .mapNotNull { it.toSafeAnimalRecord() }
                                .forEach { merged[it.id] = it }
                            if (includePrivate) {
                                db.collection("animals")
                                    .whereEqualTo("isArchived", false)
                                    .whereEqualTo("isPrivate", true)
                                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                                    .limit(MAX_ANIMALS_QUERY_LIMIT)
                                    .get(Source.CACHE).await().documents
                                    .mapNotNull { it.toSafeAnimalRecord() }
                                    .forEach { merged[it.id] = it }
                            }
                            merged.values
                                .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                        } catch (_: Exception) {
                            emptyList()
                        }
                        emit(
                            AnimalsSnapshotResult(
                                animals = cached,
                                isFromCache = true,
                                hasPendingWrites = false,
                                quotaExceeded = true
                            )
                        )
                        return@catch
                    }
                    throw error
                }
        )
    }

    override fun observeAnimalMedia(animalId: String): Flow<List<AnimalMedia>> = flow {
        val uid = requireUserId()
        require(animalId.isNotBlank()) { "Animal ID must not be blank" }
        val path = "animals/$animalId/media"
        val query = db.collection("animals").document(animalId)
            .collection("media")
            .whereEqualTo("registryScope", REGISTRY_SCOPE_PUBLIC)
            .limit(20)
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AnimalMedia::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    if (isQuotaExceededError(error)) {
                        val cached = try {
                            query.get(Source.CACHE).await().toObjects(
                                AnimalMedia::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            ).sortedBy { it.createdAt?.seconds ?: 0L }
                        } catch (_: Exception) {
                            emptyList()
                        }
                        emit(cached)
                        return@catch
                    }
                    throw error
                }
        )
    }

    override fun observeActivityLogs(isAdmin: Boolean, currentUid: String): Flow<List<ActivityLog>> = flow {
        val uid = requireUserId()
        val path = "activity_logs"
        // Server-side limit prevents full collection scans that exhaust daily free-tier read quotas.
        val query = if (isAdmin) {
            db.collection("activity_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(MAX_ACTIVITY_LOGS_QUERY_LIMIT)
        } else {
            db.collection("activity_logs")
                .whereEqualTo("actorUid", currentUid)
                .limit(MAX_ACTIVITY_LOGS_QUERY_LIMIT)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ActivityLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    if (isQuotaExceededError(error)) {
                        val cached = try {
                            query.get(Source.CACHE).await().toObjects(
                                ActivityLog::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                        } catch (_: Exception) {
                            emptyList()
                        }
                        emit(cached)
                        return@catch
                    }
                    throw error
                }
        )
    }

    override suspend fun createAnimal(
        animal: AnimalRecord,
        mediaDrafts: List<PendingMediaDraft>,
        actorRole: UserRole,
        isOnline: Boolean,
        createdByApprovedUser: Boolean
    ): Result<Pair<String, WriteOutcome>> {
        val docId = "anm_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "animals/$docId"
        return try {
            val uid = requireUserId()
            val actorName = currentDisplayName().take(80)
            val cleanName = animal.name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Animal name is required" }

            val photoDrafts = mediaDrafts.filter { it.mediaType.name == "PHOTO" }
            val videoDrafts = mediaDrafts.filter { it.mediaType.name == "VIDEO" }
            val coverPhoto = (animal.coverPhotoBase64 ?: photoDrafts.firstOrNull()?.dataBase64)
                ?.takeIf { it.isNotBlank() && it.length <= 220000 }

            val resolvedSterilization = animal.resolvedSterilizationStatus()
            val syncedTags = syncSterilizationTags(sanitizeAnimalTags(animal.tags), resolvedSterilization)
            val actorEmail = (auth.currentUser?.email ?: "").trim().lowercase().take(150)

            val exactLat = animal.safeLatitude()
            val exactLon = animal.safeLongitude()
            val roundedCoords = roundPublicCoordinates(exactLat, exactLon)
            val geohash = computePublicGeohash6(exactLat, exactLon)
            val resolvedTeamId = if (createdByApprovedUser) {
                animal.teamId?.takeIf { isValidTeamId(it) }
            } else {
                null
            }
            val resolvedIsPrivate = if (resolvedTeamId != null) animal.isPrivate else false
            val normalizedTag = normalizeEarTagId(animal.tagNumber)

            val adopterName = if (animal.resolvedStatus() == AnimalStatus.PLACED) {
                animal.adopterName.trim().take(120)
            } else ""
            val adopterPhone = if (animal.resolvedStatus() == AnimalStatus.PLACED) {
                animal.adopterPhone.trim().take(40)
            } else ""
            val adopterAddress = if (animal.resolvedStatus() == AnimalStatus.PLACED) {
                animal.adopterAddress.trim().take(250)
            } else ""
            val fosterName = if (animal.resolvedStatus() == AnimalStatus.IN_FOSTER) {
                animal.fosterName.trim().take(120)
            } else ""
            val fosterPhone = if (animal.resolvedStatus() == AnimalStatus.IN_FOSTER) {
                animal.fosterPhone.trim().take(40)
            } else ""
            val fosterAddress = if (animal.resolvedStatus() == AnimalStatus.IN_FOSTER) {
                animal.fosterAddress.trim().take(250)
            } else ""

            val payload = buildMap<String, Any?> {
                put("registryScope", REGISTRY_SCOPE_PUBLIC)
                put("name", cleanName)
                put("species", animal.resolvedSpecies().name)
                put("status", animal.resolvedStatus().name)
                put(
                    "shelterName",
                    if (animal.resolvedStatus() == AnimalStatus.IN_SHELTER) {
                        animal.shelterName.trim().take(150)
                    } else {
                        ""
                    }
                )
                put("adopterName", adopterName)
                put("adopterPhone", adopterPhone)
                put("adopterAddress", adopterAddress)
                put("fosterName", fosterName)
                put("fosterPhone", fosterPhone)
                put("fosterAddress", fosterAddress)
                put("age", animal.age.trim().take(40))
                put("sex", animal.resolvedSex().name)
                put("sterilizationStatus", resolvedSterilization.wireValue)
                put("tagNumber", normalizedTag)
                put("tags", syncedTags)
                put("healthNotes", animal.healthNotes.trim().take(2000))
                put("vaccinations", animal.vaccinations.map { it.trim().take(100) }.filter { it.isNotEmpty() }.take(30))
                put("urgentAdoption", animal.urgentAdoption)
                put("urgentReason", animal.urgentReason.trim().take(300))
                put("latitude", roundedCoords.latitude)
                put("longitude", roundedCoords.longitude)
                put("geohash", geohash)
                put("locationLabel", animal.locationLabel.trim().take(200))
                put("teamId", resolvedTeamId)
                put("isPrivate", resolvedIsPrivate)
                put("isArchived", false)
                animal.medicalCardName?.takeIf { it.isNotBlank() }?.let { put("medicalCardName", it.take(150)) }
                animal.medicalCardMimeType?.takeIf { it.isNotBlank() }?.let { put("medicalCardMimeType", it.take(80)) }
                animal.medicalCardSummary?.takeIf { it.isNotBlank() }?.let { put("medicalCardSummary", it.take(3000)) }
                coverPhoto?.let { put("coverPhotoBase64", it) }
                put("photoCount", photoDrafts.size.coerceIn(0, 20))
                put("videoCount", videoDrafts.size.coerceIn(0, 10))
                animal.videoLink?.takeIf { it.isNotBlank() }?.let { put("videoLink", it.take(500)) }
                put("createdByApprovedUser", createdByApprovedUser)
                put("createdByUid", uid)
                put("createdByName", actorName)
                put("createdByEmail", actorEmail)
                put("updatedByUid", uid)
                put("updatedByName", actorName)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
                put("updateHistory", emptyList<Map<String, Any>>())
            }

            val docRef = db.collection("animals").document(docId)
            val batch = db.batch()
            batch.set(docRef, payload)

            // Pending blind-drop users MUST NOT write private/location or private/contacts per firestore.rules.
            if (createdByApprovedUser) {
                batch.set(
                    docRef.collection("private").document("location"),
                    mapOf<String, Any?>(
                        "latitude" to exactLat,
                        "longitude" to exactLon,
                        "locationLabel" to animal.locationLabel.trim().take(200).ifEmpty { null },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val hasPrivateContacts = adopterName.isNotEmpty() || adopterPhone.isNotEmpty() ||
                    adopterAddress.isNotEmpty() || fosterName.isNotEmpty() ||
                    fosterPhone.isNotEmpty() || fosterAddress.isNotEmpty()
                if (hasPrivateContacts) {
                    batch.set(
                        docRef.collection("private").document("contacts"),
                        mapOf<String, Any?>(
                            "adopterName" to adopterName.ifEmpty { null },
                            "adopterPhone" to adopterPhone.ifEmpty { null },
                            "adopterAddress" to adopterAddress.ifEmpty { null },
                            "fosterName" to fosterName.ifEmpty { null },
                            "fosterPhone" to fosterPhone.ifEmpty { null },
                            "fosterAddress" to fosterAddress.ifEmpty { null },
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            for (draft in mediaDrafts) {
                val mediaPayload = buildMap<String, Any> {
                    put("animalId", docId)
                    put("registryScope", REGISTRY_SCOPE_PUBLIC)
                    put("mediaType", draft.mediaType.name)
                    put("fileName", draft.fileName.trim().ifBlank { "media_item" }.take(150))
                    put("mimeType", draft.mimeType.trim().ifBlank { "application/octet-stream" }.take(100))
                    draft.dataBase64?.takeIf { it.isNotBlank() && it.length <= 220000 }?.let { put("dataBase64", it) }
                    draft.externalUrl?.takeIf { it.isNotBlank() }?.let { put("externalUrl", it.take(500)) }
                    draft.localUri?.takeIf { it.isNotBlank() }?.let { put("localUri", it.take(500)) }
                    draft.durationSec?.let { put("durationSec", it.coerceIn(0L, 3600L)) }
                    put("uploadedByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                val mediaId = draft.id.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank {
                    "m_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                }
                batch.set(docRef.collection("media").document(mediaId), mediaPayload)
            }

            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("activity_logs").document(logId),
                buildActivityLogPayload(
                    actorUid = uid,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = ActivityAction.ANIMAL_CREATED,
                    targetId = docId,
                    targetName = cleanName,
                    details = "${animal.resolvedSpecies().name} • ${animal.resolvedStatus().name} • ${animal.locationLabel.take(120)}"
                )
            )

            val outcome = executeOfflineAwareWrite(isOnline) {
                batch.commit()
            }
            v1Cache.invalidateAnimalLists()

            Result.success(docId to outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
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
        val path = "animals/${animal.id}"
        return try {
            val uid = requireUserId()
            require(animal.id.isNotBlank()) { "Animal ID must not be blank for update" }
            val actorName = currentDisplayName().take(80)
            val cleanName = animal.name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Animal name is required" }

            val resolvedSterilization = animal.resolvedSterilizationStatus()
            val syncedTags = syncSterilizationTags(sanitizeAnimalTags(animal.tags), resolvedSterilization)
            val actorEmail = (auth.currentUser?.email ?: "").trim().lowercase().take(150)

            val updates = buildMap<String, Any?> {
                put("name", cleanName)
                put("species", animal.resolvedSpecies().name)
                put("status", animal.resolvedStatus().name)
                put(
                    "shelterName",
                    if (animal.resolvedStatus() == AnimalStatus.IN_SHELTER) {
                        animal.shelterName.trim().take(150)
                    } else {
                        ""
                    }
                )
                put(
                    "adopterName",
                    if (animal.resolvedStatus() == AnimalStatus.PLACED) {
                        animal.adopterName.trim().take(120)
                    } else {
                        ""
                    }
                )
                put(
                    "adopterPhone",
                    if (animal.resolvedStatus() == AnimalStatus.PLACED) {
                        animal.adopterPhone.trim().take(40)
                    } else {
                        ""
                    }
                )
                put(
                    "adopterAddress",
                    if (animal.resolvedStatus() == AnimalStatus.PLACED) {
                        animal.adopterAddress.trim().take(250)
                    } else {
                        ""
                    }
                )
                put(
                    "fosterName",
                    if (animal.resolvedStatus() == AnimalStatus.IN_FOSTER) {
                        animal.fosterName.trim().take(120)
                    } else {
                        ""
                    }
                )
                put(
                    "fosterPhone",
                    if (animal.resolvedStatus() == AnimalStatus.IN_FOSTER) {
                        animal.fosterPhone.trim().take(40)
                    } else {
                        ""
                    }
                )
                put(
                    "fosterAddress",
                    if (animal.resolvedStatus() == AnimalStatus.IN_FOSTER) {
                        animal.fosterAddress.trim().take(250)
                    } else {
                        ""
                    }
                )
                put("age", animal.age.trim().take(40))
                put("sex", animal.resolvedSex().name)
                put("sterilizationStatus", resolvedSterilization.wireValue)
                val exactLat = animal.safeLatitude()
                val exactLon = animal.safeLongitude()
                val roundedCoords = roundPublicCoordinates(exactLat, exactLon)
                val geohash = computePublicGeohash6(exactLat, exactLon)
                val resolvedTeamId = animal.teamId?.takeIf { isValidTeamId(it) }
                val resolvedIsPrivate = if (resolvedTeamId != null) animal.isPrivate else false
                put("tagNumber", normalizeEarTagId(animal.tagNumber))
                put("tags", syncedTags)
                put("healthNotes", animal.healthNotes.trim().take(2000))
                put("vaccinations", animal.vaccinations.map { it.trim().take(100) }.filter { it.isNotEmpty() }.take(30))
                put("urgentAdoption", animal.urgentAdoption)
                put("urgentReason", animal.urgentReason.trim().take(300))
                put("latitude", roundedCoords.latitude)
                put("longitude", roundedCoords.longitude)
                put("geohash", geohash)
                put("locationLabel", animal.locationLabel.trim().take(200))
                put("teamId", resolvedTeamId)
                put("isPrivate", resolvedIsPrivate)
                put("isArchived", animal.isArchived)
                put("medicalCardName", animal.medicalCardName?.trim()?.takeIf { it.isNotEmpty() }?.take(150))
                put("medicalCardMimeType", animal.medicalCardMimeType?.trim()?.takeIf { it.isNotEmpty() }?.take(80))
                put("medicalCardSummary", animal.medicalCardSummary?.trim()?.takeIf { it.isNotEmpty() }?.take(3000))
                put("coverPhotoBase64", animal.coverPhotoBase64?.takeIf { it.isNotBlank() && it.length <= 220000 })
                put("photoCount", totalPhotoCount.coerceIn(0, 20))
                put("videoCount", totalVideoCount.coerceIn(0, 10))
                animal.videoLink?.takeIf { it.isNotBlank() }?.let { put("videoLink", it.take(500)) }
                if (animal.createdByEmail.isBlank() && animal.createdByUid == uid && actorEmail.isNotBlank()) {
                    put("createdByEmail", actorEmail)
                }
                put("updatedByUid", uid)
                put("updatedByName", actorName)
                put("updatedAt", FieldValue.serverTimestamp())
                put(
                    "updateHistory",
                    buildNextUpdateHistory(
                        existing = animal,
                        fallbackActorUid = uid,
                        fallbackActorName = actorName
                    ).map { it.toFirestoreMap() }
                )
            }

            val docRef = db.collection("animals").document(animal.id)
            val batch = db.batch()
            batch.update(docRef, updates)
            batch.set(
                docRef.collection("private").document("location"),
                mapOf<String, Any?>(
                    "latitude" to animal.safeLatitude(),
                    "longitude" to animal.safeLongitude(),
                    "locationLabel" to animal.locationLabel.trim().take(200).ifEmpty { null },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            for (mediaIdToRemove in removedMediaIds.distinct()) {
                val cleanId = mediaIdToRemove.trim()
                if (cleanId.isNotEmpty() && cleanId != "cover") {
                    batch.delete(docRef.collection("media").document(cleanId))
                }
            }

            for (draft in newMediaDrafts) {
                val mediaPayload = buildMap<String, Any> {
                    put("animalId", animal.id)
                    put("registryScope", REGISTRY_SCOPE_PUBLIC)
                    put("mediaType", draft.mediaType.name)
                    put("fileName", draft.fileName.trim().ifBlank { "media_item" }.take(150))
                    put("mimeType", draft.mimeType.trim().ifBlank { "application/octet-stream" }.take(100))
                    draft.dataBase64?.takeIf { it.isNotBlank() && it.length <= 220000 }?.let { put("dataBase64", it) }
                    draft.externalUrl?.takeIf { it.isNotBlank() }?.let { put("externalUrl", it.take(500)) }
                    draft.localUri?.takeIf { it.isNotBlank() }?.let { put("localUri", it.take(500)) }
                    draft.durationSec?.let { put("durationSec", it.coerceIn(0L, 3600L)) }
                    put("uploadedByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                val mediaId = draft.id.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank {
                    "m_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                }
                batch.set(docRef.collection("media").document(mediaId), mediaPayload)
            }

            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("activity_logs").document(logId),
                buildActivityLogPayload(
                    actorUid = uid,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = ActivityAction.ANIMAL_UPDATED,
                    targetId = animal.id,
                    targetName = cleanName,
                    details = "Updated profile (${animal.resolvedStatus().name})"
                )
            )

            val outcome = executeOfflineAwareWrite(isOnline) {
                batch.commit()
            }
            v1Cache.invalidateAnimalLists()

            if (appContext != null) {
                removedLocalPaths.forEach { localPath ->
                    MediaProcessor.deleteLocalVideoIfManaged(appContext, localPath)
                    MediaProcessor.deleteLocalMedicalDocIfManaged(appContext, localPath)
                }
            }

            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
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
        val path = "animals/${animal.id}"
        return try {
            val uid = requireUserId()
            require(animal.id.isNotBlank()) { "Animal ID must not be blank" }
            val actorName = currentDisplayName().take(80)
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
            val docRef = db.collection("animals").document(animal.id)
            val batch = db.batch()
            batch.update(
                docRef,
                mapOf(
                    "status" to newStatus.name,
                    "shelterName" to resolvedShelter,
                    "adopterName" to resolvedAdopterName,
                    "adopterPhone" to resolvedAdopterPhone,
                    "adopterAddress" to resolvedAdopterAddress,
                    "fosterName" to resolvedFosterName,
                    "fosterPhone" to resolvedFosterPhone,
                    "fosterAddress" to resolvedFosterAddress,
                    "updatedByUid" to uid,
                    "updatedByName" to actorName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "updateHistory" to buildNextUpdateHistory(
                        existing = animal,
                        fallbackActorUid = uid,
                        fallbackActorName = actorName
                    ).map { it.toFirestoreMap() }
                )
            )
            val contextSuffix = when {
                newStatus == AnimalStatus.IN_SHELTER && resolvedShelter.isNotEmpty() -> " ($resolvedShelter)"
                newStatus == AnimalStatus.PLACED && resolvedAdopterName.isNotEmpty() -> " ($resolvedAdopterName)"
                newStatus == AnimalStatus.IN_FOSTER && resolvedFosterName.isNotEmpty() -> " ($resolvedFosterName)"
                else -> ""
            }
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("activity_logs").document(logId),
                buildActivityLogPayload(
                    actorUid = uid,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = ActivityAction.STATUS_CHANGED,
                    targetId = animal.id,
                    targetName = animal.name,
                    details = "${animal.status} -> ${newStatus.name}$contextSuffix"
                )
            )
            val outcome = executeOfflineAwareWrite(isOnline) {
                batch.commit()
            }
            v1Cache.invalidateAnimalLists()
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateAnimalLocation(
        animal: AnimalRecord,
        latitude: Double,
        longitude: Double,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val path = "animals/${animal.id}"
        return try {
            val uid = requireUserId()
            require(animal.id.isNotBlank()) { "Animal ID must not be blank" }
            require(latitude.isFinite() && longitude.isFinite()) { "Coordinates must be finite" }
            val safeLat = latitude.coerceIn(-85.0, 85.0)
            val safeLon = longitude.coerceIn(-180.0, 180.0)
            val roundedCoords = roundPublicCoordinates(safeLat, safeLon)
            val geohash = computePublicGeohash6(safeLat, safeLon)
            val actorName = currentDisplayName().take(80)

            val docRef = db.collection("animals").document(animal.id)
            val batch = db.batch()
            batch.update(
                docRef,
                mapOf(
                    "latitude" to roundedCoords.latitude,
                    "longitude" to roundedCoords.longitude,
                    "geohash" to geohash,
                    "updatedByUid" to uid,
                    "updatedByName" to actorName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "updateHistory" to buildNextUpdateHistory(
                        existing = animal,
                        fallbackActorUid = uid,
                        fallbackActorName = actorName
                    ).map { it.toFirestoreMap() }
                )
            )
            batch.set(
                docRef.collection("private").document("location"),
                mapOf<String, Any?>(
                    "latitude" to safeLat,
                    "longitude" to safeLon,
                    "locationLabel" to animal.locationLabel.trim().take(200).ifEmpty { null },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("activity_logs").document(logId),
                buildActivityLogPayload(
                    actorUid = uid,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = ActivityAction.ANIMAL_UPDATED,
                    targetId = animal.id,
                    targetName = animal.name,
                    details = String.format(
                        java.util.Locale.US,
                        "Moved map pin to ~%.3f, %.3f",
                        roundedCoords.latitude,
                        roundedCoords.longitude
                    )
                )
            )
            val outcome = executeOfflineAwareWrite(isOnline) {
                batch.commit()
            }
            v1Cache.invalidateAnimalLists()
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteAnimal(
        animal: AnimalRecord,
        actorRole: UserRole,
        isOnline: Boolean,
        appContext: Context?
    ): Result<WriteOutcome> {
        val path = "animals/${animal.id}"
        return try {
            val uid = requireUserId()
            require(animal.id.isNotBlank()) { "Animal ID must not be blank" }
            val actorName = currentDisplayName().take(80)
            val animalRef = db.collection("animals").document(animal.id)

            // Collect media subcollection docs to cascade-delete and clean up managed local video files
            val mediaDocs = try {
                val snap = withTimeout(if (isOnline) 2_500L else 1_000L) {
                    animalRef.collection("media")
                        .whereEqualTo("registryScope", REGISTRY_SCOPE_PUBLIC)
                        .get()
                        .await()
                }
                snap.documents
            } catch (_: Exception) {
                emptyList()
            }

            val localPathsToDelete = mediaDocs.mapNotNull { it.getString("localUri") }
            val batch = db.batch()
            for (mediaDoc in mediaDocs) {
                val uploadedBy = mediaDoc.getString("uploadedByUid")
                if (actorRole == UserRole.ADMIN || uploadedBy == uid || animal.createdByUid == uid) {
                    batch.delete(mediaDoc.reference)
                }
            }
            batch.delete(animalRef)

            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("activity_logs").document(logId),
                buildActivityLogPayload(
                    actorUid = uid,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = ActivityAction.ANIMAL_DELETED,
                    targetId = animal.id,
                    targetName = animal.name,
                    details = "Removed record ${animal.name}"
                )
            )

            val outcome = executeOfflineAwareWrite(isOnline) {
                batch.commit()
            }
            v1Cache.invalidateAnimalLists()

            if (appContext != null) {
                localPathsToDelete.forEach { localPath ->
                    MediaProcessor.deleteLocalVideoIfManaged(appContext, localPath)
                    MediaProcessor.deleteLocalMedicalDocIfManaged(appContext, localPath)
                }
            }

            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateUserRole(
        targetUser: UserProfile,
        newRole: UserRole,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val path = "users/${targetUser.uid}"
        return try {
            val uid = requireUserId()
            val actorName = currentDisplayName().take(80)
            val batch = db.batch()
            batch.update(
                db.collection("users").document(targetUser.uid),
                mapOf(
                    "role" to newRole.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("activity_logs").document(logId),
                buildActivityLogPayload(
                    actorUid = uid,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = ActivityAction.ROLE_UPDATED,
                    targetId = targetUser.uid,
                    targetName = targetUser.displayName,
                    details = "Role changed: ${targetUser.role} -> ${newRole.wireValue}"
                )
            )
            val outcome = executeOfflineAwareWrite(isOnline) {
                batch.commit()
            }
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun approveUser(
        targetUser: UserProfile,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = updateUserStatusInternal(
        targetUser = targetUser,
        newStatus = UserStatus.APPROVED,
        blockReason = "",
        action = ActivityAction.USER_APPROVED,
        details = "Approved account (${targetUser.email})",
        actorRole = actorRole,
        isOnline = isOnline
    )

    override suspend fun blockUser(
        targetUser: UserProfile,
        reason: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val cleanReason = reason.trim().take(300)
        val details = if (cleanReason.isNotEmpty()) {
            "Blocked volunteer (${targetUser.email}): $cleanReason"
        } else {
            "Blocked volunteer (${targetUser.email})"
        }
        return updateUserStatusInternal(
            targetUser = targetUser,
            newStatus = UserStatus.BLOCKED,
            blockReason = cleanReason,
            action = ActivityAction.USER_BLOCKED,
            details = details,
            actorRole = actorRole,
            isOnline = isOnline
        )
    }

    override suspend fun unblockUser(
        targetUser: UserProfile,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = updateUserStatusInternal(
        targetUser = targetUser,
        newStatus = UserStatus.APPROVED,
        blockReason = "",
        action = ActivityAction.USER_UNBLOCKED,
        details = "Unblocked volunteer (${targetUser.email})",
        actorRole = actorRole,
        isOnline = isOnline
    )

    private suspend fun updateUserStatusInternal(
        targetUser: UserProfile,
        newStatus: UserStatus,
        blockReason: String,
        action: ActivityAction,
        details: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> {
        val path = "users/${targetUser.uid}"
        return try {
            val uid = requireUserId()
            val actorName = currentDisplayName().take(80)
            val batch = db.batch()
            batch.update(
                db.collection("users").document(targetUser.uid),
                mapOf(
                    "status" to newStatus.wireValue,
                    "statusUpdatedBy" to uid,
                    "statusUpdatedAt" to FieldValue.serverTimestamp(),
                    "blockReason" to blockReason.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("activity_logs").document(logId),
                buildActivityLogPayload(
                    actorUid = uid,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = action,
                    targetId = targetUser.uid,
                    targetName = targetUser.displayName.ifBlank { targetUser.email },
                    details = details.take(500)
                )
            )
            val outcome = executeOfflineAwareWrite(isOnline) {
                batch.commit()
            }
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateOwnPreferredLanguage(langCode: String, isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            val cleanLang = if (langCode == "uk") "uk" else "en"
            executeOfflineAwareWrite(isOnline) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "preferredLanguage" to cleanLang,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordCustomActivity(
        action: ActivityAction,
        targetId: String,
        targetName: String,
        details: String,
        actorRole: UserRole,
        isOnline: Boolean
    ) {
        val uid = auth.currentUser?.uid ?: return
        try {
            logActivityInternal(
                actorUid = uid,
                actorName = currentDisplayName().take(80),
                actorRole = actorRole,
                action = action,
                targetId = targetId,
                targetName = targetName,
                details = details,
                isOnline = isOnline
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Non-fatal activity log failure: ${e.message}")
        }
    }

    private fun buildActivityLogPayload(
        actorUid: String,
        actorName: String,
        actorRole: UserRole,
        action: ActivityAction,
        targetId: String,
        targetName: String,
        details: String
    ): Map<String, Any> = mapOf(
        "actorUid" to actorUid.take(128),
        "actorName" to actorName.take(80),
        "actorRole" to actorRole.wireValue,
        "action" to action.name,
        "targetId" to targetId.take(128),
        "targetName" to targetName.take(120),
        "details" to details.take(500),
        "createdAt" to FieldValue.serverTimestamp()
    )

    private suspend fun logActivityInternal(
        actorUid: String,
        actorName: String,
        actorRole: UserRole,
        action: ActivityAction,
        targetId: String,
        targetName: String,
        details: String,
        isOnline: Boolean
    ) {
        val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val payload = buildActivityLogPayload(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            action = action,
            targetId = targetId,
            targetName = targetName,
            details = details
        )
        try {
            executeOfflineAwareWrite(isOnline) {
                db.collection("activity_logs").document(logId).set(payload)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "activity_logs/$logId")
        }
    }

    /**
     * When online, awaits server acknowledgement (with a 6s fallback in case the network drops
     * mid-flight, since Firestore has already committed the mutation to its local persistent cache).
     * When offline, enqueues the write immediately in local persistent cache so UI never blocks
     * and Firestore automatically syncs upon reconnection.
     */
    private suspend fun executeOfflineAwareWrite(
        isOnline: Boolean,
        block: () -> com.google.android.gms.tasks.Task<Void>
    ): WriteOutcome {
        val task = block()
        if (!isOnline) {
            return WriteOutcome.QUEUED_OFFLINE
        }
        return try {
            withTimeout(ONLINE_WRITE_TIMEOUT_MS) {
                task.await()
            }
            WriteOutcome.SYNCED_CLOUD
        } catch (_: TimeoutCancellationException) {
            WriteOutcome.QUEUED_OFFLINE
        }
    }

    override suspend fun flushPendingWrites() {
        try {
            withTimeoutOrNull(3_000L) {
                db.waitForPendingWrites().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Non-fatal waitForPendingWrites failure before sign-out: ${e.message}")
        }
    }
}
