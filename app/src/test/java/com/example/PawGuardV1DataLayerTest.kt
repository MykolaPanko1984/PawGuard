package com.example

import com.example.data.DirectAnimalLookupResult
import com.example.data.GeohashBound
import com.example.data.MAP_QUERY_PAGE_LIMIT
import com.example.data.PawGuardV1Cache
import com.example.data.PawGuardV1QueryCoordinator
import com.example.data.computePublicGeohash6
import com.example.data.dedupeAndSortAnimalsDesc
import com.example.data.distanceMetersBetween
import com.example.data.filterAndDedupeGeoAnimals
import com.example.data.getNormalizedGeohashBounds6
import com.example.data.normalizeGeohashBounds6
import com.example.data.roundCoord005
import com.example.data.roundPublicCoordinates
import com.example.model.AnimalRecord
import com.example.model.AnimalTeamPrivacyState
import com.example.model.Team
import com.example.model.UserProfile
import com.example.model.UserStatus
import com.example.model.normalizeEarTagId
import com.example.model.resolveInitialTeamId
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.util.CustomClassMapper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PawGuardV1DataLayerTest {

    private fun makeAnimal(
        id: String,
        lat: Double = 48.92,
        lng: Double = 24.71,
        updatedAtSec: Long = 1_700_000_000L,
        teamId: String? = null,
        isPrivate: Boolean = false,
        isArchived: Boolean = false
    ): AnimalRecord = AnimalRecord(
        id = id,
        name = "Pet $id",
        latitude = lat,
        longitude = lng,
        geohash = computePublicGeohash6(lat, lng),
        teamId = teamId,
        isPrivate = isPrivate,
        isArchived = isArchived,
        createdAt = Timestamp(updatedAtSec, 0),
        updatedAt = Timestamp(updatedAtSec, 0)
    )

    // -------------------------------------------------------------------------
    // 1. resolveInitialTeamId
    // -------------------------------------------------------------------------

    @Test
    fun resolveInitialTeamId_handlesNoTeams_singleActive_deactivated_multiTeam_andExplicitSelection() {
        // 0 teams -> null
        assertNull(resolveInitialTeamId(emptyList(), listOf("team_alpha")))

        // 1 active team on create -> auto-selected
        assertEquals(
            "team_alpha",
            resolveInitialTeamId(listOf("team_alpha"), listOf("team_alpha", "team_beta"))
        )

        // 1 deactivated team on create -> NOT auto-selected (null)
        assertNull(resolveInitialTeamId(listOf("team_old"), listOf("team_active_other")))
        assertNull(resolveInitialTeamId(listOf("team_old"), emptyList()))

        // 1 deactivated team when editing existing card -> preserved
        assertEquals(
            "team_old",
            resolveInitialTeamId(
                userTeamIds = listOf("team_old"),
                activeTeamIds = listOf("team_active_other"),
                selectedTeamId = "team_old",
                hasExplicitSelection = true
            )
        )

        // 2+ active teams on create -> null
        assertNull(
            resolveInitialTeamId(
                userTeamIds = listOf("team_alpha", "team_beta"),
                activeTeamIds = listOf("team_alpha", "team_beta")
            )
        )

        // 1 active + 1 deactivated on create -> auto-selects the 1 active team
        assertEquals(
            "team_alpha",
            resolveInitialTeamId(
                userTeamIds = listOf("team_alpha", "team_old"),
                activeTeamIds = listOf("team_alpha")
            )
        )

        // Explicit null selection -> null
        assertNull(
            resolveInitialTeamId(
                userTeamIds = listOf("team_alpha"),
                activeTeamIds = listOf("team_alpha"),
                selectedTeamId = null,
                hasExplicitSelection = true
            )
        )

        // Foreign teamId -> null
        assertNull(
            resolveInitialTeamId(
                userTeamIds = listOf("team_alpha"),
                activeTeamIds = listOf("team_alpha", "team_beta"),
                selectedTeamId = "team_beta",
                hasExplicitSelection = true
            )
        )
    }

    // -------------------------------------------------------------------------
    // 2. normalizeEarTagId
    // -------------------------------------------------------------------------

    @Test
    fun normalizeEarTagId_trimsUppercasesLimits32AndReturnsNullWhenBlank() {
        assertEquals("UA-1234A", normalizeEarTagId("  ua-1234a  "))
        assertNull(normalizeEarTagId(""))
        assertNull(normalizeEarTagId("   \t\n  "))
        assertNull(normalizeEarTagId(null))

        val longTag = normalizeEarTagId("  ab1234567890123456789012345678901234567890  ")
        assertNotNull(longTag)
        assertEquals(32, longTag!!.length)
        assertEquals("AB123456789012345678901234567890", longTag)
    }

    // -------------------------------------------------------------------------
    // 3. 6-char geohash, normalizeGeohashBounds6, radius filtering & Haversine
    // -------------------------------------------------------------------------

    @Test
    fun computePublicGeohash6_usesStrictlyRoundedCoordsAndProducesExactLength6() {
        val r1 = roundPublicCoordinates(48.9211, 24.7112)
        val r2 = roundPublicCoordinates(48.9224, 24.7091)
        assertEquals(48.92, r1.latitude, 1e-6)
        assertEquals(24.71, r1.longitude, 1e-6)
        assertEquals(r1, r2)
        assertEquals(0.0, roundCoord005(-0.0001), 0.0)

        val h1 = computePublicGeohash6(48.9211, 24.7112)
        val h2 = computePublicGeohash6(48.9224, 24.7091)
        val hRounded = computePublicGeohash6(48.92, 24.71)
        assertEquals(6, h1.length)
        assertEquals(h1, h2)
        assertEquals(h1, hRounded)
    }

    @Test
    fun normalizeGeohashBounds6_handlesLongerThan6_trailingTilde_shorterThan6_andNestedMergeMaxEnd() {
        // Bounds longer than 6 chars -> truncated to 6 + '~', matching 6-char card
        val longNorm = normalizeGeohashBounds6(listOf("u86xab2" to "u86xabk"))
        assertEquals(listOf(GeohashBound("u86xab", "u86xab~")), longNorm)
        val stored = "u86xab"
        assertTrue(stored >= longNorm[0].startHash && stored <= longNorm[0].endHash)

        // Trailing '~' + shorter than 6 chars + deduplication
        val shortNorm = normalizeGeohashBounds6(listOf("u86x~" to "u86z~", "u86x" to "u86z"))
        assertEquals(listOf(GeohashBound("u86x", "u86z~")), shortNorm)
        assertTrue("u86y12" >= shortNorm[0].startHash && "u86y12" <= shortNorm[0].endHash)

        // Nested interval MUST NOT shrink outer interval (lexicographical max(currentEnd, nextEnd))
        val merged = normalizeGeohashBounds6(
            listOf(
                "u86b" to "u86c~",
                "u86a" to "u86z~",
                "u86a" to "u86z",
                "u870" to "u872"
            )
        )
        assertEquals(
            listOf(
                GeohashBound("u86a", "u86z~"),
                GeohashBound("u870", "u872~")
            ),
            merged
        )
    }

    @Test
    fun distanceMetersBetween_matchesCrossPlatformHaversineReferenceValues() {
        // Kyiv: (50.4501, 30.5234) <-> (50.4601, 30.5434) ~ 1802.2 m
        val kyivMeters = distanceMetersBetween(50.4501, 30.5234, 50.4601, 30.5434)
        assertTrue("Expected ~1802 m, got $kyivMeters", kyivMeters in 1798.0..1808.0)

        // Ivano-Frankivsk: (48.9226, 24.7111) <-> (48.9326, 24.7211) ~ 1330.6 m
        val ifMeters = distanceMetersBetween(48.9226, 24.7111, 48.9326, 24.7211)
        assertTrue("Expected ~1331 m, got $ifMeters", ifMeters in 1326.0..1336.0)
    }

    @Test
    fun filterAndDedupeGeoAnimals_dedupesFiltersCornerPointsAndFlagsTruncationAt50() {
        val centerLat = 48.92
        val centerLng = 24.71
        val radiusMeters = 1000.0

        val dupOlder = makeAnimal(id = "pet_dup", lat = centerLat, lng = centerLng, updatedAtSec = 1000L)
        val dupNewer = makeAnimal(id = "pet_dup", lat = centerLat, lng = centerLng, updatedAtSec = 2000L)
        // ~2.3 km away (corner outside 1 km radius)
        val outsideCorner = makeAnimal(id = "pet_outside", lat = 48.94, lng = 24.72, updatedAtSec = 3000L)

        val merged = filterAndDedupeGeoAnimals(
            chunks = listOf(listOf(dupOlder, outsideCorner), listOf(dupNewer)),
            centerLatitude = centerLat,
            centerLongitude = centerLng,
            radiusMeters = radiusMeters,
            pageLimit = MAP_QUERY_PAGE_LIMIT
        )
        assertEquals(listOf("pet_dup"), merged.animals.map { it.id })
        assertEquals(2000L, merged.animals.first().updatedAt?.seconds)
        assertFalse(merged.isTruncated)

        val fiftyDocs = (0 until MAP_QUERY_PAGE_LIMIT).map { idx ->
            makeAnimal(id = "pet_$idx", lat = centerLat, lng = centerLng, updatedAtSec = 1000L + idx)
        }
        val truncated = filterAndDedupeGeoAnimals(
            chunks = listOf(fiftyDocs),
            centerLatitude = centerLat,
            centerLongitude = centerLng,
            radiusMeters = radiusMeters,
            pageLimit = MAP_QUERY_PAGE_LIMIT
        )
        assertTrue(truncated.isTruncated)
        assertEquals(MAP_QUERY_PAGE_LIMIT, truncated.animals.size)

        val bounds = getNormalizedGeohashBounds6(centerLat, centerLng, 2000.0)
        assertTrue(bounds.isNotEmpty())
        val centerHash = computePublicGeohash6(centerLat, centerLng)
        assertTrue(bounds.any { centerHash >= it.startHash && centerHash <= it.endHash })

        // Multi-team deduplication + updatedAt desc sort
        val sorted = dedupeAndSortAnimalsDesc(
            listOf(
                listOf(makeAnimal("a1", updatedAtSec = 1000L), makeAnimal("a2", updatedAtSec = 3000L)),
                listOf(makeAnimal("a2", updatedAtSec = 3000L), makeAnimal("a3", updatedAtSec = 2000L))
            ),
            MAP_QUERY_PAGE_LIMIT
        )
        assertEquals(listOf("a2", "a3", "a1"), sorted.animals.map { it.id })
        assertFalse(sorted.isTruncated)
    }

    // -------------------------------------------------------------------------
    // 4. Kotlin @PropertyName serialization/deserialization & legacy defaults
    // -------------------------------------------------------------------------

    @Test
    @Suppress("RestrictedApi", "UNCHECKED_CAST")
    fun firestorePropertyNameSerialization_preservesIsPrefixAndLegacyDefaultsWork() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val appName = "pawguard-v1-mapper-test"
        val firebaseApp = com.google.firebase.FirebaseApp.getApps(context)
            .firstOrNull { it.name == appName }
            ?: com.google.firebase.FirebaseApp.initializeApp(
                context,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:testapp")
                    .setApiKey("test-api-key")
                    .setProjectId("pawguard-test-project")
                    .build(),
                appName
            )
        val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance(firebaseApp)

        // Serialize AnimalRecord and verify `isPrivate` / `isArchived` keys keep their `is` prefix
        val animal = makeAnimal(
            id = "pet_1",
            teamId = "team_alpha",
            isPrivate = true,
            isArchived = true
        )
        val animalMap = CustomClassMapper.convertToPlainJavaTypes(animal) as Map<String, Any?>
        assertEquals(true, animalMap["isPrivate"])
        assertEquals(true, animalMap["isArchived"])
        assertFalse("Should not emit stripped 'private' key", animalMap.containsKey("private"))
        assertFalse("Should not emit stripped 'archived' key", animalMap.containsKey("archived"))
        assertEquals("team_alpha", animalMap["teamId"])

        // Deserialize AnimalRecord with explicit isPrivate/isArchived
        val parsedAnimal = CustomClassMapper.convertToCustomClass(
            mapOf(
                "name" to "Sirko",
                "geohash" to "u86xab",
                "teamId" to "team_alpha",
                "isPrivate" to true,
                "isArchived" to true
            ),
            AnimalRecord::class.java,
            firestore.collection("animals").document("pet_1")
        )
        assertEquals("pet_1", parsedAnimal.id)
        assertEquals("Sirko", parsedAnimal.name)
        assertEquals("u86xab", parsedAnimal.geohash)
        assertEquals("team_alpha", parsedAnimal.teamId)
        assertTrue(parsedAnimal.isPrivate)
        assertTrue(parsedAnimal.isArchived)

        // Legacy AnimalRecord missing all v1 fields gets safe defaults
        val legacyAnimal = CustomClassMapper.convertToCustomClass(
            mapOf("name" to "Legacy Pet", "latitude" to 48.92, "longitude" to 24.71),
            AnimalRecord::class.java,
            firestore.collection("animals").document("pet_legacy")
        )
        assertEquals("pet_legacy", legacyAnimal.id)
        assertEquals("Legacy Pet", legacyAnimal.name)
        assertEquals("", legacyAnimal.geohash)
        assertNull(legacyAnimal.teamId)
        assertFalse(legacyAnimal.isPrivate)
        assertFalse(legacyAnimal.isArchived)

        // Serialize Team and verify `isActive` keeps its `is` prefix (not stripped to `active`)
        val team = Team(id = "team_alpha", name = "Alpha Rescue", isActive = false)
        val teamMap = CustomClassMapper.convertToPlainJavaTypes(team) as Map<String, Any?>
        assertEquals(false, teamMap["isActive"])
        assertFalse("Should not emit stripped 'active' key", teamMap.containsKey("active"))

        val parsedTeam = CustomClassMapper.convertToCustomClass(
            mapOf("name" to "Alpha Rescue", "isActive" to false),
            Team::class.java,
            firestore.collection("teams").document("team_alpha")
        )
        assertEquals("team_alpha", parsedTeam.id)
        assertFalse(parsedTeam.isActive)

        // Legacy UserProfile missing `teamIds` and `status` (PawGuard uses `status` instead of `isVerified`)
        val legacyUser = CustomClassMapper.convertToCustomClass(
            mapOf("uid" to "u_legacy", "displayName" to "Legacy Vol", "role" to "volunteer"),
            UserProfile::class.java,
            firestore.collection("users").document("u_legacy")
        )
        assertEquals("u_legacy", legacyUser.id)
        assertEquals(emptyList<String>(), legacyUser.teamIds)
        assertEquals(UserStatus.APPROVED, legacyUser.resolvedStatus())
    }

    // -------------------------------------------------------------------------
    // 5. Form state logic: teamId -> null forces isPrivate = false
    // -------------------------------------------------------------------------

    @Test
    fun animalTeamPrivacyState_clearingTeamIdForcesIsPrivateFalse() {
        val initial = AnimalTeamPrivacyState(teamId = "team_alpha", isPrivate = true)

        assertEquals(
            AnimalTeamPrivacyState(teamId = null, isPrivate = false),
            initial.withTeamId(null)
        )
        assertEquals(
            AnimalTeamPrivacyState(teamId = null, isPrivate = false),
            initial.withTeamId("   ")
        )
        assertEquals(
            AnimalTeamPrivacyState(teamId = "team_beta", isPrivate = true),
            initial.withTeamId("team_beta")
        )
        // Cannot toggle isPrivate = true while teamId == null
        assertEquals(
            AnimalTeamPrivacyState(teamId = null, isPrivate = false),
            AnimalTeamPrivacyState(teamId = null, isPrivate = false).withPrivacy(true)
        )
    }

    // -------------------------------------------------------------------------
    // 6. Caches, session wipe, cooldown, and direct URL fresh lookup
    // -------------------------------------------------------------------------

    @Test
    fun cacheAndCoordinator_enforcesTtl_invalidation_cooldown_sessionWipe_andFreshDirectLookup() = runTest {
        var now = 10_000L
        val cache = PawGuardV1Cache(
            listTtlMs = 90_000L,
            areaSearchCooldownMs = 2_500L,
            nowProvider = { now }
        )
        val coordinator = PawGuardV1QueryCoordinator(cache)

        // Teams directory loads once per session; badge lookups trigger 0 extra reads
        var teamFetchCalls = 0
        val teamsMap = coordinator.loadTeamsDirectory(uid = "vol_1", teamIds = listOf("team_alpha")) {
            teamFetchCalls++
            listOf(
                Team(id = "team_alpha", name = "Alpha Rescue", isActive = true),
                Team(id = "team_old", name = "Old Rescue", isActive = false)
            )
        }
        assertEquals(1, teamFetchCalls)
        assertEquals("Alpha Rescue", teamsMap["team_alpha"]?.name)
        assertEquals(false, cache.getTeamBadge("team_old")?.isActive)

        coordinator.loadTeamsDirectory(uid = "vol_1", teamIds = listOf("team_alpha")) {
            teamFetchCalls++
            emptyList()
        }
        assertEquals(1, teamFetchCalls)

        // Area query caches within TTL and blocks spam via 2.5s cooldown
        var areaFetchCalls = 0
        val r1 = coordinator.fetchPublicAnimalsInArea(
            centerLatitude = 48.92,
            centerLongitude = 24.71,
            radiusMeters = 1500.0,
            uid = "vol_1",
            teamIds = listOf("team_alpha")
        ) {
            areaFetchCalls++
            listOf(makeAnimal("pet_1", lat = 48.92, lng = 24.71))
        }
        val firstCalls = areaFetchCalls
        assertTrue(firstCalls > 0)
        assertFalse(r1.fromCache)
        assertFalse(r1.throttled)
        assertEquals(listOf("pet_1"), r1.animals.map { it.id })

        // Same area within TTL -> served from cache (0 calls)
        now += 500L
        val r2 = coordinator.fetchPublicAnimalsInArea(
            centerLatitude = 48.92,
            centerLongitude = 24.71,
            radiusMeters = 1500.0,
            uid = "vol_1",
            teamIds = listOf("team_alpha")
        ) {
            areaFetchCalls++
            emptyList()
        }
        assertTrue(r2.fromCache)
        assertEquals(firstCalls, areaFetchCalls)

        // Spam search for a different area within 2.5s cooldown -> throttled (0 calls)
        val rSpam = coordinator.fetchPublicAnimalsInArea(
            centerLatitude = 50.45,
            centerLongitude = 30.52,
            radiusMeters = 1500.0,
            uid = "vol_1",
            teamIds = listOf("team_alpha")
        ) {
            areaFetchCalls++
            emptyList()
        }
        assertTrue(rSpam.throttled)
        assertTrue(rSpam.retryAfterMs > 0L)
        assertEquals(firstCalls, areaFetchCalls)

        // After 2.5s cooldown passes -> allowed
        now += 2_600L
        val rAfterCooldown = coordinator.fetchPublicAnimalsInArea(
            centerLatitude = 50.45,
            centerLongitude = 30.52,
            radiusMeters = 1500.0,
            uid = "vol_1",
            teamIds = listOf("team_alpha")
        ) {
            areaFetchCalls++
            emptyList()
        }
        assertFalse(rAfterCooldown.throttled)
        assertTrue(areaFetchCalls > firstCalls)

        // Direct URL lookup NEVER returns stale card from list cache & maps Firestore errors
        val denied = coordinator.getAnimalByIdFresh("pet_1") {
            throw FirebaseFirestoreException(
                "Missing or insufficient permissions",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        }
        assertTrue(denied is DirectAnimalLookupResult.PermissionDenied)

        val notFound = coordinator.getAnimalByIdFresh("pet_missing") { null }
        assertTrue(notFound is DirectAnimalLookupResult.NotFound)

        val unavailable = coordinator.getAnimalByIdFresh("pet_offline") {
            throw FirebaseFirestoreException(
                "Backend unavailable",
                FirebaseFirestoreException.Code.UNAVAILABLE
            )
        }
        assertTrue(unavailable is DirectAnimalLookupResult.Unavailable)

        val ok = coordinator.getAnimalByIdFresh("pet_1") { makeAnimal("pet_1") }
        assertTrue(ok is DirectAnimalLookupResult.Ok)

        // Mutation invalidates animal lists while keeping teams directory
        cache.invalidateAnimalLists()
        assertNotNull(cache.getTeamsMap())
        now += 3_000L
        val callsBeforeRequery = areaFetchCalls
        val rAfterInvalidate = coordinator.fetchPublicAnimalsInArea(
            centerLatitude = 48.92,
            centerLongitude = 24.71,
            radiusMeters = 1500.0,
            uid = "vol_1",
            teamIds = listOf("team_alpha")
        ) {
            areaFetchCalls++
            listOf(makeAnimal("pet_1", lat = 48.92, lng = 24.71))
        }
        assertFalse(rAfterInvalidate.fromCache)
        assertTrue(areaFetchCalls > callsBeforeRequery)

        // Changing users/{uid}.teamIds wipes BOTH teams directory and animal lists
        assertTrue(cache.syncSession("vol_1", listOf("team_alpha", "team_beta")))
        assertNull(cache.getTeamsMap())

        // Account switch (uid changed) wipes everything
        cache.setTeams(listOf(Team(id = "team_alpha", name = "Alpha", isActive = true)))
        cache.setAnimalList("MY_TEAM:team_alpha", listOf(makeAnimal("p1")), false)
        assertTrue(cache.onAuthUidChanged("vol_2"))
        assertNull(cache.getTeamsMap())
        assertNull(cache.getAnimalList("MY_TEAM:team_alpha"))

        // SignOut (uid == null) wipes everything
        cache.setTeams(listOf(Team(id = "team_alpha", name = "Alpha", isActive = true)))
        cache.setAnimalList("MY_TEAM:team_alpha", listOf(makeAnimal("p2")), false)
        assertTrue(cache.onAuthUidChanged(null))
        assertNull(cache.getTeamsMap())
        assertNull(cache.getAnimalList("MY_TEAM:team_alpha"))
    }
}
