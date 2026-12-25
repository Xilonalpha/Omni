package com.chemscanner.omniscient.marrow.services

import javax.inject.Inject
import javax.inject.Singleton

/**
 * THE SOVEREIGN KNOWLEDGE BASE (SKB) v3.0 - FREE OFFLINE SCIENTIFIC ENGINE.
 * AUTHORITY: ARCHITECT XILON.
 * MISSION: Provide instant, zero-cost scientific answers offline when network is unavailable.
 */
@Singleton
open class SovereignKnowledgeBase @Inject constructor() {

    private val knowledgeMap = mapOf(
        setOf("CO2", "H2") to "REACȚIE SABATIER: CO₂ + 4H₂ → CH₄ + 2H₂O (exotermă, ~300–400°C, catalizator Ni/Ru). Transformă atmosfera marțiană în metan (combustibil) și apă.",
        setOf("DEUTERIU", "TRITIU") to "REACȚIE FUZIUNE NUCLEARĂ: ²H + ³H → ⁴He (3.5 MeV) + n (14.1 MeV). Eliberează 17.6 MeV per reacție în reactoare Tokamak/Stellarator.",
        setOf("NA", "CL") to "REACȚIE SINTEZĂ: 2Na + Cl₂ → 2NaCl (clorură de sodiu, sare de bucătărie). Legătură ionică puternică, punct de topire 801°C.",
        setOf("HCL", "NAOH") to "NEUTRALIZARE ACIDO-BAZICĂ: HCl + NaOH → NaCl + H₂O. Reacție exotermă rapidă (ΔH ≈ -57.3 kJ/mol).",
        setOf("H2", "O2") to "COMBUSTIE HIDROGEN: 2H₂ + O₂ → 2H₂O. Eliberează ~286 kJ/mol; folosită în propulsia rachetelor și pilele de combustie cu emisii zero.",
        setOf("C6H12O6", "O2") to "RESPIRAȚIE CELULARĂ / ARDERE GLUCOZĂ: C₆H₁₂O₆ + 6O₂ → 6CO₂ + 6H₂O + energie (~2870 kJ/mol, ~36–38 ATP biologic).",
        setOf("CERN", "LHC") to "Large Hadron Collider (CERN) operează la energii de coliziune de până la 13.6 TeV, studiind bosonul Higgs, plasma quark-gluon și fizica dincolo de Modelul Standard.",
        setOf("XILON", "ARHITECT") to "Sistemul OmniSovereign Lab rulează în regim 100% gratuit și independent, cu motor hibrid local + surse științifice deschise.",
        setOf("ANTIMATERIE", "MATERIE") to "Anihilare materie–antimaterie (E = mc²): conversie de 100% a masei în fotoni gamma de înaltă energie."
    )

    private val elementQuickRef = mapOf(
        "APA" to "Apă (H₂O) — Masă molară: 18.015 g/mol | Punct fierbere: 100°C | Polară, solvent universal.",
        "WATER" to "Water (H₂O) — Molar mass: 18.015 g/mol | Boiling point: 100°C | Polar universal solvent.",
        "H2O" to "Apă (H₂O) — Masă molară: 18.015 g/mol | Geometriă unghiulară (104.5°) | Legături de hidrogen.",
        "ASPIRINA" to "Aspirină / Acid acetilsalicilic (C₉H₈O₄) — Masă molară: 180.16 g/mol | Analgezic, antiinflamator și antiagregant plachetar.",
        "CAFEINA" to "Cafeină (C₈H₁₀N₄O₂) — Masă molară: 194.19 g/mol | Alcaloid metilxantinic stimulant al sistemului nervos central.",
        "ETANOL" to "Etanol (C₂H₅OH) — Masă molară: 46.07 g/mol | Punct fierbere: 78.37°C | Alcool primar miscibil cu apa.",
        "OXIGEN" to "Oxigen (O, Z=8) — Masă atomică: 15.999 u | Gaz diatomic (O₂) ~20.95% din atmosfera Terrei, esențial pentru respirație.",
        "CARBON" to "Carbon (C, Z=6) — Masă atomică: 12.011 u | Tetravalent, baza chimiei organice (diamant, grafit, grafen, fulerene).",
        "HIDROGEN" to "Hidrogen (H, Z=1) — Masă atomică: 1.008 u | Cel mai ușor și abundent element din Univers (~75% din masa barionică).",
        "AUR" to "Aur (Au, Z=79) — Masă atomică: 196.97 u | Metal nobil tranzițional, extrem de maleabil și rezistent la coroziune.",
        "FIER" to "Fier (Fe, Z=26) — Masă atomică: 55.845 u | Metal feromagnetic, constituent principal al nucleului Terrei și al hemoglobinei.",
        "GLUC" to "Glucoză (C₆H₁₂O₆) — Masă molară: 180.16 g/mol | Monozaharidă esențială, sursă primară de energie celulară."
    )

    /**
     * SINTETIZATOR HEURISTIC: Scanează textul și oferă un răspuns științific local instant (0 cost).
     */
    open fun synthesizeLogic(input: String): String? {
        val upperInput = input.uppercase()

        for ((keywords, response) in knowledgeMap) {
            if (keywords.all { upperInput.contains(it) }) {
                return response
            }
        }

        for ((key, info) in elementQuickRef) {
            if (upperInput.contains(key)) {
                return info
            }
        }

        return when {
            upperInput.contains("CINE TE-A CREAT") || upperInput.contains("CINE TE A CREAT") || upperInput.contains("CREATOR") || upperInput.contains("XILON") ->
                "Eu sunt ANA, asistentul vocal și conversațional creat de tine, Xilon, în cadrul aplicației OmniSovereign Lab. Sunt mereu aici să vorbim liber despre orice îți dorești!"
            upperInput.contains("CINE ESTI") || upperInput.contains("CINE EȘTI") || upperInput.contains("PREZINTA-TE") || upperInput.contains("PREZINTĂ-TE") ->
                "Bună! Sunt ANA, asistentul tău inteligent creat de Xilon în OmniSovereign Lab. Putem vorbi liber despre absolut orice subiect, prin voce sau text, fără să fie nevoie să atingi telefonul."
            upperInput.contains("SALUT") || upperInput.contains("BUNA") || upperInput.contains("BUNĂ") || upperInput.contains("PROTOCOL_INIT") ->
                "Salut, Xilon! Sunt ANA, asistentul creat de tine. Te ascult cu plăcere — despre ce vrei să vorbim astăzi?"
            upperInput.contains("VREME") || upperInput.contains("METEO") ->
                "Datele meteo și de calitate a aerului sunt obținute gratuit prin Open-Meteo (fără API key). Deschide secțiunea de telemetrie atmosferică pentru detalii live."
            upperInput.contains("PLANET") || upperInput.contains("UNIVERS") || upperInput.contains("BIG BANG") ->
                "Universul observabil are o vârstă estimată la ~13.8 miliarde de ani și un diametru de ~93 miliarde de ani-lumină. Poți explora exoplanete reale din NASA Exoplanet Archive (acces public gratuit)."
            else -> null
        }
    }

    open fun getKnowledge(reactant1: String, reactant2: String): String? {
        val searchSet = setOf(reactant1.uppercase(), reactant2.uppercase())
        return knowledgeMap[searchSet]
    }
}
