package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.localization.AppStrings
import com.example.model.AnimalRecord
import com.example.model.AnimalStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExporter {

    private fun timestampFileSlug(): String =
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())

    private fun readableDate(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    suspend fun exportCsvFile(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "pawguard_report_${timestampFileSlug()}.csv")
            val sb = StringBuilder()
            // UTF-8 BOM so Excel and Google Sheets decode Ukrainian Cyrillic cleanly
            sb.append('\uFEFF')
            sb.appendLine(
                "ID,Name,Species,Status,ShelterName,Age,Sex,TagNumber,UrgentAdoption,UrgentReason,HealthNotes,Vaccinations,Location,Latitude,Longitude,MedicalCard,Photos,Videos,CreatedBy,UpdatedAt"
            )
            val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            for (animal in animals) {
                val updated = animal.updatedAt?.toDate()?.let { dateFmt.format(it) } ?: ""
                val shelterValue = if (animal.resolvedStatus() == AnimalStatus.IN_SHELTER) animal.shelterName else ""
                val row = listOf(
                    animal.id,
                    animal.name,
                    animal.resolvedSpecies().label(strings),
                    animal.resolvedStatus().label(strings),
                    shelterValue,
                    animal.age,
                    animal.resolvedSex().label(strings),
                    animal.tagNumber,
                    if (animal.urgentAdoption) "YES" else "NO",
                    animal.urgentReason,
                    animal.healthNotes,
                    animal.vaccinations.joinToString("; "),
                    animal.locationLabel,
                    String.format(Locale.US, "%.5f", animal.latitude),
                    String.format(Locale.US, "%.5f", animal.longitude),
                    animal.medicalCardName ?: "",
                    animal.photoCount.toString(),
                    animal.videoCount.toString(),
                    animal.createdByName,
                    updated
                ).joinToString(",") { escapeCsv(it) }
                sb.appendLine(row)
            }
            file.writeText(sb.toString(), Charsets.UTF_8)
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportPdfFile(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "pawguard_report_${timestampFileSlug()}.pdf")

            val document = PdfDocument()
            try {
                val pageWidth = 595 // A4 points
                val pageHeight = 842
                val margin = 36f

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1E4D3B")
                    textSize = 20f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#56635B")
                    textSize = 10.5f
                }
                val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1C231F")
                    textSize = 12.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#2B342F")
                    textSize = 9.5f
                }
                val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 8.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FBF8F3")
                    style = Paint.Style.FILL
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#E0D7C9")
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
                val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                }

                var pageNumber = 1
                var page = document.startPage(
                    PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                )
                var canvas = page.canvas
                var y = margin + 16f

                // Header
                canvas.drawText("${strings.appName} — ${strings.exportReport}", margin, y, titlePaint)
                y += 16f
                canvas.drawText(
                    "${strings.tagline}  •  ${readableDate()}  •  ${strings.totalAnimals}: ${animals.size}",
                    margin,
                    y,
                    subPaint
                )
                y += 18f

                canvas.drawRoundRect(margin, y, pageWidth - margin, y + 36f, 8f, 8f, cardBgPaint)
                canvas.drawRoundRect(margin, y, pageWidth - margin, y + 36f, 8f, 8f, borderPaint)
                val summaryLine = buildSummaryLine(animals, strings)
                canvas.drawText(summaryLine, margin + 10f, y + 22f, bodyPaint)
                y += 50f

                for (animal in animals) {
                    val cardHeight = 96f
                    if (y + cardHeight > pageHeight - margin) {
                        document.finishPage(page)
                        pageNumber++
                        page = document.startPage(
                            PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                        )
                        canvas = page.canvas
                        y = margin + 12f
                    }

                    canvas.drawRoundRect(margin, y, pageWidth - margin, y + cardHeight, 8f, 8f, cardBgPaint)
                    canvas.drawRoundRect(margin, y, pageWidth - margin, y + cardHeight, 8f, 8f, borderPaint)

                    // Animal header line
                    val status = animal.resolvedStatus()
                    val statusLabel = status.label(strings)
                    val headerText = "${animal.name} (${animal.resolvedSpecies().label(strings)}, ${animal.resolvedSex().label(strings)}, ${animal.age.ifBlank { "-" }})"
                    canvas.drawText(headerText.take(64), margin + 10f, y + 18f, headingPaint)

                    // Status badge pill on top right
                    badgeBgPaint.color = when (status) {
                        AnimalStatus.PLACED -> Color.parseColor("#2E7D32")
                        AnimalStatus.IN_SHELTER -> Color.parseColor("#C98A00")
                        AnimalStatus.IN_FOSTER -> Color.parseColor("#1565C0")
                        AnimalStatus.ON_STREET -> Color.parseColor("#C62828")
                    }
                    val badgeWidth = badgeTextPaint.measureText(statusLabel) + 16f
                    val badgeLeft = pageWidth - margin - badgeWidth - 10f
                    canvas.drawRoundRect(badgeLeft, y + 6f, pageWidth - margin - 10f, y + 22f, 6f, 6f, badgeBgPaint)
                    canvas.drawText(statusLabel, badgeLeft + 8f, y + 17f, badgeTextPaint)

                    // Tag, Shelter (if in shelter), Urgent, Location
                    val shelterPart = if (status == AnimalStatus.IN_SHELTER && animal.shelterName.isNotBlank()) {
                        "  •  ${strings.shelterLabelPrefix}: ${animal.shelterName}"
                    } else {
                        ""
                    }
                    val urgentTag = if (animal.urgentAdoption) "  [${strings.urgentBadge}]" else ""
                    val locText = "${strings.tagPrefix}${animal.tagNumber.ifBlank { "-" }}$shelterPart  •  ${animal.locationLabel.ifBlank { "${String.format(Locale.US, "%.4f", animal.latitude)}, ${String.format(Locale.US, "%.4f", animal.longitude)}" }}$urgentTag"
                    canvas.drawText(locText.take(92), margin + 10f, y + 36f, subPaint)

                    // Health notes
                    val healthLine = "${strings.shareTemplateHealth}: ${animal.healthNotes.ifBlank { "-" }}"
                    canvas.drawText(healthLine.take(95), margin + 10f, y + 54f, bodyPaint)

                    // Vaccinations
                    val vacLine = "${strings.fieldVaccinations}: ${animal.vaccinations.joinToString(", ").ifBlank { "-" }}"
                    canvas.drawText(vacLine.take(95), margin + 10f, y + 70f, bodyPaint)

                    // Footer metadata
                    val metaLine = "${strings.photosTitle}: ${animal.photoCount}  •  ${strings.videosTitle}: ${animal.videoCount}  •  ${strings.createdByLabel}: ${animal.createdByName}"
                    canvas.drawText(metaLine.take(95), margin + 10f, y + 86f, subPaint)

                    y += cardHeight + 10f
                }

                document.finishPage(page)
                FileOutputStream(file).use { out -> document.writeTo(out) }
            } finally {
                document.close()
            }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareExportedFile(context: Context, file: File, mimeType: String, title: String): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, title)
            if (context !is android.app.Activity) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    internal fun buildSummaryLine(animals: List<AnimalRecord>, strings: AppStrings): String {
        val placed = animals.count { it.resolvedStatus() == AnimalStatus.PLACED }
        val shelter = animals.count { it.resolvedStatus() == AnimalStatus.IN_SHELTER }
        val foster = animals.count { it.resolvedStatus() == AnimalStatus.IN_FOSTER }
        val street = animals.count { it.resolvedStatus() == AnimalStatus.ON_STREET }
        val urgent = animals.count { it.urgentAdoption }
        return "${strings.statusPlaced}: $placed   |   ${strings.statusInShelter}: $shelter   |   ${strings.statusInFoster}: $foster   |   ${strings.statusOnStreet}: $street   |   ${strings.urgentNeeds}: $urgent"
    }

    internal fun escapeCsv(value: String): String {
        val flattened = value.replace("\r", " ").replace("\n", " ")
        val first = flattened.firstOrNull()
        val safe = if (
            first == '=' || first == '+' || first == '@' || first == '\t' ||
            (first == '-' && flattened.toDoubleOrNull() == null)
        ) {
            "'$flattened"
        } else {
            flattened
        }
        return if (safe.contains(',') || safe.contains('"')) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }
}
