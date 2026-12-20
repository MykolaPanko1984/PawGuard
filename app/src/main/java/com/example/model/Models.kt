package com.example.model

import androidx.annotation.Keep
import com.example.localization.AppStrings
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

const val REGISTRY_SCOPE_PUBLIC = "public_rescue"
const val PERMANENT_ADMIN_EMAIL = "punkfranuk@gmail.com"
const val BOOTSTRAPPED_ADMIN_EMAIL = PERMANENT_ADMIN_EMAIL
val BOOTSTRAPPED_ADMIN_EMAILS: Set<String> = setOf(
    "punkfranuk@gmail.com",
    "testtraveler23@gmail.com"
)
const val MAX_PET_PHOTOS = 3
const val MAX_MEDICAL_CARD_PAGES = 3
const val MAX_ANIMAL_TAGS = 15
const val MAX_TAG_LENGTH = 32
const val MAX_TAG_NUMBER_LENGTH = 32
const val MAX_TEAMS_LIMIT = 50
const val GEOHASH_PRECISION = 6
const val PUBLIC_COORD_ROUND_STEP = 0.005
val TEAM_ID_REGEX = Regex("^[a-z0-9_]{2,40}$")
const val MAX_UPDATE_HISTORY_ENTRIES = 50

fun isValidTeamId(id: String?): Boolean = !id.isNullOrBlank() && TEAM_ID_REGEX.matches(id)

private val CYRILLIC_TO_LATIN: Map<Char, String> = mapOf(
    'а' to "a", 'б' to "b", 'в' to "v", 'г' to "h", 'ґ' to "g",
    'д' to "d", 'е' to "e", 'є' to "ye", 'ж' to "zh", 'з' to "z",
    'и' to "y", 'і' to "i", 'ї' to "yi", 'й' to "y", 'к' to "k",
    'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p",
    'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f",
    'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch",
    'ь' to "", 'ю' to "yu", 'я' to "ya", 'ы' to "y", 'э' to "e",
    'ё' to "yo", 'ъ' to ""
)

/**
 * Live-sanitizes Team ID input while typing: lowercases, transliterates Ukrainian/Cyrillic
 * characters, converts spaces/hyphens to underscores, and keeps only [a-z0-9_].
 */
fun sanitizeTeamIdInput(raw: String): String {
    val sb = StringBuilder(raw.length)
    var prevUnderscore = false
    for (ch in raw.lowercase()) {
        val mapped = CYRILLIC_TO_LATIN[ch]
        when {
            mapped != null -> {
                if (mapped.isNotEmpty()) {
                    sb.append(mapped)
                    prevUnderscore = false
                }
            }
            ch in 'a'..'z' || ch in '0'..'9' -> {
                sb.append(ch)
                prevUnderscore = false
            }
            ch == '_' || ch == '-' || ch == ' ' || ch == '.' || ch == '/' -> {
                if (!prevUnderscore && sb.isNotEmpty()) {
                    sb.append('_')
                    prevUnderscore = true
                }
            }
        }
        if (sb.length >= 40) break
    }
    return sb.toString().take(40)
}

/** Finalizes a raw team ID or team name into a trimmed slug suitable for `isValidTeamId`. */
fun normalizeTeamIdForSubmit(raw: String): String =
    sanitizeTeamIdInput(raw).trim('_').take(40)

/** Generates a valid `a-z, 0-9, _` team ID suggestion from a human-readable team name. */
fun suggestTeamIdFromName(name: String): String =
    normalizeTeamIdForSubmit(name)

fun normalizeTagNumber(raw: String?): String? {
    val cleaned = raw?.trim()?.uppercase()?.take(MAX_TAG_NUMBER_LENGTH).orEmpty()
    return cleaned.ifEmpty { null }
}

/** Alias matching v1 specification for normalizing ear tag / tagNumber values. */
fun normalizeEarTagId(raw: String?): String? = normalizeTagNumber(raw)

