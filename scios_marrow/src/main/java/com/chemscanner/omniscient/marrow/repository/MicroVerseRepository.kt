package com.chemscanner.omniscient.marrow.repository

import javax.inject.Inject
import javax.inject.Singleton

/**
 * MICROVERSE REPOSITORY v3.0 — Real Cellular Biology & Organelle Atlas.
 */
@Singleton
class MicroVerseRepository @Inject constructor() {

    data class OrganelleSpec(
        val name: String,
        val function: String,
        val typicalSize: String,
        val normX: Float,   // 0..1 relative inside cell canvas
        val normY: Float,   // 0..1 relative inside cell canvas
        val normRadius: Float
    )

    data class CellStructure(
        val id: String,
        val name: String,
        val type: CellType,
        val description: String,
        val organelles: List<String>,
        val diameterLabel: String = "20 µm",
        val organelleSpecs: List<OrganelleSpec> = emptyList()
    )

    enum class CellType {
        EUKARYOTIC, PROKARYOTIC, VIRUS
    }

    data class MicroscopyChallenge(
        val id: String,
        val title: String,
        val objective: String,
        val zoomLevelRequired: Float
    )

    fun getCellStructures(): List<CellStructure> {
        return listOf(
            CellStructure(
                id = "animal_cell",
                name = "Celulă Animală (Eucariotă)",
                type = CellType.EUKARYOTIC,
                description = "Celulă eucariotă tipică delimitată de membrană fosfolipidică (10–30 µm), cu nucleu real și mitocondrii.",
                organelles = listOf("Nucleu", "Mitocondrie", "Reticul Endoplasmic", "Aparat Golgi", "Ribozomi", "Lizozomi"),
                diameterLabel = "20 µm (20.000 nm)",
                organelleSpecs = listOf(
                    OrganelleSpec("Nucleu", "Stochează ADN-ul genomic și coordonează transcripția genică.", "5–10 µm", 0.50f, 0.46f, 0.16f),
                    OrganelleSpec("Mitocondrie", "Sintetizează ATP prin fosforilare oxidativă (ciclul Krebs).", "0.5–3 µm", 0.72f, 0.35f, 0.08f),
                    OrganelleSpec("Reticul Endoplasmic", "Sinteza și plierea proteinelor (RER) și a lipidelor (REN).", "1–4 µm", 0.32f, 0.58f, 0.09f),
                    OrganelleSpec("Aparat Golgi", "Modifică, sortează și împachetează proteinele în vezicule.", "1–3 µm", 0.68f, 0.64f, 0.08f),
                    OrganelleSpec("Ribozomi", "Complexe ribonucleoproteice responsabile de translația ARNm.", "20–30 nm", 0.36f, 0.32f, 0.05f),
                    OrganelleSpec("Lizozomi", "Degradează macromolecule și organite uzate prin enzime hidrolitice (pH ~4.8).", "0.1–1.2 µm", 0.52f, 0.73f, 0.06f)
                )
            ),
            CellStructure(
                id = "plant_cell",
                name = "Celulă Vegetală",
                type = CellType.EUKARYOTIC,
                description = "Eucariotă fotosintetică (20–100 µm) cu perete celular rigid din celuloză, cloroplaste și vacuolă centrală.",
                organelles = listOf("Perete Celular", "Vacuolă Centrală", "Cloroplast", "Nucleu", "Mitocondrie"),
                diameterLabel = "50 µm (50.000 nm)",
                organelleSpecs = listOf(
                    OrganelleSpec("Vacuolă Centrală", "Menține presiunea de turgescență și stochează apă/ioni.", "15–40 µm", 0.48f, 0.52f, 0.19f),
                    OrganelleSpec("Cloroplast", "Efectuează fotosinteza (clorofilă a/b, ciclul Calvin).", "3–10 µm", 0.74f, 0.34f, 0.09f),
                    OrganelleSpec("Nucleu", "Poziționat periferic de vacuolă; conține genomul nuclear.", "5–10 µm", 0.28f, 0.34f, 0.11f),
                    OrganelleSpec("Mitocondrie", "Respirație celulară aerobă pentru producția de ATP.", "1–3 µm", 0.72f, 0.70f, 0.07f),
                    OrganelleSpec("Perete Celular", "Rețea rigidă de celuloză și pectine care conferă suport mecanic.", "0.1–2 µm grosime", 0.22f, 0.72f, 0.07f)
                )
            ),
            CellStructure(
                id = "bacteria_e_coli",
                name = "Bacterie E. coli (Procariotă)",
                type = CellType.PROKARYOTIC,
                description = "Bacil Gram-negativ anaerob facultativ (1–2 µm) fără nucleu delimitat de membrană, cu ADN circular în nucleoid.",
                organelles = listOf("Nucleoid", "Plasmide", "Ribozomi 70S", "Perete Peptidoglican", "Flagel"),
                diameterLabel = "2.0 µm × 0.5 µm",
                organelleSpecs = listOf(
                    OrganelleSpec("Nucleoid", "Regiune citoplasmatică cu cromozomul bacterian circular (~4.6 Mbp).", "0.8 µm", 0.48f, 0.50f, 0.14f),
                    OrganelleSpec("Plasmide", "Molecule mici de ADN extracromozomial circular (transfer orizontal).", "50–200 nm", 0.68f, 0.42f, 0.06f),
                    OrganelleSpec("Ribozomi 70S", "Subunități 50S + 30S — țintă moleculară pentru numeroase antibiotice.", "20 nm", 0.34f, 0.42f, 0.06f),
                    OrganelleSpec("Flagel", "Motor rotativ proteic (flagelină) acționat de gradientul de protoni.", "5–10 µm lungime", 0.78f, 0.64f, 0.08f)
                )
            ),
            CellStructure(
                id = "rna_virion",
                name = "Virion ARN Încapsulat",
                type = CellType.VIRUS,
                description = "Particulă acelulară nanometrică (80–120 nm) formată din genom ARN, capsidă proteică și anvelopă lipidică.",
                organelles = listOf("Genom ARN", "Capsidă Proteică", "Anvelopă Lipidică", "Glicoproteine Spike"),
                diameterLabel = "100 nm (0.1 µm)",
                organelleSpecs = listOf(
                    OrganelleSpec("Genom ARN", "Catena de ARN viral care codifică polimeraza și proteinele structurale.", "30–50 nm", 0.50f, 0.50f, 0.13f),
                    OrganelleSpec("Capsidă Proteică", "Carcasă simetrică din capsomere care protejează materialul genetic.", "60–80 nm", 0.33f, 0.50f, 0.08f),
                    OrganelleSpec("Glicoproteine Spike", "Domenii de legare la receptorii celulei gazdă (ex. ACE2).", "15–20 nm", 0.75f, 0.33f, 0.08f),
                    OrganelleSpec("Anvelopă Lipidică", "Bistrat fosfolipidic derivat din membrana celulei gazdă.", "5–7 nm", 0.68f, 0.68f, 0.07f)
                )
            )
        )
    }

    fun getChallenges(): List<MicroscopyChallenge> {
        return listOf(
            MicroscopyChallenge(
                "find_mitochondria",
                "Identificare Mitocondrie",
                "Selectează o celulă eucariotă și inspectează mitocondria la mărire ≥ 1000×.",
                1000f
            ),
            MicroscopyChallenge(
                "virus_detection",
                "Microscopie Electronică (TEM)",
                "Comută la Virion ARN și inspectează glicoproteinele de suprafață la mărire ≥ 5000×.",
                5000f
            )
        )
    }
}
