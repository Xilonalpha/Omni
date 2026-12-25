package com.chemscanner.omniscient.marrow.repository

import javax.inject.Inject
import javax.inject.Singleton

/**
 * REAL IMU KINETIC & TREMOR LAB REPOSITORY v4.0.
 * Grounded exclusively in physical Android Accelerometer & Gyroscope measurements.
 */
@Singleton
class NeuroPhysRepository @Inject constructor() {

    data class NeuroScenario(
        val id: String,
        val title: String,
        val description: String,
        val physicsConcept: String,
        val difficulty: Int // 1-5
    )

    fun getScenarios(): List<NeuroScenario> {
        return listOf(
            NeuroScenario(
                id = "stability_balance",
                title = "Nivelă 2D (Înclinare)",
                description = "Menține bila în centrul țintei folosind senzorul gravitațional real al telefonului (Pitch/Roll).",
                physicsConcept = "Vector Gravitațional g & Echilibru Static",
                difficulty = 1
            ),
            NeuroScenario(
                id = "tremor_analyzer",
                title = "Analizor Micro-Tremor",
                description = "Măsoară în timp real accelerația liniară RMS (m/s²) și viteza unghiulară a giroscopului (rad/s).",
                physicsConcept = "Filtru Trece-Sus & Cinematics IMU",
                difficulty = 2
            ),
            NeuroScenario(
                id = "steadiness_hold",
                title = "Test Stabilitate Fină",
                description = "Ține dispozitivul nemișcat sub pragul de 0.25 m/s² RMS pentru a atinge 100% stabilitate.",
                physicsConcept = "Amortizare Kinetică & Precizie Motorie",
                difficulty = 3
            )
        )
    }
}