/**
 * Resolves the initial/effective teamId for animal creation or editing:
 * - No user teams -> null
 * - Explicit selection (hasExplicitSelection == true, including explicit null or editing existing card):
 *   preserves selectedTeamId if user belongs to it (even if deactivated), else null
 * - Create mode (hasExplicitSelection == false): intersects userTeamIds with activeTeamIds;
 *   auto-selects ONLY when exactly 1 active team exists, otherwise null.
 */
fun resolveInitialTeamId(
    userTeamIds: List<String>,
    activeTeamIds: Collection<String>,
    selectedTeamId: String? = null,
    hasExplicitSelection: Boolean = false
): String? {
    val validUserTeams = userTeamIds.filter { isValidTeamId(it) }.distinct()
    if (validUserTeams.isEmpty()) return null

    if (hasExplicitSelection) {
        if (selectedTeamId == null) return null
        return if (selectedTeamId in validUserTeams) selectedTeamId else null
    }

    val activeSet = activeTeamIds.toSet()
    val activeMemberTeams = validUserTeams.filter { it in activeSet }
    return if (activeMemberTeams.size == 1) activeMemberTeams.first() else null
}

/**
 * Form state helper enforcing the v1 invariant: clearing teamId to null (or blank/invalid)
 * always forces isPrivate = false.
 */
data class AnimalTeamPrivacyState(
    val teamId: String? = null,
    val isPrivate: Boolean = false
) {
    fun withTeamId(nextTeamId: String?): AnimalTeamPrivacyState {
        val validTeam = nextTeamId?.takeIf { isValidTeamId(it) }
        return if (validTeam == null) {
            copy(teamId = null, isPrivate = false)
        } else {
            copy(teamId = validTeam)
        }
    }

    fun withPrivacy(nextPrivate: Boolean): AnimalTeamPrivacyState =
        if (teamId == null) copy(isPrivate = false) else copy(isPrivate = nextPrivate)
}

fun isPermanentAdminEmail(email: String?): Boolean =
    email?.trim()?.equals(PERMANENT_ADMIN_EMAIL, ignoreCase = true) == true

fun isBootstrappedAdminEmail(email: String?): Boolean =
    email?.trim()?.lowercase()?.let { it in BOOTSTRAPPED_ADMIN_EMAILS } == true

enum class AnimalSpecies {
    DOG, CAT;

    fun label(s: AppStrings): String = when (this) {
        DOG -> s.speciesDog
        CAT -> s.speciesCat
    }

    companion object {
        fun fromRaw(raw: String?): AnimalSpecies =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DOG
    }
}

enum class AnimalStatus {
    ON_STREET,
    IN_SHELTER,
    IN_FOSTER,
    PLACED;

    fun label(s: AppStrings): String = when (this) {
        PLACED -> s.statusPlaced
        IN_SHELTER -> s.statusInShelter
        IN_FOSTER -> s.statusInFoster
        ON_STREET -> s.statusOnStreet
    }

    companion object {
        fun fromRaw(raw: String?): AnimalStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ON_STREET
    }
}

enum class AnimalSex {
    MALE, FEMALE, UNKNOWN;

    fun label(s: AppStrings): String = when (this) {
        MALE -> s.sexMale
        FEMALE -> s.sexFemale
        UNKNOWN -> s.sexUnknown
    }

    companion object {
        fun fromRaw(raw: String?): AnimalSex =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNKNOWN
    }
}

enum class SterilizationStatus(val wireValue: String) {
    STERILIZED("sterilized"),
    NOT_STERILIZED("not_sterilized"),
    UNKNOWN("unknown");

    fun label(s: AppStrings): String = when (this) {
        STERILIZED -> s.sterilizationSterilized
        NOT_STERILIZED -> s.sterilizationNotSterilized
        UNKNOWN -> s.sterilizationUnknown
    }

    companion object {
        fun fromRawOrNull(raw: String?): SterilizationStatus? = when (raw?.trim()?.lowercase()) {
            "sterilized" -> STERILIZED
            "not_sterilized" -> NOT_STERILIZED
            "unknown" -> UNKNOWN
            else -> null
        }
    }
}

