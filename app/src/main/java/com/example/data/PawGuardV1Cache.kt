package com.example.data

import com.example.model.AnimalRecord
import com.example.model.Team
import com.example.model.isValidTeamId
import java.util.Locale
import kotlin.math.roundToInt

const val DEFAULT_ANIMAL_LIST_TTL_MS = 90_000L // 1.5 minutes (within 1–2 min window)
const val DEFAULT_AREA_SEARCH_COOLDOWN_MS = 2_500L // 2.5 seconds (within 2–3 s window)

data class TeamBadgeInfo(
    val id: String,
    val name: String,
    val isActive: Boolean
)

data class CachedAnimalListEntry(
    val animals: List<AnimalRecord>,
    val isTruncated: Boolean,
    val fetchedAtMs: Long
)

data class CooldownCheckResult(
    val allowed: Boolean,
    val retryAfterMs: Long
)

private fun canonicalTeamIdsKey(teamIds: List<String>?): String {
    if (teamIds.isNullOrEmpty()) return ""
    return teamIds.filter { isValidTeamId(it) }.distinct().sorted().joinToString(",")
}

fun buildPublicAreaCacheKey(
    centerLatitude: Double,
    centerLongitude: Double,
    radiusMeters: Double
): String {
    val latKey = String.format(Locale.US, "%.3f", roundCoord005(centerLatitude))
    val lngKey = String.format(Locale.US, "%.3f", roundCoord005(centerLongitude))
    val radiusBucket = ((radiusMeters / 50.0).roundToInt() * 50).coerceAtLeast(50)
    return "ALL:$latKey:$lngKey:$radiusBucket"
}

fun buildMyTeamCacheKey(teamIds: List<String>): String =
    "MY_TEAM:${canonicalTeamIdsKey(teamIds)}"

/**
 * Thread-safe in-memory Spark-quota-friendly cache for PawGuard v1:
 * - Session-scoped `teams` directory map (teamId -> { name, isActive }), zero per-badge reads.
 * - TTL cache (1–2 min) for map/list queries (`ALL` and `MY_TEAM`), invalidated on any mutation.
 * - Area-search cooldown (2–3 s) to guard Spark daily read quota.
 * - Automatic full wipe on signOut, uid change, or users/{uid}.teamIds change.
 *
 * NOTE: Direct card lookups (`getAnimalById`) MUST NEVER read from this list cache.
 */
class PawGuardV1Cache(
    private val listTtlMs: Long = DEFAULT_ANIMAL_LIST_TTL_MS,
    private val areaSearchCooldownMs: Long = DEFAULT_AREA_SEARCH_COOLDOWN_MS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private var activeUid: String? = null
    private var activeTeamIdsKey: String = ""
    private var teamsMap: Map<String, TeamBadgeInfo>? = null
    private val animalLists = mutableMapOf<String, CachedAnimalListEntry>()
    private var lastAreaSearchAtMs: Long? = null

    /**
     * Synchronizes cache ownership with the active auth session and user's team membership.
     * Immediately clears ALL caches (animal lists, teams directory, and cooldown) on:
     * - signOut (`uid == null`)
     * - account switch (`uid` changed)
     * - any change to `users/{uid}.teamIds`
     */
    @Synchronized
    fun syncSession(uid: String?, teamIds: List<String>? = null): Boolean {
        if (uid.isNullOrBlank()) {
            val hadState = activeUid != null ||
                activeTeamIdsKey.isNotEmpty() ||
                teamsMap != null ||
                animalLists.isNotEmpty()
            clearAll()
            activeUid = null
            activeTeamIdsKey = ""
            return hadState
        }

        val nextTeamsKey = canonicalTeamIdsKey(teamIds)
        val uidChanged = activeUid != null && activeUid != uid
        val teamsChanged = activeUid == uid && activeTeamIdsKey != nextTeamsKey

        if (uidChanged || teamsChanged) {
            clearAll()
        }

        activeUid = uid
        activeTeamIdsKey = nextTeamsKey
        return uidChanged || teamsChanged
    }

    /**
     * Lightweight hook for FirebaseAuth.AuthStateListener: clears all caches on sign-out
     * (`uid == null`) or account switch (`uid` changed), while preserving `activeTeamIdsKey`
     * on routine token refreshes for the same user.
     */
    @Synchronized
    fun onAuthUidChanged(uid: String?): Boolean {
        if (uid.isNullOrBlank()) {
            return syncSession(null, null)
        }
        val uidChanged = activeUid != null && activeUid != uid
        if (uidChanged) {
            clearAll()
            activeTeamIdsKey = ""
        }
        activeUid = uid
        return uidChanged
    }

    @Synchronized
    fun clearAll() {
        animalLists.clear()
        teamsMap = null
        lastAreaSearchAtMs = null
    }

    @Synchronized
    fun invalidateAnimalLists() {
        animalLists.clear()
    }

    @Synchronized
    fun invalidateTeams() {
        teamsMap = null
    }

    @Synchronized
    fun getAnimalList(key: String): CachedAnimalListEntry? {
        val entry = animalLists[key] ?: return null
        val ageMs = nowProvider() - entry.fetchedAtMs
        if (ageMs < 0L || ageMs >= listTtlMs) {
            animalLists.remove(key)
            return null
        }
        return entry.copy(animals = entry.animals.toList())
    }

    @Synchronized
    fun setAnimalList(key: String, animals: List<AnimalRecord>, isTruncated: Boolean) {
        animalLists[key] = CachedAnimalListEntry(
            animals = animals.toList(),
            isTruncated = isTruncated,
            fetchedAtMs = nowProvider()
        )
    }

    @Synchronized
    fun getTeamsMap(): Map<String, TeamBadgeInfo>? = teamsMap

    @Synchronized
    fun setTeams(teams: List<Team>): Map<String, TeamBadgeInfo> {
        val next = linkedMapOf<String, TeamBadgeInfo>()
        for (team in teams) {
            if (team.id.isBlank()) continue
            next[team.id] = TeamBadgeInfo(
                id = team.id,
                name = team.name,
                isActive = team.isActive
            )
        }
        teamsMap = next
        return next
    }

    @Synchronized
    fun getTeamBadge(teamId: String?): TeamBadgeInfo? {
        if (teamId.isNullOrBlank()) return null
        return teamsMap?.get(teamId)
    }

    @Synchronized
    fun checkAreaSearchCooldown(): CooldownCheckResult {
        val last = lastAreaSearchAtMs ?: return CooldownCheckResult(allowed = true, retryAfterMs = 0L)
        val elapsed = nowProvider() - last
        if (elapsed >= areaSearchCooldownMs) {
            return CooldownCheckResult(allowed = true, retryAfterMs = 0L)
        }
        val remaining = (areaSearchCooldownMs - elapsed.coerceAtLeast(0L)).coerceAtLeast(0L)
        return CooldownCheckResult(allowed = false, retryAfterMs = remaining)
    }

    @Synchronized
    fun recordAreaSearch() {
        lastAreaSearchAtMs = nowProvider()
    }

    @Synchronized
    fun resetAreaSearchCooldown() {
        lastAreaSearchAtMs = null
    }
}
