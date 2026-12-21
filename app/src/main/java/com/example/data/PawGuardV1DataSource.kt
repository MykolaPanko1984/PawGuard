package com.example.data

import com.example.model.ActivityAction
import com.example.model.AnimalRecord
import com.example.model.MAX_TEAMS_LIMIT
import com.example.model.PrivateAnimalContacts
import com.example.model.PrivateAnimalLocation
import com.example.model.Team
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.WriteOutcome
import com.example.model.isValidTeamId
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.UUID

const val FIRESTORE_IN_QUERY_MAX = 30
const val ADMIN_BOUNDED_PAGE_LIMIT = 50L

data class V1AnimalsQueryResult(
    val animals: List<AnimalRecord>,
    val isTruncated: Boolean,
    val fromCache: Boolean,
    val throttled: Boolean = false,
    val retryAfterMs: Long = 0L
)

data class LegacyMigrationReport(
    val scannedCount: Int = 0,
    val migratedCount: Int = 0,
    val failedCount: Int = 0
)

sealed interface DirectAnimalLookupResult {
    data class Ok(val animal: AnimalRecord) : DirectAnimalLookupResult
    data class PermissionDenied(val message: String) : DirectAnimalLookupResult
    data class NotFound(val message: String) : DirectAnimalLookupResult
    data class Unavailable(val message: String) : DirectAnimalLookupResult
}

fun mapDirectLookupError(error: Throwable): DirectAnimalLookupResult {
    val firestoreErr = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    val message = firestoreErr?.message ?: error.message ?: "Firestore request failed"
    return when (firestoreErr?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            DirectAnimalLookupResult.PermissionDenied(message)
        FirebaseFirestoreException.Code.NOT_FOUND ->
            DirectAnimalLookupResult.NotFound(message)
        else -> {
            val lower = message.lowercase()
            when {
                lower.contains("permission_denied") || lower.contains("permission-denied") ->
                    DirectAnimalLookupResult.PermissionDenied(message)
                lower.contains("not_found") || lower.contains("not-found") ->
                    DirectAnimalLookupResult.NotFound(message)
                else -> DirectAnimalLookupResult.Unavailable(message)
            }
        }
    }
}

/**
 * Safely converts a Firestore DocumentSnapshot into [AnimalRecord], ensuring legacy missing
 * fields and explicitly null `tagNumber` values never produce null-dereference crashes.
 */
fun DocumentSnapshot.toSafeAnimalRecord(): AnimalRecord? {
    if (!exists()) return null
    val raw = toObject(
        AnimalRecord::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
    ) ?: return null
    @Suppress("USELESS_ELVIS")
    val safeTag: String = raw.tagNumber ?: ""
    val validTeamId = raw.teamId?.takeIf { isValidTeamId(it) }
    val safePrivate = raw.isPrivate && validTeamId != null
    return if (safeTag !== raw.tagNumber || validTeamId != raw.teamId || safePrivate != raw.isPrivate) {
        raw.copy(
            tagNumber = safeTag,
            teamId = validTeamId,
            isPrivate = safePrivate
        )
    } else {
        raw
    }
}

/**
 * Pure cache/cooldown-aware query orchestrator decoupled from Firebase SDK so unit tests
 * can deterministically verify TTL caching, mutation invalidation, session wipes, cooldowns,
 * and fresh direct-link bypass without mocking final Firestore classes.
 */