enum class AnimalSortOption(val wireValue: String) {
    NEWEST("newest"),
    OLDEST("oldest"),
    VOLUNTEER_ASC("volunteer_asc"),
    VOLUNTEER_DESC("volunteer_desc");

    fun label(s: AppStrings): String = when (this) {
        NEWEST -> s.sortNewest
        OLDEST -> s.sortOldest
        VOLUNTEER_ASC -> s.sortVolunteerAsc
        VOLUNTEER_DESC -> s.sortVolunteerDesc
    }
}

data class VolunteerOption(
    val uid: String,
    val displayName: String,
    val email: String,
    val petCount: Int
) {
    val formattedLabel: String
        get() = formatVolunteerDisplay(displayName, email)
}

fun resolveSterilizationStatus(rawStatus: String?, tags: List<String>): SterilizationStatus {
    SterilizationStatus.fromRawOrNull(rawStatus)?.let { return it }
    return if (tags.any { it.trim().equals("sterilized", ignoreCase = true) }) {
        SterilizationStatus.STERILIZED
    } else {
        SterilizationStatus.UNKNOWN
    }
}

fun syncSterilizationTags(tags: List<String>, status: SterilizationStatus): List<String> {
    val sanitized = sanitizeAnimalTags(tags)
    return if (status == SterilizationStatus.NOT_STERILIZED) {
        sanitized.filterNot { it.equals("sterilized", ignoreCase = true) }
    } else {
        sanitized
    }
}

fun formatVolunteerDisplay(name: String?, email: String?): String {
    val cleanName = name?.trim().orEmpty()
    val cleanEmail = email?.trim().orEmpty()
    return when {
        cleanName.isNotEmpty() && cleanEmail.isNotEmpty() &&
            !cleanName.equals(cleanEmail, ignoreCase = true) -> "$cleanName ($cleanEmail)"
        cleanName.isNotEmpty() -> cleanName
        cleanEmail.isNotEmpty() -> cleanEmail
        else -> "Rescuer"
    }
}

enum class UserRole(val wireValue: String) {
    ADMIN("admin"),
    VOLUNTEER("volunteer"),
    VIEWER("viewer");

    fun label(s: AppStrings): String = when (this) {
        ADMIN -> s.roleAdmin
        VOLUNTEER -> s.roleVolunteer
        VIEWER -> s.roleViewer
    }

    /** Every admin also holds the volunteer role (write + volunteer directory inclusion). */
    fun hasVolunteerRole(): Boolean = this == ADMIN || this == VOLUNTEER

    fun canWrite(): Boolean = hasVolunteerRole()

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: VIEWER
    }
}

enum class UserStatus(val wireValue: String) {
    PENDING("pending"),
    APPROVED("approved"),
    BLOCKED("blocked");

    fun label(s: AppStrings): String = when (this) {
        PENDING -> s.accountStatusPending
        APPROVED -> s.accountStatusApproved
        BLOCKED -> s.accountStatusBlocked
    }

    companion object {
        /**
         * Legacy /users/{uid} documents without a `status` field are grandfathered as APPROVED.
         */
        fun fromRaw(raw: String?): UserStatus = when (raw?.trim()?.lowercase()) {
            "pending" -> PENDING
            "blocked" -> BLOCKED
            "approved", null, "" -> APPROVED
            else -> PENDING
        }
    }
}

enum class AccountAccessState {
    LOADING,
    PENDING,
    APPROVED,
    BLOCKED
}

enum class MediaType {
    PHOTO, VIDEO, MEDICAL_CARD;

    companion object {
        fun fromRaw(raw: String?): MediaType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PHOTO
    }
}

