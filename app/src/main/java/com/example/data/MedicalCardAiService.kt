package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Log
import com.example.localization.AppLanguage
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.ParsedMedicalCard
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
private const val MAX_PDF_PAGES = 3
private const val MAX_IMAGE_DIM = 1400

class MedicalCardAiService {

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

    suspend fun parseMedicalCard(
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

            val response = try {
                withTimeout(AI_TIMEOUT_MS) {
                    model.generateContent(
                        content {
                            bitmaps.forEach { bmp -> image(bmp) }
                            text(promptText)
                        }
                    )
                }
            } finally {
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }

            val jsonText = response.text?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.failure(
                    IllegalStateException("AI returned an empty response.")
                )

            val json = JSONObject(jsonText)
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

            Result.success(
                ParsedMedicalCard(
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
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Medical card parsing timed out", e)
            Result.failure(Exception("AI parsing timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse medical card", e)
            Result.failure(e)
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
                val count = minOf(renderer.pageCount, MAX_PDF_PAGES)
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
}
