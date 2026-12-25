package com.chemscanner.omniscient.marrow.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * GENERAL RELATIVITY SCHWARZSCHILD BLACK HOLE ENGINE.
 * Exact Schwarzschild radius, Hawking temperature, Bekenstein-Hawking entropy,
 * Hawking evaporation time, gravitational time dilation, orbital speed, and tidal gradient.
 */
@Singleton
class BlackHoleRepository @Inject constructor() {

    data class BlackHoleMetrics(
        val massSolar: Double,
        val schwarzschildRadiusKm: Double,
        val photonSphereKm: Double,
        val iscoKm: Double,
        val hawkingTemperatureK: Double,
        val entropy: Double,
        val evaporationTimeYears: Double
    )

    data class TimeDilationResult(
        val rKm: Double,
        val distanceRatioRs: Double,
        val dilationFactor: Double,
        val escapeVelocityFractionC: Double,
        val tidalAccelerationGPerMeter: Double,
        val orbitalRegime: String
    )

    private val g = 6.67430e-11
    private val c = 299792458.0
    private val mSolar = 1.98847e30
    private val hBar = 1.054571817e-34
    private val kB = 1.380649e-23
    private val standardGravity = 9.80665

    fun calculateMetrics(massSolar: Double): BlackHoleMetrics {
        val safeMass = massSolar.coerceAtLeast(0.1)
        val massKg = safeMass * mSolar
        val rs = (2.0 * g * massKg) / c.pow(2)
        val temp = (hBar * c.pow(3)) / (8.0 * PI * g * massKg * kB)
        val area = 4.0 * PI * rs.pow(2)
        val entropy = (area * kB * c.pow(3)) / (4.0 * g * hBar)
        val timeSec = (5120.0 * PI * g.pow(2) * massKg.pow(3)) / (hBar * c.pow(4))
        val years = timeSec / (365.25 * 24.0 * 3600.0)
        val rsKm = rs / 1000.0

        return BlackHoleMetrics(
            massSolar = safeMass,
            schwarzschildRadiusKm = rsKm,
            photonSphereKm = rsKm * 1.5,
            iscoKm = rsKm * 3.0,
            hawkingTemperatureK = temp,
            entropy = entropy,
            evaporationTimeYears = years
        )
    }

    fun calculateTimeDilation(massSolar: Double, distanceRatioRs: Double): TimeDilationResult {
        val safeMass = massSolar.coerceAtLeast(0.1)
        val safeRatio = distanceRatioRs.coerceAtLeast(1.01)
        val massKg = safeMass * mSolar
        val rs = (2.0 * g * massKg) / c.pow(2)
        val r = rs * safeRatio
        val dilation = sqrt((1.0 - (rs / r)).coerceAtLeast(0.0))
        val escapeVelocityC = sqrt((rs / r).coerceIn(0.0, 1.0))
        // Tidal acceleration across 1 meter radial span: da = 2 G M dr / r^3
        val tidalG = ((2.0 * g * massKg * 1.0) / r.pow(3)) / standardGravity
        val regime = when {
            safeRatio < 1.5 -> "Sub Sfera Fotonică (r < 1.5 r_s — prăbușire inevitabilă)"
            safeRatio < 3.0 -> "Între Sfera Fotonică și ISCO (orbite circulare instabile)"
            else -> "Deasupra ISCO (r ≥ 3 r_s — orbite circulare stabile)"
        }
        return TimeDilationResult(
            rKm = r / 1000.0,
            distanceRatioRs = safeRatio,
            dilationFactor = dilation,
            escapeVelocityFractionC = escapeVelocityC,
            tidalAccelerationGPerMeter = tidalG,
            orbitalRegime = regime
        )
    }
}