class PawGuardV1QueryCoordinator(
    val cache: PawGuardV1Cache = PawGuardV1Cache()
) {
    suspend fun loadTeamsDirectory(
        uid: String? = null,
        teamIds: List<String>? = null,
        forceRefresh: Boolean = false,
        fetcher: suspend () -> List<Team>
    ): Map<String, TeamBadgeInfo> {
        if (uid != null) {
            cache.syncSession(uid, teamIds)
        }
        if (!forceRefresh) {
            cache.getTeamsMap()?.let { return it }
        }
        return cache.setTeams(fetcher())
    }

    suspend fun fetchPublicAnimalsInArea(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMeters: Double,
        uid: String? = null,
        teamIds: List<String>? = null,
        forceRefresh: Boolean = false,
        respectCooldown: Boolean = true,
        includePrivate: Boolean = false,
        queryBound: suspend (GeohashBound) -> List<AnimalRecord>
    ): V1AnimalsQueryResult {
        if (uid != null) {
            cache.syncSession(uid, teamIds)
        }
        val baseKey = buildPublicAreaCacheKey(centerLatitude, centerLongitude, radiusMeters)
        val cacheKey = if (includePrivate) "$baseKey|admin_all" else baseKey
        if (!forceRefresh) {
            cache.getAnimalList(cacheKey)?.let { cached ->
                return V1AnimalsQueryResult(
                    animals = cached.animals,
                    isTruncated = cached.isTruncated,
                    fromCache = true,
                    throttled = false,
                    retryAfterMs = 0L
                )
            }
        }
        if (respectCooldown) {
            val cooldown = cache.checkAreaSearchCooldown()
            if (!cooldown.allowed) {
                return V1AnimalsQueryResult(
                    animals = emptyList(),
                    isTruncated = false,
                    fromCache = false,
                    throttled = true,
                    retryAfterMs = cooldown.retryAfterMs
                )
            }
        }
        cache.recordAreaSearch()
        val bounds = getNormalizedGeohashBounds6(centerLatitude, centerLongitude, radiusMeters)
        val chunks = coroutineScope {
            bounds.map { bound -> async { queryBound(bound) } }.awaitAll()
        }
        val merged = filterAndDedupeGeoAnimals(
            chunks = chunks,
            centerLatitude = centerLatitude,
            centerLongitude = centerLongitude,
            radiusMeters = radiusMeters,
            pageLimit = MAP_QUERY_PAGE_LIMIT
        )
        cache.setAnimalList(cacheKey, merged.animals, merged.isTruncated)
        return V1AnimalsQueryResult(
            animals = merged.animals,
            isTruncated = merged.isTruncated,
            fromCache = false,
            throttled = false,
            retryAfterMs = 0L
        )
    }

    suspend fun fetchMyTeamAnimals(
        userTeamIds: List<String>,
        uid: String? = null,
        forceRefresh: Boolean = false,
        queryChunk: suspend (List<String>) -> List<AnimalRecord>
    ): V1AnimalsQueryResult {
        if (uid != null) {
            cache.syncSession(uid, userTeamIds)
        }
        val validTeamIds = userTeamIds.filter { isValidTeamId(it) }.distinct()
        if (validTeamIds.isEmpty()) {
            return V1AnimalsQueryResult(
                animals = emptyList(),
                isTruncated = false,
                fromCache = false
            )
        }
        val cacheKey = buildMyTeamCacheKey(validTeamIds)
        if (!forceRefresh) {
            cache.getAnimalList(cacheKey)?.let { cached ->
                return V1AnimalsQueryResult(
                    animals = cached.animals,
                    isTruncated = cached.isTruncated,
                    fromCache = true
                )
            }
        }
        val teamChunks = validTeamIds.chunked(FIRESTORE_IN_QUERY_MAX)
        val resultChunks = coroutineScope {
            teamChunks.map { chunk -> async { queryChunk(chunk) } }.awaitAll()
        }
        val merged = dedupeAndSortAnimalsDesc(resultChunks, MAP_QUERY_PAGE_LIMIT)
        cache.setAnimalList(cacheKey, merged.animals, merged.isTruncated)
        return V1AnimalsQueryResult(
            animals = merged.animals,
            isTruncated = merged.isTruncated,
            fromCache = false
        )
    }

    /**
     * Direct card lookup ALWAYS bypasses the in-memory list cache so revoked access
     * immediately surfaces PermissionDenied rather than returning a stale cached record.
     */
    suspend fun getAnimalByIdFresh(
        animalId: String,
        serverFetch: suspend (String) -> AnimalRecord?
    ): DirectAnimalLookupResult {
        val cleanId = animalId.trim()
        if (cleanId.isEmpty()) {
            return DirectAnimalLookupResult.NotFound("Animal ID is empty.")
        }
        return try {
            val animal = serverFetch(cleanId)
            if (animal == null) {
                DirectAnimalLookupResult.NotFound("Animal $cleanId not found.")
            } else {
                DirectAnimalLookupResult.Ok(animal)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            mapDirectLookupError(e)
        }
    }
}

/**
 * Firestore-backed PawGuard v1 data source implementing one-shot bounded queries,
 * fresh direct card lookups, private subcollection reads, and team/archive mutations.
 */
class PawGuardV1DataSource(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    val cache: PawGuardV1Cache = PawGuardV1Cache()
) {
    private val coordinator = PawGuardV1QueryCoordinator(cache)

    companion object {
        private const val ONLINE_WRITE_TIMEOUT_MS = 6_000L
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    private fun currentDisplayName(): String {
        val user = auth.currentUser
        return user?.displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: user?.email?.substringBefore("@")?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Rescuer"
    }

    fun syncSession(uid: String?, teamIds: List<String>? = null): Boolean =
        cache.syncSession(uid, teamIds)

    fun clearAllCaches() {
        cache.clearAll()
    }

    suspend fun loadTeamsDirectory(
        userTeamIds: List<String>? = null,
        forceRefresh: Boolean = false
    ): Result<Map<String, TeamBadgeInfo>> = runCatching {
        val uid = requireUserId()
        try {
            auth.currentUser?.getIdToken(false)?.await()
        } catch (_: Exception) {
            // Best-effort token warm-up; proceed so offline cache still works.
        }
        coordinator.loadTeamsDirectory(
            uid = uid,
            teamIds = userTeamIds,
            forceRefresh = forceRefresh
        ) {
            val snapshot = db.collection("teams")
                .limit(MAX_TEAMS_LIMIT.toLong())
                .get()
                .await()
            snapshot.documents.mapNotNull { doc ->
                val id = doc.id.trim()
                if (id.isBlank()) return@mapNotNull null
                val name = doc.getString("name")?.trim()?.takeIf { it.isNotEmpty() } ?: id
                val isActive = doc.getBoolean("isActive") ?: true
                Team(
                    id = id,
                    name = name,
                    isActive = isActive,
                    createdAt = doc.getTimestamp(
                        "createdAt",
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ),
                    updatedAt = doc.getTimestamp(
                        "updatedAt",
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }
        }
    }

    /**
     * Public map query ("All" tab):
     * Parallel one-shot .get() calls using normalized 6-char geohash bounds,
     * explicit isArchived == false + isPrivate == false + limit(50).
     */
    suspend fun fetchPublicAnimalsInArea(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMeters: Double,
        userTeamIds: List<String>? = null,
        forceRefresh: Boolean = false,
        respectCooldown: Boolean = true,
        includePrivate: Boolean = false
    ): Result<V1AnimalsQueryResult> = runCatching {
        val uid = requireUserId()
        coordinator.fetchPublicAnimalsInArea(
            centerLatitude = centerLatitude,
            centerLongitude = centerLongitude,
            radiusMeters = radiusMeters,
            uid = uid,
            teamIds = userTeamIds,
            forceRefresh = forceRefresh,
            respectCooldown = respectCooldown,
            includePrivate = includePrivate
        ) { bound ->
            val publicDocs = db.collection("animals")
                .whereEqualTo("isArchived", false)
                .whereEqualTo("isPrivate", false)
                .orderBy("geohash")
                .startAt(bound.startHash)
                .endAt(bound.endHash)
                .limit(MAP_QUERY_PAGE_LIMIT.toLong())
                .get()
                .await()
                .documents
                .mapNotNull { it.toSafeAnimalRecord() }
            if (!includePrivate) {
                publicDocs
            } else {
                val privateDocs = db.collection("animals")
                    .whereEqualTo("isArchived", false)
                    .whereEqualTo("isPrivate", true)
                    .orderBy("geohash")
                    .startAt(bound.startHash)
                    .endAt(bound.endHash)
                    .limit(MAP_QUERY_PAGE_LIMIT.toLong())
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toSafeAnimalRecord() }
                publicDocs + privateDocs
            }
        }
    }

    /**
     * "My Team" query:
     * Uses Stage 2 confirmed `whereIn("teamId", chunk)` (chunked at 30) + `isArchived == false`
     * + `orderBy("updatedAt", DESCENDING)` + `limit(50)`.
     */
    suspend fun fetchMyTeamAnimals(
        userTeamIds: List<String>,
        forceRefresh: Boolean = false
    ): Result<V1AnimalsQueryResult> = runCatching {
        val uid = requireUserId()
        coordinator.fetchMyTeamAnimals(
            userTeamIds = userTeamIds,
            uid = uid,
            forceRefresh = forceRefresh
        ) { chunk ->
            db.collection("animals")
                .whereEqualTo("isArchived", false)
                .whereIn("teamId", chunk)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(MAP_QUERY_PAGE_LIMIT.toLong())
                .get()
                .await()
                .documents
                .mapNotNull { it.toSafeAnimalRecord() }
        }
    }

    /**
     * Direct card lookup (deep link / detail):
     * ALWAYS fetches fresh from Firestore SERVER (never from the list cache).
     */
    suspend fun getAnimalById(animalId: String): DirectAnimalLookupResult =
        coordinator.getAnimalByIdFresh(animalId) { cleanId ->
            val snap = db.collection("animals").document(cleanId).get(Source.SERVER).await()
            snap.toSafeAnimalRecord()
        }

    suspend fun getAnimalPrivateLocation(animalId: String): Result<PrivateAnimalLocation?> = try {
        val cleanId = animalId.trim()
        if (cleanId.isEmpty()) {
            Result.success(null)
        } else {
            val snap = db.collection("animals").document(cleanId)
                .collection("private").document("location")
                .get(Source.SERVER)
                .await()
            val loc = if (snap.exists()) {
                snap.toObject(
                    PrivateAnimalLocation::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }
            Result.success(loc)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseFirestoreException) {
        if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            e.code == FirebaseFirestoreException.Code.NOT_FOUND
        ) {
            Result.success(null)
        } else {
            Result.failure(e)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getAnimalPrivateContacts(animalId: String): Result<PrivateAnimalContacts?> = try {
        val cleanId = animalId.trim()
        if (cleanId.isEmpty()) {
            Result.success(null)
        } else {
            val snap = db.collection("animals").document(cleanId)
                .collection("private").document("contacts")
                .get(Source.SERVER)
                .await()
            val contacts = if (snap.exists()) {
                snap.toObject(
                    PrivateAnimalContacts::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }
            Result.success(contacts)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseFirestoreException) {
        if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            e.code == FirebaseFirestoreException.Code.NOT_FOUND
        ) {
            Result.success(null)
        } else {
            Result.failure(e)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Claims an unowned active card into the actor's team.
     * Strictly modifies ONLY teamId + audit timestamps (never isPrivate or isArchived).
     */
    suspend fun claimAnimalToTeam(
        animalId: String,
        teamId: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = try {
        val uid = requireUserId()
        require(animalId.isNotBlank()) { "Animal ID must not be blank" }
        require(isValidTeamId(teamId)) { "Invalid teamId" }
        val actorName = currentDisplayName().take(80)
        val batch = db.batch()
        batch.update(
            db.collection("animals").document(animalId),
            mapOf(
                "teamId" to teamId,
                "updatedByUid" to uid,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("activity_logs").document(newLogId()),
            buildLogPayload(
                actorUid = uid,
                actorName = actorName,
                actorRole = actorRole,
                action = ActivityAction.ANIMAL_UPDATED,
                targetId = animalId,
                targetName = animalId.take(120),
                details = "Claimed into team $teamId"
            )
        )
        val outcome = executeOfflineAwareWrite(isOnline) { batch.commit() }
        cache.invalidateAnimalLists()
        Result.success(outcome)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Releases a card from its team, explicitly setting `teamId: null` and `isPrivate: false`.
     */
    suspend fun releaseAnimalFromTeam(
        animalId: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = try {
        val uid = requireUserId()
        require(animalId.isNotBlank()) { "Animal ID must not be blank" }
        val actorName = currentDisplayName().take(80)
        val batch = db.batch()
        batch.update(
            db.collection("animals").document(animalId),
            mapOf<String, Any?>(
                "teamId" to null,
                "isPrivate" to false,
                "updatedByUid" to uid,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("activity_logs").document(newLogId()),
            buildLogPayload(
                actorUid = uid,
                actorName = actorName,
                actorRole = actorRole,
                action = ActivityAction.ANIMAL_UPDATED,
                targetId = animalId,
                targetName = animalId.take(120),
                details = "Released from team to public registry"
            )
        )
        val outcome = executeOfflineAwareWrite(isOnline) { batch.commit() }
        cache.invalidateAnimalLists()
        Result.success(outcome)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Soft-archives a duplicate/inactive card (`isArchived: true`). */
    suspend fun markDuplicate(
        animalId: String,
        animalName: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = setArchivedState(
        animalId = animalId,
        animalName = animalName,
        isArchived = true,
        action = ActivityAction.ANIMAL_ARCHIVED,
        details = "Archived card as duplicate/inactive",
        actorRole = actorRole,
        isOnline = isOnline
    )

    /** Restores a soft-archived card (`isArchived: false`) for undo snackbar or admin restore. */
    suspend fun restoreAnimal(
        animalId: String,
        animalName: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = setArchivedState(
        animalId = animalId,
        animalName = animalName,
        isArchived = false,
        action = ActivityAction.ANIMAL_UNARCHIVED,
        details = "Restored archived card",
        actorRole = actorRole,
        isOnline = isOnline
    )

    private suspend fun setArchivedState(
        animalId: String,
        animalName: String,
        isArchived: Boolean,
        action: ActivityAction,
        details: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = try {
        val uid = requireUserId()
        require(animalId.isNotBlank()) { "Animal ID must not be blank" }
        val actorName = currentDisplayName().take(80)
        val batch = db.batch()
        batch.update(
            db.collection("animals").document(animalId),
            mapOf(
                "isArchived" to isArchived,
                "updatedByUid" to uid,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("activity_logs").document(newLogId()),
            buildLogPayload(
                actorUid = uid,
                actorName = actorName,
                actorRole = actorRole,
                action = action,
                targetId = animalId,
                targetName = animalName.trim().take(120),
                details = details
            )
        )
        val outcome = executeOfflineAwareWrite(isOnline) { batch.commit() }
        cache.invalidateAnimalLists()
        Result.success(outcome)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Admin bounded user listing (protects Spark read quota). */
    suspend fun listUsersForAdminBounded(
        pageLimit: Long = ADMIN_BOUNDED_PAGE_LIMIT
    ): Result<List<UserProfile>> = runCatching {
        requireUserId()
        val safeLimit = pageLimit.coerceIn(1L, ADMIN_BOUNDED_PAGE_LIMIT)
        db.collection("users")
            .limit(safeLimit)
            .get()
            .await()
            .toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.displayName.lowercase() }
    }

    /** Admin exact-email user lookup (1-doc bounded read). */
    suspend fun findUserByExactEmailForAdmin(email: String): Result<UserProfile?> = runCatching {
        requireUserId()
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isEmpty()) return@runCatching null
        db.collection("users")
            .whereEqualTo("email", cleanEmail)
            .limit(1)
            .get()
            .await()
            .toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .firstOrNull()
    }

    /** Admin bounded archived animals listing (`isArchived == true`, max 50). */
    suspend fun listArchivedAnimalsForAdmin(
        pageLimit: Long = MAP_QUERY_PAGE_LIMIT.toLong()
    ): Result<List<AnimalRecord>> = runCatching {
        requireUserId()
        val safeLimit = pageLimit.coerceIn(1L, MAP_QUERY_PAGE_LIMIT.toLong())
        db.collection("animals")
            .whereEqualTo("isArchived", true)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(safeLimit)
            .get()
            .await()
            .documents
            .mapNotNull { it.toSafeAnimalRecord() }
    }

    /**
     * Admin-only, idempotent, Spark-safe backfill for pre-v1 animal documents missing
     * `isArchived`, `isPrivate`, `teamId`, `geohash`, or `updatedAt`.
     * Uses bounded `limit(50)` pagination allowed by `firestore.rules` for admins so legacy
     * records immediately appear in v1 filtered queries for all approved users.
     */
    suspend fun migrateLegacyV0AnimalsForAdmin(
        maxPages: Int = 20
    ): Result<LegacyMigrationReport> = try {
        val uid = requireUserId()
        val actorName = currentDisplayName().take(80)
        var scannedCount = 0
        var migratedCount = 0
        var failedCount = 0
        var lastDoc: DocumentSnapshot? = null
        var page = 0

        while (page < maxPages) {
            page++
            var query = db.collection("animals")
                .limit(MAP_QUERY_PAGE_LIMIT.toLong())
            val cursor = lastDoc
            if (cursor != null) {
                query = query.startAfter(cursor)
            }
            val snap = query.get(Source.SERVER).await()
            val docs = snap.documents
            if (docs.isEmpty()) break
            scannedCount += docs.size
            lastDoc = docs.last()

            data class PendingDocMigration(
                val doc: DocumentSnapshot,
                val updatePayload: Map<String, Any?>,
                val privateLocationPayload: Map<String, Any?>?
            )

            val pending = mutableListOf<PendingDocMigration>()
            for (doc in docs) {
                val rawIsArchived = doc.get("isArchived") as? Boolean
                val rawIsPrivate = doc.get("isPrivate") as? Boolean
                val hasTeamIdKey = doc.contains("teamId")
                val rawTeamId = (doc.get("teamId") as? String)?.takeIf { isValidTeamId(it) }
                val rawGeohash = doc.get("geohash") as? String
                val existingUpdatedAt = doc.get("updatedAt") as? com.google.firebase.Timestamp
                val existingCreatedAt = doc.get("createdAt") as? com.google.firebase.Timestamp
                val lat = (doc.get("latitude") as? Number)?.toDouble()
                val lon = (doc.get("longitude") as? Number)?.toDouble()
                val hasValidCoords = lat != null && lon != null &&
                    lat.isFinite() && lon.isFinite() &&
                    lat in -90.0..90.0 && lon in -180.0..180.0
                val needsGeohash = hasValidCoords && (rawGeohash == null || rawGeohash.length != 6)
                val needsMigration =
                    rawIsArchived == null ||
                        rawIsPrivate == null ||
                        !hasTeamIdKey ||
                        needsGeohash ||
                        existingUpdatedAt == null

                if (!needsMigration) continue

                val safeTeamId: String? = rawTeamId
                val safeArchived: Boolean = rawIsArchived ?: false
                val safePrivate: Boolean = (rawIsPrivate ?: false) && safeTeamId != null
                val updatePayload = linkedMapOf<String, Any?>(
                    "isArchived" to safeArchived,
                    "isPrivate" to safePrivate,
                    "teamId" to safeTeamId,
                    "updatedByUid" to uid,
                    "updatedByName" to actorName
                )
                if (needsGeohash) {
                    updatePayload["geohash"] = computePublicGeohash6(lat, lon)
                }
                if (existingUpdatedAt == null) {
                    updatePayload["updatedAt"] = existingCreatedAt ?: FieldValue.serverTimestamp()
                }

                val privLocPayload = if (needsGeohash) {
                    linkedMapOf<String, Any?>(
                        "latitude" to lat,
                        "longitude" to lon,
                        "updatedAt" to (existingUpdatedAt ?: existingCreatedAt ?: FieldValue.serverTimestamp())
                    ).apply {
                        val label = (doc.get("locationLabel") as? String)?.trim()?.take(200)
                        if (!label.isNullOrEmpty()) {
                            this["locationLabel"] = label
                        }
                    }
                } else {
                    null
                }

                pending.add(PendingDocMigration(doc, updatePayload, privLocPayload))
            }

            if (pending.isNotEmpty()) {
                try {
                    val batch = db.batch()
                    for (item in pending) {
                        batch.update(item.doc.reference, item.updatePayload)
                        if (item.privateLocationPayload != null) {
                            val privLocRef = item.doc.reference
                                .collection("private")
                                .document("location")
                            batch.set(privLocRef, item.privateLocationPayload)
                        }
                    }
                    batch.commit().await()
                    migratedCount += pending.size
                } catch (batchErr: CancellationException) {
                    throw batchErr
                } catch (_: Exception) {
                    // Isolate any single malformed legacy doc so it never blocks migrating the rest
                    for (item in pending) {
                        try {
                            item.doc.reference.update(item.updatePayload).await()
                            if (item.privateLocationPayload != null) {
                                try {
                                    item.doc.reference
                                        .collection("private")
                                        .document("location")
                                        .set(item.privateLocationPayload)
                                        .await()
                                } catch (_: Exception) {
                                    // Non-fatal: parent animal doc is already migrated and visible
                                }
                            }
                            migratedCount++
                        } catch (itemCancel: CancellationException) {
                            throw itemCancel
                        } catch (_: Exception) {
                            failedCount++
                        }
                    }
                }
            }

            if (docs.size < MAP_QUERY_PAGE_LIMIT) break
        }

        if (migratedCount > 0) {
            cache.invalidateAnimalLists()
        }
        Result.success(
            LegacyMigrationReport(
                scannedCount = scannedCount,
                migratedCount = migratedCount,
                failedCount = failedCount
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Admin creates a new team (`teams/{teamId}`) without any PII/contacts. */
    suspend fun createTeam(
        teamId: String,
        name: String,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = try {
        val uid = requireUserId()
        require(isValidTeamId(teamId)) { "Invalid teamId format" }
        val cleanName = name.trim()
        require(cleanName.length in 2..80) { "Team name must be between 2 and 80 characters" }
        val actorName = currentDisplayName().take(80)
        val batch = db.batch()
        batch.set(
            db.collection("teams").document(teamId),
            mapOf(
                "name" to cleanName,
                "isActive" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("activity_logs").document(newLogId()),
            buildLogPayload(
                actorUid = uid,
                actorName = actorName,
                actorRole = actorRole,
                action = ActivityAction.TEAM_CREATED,
                targetId = teamId,
                targetName = cleanName.take(120),
                details = "Created team $teamId"
            )
        )
        val outcome = executeOfflineAwareWrite(isOnline) { batch.commit() }
        cache.invalidateTeams()
        Result.success(outcome)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Admin updates team name or soft-deactivates/reactivates team (`isActive`). */
    suspend fun updateTeam(
        teamId: String,
        name: String,
        isActive: Boolean,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = try {
        val uid = requireUserId()
        require(isValidTeamId(teamId)) { "Invalid teamId format" }
        val cleanName = name.trim()
        require(cleanName.length in 2..80) { "Team name must be between 2 and 80 characters" }
        val actorName = currentDisplayName().take(80)
        val batch = db.batch()
        batch.update(
            db.collection("teams").document(teamId),
            mapOf(
                "name" to cleanName,
                "isActive" to isActive,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("activity_logs").document(newLogId()),
            buildLogPayload(
                actorUid = uid,
                actorName = actorName,
                actorRole = actorRole,
                action = ActivityAction.TEAM_UPDATED,
                targetId = teamId,
                targetName = cleanName.take(120),
                details = if (isActive) "Updated team $teamId" else "Deactivated team $teamId"
            )
        )
        val outcome = executeOfflineAwareWrite(isOnline) { batch.commit() }
        cache.invalidateTeams()
        Result.success(outcome)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Admin updates `users/{uid}.teamIds` — always writes an explicit `List<String>` (max 50). */
    suspend fun updateUserTeams(
        targetUser: UserProfile,
        teamIds: List<String>,
        actorRole: UserRole,
        isOnline: Boolean
    ): Result<WriteOutcome> = try {
        val uid = requireUserId()
        val sanitized = teamIds.filter { isValidTeamId(it) }.distinct().take(MAX_TEAMS_LIMIT)
        val actorName = currentDisplayName().take(80)
        val batch = db.batch()
        batch.update(
            db.collection("users").document(targetUser.uid),
            mapOf(
                "teamIds" to sanitized,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("activity_logs").document(newLogId()),
            buildLogPayload(
                actorUid = uid,
                actorName = actorName,
                actorRole = actorRole,
                action = ActivityAction.USER_TEAMS_UPDATED,
                targetId = targetUser.uid,
                targetName = targetUser.displayName.ifBlank { targetUser.email }.take(120),
                details = "Teams updated (${sanitized.size})"
            )
        )
        val outcome = executeOfflineAwareWrite(isOnline) { batch.commit() }
        if (targetUser.uid == uid) {
            cache.syncSession(uid, sanitized)
        }
        Result.success(outcome)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun newLogId(): String =
        "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun buildLogPayload(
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

    private suspend fun executeOfflineAwareWrite(
        isOnline: Boolean,
        block: () -> com.google.android.gms.tasks.Task<Void>
    ): WriteOutcome {
        val task = block()
        if (!isOnline) return WriteOutcome.QUEUED_OFFLINE
        return try {
            withTimeout(ONLINE_WRITE_TIMEOUT_MS) { task.await() }
            WriteOutcome.SYNCED_CLOUD
        } catch (_: TimeoutCancellationException) {
            WriteOutcome.QUEUED_OFFLINE
        }
    }
}
