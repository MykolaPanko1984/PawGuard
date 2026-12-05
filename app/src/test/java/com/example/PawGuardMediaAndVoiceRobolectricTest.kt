package com.example

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.data.MediaProcessor
import com.example.data.MedicalCardAiService
import com.example.localization.EnStrings
import com.example.localization.LocalAppStrings
import com.example.localization.UkStrings
import com.example.model.AnimalMedia
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.MediaType
import com.example.model.ParsedMedicalCard
import com.example.model.ParsedVoiceIntake
import com.example.model.UserRole
import com.example.ui.screens.AnimalDetailScreen
import com.example.ui.screens.AnimalEditorScreen
import com.example.ui.theme.PawGuardTheme
import com.example.viewmodel.AiParseState
import com.example.viewmodel.VoiceParseState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PawGuardMediaAndVoiceRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleTinyBase64(): String {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.GREEN)
        }
        return try {
            MediaProcessor.compressToBoundedBase64(bmp, 170_000)
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun editorScreen_appliesMedicalCardResultForReviewAndSavesReviewerEdits() {
        var savedRecord: AnimalRecord? = null
        val parsedCard = ParsedMedicalCard(
            name = "Luna",
            species = AnimalSpecies.CAT,
            age = "3 years",
            sex = AnimalSex.FEMALE,
            tagNumber = "UA-901",
            healthNotes = "Dental check required",
            vaccinations = listOf("Rabies 2026"),
            urgentCareNeeded = true,
            summary = "Needs a dental examination and vaccination follow-up."
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Success(parsedCard),
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { record, _, _, _ -> savedRecord = record },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(EnStrings.aiParsedSuccess).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_name_input")
            .performScrollTo()
            .assertTextContains("Luna")
            .performTextReplacement("Reviewed Luna")
        composeTestRule.onNodeWithTag("editor_age_input")
            .performScrollTo()
            .assertTextContains("3 years")
        composeTestRule.onNodeWithTag("editor_microchip_input")
            .performScrollTo()
            .assertTextContains("UA-901")
        composeTestRule.onNodeWithTag("editor_health_input")
            .performScrollTo()
            .assertTextContains("Dental check required")

        assertEquals("AI results must remain a draft until the user saves", null, savedRecord)
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Reviewed Luna", savedRecord?.name)
        assertEquals(AnimalSpecies.CAT.name, savedRecord?.species)
        assertEquals("3 years", savedRecord?.age)
        assertEquals(AnimalSex.FEMALE.name, savedRecord?.sex)
        assertEquals("UA-901", savedRecord?.tagNumber)
        assertEquals("Dental check required", savedRecord?.healthNotes)
        assertEquals(listOf("Rabies 2026"), savedRecord?.vaccinations)
        assertTrue(savedRecord?.urgentAdoption == true)
        assertEquals(parsedCard.summary, savedRecord?.medicalCardSummary)
    }

    @Test
    fun editorScreen_surfacesMedicalCardAiFailureWithoutDiscardingManualEntry() {
        var savedRecord: AnimalRecord? = null
        val parserError = "AI service unavailable. Please try again."

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Error(parserError),
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { record, _, _, _ -> savedRecord = record },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(EnStrings.aiServiceBusyTitle)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_ai_error_message")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(EnStrings.aiServiceBusyMessage, substring = true)
        composeTestRule.onNodeWithTag("editor_name_input")
            .performScrollTo()
            .performTextInput("Manual entry")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Manual entry", savedRecord?.name)
    }

    @Test
    fun detailScreen_opensFullScreenViewerForPetPhotosAndMedicalCardPages() {
        val imgB64 = sampleTinyBase64()
        val animal = AnimalRecord(
            id = "anm_view_1",
            name = "Rex",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            age = "5 years",
            sex = AnimalSex.MALE.name,
            medicalCardName = "vet_exam.pdf",
            medicalCardMimeType = "application/pdf",
            medicalCardSummary = "Laceration sutured, antibiotics prescribed",
            createdByUid = "u1",
            createdByName = "Olena"
        )
        val media = listOf(
            AnimalMedia(id = "p1", animalId = animal.id, mediaType = MediaType.PHOTO.name, fileName = "front.jpg", mimeType = "image/jpeg", dataBase64 = imgB64),
            AnimalMedia(id = "p2", animalId = animal.id, mediaType = MediaType.PHOTO.name, fileName = "side.jpg", mimeType = "image/jpeg", dataBase64 = imgB64),
            AnimalMedia(id = "med_1_p1", animalId = animal.id, mediaType = MediaType.MEDICAL_CARD.name, fileName = "vet_exam.pdf (1/3)", mimeType = "application/pdf", dataBase64 = imgB64),
            AnimalMedia(id = "med_1_p2", animalId = animal.id, mediaType = MediaType.MEDICAL_CARD.name, fileName = "vet_exam.pdf (2/3)", mimeType = "application/pdf", dataBase64 = imgB64),
            AnimalMedia(id = "med_1_p3", animalId = animal.id, mediaType = MediaType.MEDICAL_CARD.name, fileName = "vet_exam.pdf (3/3)", mimeType = "application/pdf", dataBase64 = imgB64)
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalDetailScreen(
                        animal = animal,
                        mediaItems = media,
                        userRole = UserRole.VOLUNTEER,
                        currentUserId = "u1",
                        onBack = {},
                        onEdit = {},
                        onDelete = {},
                        onStatusChange = {}
                    )
                }
            }
        }

        // Open full-size pet photo viewer from carousel
        composeTestRule.onNodeWithTag("detail_photo_0").performClick()
        composeTestRule.onNodeWithTag("full_screen_media_viewer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_viewer_page_counter").assertTextContains("1 / 2", substring = true)
        composeTestRule.onNodeWithTag("media_viewer_share_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_viewer_close_btn").performClick()
        composeTestRule.onNodeWithTag("full_screen_media_viewer").assertDoesNotExist()

        // Open full-size 3-page PDF medical card viewer
        composeTestRule.onNodeWithTag("detail_open_medcard_btn").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("full_screen_media_viewer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_viewer_page_counter").assertTextContains("1 / 3", substring = true)
        composeTestRule.onNodeWithTag("media_viewer_close_btn").performClick()
        composeTestRule.onNodeWithTag("full_screen_media_viewer").assertDoesNotExist()
    }

    @Test
    fun editorScreen_enforcesThreePhotoLimitAndAllowsSwapAfterRemoval() {
        val imgB64 = sampleTinyBase64()
        val existingAnimal = AnimalRecord(
            id = "anm_cap_1",
            name = "Bim",
            createdByUid = "u1"
        )
        val threePhotos = (1..3).map { idx ->
            AnimalMedia(
                id = "photo_$idx",
                animalId = existingAnimal.id,
                mediaType = MediaType.PHOTO.name,
                fileName = "pet_$idx.jpg",
                mimeType = "image/jpeg",
                dataBase64 = imgB64,
                uploadedByUid = "u1"
            )
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = existingAnimal,
                        existingMedia = threePhotos,
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { _, _, _, _ -> },
                        onBack = {},
                        userRole = UserRole.VOLUNTEER,
                        currentUserId = "u1"
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("editor_photo_counter").performScrollTo()
            .assertTextContains("3 / 3", substring = true)
        composeTestRule.onNodeWithTag("editor_add_photos_button").assertIsNotEnabled()

        // Scroll photo row fully into view, remove one existing photo -> slot opens and Add Photos becomes enabled
        composeTestRule.onNodeWithTag("editor_add_video_btn").performScrollTo()
        composeTestRule.onNodeWithTag("editor_remove_existing_photo_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_photo_counter").performScrollTo()
            .assertTextContains("2 / 3", substring = true)
        composeTestRule.onNodeWithTag("editor_add_photos_button").assertIsEnabled()
    }

    @Test
    fun editorScreen_deletesIndividualAndAllMedicalCardDocsSameAsPhotos() {
        val imgB64 = sampleTinyBase64()
        val existingAnimal = AnimalRecord(
            id = "anm_med_del_1",
            name = "Rex",
            medicalCardName = "vet_exam.pdf",
            medicalCardMimeType = "application/pdf",
            medicalCardSummary = "Annual checkup ok",
            createdByUid = "u1"
        )
        val medDocs = listOf(
            AnimalMedia(
                id = "med_doc_1",
                animalId = existingAnimal.id,
                mediaType = MediaType.MEDICAL_CARD.name,
                fileName = "vet_exam.pdf (1/2)",
                mimeType = "application/pdf",
                dataBase64 = imgB64,
                uploadedByUid = "u1"
            ),
            AnimalMedia(
                id = "med_doc_2",
                animalId = existingAnimal.id,
                mediaType = MediaType.MEDICAL_CARD.name,
                fileName = "vet_exam.pdf (2/2)",
                mimeType = "application/pdf",
                dataBase64 = imgB64,
                uploadedByUid = "u1"
            )
        )
        var savedRecord: AnimalRecord? = null
        var removedIdsCaptured: List<String> = emptyList()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = existingAnimal,
                        existingMedia = medDocs,
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { _, _, _, _ -> },
                        onSaveWithRemovals = { record, _, _, _, removedIds, _ ->
                            savedRecord = record
                            removedIdsCaptured = removedIds
                        },
                        onBack = {},
                        userRole = UserRole.VOLUNTEER,
                        currentUserId = "u1"
                    )
                }
            }
        }

        // Both medical card pages are visible with remove buttons
        composeTestRule.onNodeWithTag("editor_medcard_docs_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_existing_medcard_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_existing_medcard_1").assertIsDisplayed()

        // Remove first doc -> second doc remains and medicalCardName stays intact
        composeTestRule.onNodeWithTag("editor_remove_existing_medcard_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_existing_medcard_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_existing_medcard_1").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_preview_medcard_btn").assertIsDisplayed()

        // Remove remaining doc -> medical card thumbnails & metadata clear
        composeTestRule.onNodeWithTag("editor_remove_existing_medcard_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_existing_medcard_0").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_preview_medcard_btn").assertDoesNotExist()

        // Save -> both medical doc IDs passed in removedMediaIds and metadata cleared
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("med_doc_1", "med_doc_2"), removedIdsCaptured)
        assertNull(savedRecord?.medicalCardName)
        assertNull(savedRecord?.medicalCardMimeType)
        assertNull(savedRecord?.medicalCardSummary)
    }

    @Test
    fun editorScreen_handlesLegacyFourPhotosSafelyWithoutCrash() {
        val imgB64 = sampleTinyBase64()
        val existingAnimal = AnimalRecord(id = "anm_legacy", name = "LegacyDog", createdByUid = "u1")
        val fourPhotos = (1..4).map { idx ->
            AnimalMedia(
                id = "legacy_p$idx",
                animalId = existingAnimal.id,
                mediaType = MediaType.PHOTO.name,
                fileName = "old_$idx.jpg",
                mimeType = "image/jpeg",
                dataBase64 = imgB64,
                uploadedByUid = "u1"
            )
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = existingAnimal,
                        existingMedia = fourPhotos,
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { _, _, _, _ -> },
                        onBack = {},
                        userRole = UserRole.ADMIN,
                        currentUserId = "admin1"
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("editor_photo_counter").performScrollTo()
            .assertTextContains("4 / 3", substring = true)
        composeTestRule.onNodeWithTag("editor_add_photos_button").assertIsNotEnabled()
    }

    @Test
    fun editorScreen_voiceModePreFillsFormInUkrainianAndEnglish() {
        var voiceState by mutableStateOf<VoiceParseState>(VoiceParseState.Idle)
        var capturedTranscript = ""
        var savedRecord: AnimalRecord? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    AnimalEditorScreen(
                        existingAnimal = null,
                        existingMedia = emptyList(),
                        initialLat = 50.45,
                        initialLon = 30.52,
                        aiParseState = AiParseState.Idle,
                        isSaving = false,
                        onParseMedicalCard = { _, _, _ -> },
                        onResetAiState = {},
                        onSave = { rec, _, _, _ -> savedRecord = rec },
                        onBack = {},
                        voiceParseState = voiceState,
                        onParseVoiceTranscript = { text ->
                            capturedTranscript = text
                            voiceState = VoiceParseState.Success(
                                ParsedVoiceIntake(
                                    species = AnimalSpecies.DOG,
                                    sex = AnimalSex.MALE,
                                    age = "5 років",
                                    healthNotes = "Рвана рана з кровотечею, кульгає на передню лапу",
                                    urgentAdoption = true,
                                    urgentReason = "Кровотеча та кульгавість потребують термінової допомоги"
                                )
                            )
                        },
                        onResetVoiceState = { voiceState = VoiceParseState.Idle }
                    )
                }
            }
        }

        // Open Voice Mode sheet
        composeTestRule.onNodeWithTag("editor_voice_mode_btn").performClick()
        composeTestRule.onNodeWithTag("voice_intake_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_lang_en").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_lang_uk").assertIsDisplayed()

        // Enter spoken/edited transcript and trigger AI form fill
        composeTestRule.onNodeWithTag("voice_transcript_input")
            .performTextInput("Собака, самець, 5 років, кровотеча і кульгає")
        composeTestRule.onNodeWithTag("voice_fill_form_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Собака, самець, 5 років, кровотеча і кульгає", capturedTranscript)
        composeTestRule.onNodeWithTag("editor_voice_success_banner").assertIsDisplayed()

        // Enter a name and save to verify all voice-extracted fields are persisted cleanly
        composeTestRule.onNodeWithTag("editor_name_input").performScrollTo().performTextInput("Байрактар")
        composeTestRule.onNodeWithTag("editor_save_button").performScrollTo().performClick()

        assertEquals("Байрактар", savedRecord?.name)
        assertEquals(AnimalSpecies.DOG.name, savedRecord?.species)
        assertEquals(AnimalSex.MALE.name, savedRecord?.sex)
        assertEquals("5 років", savedRecord?.age)
        assertTrue(savedRecord?.urgentAdoption == true)
        assertTrue(savedRecord?.healthNotes?.contains("кровотечею") == true)
    }

    @Test
    fun parseVoiceIntakeJson_extractsEnglishAndUkrainianTraumaCases() {
        val enJson = """
            {
              "name": "",
              "species": "DOG",
              "age": "5 years",
              "sex": "MALE",
              "tagNumber": "",
              "healthNotes": "Bleeding laceration and limping",
              "vaccinations": [],
              "urgentAdoption": true,
              "urgentReason": "Bleeding laceration requires immediate veterinary care",
              "locationLabel": "Central Park",
              "status": "ON_STREET",
              "shelterName": ""
            }
        """.trimIndent()
        val parsedEn = MedicalCardAiService.parseVoiceIntakeJson(
            enJson,
            "it is 5 years dog, male, with bleeding laceration or limps"
        )
        assertEquals(AnimalSpecies.DOG, parsedEn.species)
        assertEquals(AnimalSex.MALE, parsedEn.sex)
        assertEquals("5 years", parsedEn.age)
        assertTrue(parsedEn.urgentAdoption)
        assertTrue(parsedEn.healthNotes.contains("Bleeding laceration"))
        assertEquals("Central Park", parsedEn.locationLabel)

        val ukJson = """
            {
              "name": "Мурчик",
              "species": "CAT",
              "age": "2 роки",
              "sex": "FEMALE",
              "tagNumber": "UA-441",
              "healthNotes": "Кульгає на задню лапу, виснажена",
              "vaccinations": ["Сказ"],
              "urgentAdoption": true,
              "urgentReason": "Травма лапи та виснаження",
              "locationLabel": "вул. Шевченка",
              "status": "IN_FOSTER",
              "shelterName": ""
            }
        """.trimIndent()
        val parsedUk = MedicalCardAiService.parseVoiceIntakeJson(ukJson, "кішка Мурчик 2 роки")
        assertEquals("Мурчик", parsedUk.name)
        assertEquals(AnimalSpecies.CAT, parsedUk.species)
        assertEquals(AnimalSex.FEMALE, parsedUk.sex)
        assertEquals("2 роки", parsedUk.age)
        assertEquals("UA-441", parsedUk.tagNumber)
        assertEquals(listOf("Сказ"), parsedUk.vaccinations)
        assertEquals(AnimalStatus.IN_FOSTER, parsedUk.status)
    }

    @Test
    fun mediaProcessor_boundedBase64StaysUnderFirestoreLimit() {
        val largeBmp = Bitmap.createBitmap(1200, 1200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.DKGRAY)
        }
        val encoded = try {
            MediaProcessor.compressToBoundedBase64(largeBmp, 205_000)
        } finally {
            largeBmp.recycle()
        }
        assertTrue("Encoded base64 must stay <= 205,000 chars for Firestore rule compliance", encoded.length <= 205_000)
        assertTrue("Encoded base64 must be non-empty", encoded.isNotEmpty())
    }

    @Test
    fun mediaProcessor_appliesExifOrientationForPortraitAndLandscapePhotos() {
        // Raw phone camera sensor captures landscape (40x20) and stores EXIF ROTATE_90 / ROTATE_270 for vertical ("book") photos
        val portrait90Src = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val portrait90 = MediaProcessor.applyExifOrientation(portrait90Src, ExifInterface.ORIENTATION_ROTATE_90)
        assertEquals("EXIF ROTATE_90 must produce vertical (book) width", 20, portrait90.width)
        assertEquals("EXIF ROTATE_90 must produce vertical (book) height", 40, portrait90.height)
        assertTrue("Rotated portrait photo must have height > width", portrait90.height > portrait90.width)
        portrait90.recycle()

        val portrait270Src = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val portrait270 = MediaProcessor.applyExifOrientation(portrait270Src, ExifInterface.ORIENTATION_ROTATE_270)
        assertEquals("EXIF ROTATE_270 must produce vertical (book) width", 20, portrait270.width)
        assertEquals("EXIF ROTATE_270 must produce vertical (book) height", 40, portrait270.height)
        portrait270.recycle()

        val landscapeNormalSrc = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val landscapeNormal = MediaProcessor.applyExifOrientation(landscapeNormalSrc, ExifInterface.ORIENTATION_NORMAL)
        assertEquals("EXIF NORMAL must keep horizontal width", 40, landscapeNormal.width)
        assertEquals("EXIF NORMAL must keep horizontal height", 20, landscapeNormal.height)
        assertTrue("Landscape photo must keep width > height", landscapeNormal.width > landscapeNormal.height)
        landscapeNormal.recycle()

        val landscape180Src = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.YELLOW) }
        val landscape180 = MediaProcessor.applyExifOrientation(landscape180Src, ExifInterface.ORIENTATION_ROTATE_180)
        assertEquals("EXIF ROTATE_180 must keep horizontal width", 40, landscape180.width)
        assertEquals("EXIF ROTATE_180 must keep horizontal height", 20, landscape180.height)
        landscape180.recycle()
    }

    @Test
    fun voiceIntakeSheet_displaysAiErrorWithoutFalseUnavailableNoticeAndAllowsRetry() {
        var voiceState by mutableStateOf<VoiceParseState>(
            VoiceParseState.Error("Firebase App Check token is invalid.")
        )
        var submittedText = ""

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    com.example.ui.components.VoiceIntakeSheet(
                        voiceParseState = voiceState,
                        onParseTranscript = { submittedText = it },
                        onDismiss = {}
                    )
                }
            }
        }

        // AI error is visible while no false "voiceNotAvailable" status banner is shown
        composeTestRule.onNodeWithTag("voice_ai_error_message")
            .assertIsDisplayed()
            .assertTextContains("Firebase App Check token is invalid.", substring = true)
        composeTestRule.onNodeWithTag("voice_status_message").assertDoesNotExist()

        // User can type/edit transcript, submit to AI, and clear cleanly
        composeTestRule.onNodeWithTag("voice_transcript_input")
            .performTextInput("собака Рея три роки самка хвора задня лапа")
        composeTestRule.onNodeWithTag("voice_fill_form_btn").performClick()
        assertEquals("собака Рея три роки самка хвора задня лапа", submittedText)

        composeTestRule.onNodeWithTag("voice_clear_btn").performClick()
        composeTestRule.onNodeWithTag("voice_clear_btn").assertIsNotEnabled()
    }

    @Test
    fun voiceIntakeSheet_wrapsHighDemandErrorIntoLocalizedBannerWithRetryButton() {
        var submittedText = ""
        val rawHighDemand = "This model is currently experiencing high demand. Spikes in demand are usually temporary. Please try again later."

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides UkStrings) {
                PawGuardTheme {
                    com.example.ui.components.VoiceIntakeSheet(
                        voiceParseState = VoiceParseState.Error(rawHighDemand),
                        onParseTranscript = { submittedText = it },
                        onDismiss = {}
                    )
                }
            }
        }

        // Raw English high-demand text is wrapped in localized Ukrainian guidance
        composeTestRule.onNodeWithText(UkStrings.aiServiceBusyTitle).assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_ai_error_message")
            .assertIsDisplayed()
            .assertTextContains(UkStrings.aiServiceBusyMessage, substring = true)

        // Typing transcript enables inline Retry button directly on the wrapped error banner
        composeTestRule.onNodeWithTag("voice_transcript_input")
            .performTextInput("собака Рея самка 4 роки")
        composeTestRule.onNodeWithTag("voice_ai_retry_btn").assertIsDisplayed().performClick()
        assertEquals("собака Рея самка 4 роки", submittedText)
    }
}
