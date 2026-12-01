package com.example.model

import androidx.annotation.Keep
import com.example.localization.AppStrings
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val REGISTRY_SCOPE_PUBLIC = "public_rescue"
const val BOOTSTRAPPED_ADMIN_EMAIL = "punkfranuk@gmail.com"
const val MAX_PET_PHOTOS = 3
const val MAX_MEDICAL_CARD_PAGES = 3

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

enum class UserRole(val wireValue: String) {
    ADMIN("admin"),
    VOLUNTEER("volunteer"),
    VIEWER("viewer");

    fun label(s: AppStrings): String = when (this) {
        ADMIN -> s.roleAdmin
        VOLUNTEER -> s.roleVolunteer
        VIEWER -> s.roleViewer
    }

    fun canWrite(): Boolean = this == ADMIN || this == VOLUNTEER

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: VIEWER
    }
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
    MEDICAL_PARSED,
    MEDIA_ADDED,
    ROLE_UPDATED,
    REPORT_EXPORTED;

    companion object {
        fun fromRaw(raw: String?): ActivityAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANIMAL_UPDATED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = UserRole.VOLUNTEER.wireValue,
    val preferredLanguage: String = "en",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedRole(): UserRole = UserRole.fromRaw(role)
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
    val age: String = "",
    val sex: String = AnimalSex.UNKNOWN.name,
    val tagNumber: String = "",
    val healthNotes: String = "",
    val vaccinations: List<String> = emptyList(),
    val urgentAdoption: Boolean = false,
    val urgentReason: String = "",
    val latitude: Double = 50.4501,
    val longitude: Double = 30.5234,
    val locationLabel: String = "",
    val medicalCardName: String? = null,
    val medicalCardMimeType: String? = null,
    val medicalCardSummary: String? = null,
    val coverPhotoBase64: String? = null,
    val photoCount: Long = 0L,
    val videoCount: Long = 0L,
    val videoLink: String? = null,
    val createdByUid: String = "",
    val createdByName: String = "",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedSpecies(): AnimalSpecies = AnimalSpecies.fromRaw(species)
    fun resolvedStatus(): AnimalStatus = AnimalStatus.fromRaw(status)
    fun resolvedSex(): AnimalSex = AnimalSex.fromRaw(sex)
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
