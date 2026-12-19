package com.example.data

import com.example.model.AnimalRecord
import com.example.model.GEOHASH_PRECISION
import com.example.model.PUBLIC_COORD_ROUND_STEP
import com.firebase.geofire.GeoFireUtils
import com.firebase.geofire.GeoLocation
import kotlin.math.roundToLong

const val MAP_QUERY_PAGE_LIMIT = 50

data class RoundedCoordinates(
    val latitude: Double,
    val longitude: Double
)

data class GeohashBound(
    val startHash: String,
    val endHash: String
)

data class GeoQueryMergeResult<T>(
    val animals: List<T>,
    val isTruncated: Boolean
)

/**
 * Rounds a coordinate to the 0.005° public grid (~365–555 m at ~48.9° N)
 * while eliminating IEEE-754 floating-point tails and -0.0.
 */
fun roundCoord005(value: Double): Double {
    val stepped = (value / PUBLIC_COORD_ROUND_STEP).roundToLong() * PUBLIC_COORD_ROUND_STEP
    val rounded = (stepped * 1000.0).roundToLong() / 1000.0
    return if (rounded == 0.0) 0.0 else rounded
}

fun safeLat(value: Double): Double =
    if (value.isFinite()) value.coerceIn(-90.0, 90.0) else 50.4501

fun safeLng(value: Double): Double =
    if (value.isFinite()) value.coerceIn(-180.0, 180.0) else 30.5234

fun roundPublicCoordinates(latitude: Double, longitude: Double): RoundedCoordinates =
    RoundedCoordinates(
        latitude = roundCoord005(safeLat(latitude)),
        longitude = roundCoord005(safeLng(longitude))
    )

/**
 * Computes the public 6-character geohash strictly from the 0.005°-rounded coordinates
 * (never from exact GPS coordinates) so exact locations cannot be reconstructed from geohash.
 */
fun computePublicGeohash6(exactLatitude: Double, exactLongitude: Double): String {
    val rounded = roundPublicCoordinates(exactLatitude, exactLongitude)
    return GeoFireUtils.getGeoHashForLocation(
        GeoLocation(rounded.latitude, rounded.longitude),
        GEOHASH_PRECISION
    ).take(GEOHASH_PRECISION)
}

/**
 * Normalizes geofire query bounds to match 6-character stored geohashes:
 * 1. Strip any trailing '~' from startHash and endHash.
 * 2. Truncate both to at most 6 characters.
 * 3. Append '~' to endHash.
 * 4. Sort ascending by start, deduplicate, and merge overlapping intervals
 *    (nextStart <= currentEnd) using lexicographical max(currentEnd, nextEnd).
 */
fun normalizeGeohashBounds6(rawBounds: List<Pair<String, String>>): List<GeohashBound> {
    if (rawBounds.isEmpty()) return emptyList()

    val normalized = rawBounds.map { (rawStart, rawEnd) ->
        val cleanStart = rawStart.trimEnd('~').take(GEOHASH_PRECISION)
        val cleanEnd = rawEnd.trimEnd('~').take(GEOHASH_PRECISION)
        val start = if (cleanStart <= cleanEnd) cleanStart else cleanEnd
        val endBase = if (cleanStart <= cleanEnd) cleanEnd else cleanStart
        GeohashBound(startHash = start, endHash = "$endBase~")
    }.sortedWith(compareBy<GeohashBound> { it.startHash }.thenBy { it.endHash })

    val merged = mutableListOf<GeohashBound>()
    for (next in normalized) {
        if (merged.isEmpty()) {
            merged.add(next)
            continue
        }
        val lastIdx = merged.lastIndex
        val current = merged[lastIdx]
        if (next.startHash <= current.endHash) {
            // Lexicographical maximum so a nested shorter interval never shrinks a wider one.
            val maxEnd = if (next.endHash > current.endHash) next.endHash else current.endHash
            merged[lastIdx] = current.copy(endHash = maxEnd)
        } else {
            merged.add(next)
        }
    }
    return merged
}

fun getNormalizedGeohashBounds6(
    centerLatitude: Double,
    centerLongitude: Double,
    radiusMeters: Double
): List<GeohashBound> {
    val safeRadius = if (radiusMeters.isFinite()) radiusMeters.coerceAtLeast(1.0) else 1000.0
    val raw = GeoFireUtils.getGeoHashQueryBounds(
        GeoLocation(safeLat(centerLatitude), safeLng(centerLongitude)),
        safeRadius
    ).map { it.startHash to it.endHash }
    return normalizeGeohashBounds6(raw)
}

/**
 * Great-circle distance in meters using GeoFireUtils.getDistanceBetween (which returns meters).
 */
fun distanceMetersBetween(
    lat1: Double,
    lng1: Double,
    lat2: Double,
    lng2: Double
): Double = GeoFireUtils.getDistanceBetween(
    GeoLocation(lat1, lng1),
    GeoLocation(lat2, lng2)
)

internal fun animalSortTimestampMs(animal: AnimalRecord): Long {
    val ts = animal.updatedAt ?: animal.createdAt ?: return 0L
    return ts.seconds * 1000L + (ts.nanoseconds / 1_000_000L)
}

fun filterAndDedupeGeoAnimals(
    chunks: List<List<AnimalRecord>>,
    centerLatitude: Double,
    centerLongitude: Double,
    radiusMeters: Double,
    pageLimit: Int = MAP_QUERY_PAGE_LIMIT
): GeoQueryMergeResult<AnimalRecord> {
    val isTruncated = chunks.any { it.size >= pageLimit }
    val byId = linkedMapOf<String, AnimalRecord>()
    for (chunk in chunks) {
        for (item in chunk) {
            val prev = byId[item.id]
            if (prev == null || animalSortTimestampMs(item) > animalSortTimestampMs(prev)) {
                byId[item.id] = item
            }
        }
    }
    val cLat = safeLat(centerLatitude)
    val cLng = safeLng(centerLongitude)
    val maxRadius = if (radiusMeters.isFinite()) radiusMeters.coerceAtLeast(0.0) else 0.0
    val filtered = byId.values
        .filter { animal ->
            distanceMetersBetween(cLat, cLng, animal.safeLatitude(), animal.safeLongitude()) <= maxRadius
        }
        .sortedWith(
            compareByDescending<AnimalRecord> { animalSortTimestampMs(it) }
                .thenBy { it.id }
        )
    return GeoQueryMergeResult(animals = filtered, isTruncated = isTruncated)
}

fun dedupeAndSortAnimalsDesc(
    chunks: List<List<AnimalRecord>>,
    pageLimit: Int = MAP_QUERY_PAGE_LIMIT
): GeoQueryMergeResult<AnimalRecord> {
    val isTruncated = chunks.any { it.size >= pageLimit }
    val byId = linkedMapOf<String, AnimalRecord>()
    for (chunk in chunks) {
        for (item in chunk) {
            val prev = byId[item.id]
            if (prev == null || animalSortTimestampMs(item) > animalSortTimestampMs(prev)) {
                byId[item.id] = item
            }
        }
    }
    val sorted = byId.values.sortedWith(
        compareByDescending<AnimalRecord> { animalSortTimestampMs(it) }
            .thenBy { it.id }
    )
    return GeoQueryMergeResult(animals = sorted, isTruncated = isTruncated)
}