enum class ActivityAction {
    ANIMAL_CREATED,
    ANIMAL_UPDATED,
    STATUS_CHANGED,
    ANIMAL_DELETED,
    ANIMAL_ARCHIVED,
    ANIMAL_UNARCHIVED,
    MEDICAL_PARSED,
    MEDIA_ADDED,
    ROLE_UPDATED,
    REPORT_EXPORTED,
    USER_APPROVED,
    USER_BLOCKED,
    USER_UNBLOCKED,
    USER_TEAMS_UPDATED,
    TEAM_CREATED,
    TEAM_UPDATED;

    companion object {
        fun fromRaw(raw: String?): ActivityAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANIMAL_UPDATED
    }
}

@Keep
@IgnoreExtraProperties
data class Team(
    @DocumentId val id: String = "",
    val name: String = "",
    @get:PropertyName("isActive")
    @set:PropertyName("isActive")
    var isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateAnimalLocation(
    val latitude: Double = 50.4501,
    val longitude: Double = 30.5234,
    val locationLabel: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateAnimalContacts(
    val adopterName: String? = null,
    val adopterPhone: String? = null,
    val adopterAddress: String? = null,
    val fosterName: String? = null,
    val fosterPhone: String? = null,
    val fosterAddress: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = UserRole.VOLUNTEER.wireValue,
    val status: String = UserStatus.APPROVED.wireValue,
    val teamIds: List<String> = emptyList(),
    val statusUpdatedBy: String? = null,
    val statusUpdatedAt: Timestamp? = null,
    val blockReason: String? = null,
    val preferredLanguage: String = "en",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedRole(): UserRole =
        if (isPermanentAdminEmail(email)) UserRole.ADMIN else UserRole.fromRaw(role)

    fun resolvedStatus(): UserStatus =
        if (isBootstrappedAdminEmail(email)) UserStatus.APPROVED else UserStatus.fromRaw(status)

    fun isProtectedAdmin(): Boolean = isBootstrappedAdminEmail(email)

    fun hasVolunteerRole(): Boolean = resolvedRole().hasVolunteerRole()

    fun isApprovedVolunteerOrAdmin(): Boolean =
        resolvedStatus() == UserStatus.APPROVED && hasVolunteerRole()
}

@Keep
@IgnoreExtraProperties
data class RecordDateEntry(
    val timestamp: Timestamp? = null,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val action: String = RECORD_HISTORY_ACTION_UPDATED
) {
    fun toFirestoreMap(fallbackTimestamp: Timestamp = Timestamp.now()): Map<String, Any> = mapOf(
        "timestamp" to (timestamp ?: fallbackTimestamp),
        "updatedByUid" to updatedByUid.trim().ifBlank { "unknown" }.take(128),
        "updatedByName" to updatedByName.trim().ifBlank { "Rescuer" }.take(80),
        "action" to normalizeRecordHistoryAction(action)
    )
}

const val RECORD_HISTORY_ACTION_CREATED = "CREATED"
const val RECORD_HISTORY_ACTION_UPDATED = "UPDATED"
const val RECORD_HISTORY_ACTION_STATUS_CHANGED = "STATUS_CHANGED"

fun normalizeRecordHistoryAction(raw: String?): String = when (raw?.trim()?.uppercase()) {
    RECORD_HISTORY_ACTION_CREATED -> RECORD_HISTORY_ACTION_CREATED
    RECORD_HISTORY_ACTION_STATUS_CHANGED -> RECORD_HISTORY_ACTION_STATUS_CHANGED
    else -> RECORD_HISTORY_ACTION_UPDATED
}

fun normalizeSingleTag(raw: String): String =
    raw.trim()
        .trimStart('#')
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_TAG_LENGTH)

fun parseTagInputBatch(rawInput: String): List<String> =
    rawInput.split(',', '\n', ';')
        .map { normalizeSingleTag(it) }
        .filter { it.isNotEmpty() }

fun sanitizeAnimalTags(rawTags: List<String>): List<String> {
    val seenLower = mutableSetOf<String>()
    val result = mutableListOf<String>()
    for (raw in rawTags) {
        val clean = normalizeSingleTag(raw)
        if (clean.isEmpty()) continue
        val key = clean.lowercase()
        if (seenLower.add(key)) {
            result.add(clean)
            if (result.size >= MAX_ANIMAL_TAGS) break
        }
    }
    return result
}

/**
 * Archives the existing record's previous [AnimalRecord.updatedAt] (or [AnimalRecord.createdAt])
 * and editor metadata into [AnimalRecord.updateHistory] before advancing `updatedAt`.
 * Preserves all prior entries (deduplicated and bounded to [MAX_UPDATE_HISTORY_ENTRIES]).
 */
fun buildNextUpdateHistory(
    existing: AnimalRecord,
    fallbackActorUid: String,
    fallbackActorName: String,
    nowFallback: Timestamp = Timestamp.now()
): List<RecordDateEntry> {
    val priorTimestamp = existing.updatedAt ?: existing.createdAt ?: nowFallback
    val priorUid = existing.updatedByUid.ifBlank { existing.createdByUid }.ifBlank { fallbackActorUid }.ifBlank { "unknown" }.take(128)
    val priorName = existing.updatedByName.ifBlank { existing.createdByName }.ifBlank { fallbackActorName }.ifBlank { "Rescuer" }.take(80)
    val priorAction = if (
        existing.updateHistory.isEmpty() &&
        (existing.createdAt == null || priorTimestamp.seconds == existing.createdAt.seconds)
    ) {
        RECORD_HISTORY_ACTION_CREATED
    } else {
        RECORD_HISTORY_ACTION_UPDATED
    }

    val archivedEntry = RecordDateEntry(
        timestamp = priorTimestamp,
        updatedByUid = priorUid,
        updatedByName = priorName,
        action = priorAction
    )

    val cleanedExisting = existing.updateHistory
        .filter { it.timestamp != null }
        .map { entry ->
            entry.copy(
                updatedByUid = entry.updatedByUid.trim().ifBlank { priorUid }.take(128),
                updatedByName = entry.updatedByName.trim().ifBlank { priorName }.take(80),
                action = normalizeRecordHistoryAction(entry.action)
            )
        }

    val alreadyHasArchived = cleanedExisting.any {
        it.timestamp?.seconds == archivedEntry.timestamp?.seconds &&
            it.timestamp?.nanoseconds == archivedEntry.timestamp?.nanoseconds &&
            it.updatedByUid == archivedEntry.updatedByUid &&
            it.action == archivedEntry.action
    }

    val combined = if (alreadyHasArchived) cleanedExisting else cleanedExisting + archivedEntry
    return if (combined.size > MAX_UPDATE_HISTORY_ENTRIES) {
        combined.takeLast(MAX_UPDATE_HISTORY_ENTRIES)
    } else {
        combined
    }
}

enum class RecordTimelineKind {
    LATEST_UPDATE,
    PREVIOUS_UPDATE,
    CREATED
}

data class RecordTimelineNode(
    val timestamp: Timestamp?,
    val actorName: String,
    val kind: RecordTimelineKind
)

/**
 * Builds a clean, deduplicated reverse-chronological timeline for the Animal Detail screen:
 * Latest Update (top) -> Previous Updates (newest first) -> Created (bottom anchor).
 */
fun buildRecordTimeline(animal: AnimalRecord): List<RecordTimelineNode> {
    val nodes = mutableListOf<RecordTimelineNode>()
    val createdEntryFromHistory = animal.updateHistory.firstOrNull {
        it.action.equals(RECORD_HISTORY_ACTION_CREATED, ignoreCase = true)
    }
    val effectiveCreatedAt = animal.createdAt ?: createdEntryFromHistory?.timestamp
    val effectiveCreatedBy = animal.createdByName
        .ifBlank { createdEntryFromHistory?.updatedByName.orEmpty() }
        .ifBlank { "Rescuer" }

    val hasBeenUpdated = animal.updateHistory.isNotEmpty() ||
        (animal.updatedAt != null && effectiveCreatedAt != null && animal.updatedAt.seconds != effectiveCreatedAt.seconds) ||
        (animal.updatedByUid.isNotBlank() && animal.createdByUid.isNotBlank() && animal.updatedByUid != animal.createdByUid)

    val latestTimestamp = if (hasBeenUpdated) animal.updatedAt else null
    if (hasBeenUpdated && latestTimestamp != null) {
        nodes.add(
            RecordTimelineNode(
                timestamp = latestTimestamp,
                actorName = animal.updatedByName.ifBlank { effectiveCreatedBy },
                kind = RecordTimelineKind.LATEST_UPDATE
            )
        )
    }

    val seenPrevKeys = mutableSetOf<String>()
    val previousEntries = animal.updateHistory
        .filter { entry ->
            val isCreatedOrigin = entry.action.equals(RECORD_HISTORY_ACTION_CREATED, ignoreCase = true) ||
                (effectiveCreatedAt != null && entry.timestamp?.seconds == effectiveCreatedAt.seconds &&
                    entry.timestamp.nanoseconds == effectiveCreatedAt.nanoseconds &&
                    entry.updatedByUid == animal.createdByUid)
            val isDuplicateOfLatest = latestTimestamp != null &&
                entry.timestamp?.seconds == latestTimestamp.seconds &&
                entry.timestamp.nanoseconds == latestTimestamp.nanoseconds &&
                entry.updatedByUid == animal.updatedByUid
            !isCreatedOrigin && !isDuplicateOfLatest
        }
        .sortedByDescending { it.timestamp?.seconds ?: 0L }

    for (entry in previousEntries) {
        val dedupeKey = "${entry.timestamp?.seconds}_${entry.timestamp?.nanoseconds}_${entry.updatedByUid}"
        if (seenPrevKeys.add(dedupeKey)) {
            nodes.add(
                RecordTimelineNode(
                    timestamp = entry.timestamp,
                    actorName = entry.updatedByName.ifBlank { "Rescuer" },
                    kind = RecordTimelineKind.PREVIOUS_UPDATE
                )
            )
        }
    }

    if (effectiveCreatedAt != null || animal.createdByName.isNotBlank()) {
        nodes.add(
            RecordTimelineNode(
                timestamp = effectiveCreatedAt,
                actorName = effectiveCreatedBy,
                kind = RecordTimelineKind.CREATED
            )
        )
    }

    return nodes
}

@Keep
@IgnoreExtraProperties
data class AnimalRecord(
    @DocumentId val id: String = "",
    val registryScope: String = REGISTRY_SCOPE_PUBLIC,
    val name: String = "",
    val species: String = AnimalSpecies.DOG.name,
    val status: String = AnimalStatus.ON_STREET.name,
    val shelterName: String = "",
    val adopterName: String = "",
    val adopterPhone: String = "",
    val adopterAddress: String = "",
    val fosterName: String = "",
    val fosterPhone: String = "",
    val fosterAddress: String = "",
    val age: String = "",
    val sex: String = AnimalSex.UNKNOWN.name,
    val sterilizationStatus: String? = null,
    val tagNumber: String = "",
    val tags: List<String> = emptyList(),
    val healthNotes: String = "",
    val vaccinations: List<String> = emptyList(),
    val urgentAdoption: Boolean = false,
    val urgentReason: String = "",
    val latitude: Double = 50.4501,
    val longitude: Double = 30.5234,
    val geohash: String = "",
    val locationLabel: String = "",
    val teamId: String? = null,
    @get:PropertyName("isPrivate")
    @set:PropertyName("isPrivate")
    var isPrivate: Boolean = false,
    @get:PropertyName("isArchived")
    @set:PropertyName("isArchived")
    var isArchived: Boolean = false,
    val medicalCardName: String? = null,
    val medicalCardMimeType: String? = null,
    val medicalCardSummary: String? = null,
    val coverPhotoBase64: String? = null,
    val photoCount: Long = 0L,
    val videoCount: Long = 0L,
    val videoLink: String? = null,
    val createdByApprovedUser: Boolean = true,
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdByEmail: String = "",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val updateHistory: List<RecordDateEntry> = emptyList()
) {
    fun resolvedSpecies(): AnimalSpecies = AnimalSpecies.fromRaw(species)
    fun resolvedStatus(): AnimalStatus = AnimalStatus.fromRaw(status)
    fun resolvedSex(): AnimalSex = AnimalSex.fromRaw(sex)
    fun resolvedSterilizationStatus(): SterilizationStatus =
        resolveSterilizationStatus(sterilizationStatus, tags)
    fun hasAdopterInfo(): Boolean =
        adopterName.isNotBlank() || adopterPhone.isNotBlank() || adopterAddress.isNotBlank()
    fun hasFosterInfo(): Boolean =
        fosterName.isNotBlank() || fosterPhone.isNotBlank() || fosterAddress.isNotBlank()
    fun formattedVolunteerLabel(): String =
        formatVolunteerDisplay(createdByName, createdByEmail)
    fun safeLatitude(): Double = latitude.takeUnless { !it.isFinite() }?.coerceIn(-90.0, 90.0) ?: 50.4501
    fun safeLongitude(): Double = longitude.takeUnless { !it.isFinite() }?.coerceIn(-180.0, 180.0) ?: 30.5234
}

@Keep
@IgnoreExtraProperties
data class AnimalMedia(
    @DocumentId val id: String = "",
    val animalId: String = "",
    val registryScope: String = REGISTRY_SCOPE_PUBLIC,
    val mediaType: String = MediaType.PHOTO.name,
    val fileName: String = "",
    val mimeType: String = "",
    val dataBase64: String? = null,
    val externalUrl: String? = null,
    val localUri: String? = null,
    val durationSec: Long? = null,
    val uploadedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedMediaType(): MediaType = MediaType.fromRaw(mediaType)
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = UserRole.VOLUNTEER.wireValue,
    val action: String = ActivityAction.ANIMAL_UPDATED.name,
    val targetId: String = "",
    val targetName: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedAction(): ActivityAction = ActivityAction.fromRaw(action)
    fun resolvedRole(): UserRole = UserRole.fromRaw(actorRole)
}

data class ParsedMedicalCard(
    val name: String = "",
    val species: AnimalSpecies? = null,
    val age: String = "",
    val sex: AnimalSex = AnimalSex.UNKNOWN,
    val tagNumber: String = "",
    val healthNotes: String = "",
    val vaccinations: List<String> = emptyList(),
    val urgentCareNeeded: Boolean = false,
    val summary: String = ""
)

data class ParsedVoiceIntake(
    val name: String = "",
    val species: AnimalSpecies? = null,
    val age: String = "",
    val sex: AnimalSex = AnimalSex.UNKNOWN,
    val tagNumber: String = "",
    val healthNotes: String = "",
    val vaccinations: List<String> = emptyList(),
    val urgentAdoption: Boolean = false,
    val urgentReason: String = "",
    val locationLabel: String = "",
    val status: AnimalStatus? = null,
    val shelterName: String = "",
    val rawTranscript: String = ""
)

data class FullScreenMediaPage(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val dataBase64: String? = null,
    val mimeType: String = "image/jpeg",
    val localPdfPath: String? = null
)

data class PendingMediaDraft(
    val id: String,
    val mediaType: MediaType,
    val fileName: String,
    val mimeType: String,
    val dataBase64: String? = null,
    val externalUrl: String? = null,
    val localUri: String? = null,
    val durationSec: Long? = null
)

data class InAppNotification(
    val id: String,
    val animalId: String,
    val animalName: String,
    val urgent: Boolean,
    val message: String,
    val timestampMillis: Long,
    val read: Boolean = false
)

enum class SyncBadgeState {
    ONLINE_SYNCED,
    SYNCING_PENDING,
    OFFLINE_QUEUED
}

enum class WriteOutcome {
    SYNCED_CLOUD,
    QUEUED_OFFLINE
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
