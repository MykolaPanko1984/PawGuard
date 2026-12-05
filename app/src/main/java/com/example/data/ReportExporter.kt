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
                "ID,Name,Species,Status,ShelterName,AdopterName,AdopterPhone,AdopterAddress,FosterName,FosterPhone,FosterAddress,Age,Sex,TagNumber,UrgentAdoption,UrgentReason,HealthNotes,Vaccinations,Location,Latitude,Longitude,MedicalCard,Photos,Videos,CreatedBy,UpdatedAt"
            )
            val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            for (animal in animals) {
                val updated = animal.updatedAt?.toDate()?.let { dateFmt.format(it) } ?: ""
                val isPlaced = animal.resolvedStatus() == AnimalStatus.PLACED
                val isFoster = animal.resolvedStatus() == AnimalStatus.IN_FOSTER
                val shelterValue = if (animal.resolvedStatus() == AnimalStatus.IN_SHELTER) animal.shelterName else ""
                val row = listOf(
                    animal.id,
                    animal.name,
                    animal.resolvedSpecies().label(strings),
                    animal.resolvedStatus().label(strings),
                    shelterValue,
                    if (isPlaced) animal.adopterName else "",
                    if (isPlaced) animal.adopterPhone else "",
                    if (isPlaced) animal.adopterAddress else "",
                    if (isFoster) animal.fosterName else "",
                    if (isFoster) animal.fosterPhone else "",
                    if (isFoster) animal.fosterAddress else "",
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

    internal data class PdfAnimalCardModel(
        val status: AnimalStatus,
        val statusLabel: String,
        val headerText: String,
        val locationText: String,
        val healthLine: String,
        val vaccinationsLine: String,
        val metadataLine: String
    )

    internal data class PdfPageModel(
        val pageNumber: Int,
        val cards: List<PdfAnimalCardModel>
    )

    internal data class PdfReportModel(
        val pageWidth: Int,
        val pageHeight: Int,
        val margin: Float,
        val cardHeight: Float,
        val title: String,
        val subtitle: String,
        val summaryLine: String,
        val pages: List<PdfPageModel>
    )

    internal fun buildPdfReportModel(
        animals: List<AnimalRecord>,
        strings: AppStrings,
        dateText: String = readableDate()
    ): PdfReportModel {
        val pageWidth = 595 // A4 points
        val pageHeight = 842
        val margin = 36f
        val cardHeight = 96f

        val pages = mutableListOf<PdfPageModel>()
        var currentCards = mutableListOf<PdfAnimalCardModel>()
        var pageNumber = 1
        var y = margin + 16f + 16f + 18f + 50f // Header + subtitle + summary box height

        for (animal in animals) {
            if (y + cardHeight > pageHeight - margin && currentCards.isNotEmpty()) {
                pages.add(PdfPageModel(pageNumber = pageNumber, cards = currentCards))
                pageNumber++
                currentCards = mutableListOf()
                y = margin + 12f
            }

            val status = animal.resolvedStatus()
            val statusLabel = status.label(strings)
            val headerText =
                "${animal.name} (${animal.resolvedSpecies().label(strings)}, ${animal.resolvedSex().label(strings)}, ${animal.age.ifBlank { "-" }})"
            val shelterPart = if (status == AnimalStatus.IN_SHELTER && animal.shelterName.isNotBlank()) {
                "  •  ${strings.shelterLabelPrefix}: ${animal.shelterName}"
            } else {
                ""
            }
            val urgentTag = if (animal.urgentAdoption) "  [${strings.urgentBadge}]" else ""
            val baseLocText =
                "${strings.tagPrefix}${animal.tagNumber.ifBlank { "-" }}$shelterPart  •  ${
                    animal.locationLabel.ifBlank {
                        "${String.format(Locale.US, "%.4f", animal.latitude)}, ${String.format(Locale.US, "%.4f", animal.longitude)}"
                    }
                }"
            val locText = if (urgentTag.isNotEmpty()) {
                val maxBase = (92 - urgentTag.length).coerceAtLeast(0)
                baseLocText.take(maxBase) + urgentTag
            } else {
                baseLocText.take(92)
            }

            currentCards.add(
                PdfAnimalCardModel(
                    status = status,
                    statusLabel = statusLabel,
                    headerText = headerText.take(64),
                    locationText = locText,
                    healthLine = "${strings.shareTemplateHealth}: ${animal.healthNotes.ifBlank { "-" }}".take(95),
                    vaccinationsLine = "${strings.fieldVaccinations}: ${animal.vaccinations.joinToString(", ").ifBlank { "-" }}".take(95),
                    metadataLine = "${strings.photosTitle}: ${animal.photoCount}  •  ${strings.videosTitle}: ${animal.videoCount}  •  ${strings.createdByLabel}: ${animal.createdByName}".take(95)
                )
            )
            y += cardHeight + 10f
        }
        pages.add(PdfPageModel(pageNumber = pageNumber, cards = currentCards))

        return PdfReportModel(
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            margin = margin,
            cardHeight = cardHeight,
            title = "${strings.appName} — ${strings.exportReport}",
            subtitle = "${strings.tagline}  •  $dateText  •  ${strings.totalAnimals}: ${animals.size}",
            summaryLine = buildSummaryLine(animals, strings),
            pages = pages
        )
    }

    suspend fun exportPdfFile(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "pawguard_report_${timestampFileSlug()}.pdf")
            val report = buildPdfReportModel(animals, strings)

            val document = PdfDocument()
            try {
                val pageWidth = report.pageWidth
                val pageHeight = report.pageHeight
                val margin = report.margin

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

                for (pageModel in report.pages) {
                    val page = document.startPage(
                        PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageModel.pageNumber).create()
                    )
                    val canvas = page.canvas
                    var y = if (pageModel.pageNumber == 1) {
                        var headerY = margin + 16f
                        canvas.drawText(report.title, margin, headerY, titlePaint)
                        headerY += 16f
                        canvas.drawText(report.subtitle, margin, headerY, subPaint)
                        headerY += 18f

                        canvas.drawRoundRect(margin, headerY, pageWidth - margin, headerY + 36f, 8f, 8f, cardBgPaint)
                        canvas.drawRoundRect(margin, headerY, pageWidth - margin, headerY + 36f, 8f, 8f, borderPaint)
                        canvas.drawText(report.summaryLine, margin + 10f, headerY + 22f, bodyPaint)
                        headerY + 50f
                    } else {
                        margin + 12f
                    }

                    for (card in pageModel.cards) {
                        val cardHeight = report.cardHeight
                        canvas.drawRoundRect(margin, y, pageWidth - margin, y + cardHeight, 8f, 8f, cardBgPaint)
                        canvas.drawRoundRect(margin, y, pageWidth - margin, y + cardHeight, 8f, 8f, borderPaint)

                        canvas.drawText(card.headerText, margin + 10f, y + 18f, headingPaint)

                        badgeBgPaint.color = when (card.status) {
                            AnimalStatus.PLACED -> Color.parseColor("#2E7D32")
                            AnimalStatus.IN_SHELTER -> Color.parseColor("#C98A00")
                            AnimalStatus.IN_FOSTER -> Color.parseColor("#1565C0")
                            AnimalStatus.ON_STREET -> Color.parseColor("#C62828")
                        }
                        val badgeWidth = badgeTextPaint.measureText(card.statusLabel) + 16f
                        val badgeLeft = pageWidth - margin - badgeWidth - 10f
                        canvas.drawRoundRect(badgeLeft, y + 6f, pageWidth - margin - 10f, y + 22f, 6f, 6f, badgeBgPaint)
                        canvas.drawText(card.statusLabel, badgeLeft + 8f, y + 17f, badgeTextPaint)

                        canvas.drawText(card.locationText, margin + 10f, y + 36f, subPaint)
                        canvas.drawText(card.healthLine, margin + 10f, y + 54f, bodyPaint)
                        canvas.drawText(card.vaccinationsLine, margin + 10f, y + 70f, bodyPaint)
                        canvas.drawText(card.metadataLine, margin + 10f, y + 86f, subPaint)

                        y += cardHeight + 10f
                    }

                    document.finishPage(page)
                }

                FileOutputStream(file).use { out -> document.writeTo(out) }
            } finally {
                document.close()
            }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildExportShareIntent(context: Context, file: File, mimeType: String, title: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun shareExportedFile(context: Context, file: File, mimeType: String, title: String): Boolean {
        return try {
            val shareIntent = buildExportShareIntent(context, file, mimeType, title)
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
