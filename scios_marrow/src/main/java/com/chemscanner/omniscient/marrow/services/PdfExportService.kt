package com.chemscanner.omniscient.marrow.services

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Environment
import com.chemscanner.omniscient.marrow.data.models.Experiment
import com.chemscanner.omniscient.marrow.repository.NeuroBioRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * REAL ANDROID PDF EXPORT SERVICE v2.0.
 * Uses android.graphics.pdf.PdfDocument to generate real A4 multi-page PDF reports
 * stored in app-scoped Documents storage (zero broad storage permissions required).
 */
@Singleton
class PdfExportService @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    fun exportExperimentReport(experiment: Experiment, steps: List<String>): File? {
        val body = buildString {
            appendLine("Experiment: ${experiment.title}")
            appendLine("Descriere: ${experiment.description}")
            appendLine()
            appendLine("Pași de procedură (${steps.size}):")
            steps.forEachIndexed { idx, step ->
                appendLine("${idx + 1}. $step")
            }
        }
        return writePdfDocument(
            filePrefix = "experiment_${experiment.id}",
            headerTitle = "OMNISOVEREIGN LAB — RAPORT EXPERIMENT",
            subtitle = experiment.title,
            bodyText = body
        )
    }

    fun exportNeuralDesign(neuron: NeuroBioRepository.NeuronModel, design: String): File? {
        val body = buildString {
            appendLine("Model Neuron: ${neuron.name} (${neuron.type})")
            appendLine("Regiune Anatomică: ${neuron.region}")
            appendLine("Complexitate Sinaptică: ${neuron.synapseComplexity}/10")
            appendLine("Descriere: ${neuron.description}")
            appendLine()
            appendLine("--- ARHITECTURĂ SINAPTICĂ GENERATĂ ---")
            appendLine(design)
        }
        return writePdfDocument(
            filePrefix = "neuro_${neuron.id}",
            headerTitle = "OMNISOVEREIGN LAB — RAPORT NEURO-BIO",
            subtitle = "${neuron.name} | ${neuron.region}",
            bodyText = body
        )
    }

    private fun writePdfDocument(
        filePrefix: String,
        headerTitle: String,
        subtitle: String,
        bodyText: String
    ): File? {
        val document = PdfDocument()
        return try {
            val pageWidth = 595   // A4 @ 72 DPI
            val pageHeight = 842
            val margin = 44f
            val maxLineWidth = pageWidth - margin * 2

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(71, 85, 105)
                textSize = 11f
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 10.5f
            }
            val linePaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 1f
            }

            val wrappedLines = wrapText(bodyText, bodyPaint, maxLineWidth)
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

            var pageNumber = 1
            var lineIdx = 0

            while (lineIdx < wrappedLines.size || pageNumber == 1) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                var y = margin + 12f
                if (pageNumber == 1) {
                    canvas.drawText(headerTitle, margin, y, titlePaint)
                    y += 18f
                    canvas.drawText("$subtitle   •   $timestamp", margin, y, subPaint)
                    y += 10f
                    canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                    y += 22f
                } else {
                    canvas.drawText("$headerTitle (Pag. $pageNumber)", margin, y, subPaint)
                    y += 22f
                }

                while (lineIdx < wrappedLines.size && y < pageHeight - margin) {
                    canvas.drawText(wrappedLines[lineIdx], margin, y, bodyPaint)
                    y += 15f
                    lineIdx++
                }

                document.finishPage(page)
                pageNumber++
                if (lineIdx >= wrappedLines.size) break
            }

            val outDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
            if (!outDir.exists()) outDir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(outDir, "${filePrefix}_$stamp.pdf")

            FileOutputStream(outFile).use { fos ->
                document.writeTo(fos)
            }
            Timber.i("PdfExportService: Exported real PDF to ${outFile.absolutePath}")
            outFile
        } catch (e: Exception) {
            Timber.e(e, "PdfExportService: Failed to write PDF")
            null
        } finally {
            document.close()
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            if (paragraph.isBlank()) {
                result.add("")
                continue
            }
            val words = paragraph.split(' ')
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) result.add(current.toString())
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        return result
    }
}
