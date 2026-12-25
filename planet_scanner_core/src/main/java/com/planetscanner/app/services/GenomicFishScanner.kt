package com.planetscanner.app.services

import android.graphics.Bitmap
import android.graphics.Color
import com.planetscanner.app.data.models.MicroFishResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

class GenomicFishScanner {

    /**
     * Real pixel-level RGB optical fluorescence / chromatic distribution analysis of the captured Bitmap.
     * Computes actual channel intensities and signal contrast directly from camera pixels without random data.
     */
    suspend fun analyzeMicroscopicImage(bitmap: Bitmap): MicroFishResult = withContext(Dispatchers.Default) {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) {
            return@withContext MicroFishResult(
                speciesName = "Imagine invalidă (0×0 px)",
                genomicMarkers = emptyList(),
                healthStatus = "Indisponibil",
                confidence = 0f,
                mutationDetected = false,
                anomalyDescription = "Nu au fost primiți pixeli pentru analiză optică."
            )
        }

        val stepX = (width / 64).coerceAtLeast(1)
        val stepY = (height / 64).coerceAtLeast(1)
        var samples = 0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var sumLuma = 0.0
        var sumLumaSq = 0.0
        var brightGreenPixels = 0
        var brightRedPixels = 0
        var brightBluePixels = 0

        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                sumR += r
                sumG += g
                sumB += b
                val luma = 0.299 * r + 0.587 * g + 0.114 * b
                sumLuma += luma
                sumLumaSq += luma * luma
                if (g > 160 && g > r + 30 && g > b + 30) brightGreenPixels++
                if (r > 160 && r > g + 30 && r > b + 30) brightRedPixels++
                if (b > 160 && b > r + 30 && b > g + 30) brightBluePixels++
                samples++
                x += stepX
            }
            y += stepY
        }

        val n = samples.coerceAtLeast(1).toDouble()
        val meanR = sumR / n
        val meanG = sumG / n
        val meanB = sumB / n
        val meanLuma = sumLuma / n
        val stdLuma = sqrt((sumLumaSq / n - meanLuma * meanLuma).coerceAtLeast(0.0))

        val greenPct = (brightGreenPixels * 100.0 / n)
        val redPct = (brightRedPixels * 100.0 / n)
        val bluePct = (brightBluePixels * 100.0 / n)
        val contrastScore = (stdLuma / 80.0).coerceIn(0.0, 1.0).toFloat()

        val markers = buildList {
            add("RGB medie: R=${meanR.toInt()} G=${meanG.toInt()} B=${meanB.toInt()}")
            add("FITC/Verde: ${"%.1f".format(greenPct)}% | TRITC/Roșu: ${"%.1f".format(redPct)}% | DAPI/Albastru: ${"%.1f".format(bluePct)}%")
            add("Contrast optic (σ): ${"%.1f".format(stdLuma)} (${width}×${height} px)")
        }

        val hasStrongChromaticSignal = (greenPct >= 5.0 || redPct >= 5.0 || bluePct >= 5.0)
        val status = when {
            meanLuma < 20.0 -> "Subexpus (lumină insuficientă)"
            meanLuma > 240.0 -> "Supraexpus (saturație optică)"
            hasStrongChromaticSignal -> "Semnal cromatic intens detectat"
            else -> "Spectru optic normal"
        }

        MicroFishResult(
            speciesName = "Analiză optică RGB reală (${samples} eșantioane)",
            genomicMarkers = markers,
            healthStatus = status,
            confidence = contrastScore,
            mutationDetected = hasStrongChromaticSignal,
            anomalyDescription = if (hasStrongChromaticSignal) {
                "Concentrație cromatică ridicată măsurată pe canalele optice (G=${"%.1f".format(greenPct)}%, R=${"%.1f".format(redPct)}%, B=${"%.1f".format(bluePct)}%). Notă: camera telefonului nu înlocuiește un microscop de fluorescență de laborator."
            } else {
                null
            }
        )
    }
}
