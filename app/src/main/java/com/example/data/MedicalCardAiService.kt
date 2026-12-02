package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.firebase.AppCheckTokenProbeResult
import com.example.firebase.effectiveAppCheckTokenError
import com.example.firebase.formatAppCheckAiError
import com.example.firebase.formatAppCheckException
import com.example.firebase.isAppCheckBackoffError
import com.example.firebase.isAppCheckFailureMessage
import com.example.firebase.readLocalAppCheckDebugSecret
import com.example.firebase.recordAppCheckTokenError
import com.example.firebase.refreshAppCheckTokenForDiagnostics
import com.example.localization.AppLanguage
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.MAX_MEDICAL_CARD_PAGES
import com.example.model.ParsedMedicalCard
import com.example.model.ParsedVoiceIntake
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "MedicalCardAiService"
private const val AI_TIMEOUT_MS = 60_000L
private const val MAX_IMAGE_DIM = 1400

class MedicalCardAiService : MedicalCardAiContract {

    private val medicalCardSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(
                description = "Animal's name if mentioned on the medical card, otherwise empty string."
            ),
            "species" to Schema.enumeration(
                values = listOf("DOG", "CAT", "UNKNOWN"),
                description = "Species of the animal: DOG, CAT, or UNKNOWN."
            ),
            "age" to Schema.string(
                description = "Estimated age or date of birth formatted concisely (e.g. '2 years' or '8 months')."
            ),
            "sex" to Schema.enumeration(
                values = listOf("MALE", "FEMALE", "UNKNOWN"),
                description = "Sex of the animal."
            ),
            "tagNumber" to Schema.string(
                description = "Microchip number, ear tag ID, or registration number if present."
            ),
            "healthNotes" to Schema.string(
                description = "Concise clinical summary: diagnoses, injuries, medications, sterilization status, and veterinary recommendations."
            ),
            "vaccinations" to Schema.array(
                items = Schema.string(),
                description = "List of vaccinations with dates if shown (e.g. 'Rabies (2026-02-10)')."
            ),
            "urgentCareNeeded" to Schema.boolean(
                description = "True if the medical card indicates urgent treatment, trauma, critical condition, or urgent shelter/foster need."
            ),
            "summary" to Schema.string(
                description = "Human-readable 2-3 sentence summary of this veterinary medical card."
            )
        ),
        optionalProperties = listOf("name", "age", "tagNumber", "healthNotes")
    )

    private val voiceIntakeSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(
                description = "Animal's name if spoken by the user, otherwise empty string."
            ),
            "species" to Schema.enumeration(
                values = listOf("DOG", "CAT", "UNKNOWN"),
                description = "DOG if dog/puppy/пес/собака/цуценя; CAT if cat/kitten/кіт/кішка/кошеня; otherwise UNKNOWN."
            ),
            "age" to Schema.string(
                description = "Estimated age concisely formatted in the target output language (e.g. '5 years', '6 months', '5 років')."
            ),
            "sex" to Schema.enumeration(
                values = listOf("MALE", "FEMALE", "UNKNOWN"),
                description = "MALE (male/boy/хлопчик/самець/пес/кіт), FEMALE (female/girl/дівчинка/самка/кішка), or UNKNOWN."
            ),
            "tagNumber" to Schema.string(
                description = "Ear tag or microchip ID if mentioned, otherwise empty string."
            ),
            "healthNotes" to Schema.string(
                description = "Concise clinical summary of all described injuries, symptoms, conditions, bleeding, lacerations, limping, sterilization, or behavior."
            ),
            "vaccinations" to Schema.array(
                items = Schema.string(),
                description = "Any vaccinations explicitly mentioned in the speech."
            ),
            "urgentAdoption" to Schema.boolean(
                description = "True if the description mentions bleeding, open wounds, lacerations, fractures, limping/trauma, severe illness, starvation, or urgent rescue need."
            ),
            "urgentReason" to Schema.string(
                description = "Short 1-sentence urgency reason in the target output language if urgentAdoption is true, otherwise empty string."
            ),
            "locationLabel" to Schema.string(
                description = "Street, park, landmark, or district if mentioned, otherwise empty string."
            ),
            "status" to Schema.enumeration(
                values = listOf("ON_STREET", "IN_SHELTER", "IN_FOSTER", "PLACED", "UNKNOWN"),
                description = "Placement status if mentioned, otherwise UNKNOWN."
            ),
            "shelterName" to Schema.string(
                description = "Shelter name if mentioned, otherwise empty string."
            )
        ),
        optionalProperties = listOf(
            "name", "age", "tagNumber", "healthNotes", "urgentReason", "locationLabel", "shelterName"
        )
    )

    // Lazy initialization so Firebase.ai is only evaluated upon inference after App Check is configured
    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = medicalCardSchema
            }
        )
    }

    private val voiceModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceIntakeSchema
            }
        )
    }

    override suspend fun parseMedicalCard(
        context: Context,
        uri: Uri,
        mimeType: String,
        outputLanguage: AppLanguage
    ): Result<ParsedMedicalCard> = withContext(Dispatchers.IO) {
        try {
            val bitmaps = extractBitmaps(context, uri, mimeType)
            if (bitmaps.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Could not read pages or image from the selected file.")
                )
            }

            val langInstruction = if (outputLanguage == AppLanguage.UK) {
                "Write healthNotes, age, vaccinations, and summary in natural Ukrainian."
            } else {
                "Write healthNotes, age, vaccinations, and summary in clear English."
            }

            val promptText = buildString {
                append("You are a veterinary assistant parsing a homeless dog or cat medical card (PDF page images or photo). ")
                append("Extract the animal's name, species (DOG/CAT), age, sex (MALE/FEMALE/UNKNOWN), microchip or ear tag number, ")
                append("health notes (diagnosis, treatments, sterilization/spay/neuter, prescriptions), vaccinations with dates, ")
                append("whether urgent care/adoption is indicated, and a concise clinical summary. ")
                append("If a field is not visible in the document, leave it as an empty string or UNKNOWN. ")
                append(langInstruction)
            }

            val requestContent = content {
                bitmaps.forEach { bmp -> image(bmp) }
                text(promptText)
            }
            val response = try {
                executeWithAppCheckRecovery {
                    withTimeout(AI_TIMEOUT_MS) {
                        model.generateContent(requestContent)
                    }
                }
            } finally {
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }

            val jsonText = response.text?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.failure(
                    IllegalStateException("AI returned an empty response.")
                )

            Result.success(parseMedicalCardJson(jsonText))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Medical card parsing timed out", e)
            Result.failure(Exception("AI parsing timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: AppCheckRecoveredFailureException) {
            Log.e(TAG, "Failed to parse medical card (App Check)", e)
            val detailed = formatAppCheckAiError(
                rawMessage = e.original.localizedMessage ?: "AI parsing failed.",
                isDebugBuild = BuildConfig.DEBUG,
                localDebugToken = readLocalAppCheckDebugSecret(),
                tokenError = e.tokenProbeDetail
            )
            Result.failure(Exception(detailed, e.original))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse medical card", e)
            val detailed = formatAppCheckAiError(
                rawMessage = e.localizedMessage ?: "AI parsing failed.",
                isDebugBuild = BuildConfig.DEBUG,
                localDebugToken = readLocalAppCheckDebugSecret()
            )
            Result.failure(Exception(detailed, e))
        }
    }

    override suspend fun parseVoiceIntake(
        transcript: String,
        outputLanguage: AppLanguage
    ): Result<ParsedVoiceIntake> = withContext(Dispatchers.IO) {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Transcript is empty."))
        }
        try {
            val langInstruction = if (outputLanguage == AppLanguage.UK) {
                "Write age, healthNotes, urgentReason, vaccinations, and locationLabel in natural Ukrainian."
            } else {
                "Write age, healthNotes, urgentReason, vaccinations, and locationLabel in clear English."
            }

            val promptText = buildString {
                append("You are an animal rescue intake assistant for homeless dogs and cats. ")
                append("A rescuer dictated field notes in English, Ukrainian, or a mix of both languages. ")
                append("Parse the spoken transcript into structured fields: name (only if explicitly named), ")
                append("species (DOG/CAT/UNKNOWN), age, sex (MALE/FEMALE/UNKNOWN), tagNumber, ")
                append("healthNotes (capture every medical detail such as bleeding, lacerations, limping, wounds, skin issues, sterilization, demeanor), ")
                append("vaccinations, urgentAdoption (set true if bleeding, lacerations, wounds, limping, trauma, or acute emergency is described), ")
                append("urgentReason (short reason if urgent), locationLabel (street/park/district if mentioned), ")
                append("status (ON_STREET/IN_SHELTER/IN_FOSTER/PLACED/UNKNOWN), and shelterName. ")
                append("Do not invent details that were not spoken; leave unmentioned fields empty or UNKNOWN. ")
                append(langInstruction)
                append("\n\nSpoken transcript:\n")
                append(cleaned.take(2500))
            }

            val response = executeWithAppCheckRecovery {
                withTimeout(AI_TIMEOUT_MS) {
                    voiceModel.generateContent(promptText)
                }
            }

            val jsonText = response.text?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.failure(
                    IllegalStateException("AI returned an empty response.")
                )

            Result.success(parseVoiceIntakeJson(jsonText, cleaned))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Voice intake parsing timed out", e)
            Result.failure(Exception("Voice AI parsing timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: AppCheckRecoveredFailureException) {
            Log.e(TAG, "Failed to parse voice intake (App Check)", e)
            val detailed = formatAppCheckAiError(
                rawMessage = e.original.localizedMessage ?: "Voice AI parsing failed.",
                isDebugBuild = BuildConfig.DEBUG,
                localDebugToken = readLocalAppCheckDebugSecret(),
                tokenError = e.tokenProbeDetail
            )
            Result.failure(Exception(detailed, e.original))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse voice intake", e)
            val detailed = formatAppCheckAiError(
                rawMessage = e.localizedMessage ?: "Voice AI parsing failed.",
                isDebugBuild = BuildConfig.DEBUG,
                localDebugToken = readLocalAppCheckDebugSecret()
            )
            Result.failure(Exception(detailed, e))
        }
    }

    private class AppCheckRecoveredFailureException(
        val original: Exception,
        val tokenProbeDetail: String
    ) : Exception(original)

    private suspend fun <T> executeWithAppCheckRecovery(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isAppCheckFailureMessage(e.localizedMessage)) throw e
            val exceptionDetail = formatAppCheckException(e)
            if (isAppCheckBackoffError(exceptionDetail)) {
                recordAppCheckTokenError(exceptionDetail)
                throw AppCheckRecoveredFailureException(
                    original = e,
                    tokenProbeDetail = effectiveAppCheckTokenError(exceptionDetail) ?: exceptionDetail
                )
            }
            when (val probe = refreshAppCheckTokenForDiagnostics()) {
                is AppCheckTokenProbeResult.Success -> {
                    try {
                        block()
                    } catch (retryError: CancellationException) {
                        throw retryError
                    } catch (retryError: Exception) {
                        throw AppCheckRecoveredFailureException(
                            original = retryError,
                            tokenProbeDetail = "token refreshed (len=${probe.tokenLength}) but rejected by AI backend"
                        )
                    }
                }

                is AppCheckTokenProbeResult.Failure -> {
                    throw AppCheckRecoveredFailureException(
                        original = e,
                        tokenProbeDetail = probe.reason
                    )
                }
            }
        }
    }

    private fun extractBitmaps(context: Context, uri: Uri, mimeType: String): List<Bitmap> {
        return if (mimeType.contains("pdf", ignoreCase = true)) {
            renderPdfPages(context, uri)
        } else {
            decodeScaledImage(context, uri)?.let { listOf(it) } ?: emptyList()
        }
    }

    private fun renderPdfPages(context: Context, uri: Uri): List<Bitmap> {
        val result = mutableListOf<Bitmap>()
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = minOf(renderer.pageCount, MAX_MEDICAL_CARD_PAGES)
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val scale = minOf(
                            MAX_IMAGE_DIM.toFloat() / maxOf(page.width, 1),
                            MAX_IMAGE_DIM.toFloat() / maxOf(page.height, 1),
                            2f
                        )
                        val targetW = maxOf((page.width * scale).toInt(), 300)
                        val targetH = maxOf((page.height * scale).toInt(), 300)
                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        result.add(bitmap)
                    }
                }
            }
        }
        return result
    }

    private fun decodeScaledImage(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > MAX_IMAGE_DIM ||
            boundsOpts.outHeight / sampleSize > MAX_IMAGE_DIM
        ) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    companion object {
        internal fun parseMedicalCardJson(jsonText: String): ParsedMedicalCard {
            val cleaned = jsonText.trim()
            if (cleaned.isEmpty()) {
                throw IllegalStateException("AI returned an empty response.")
            }
            val json = JSONObject(cleaned)
            val speciesRaw = json.optString("species", "UNKNOWN")
            val parsedSpecies = when (speciesRaw.uppercase()) {
                "DOG" -> AnimalSpecies.DOG
                "CAT" -> AnimalSpecies.CAT
                else -> null
            }

            val vacArray = json.optJSONArray("vaccinations")
            val vaccines = mutableListOf<String>()
            if (vacArray != null) {
                for (i in 0 until minOf(vacArray.length(), 25)) {
                    val v = vacArray.optString(i).trim()
                    if (v.isNotEmpty()) vaccines.add(v.take(100))
                }
            }

            return ParsedMedicalCard(
                name = json.optString("name", "").trim().take(80),
                species = parsedSpecies,
                age = json.optString("age", "").trim().take(40),
                sex = AnimalSex.fromRaw(json.optString("sex", "UNKNOWN")),
                tagNumber = json.optString("tagNumber", "").trim().take(60),
                healthNotes = json.optString("healthNotes", "").trim().take(1800),
                vaccinations = vaccines,
                urgentCareNeeded = json.optBoolean("urgentCareNeeded", false),
                summary = json.optString("summary", "").trim().take(2800)
            )
        }

        internal fun parseVoiceIntakeJson(jsonText: String, rawTranscript: String): ParsedVoiceIntake {
            val json = JSONObject(jsonText)
            val parsedSpecies = when (json.optString("species", "UNKNOWN").uppercase()) {
                "DOG" -> AnimalSpecies.DOG
                "CAT" -> AnimalSpecies.CAT
                else -> null
            }
            val parsedStatus = when (json.optString("status", "UNKNOWN").uppercase()) {
                "ON_STREET" -> AnimalStatus.ON_STREET
                "IN_SHELTER" -> AnimalStatus.IN_SHELTER
                "IN_FOSTER" -> AnimalStatus.IN_FOSTER
                "PLACED" -> AnimalStatus.PLACED
                else -> null
            }
            val vacArray = json.optJSONArray("vaccinations")
            val vaccines = mutableListOf<String>()
            if (vacArray != null) {
                for (i in 0 until minOf(vacArray.length(), 25)) {
                    val v = vacArray.optString(i).trim()
                    if (v.isNotEmpty()) vaccines.add(v.take(100))
                }
            }
            return ParsedVoiceIntake(
                name = json.optString("name", "").trim().take(80),
                species = parsedSpecies,
                age = json.optString("age", "").trim().take(40),
                sex = AnimalSex.fromRaw(json.optString("sex", "UNKNOWN")),
                tagNumber = json.optString("tagNumber", "").trim().take(60),
                healthNotes = json.optString("healthNotes", "").trim().take(1800),
                vaccinations = vaccines,
                urgentAdoption = json.optBoolean("urgentAdoption", false),
                urgentReason = json.optString("urgentReason", "").trim().take(300),
                locationLabel = json.optString("locationLabel", "").trim().take(200),
                status = parsedStatus,
                shelterName = json.optString("shelterName", "").trim().take(150),
                rawTranscript = rawTranscript.take(2500)
            )
        }
    }
}
