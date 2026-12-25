package com.chemscanner.omniscient.marrow.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.exp
import kotlin.math.pow

@Singleton
class AbyssalRepository @Inject constructor() {

    data class AbyssalZone(
        val id: String,
        val name: String,
        val maxDepth: Double,      // meters (GEBCO / NOAA verified trench max depth)
        val latitude: Double,
        val longitude: Double,
        val bottomTempC: Float,    // °C at trench floor
        val surfaceTempC: Float,   // °C at ocean surface
        val salinity: Float,       // PSU
        val features: List<String>
    )

    data class DepthTelemetry(
        val depthMeters: Double,
        val pressureAtm: Double,
        val pressureMpa: Double,
        val temperatureC: Double,
        val salinityPsu: Double,
        val soundSpeedMs: Double,
        val sunlightPercent: Double,
        val pelagicZone: String
    )

    fun getExplorationZones(): List<AbyssalZone> {
        return listOf(
            AbyssalZone(
                id = "mariana_trench",
                name = "Mariana Trench (Challenger Deep)",
                maxDepth = 10935.0,
                latitude = 11.3733,
                longitude = 142.5917,
                bottomTempC = 1.9f,
                surfaceTempC = 28.5f,
                salinity = 34.7f,
                features = listOf("Subducție Placa Pacificului", "Hidrotermalism serpentinitic", "Faună hadală barofilă")
            ),
            AbyssalZone(
                id = "tonga_trench",
                name = "Tonga Trench (Horizon Deep)",
                maxDepth = 10882.0,
                latitude = -23.2583,
                longitude = -174.7267,
                bottomTempC = 1.7f,
                surfaceTempC = 25.0f,
                salinity = 34.7f,
                features = listOf("Cea mai rapidă subducție tectonică", "Activitate seismică profundă", "Curenți abisali antarctici")
            ),
            AbyssalZone(
                id = "puerto_rico_trench",
                name = "Puerto Rico Trench (Milwaukee Deep)",
                maxDepth = 8376.0,
                latitude = 19.5833,
                longitude = -66.5000,
                bottomTempC = 2.1f,
                surfaceTempC = 27.0f,
                salinity = 34.9f,
                features = listOf("Anomalie gravitațională negativă (-380 mGal)", "Falia Caraibelor - Nord-Americană", "Câmpie abisală atlantică")
            ),
            AbyssalZone(
                id = "java_trench",
                name = "Java / Sunda Trench",
                maxDepth = 7290.0,
                latitude = -10.3167,
                longitude = 109.9667,
                bottomTempC = 1.4f,
                surfaceTempC = 28.0f,
                salinity = 34.7f,
                features = listOf("Zonă de subducție Indo-Australiană", "Depozite de hidrați de metan", "Arc vulcanic indonezian")
            )
        )
    }

    /**
     * Exact oceanography physics at depth h (meters):
     * - Hydrostatic pressure with seawater compressibility correction
     * - Realistic oceanic thermocline + hadal adiabatic temperature profile
     * - Mackenzie (1981) 9-term speed of sound in seawater (m/s)
     * - Beer-Lambert photic zone attenuation
     */
    fun calculateDepthTelemetry(zone: AbyssalZone, depthMeters: Double): DepthTelemetry {
        val h = depthMeters.coerceIn(0.0, zone.maxDepth)
        val g = 9.80665
        // Seawater density (~1025 kg/m³ at surface, slightly compressed at abyssal pressure)
        val avgDensity = 1025.0 * (1.0 + 2.25e-6 * h)
        val pressurePa = 101325.0 + avgDensity * g * h
        val pressureAtm = pressurePa / 101325.0
        val pressureMpa = pressurePa / 1_000_000.0

        // Thermocline profile: rapid cooling 100-1000m, stable abyssal 1-2°C, slight adiabatic warming >4000m
        val tSurface = zone.surfaceTempC.toDouble()
        val tDeep = zone.bottomTempC.toDouble()
        val tempC = when {
            h <= 50.0 -> tSurface - (h / 50.0) * 0.5
            h <= 4000.0 -> tDeep + (tSurface - 0.5 - tDeep) * exp(-(h - 50.0) / 420.0)
            else -> tDeep + ((h - 4000.0) / 1000.0) * 0.13 // adiabatic compression ~0.13°C/km
        }

        val s = zone.salinity.toDouble()
        // Mackenzie (1981) speed of sound in seawater (m/s)
        val soundSpeed = 1448.96 +
            4.591 * tempC -
            5.304e-2 * tempC.pow(2) +
            2.374e-4 * tempC.pow(3) +
            1.340 * (s - 35.0) +
            1.630e-2 * h +
            1.675e-7 * h.pow(2) -
            1.025e-2 * tempC * (s - 35.0) -
            7.139e-13 * tempC * h.pow(3)

        // Open-ocean clear water attenuation (Kd ≈ 0.035 m^-1)
        val sunlightPct = if (h > 1000.0) 0.0 else (100.0 * exp(-0.035 * h)).coerceIn(0.0, 100.0)

        val pelagicZone = when {
            h < 200.0 -> "Epipelagică (Zona Fotică)"
            h < 1000.0 -> "Mezopelagică (Zona Crepusculară)"
            h < 4000.0 -> "Batipelagică (Zona Afotică)"
            h < 6000.0 -> "Abisopelagică (Abisală)"
            else -> "Hadalopelagică (Fose Oceanice)"
        }

        return DepthTelemetry(
            depthMeters = h,
            pressureAtm = pressureAtm,
            pressureMpa = pressureMpa,
            temperatureC = tempC,
            salinityPsu = s,
            soundSpeedMs = soundSpeed,
            sunlightPercent = sunlightPct,
            pelagicZone = pelagicZone
        )
    }
}
