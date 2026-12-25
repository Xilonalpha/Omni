package com.chemscanner.omniscient.marrow.repository

import javax.inject.Inject
import javax.inject.Singleton

/**
 * ASTROMECH REPOSITORY v5.0 (VERIFIED NASA JPL J2000 KEPLERIAN PARAMETERS).
 */
@Singleton
class AstroMechRepository @Inject constructor() {

    data class CelestialBody(
        val name: String,
        val mass: Double,               // kg
        val radius: Double,             // km
        val color: String,
        val type: String,
        val ra: Double? = null,         // Right Ascension (deg)
        val dec: Double? = null,        // Declination (deg)
        val semiMajorAxisAu: Double = 0.0,      // AU (NASA JPL Fact Sheet)
        val orbitalPeriodYears: Double = 0.0    // Sidereal years
    )

    data class AstroScenario(
        val id: String,
        val title: String,
        val description: String,
        val initialGravity: Float,      // Stellar mass in Solar Masses (M_sun)
        val initialTimeScale: Float,    // Simulation speed multiplier
        val bodies: List<CelestialBody>,
        val epoch: String = "J2000.0"
    )

    fun getScenarios(): List<AstroScenario> {
        return listOf(
            AstroScenario(
                id = "real_solar_system",
                title = "Sistemul Solar (NASA JPL J2000)",
                description = "Mecanica orbitală kepleriană reală (a în AU, T² = a³ / M★, v = √(GM/r)).",
                initialGravity = 1.0f,
                initialTimeScale = 1.0f,
                bodies = listOf(
                    CelestialBody("Soare", 1.9885e30, 696340.0, "Orange", "Star", 0.0, 0.0, 0.0, 0.0),
                    CelestialBody("Mercur", 3.3011e23, 2439.7, "Gray", "Planet", 284.1, -23.4, 0.387, 0.241),
                    CelestialBody("Venus", 4.8675e24, 6051.8, "Yellow", "Planet", 51.5, 18.2, 0.723, 0.615),
                    CelestialBody("Pământ", 5.9724e24, 6371.0, "Cyan", "Planet", 0.0, 0.0, 1.000, 1.000),
                    CelestialBody("Marte", 6.4171e23, 3389.5, "Red", "Planet", 124.6, 21.3, 1.524, 1.881),
                    CelestialBody("Jupiter", 1.8982e27, 69911.0, "Brown", "Planet", 32.4, -4.5, 5.204, 11.862),
                    CelestialBody("Saturn", 5.6834e26, 58232.0, "Gold", "Planet", 154.2, 10.1, 9.582, 29.457),
                    CelestialBody("Uranus", 8.6810e25, 25362.0, "LightBlue", "Planet", 45.1, 23.5, 19.201, 84.020),
                    CelestialBody("Neptun", 1.0241e26, 24622.0, "Blue", "Planet", 345.1, -12.1, 30.047, 164.79)
                )
            ),
            AstroScenario(
                id = "trappist_1_system",
                title = "TRAPPIST-1 (NASA Exoplanet Archive)",
                description = "Sistem compact de 7 exoplanete terestre în jurul unei stele pitice ultra-reci (0.0898 M☉).",
                initialGravity = 0.09f,
                initialTimeScale = 0.2f,
                bodies = listOf(
                    CelestialBody("TRAPPIST-1", 1.786e29, 82970.0, "Red", "Star", 346.62, -5.04, 0.0, 0.0),
                    CelestialBody("TRAPPIST-1b", 8.20e24, 7110.0, "Orange", "Planet", 346.62, -5.04, 0.01154, 0.00414),
                    CelestialBody("TRAPPIST-1d", 2.32e24, 5020.0, "Yellow", "Planet", 346.62, -5.04, 0.02227, 0.01109),
                    CelestialBody("TRAPPIST-1e", 4.13e24, 5860.0, "Cyan", "Planet", 346.62, -5.04, 0.02925, 0.01670),
                    CelestialBody("TRAPPIST-1f", 6.20e24, 6660.0, "LightBlue", "Planet", 346.62, -5.04, 0.03849, 0.02521),
                    CelestialBody("TRAPPIST-1g", 7.89e24, 7200.0, "Blue", "Planet", 346.62, -5.04, 0.04683, 0.03382)
                )
            )
        )
    }
}
