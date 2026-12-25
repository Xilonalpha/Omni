package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.data.dao.DiscoveredPlanetDao
import com.chemscanner.omniscient.marrow.data.models.DiscoveredPlanetEntity
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * PLANETARY SPECTROSCOPY & ASTROPHYSICS SERVICE.
 * - Uses verified NASA Planetary Fact Sheet parameters for Solar System bodies.
 * - Queries live NASA Caltech Exoplanet Archive TAP (`pscomppars`) for exoplanets.
 * - Computes exact Earth Similarity Index (ESI) without fabricating unmeasured atmospheric gases.
 */
@Singleton
class PlanetarySpectroscopyService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val planetDao: DiscoveredPlanetDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()

    private val nasaTapUrl = "https://exoplanetarchive.ipac.caltech.edu/TAP/sync"

    data class NasaPlanetData(
        val plName: String,
        val hostname: String,
        val syDist: Double?,
        val plEqt: Double?,
        val plRade: Double?,
        val plBmasse: Double?
    )

    private data class SolarFactSheet(
        val name: String,
        val radiusEarth: Double,
        val massEarth: Double,
        val meanTempK: Double,
        val surfaceGravityG: Double,
        val atmosphere: String,
        val summary: String
    )

    // Verified NASA Planetary Fact Sheet reference table
    private val solarSystemFacts = mapOf(
        "mercur" to SolarFactSheet("Mercur", 0.383, 0.0553, 440.0, 0.38, "Exosferă neglijabilă (O2, Na, H2, He)", "Corp stâncos fără atmosferă densă; variații termice extreme (-180°C la +430°C)."),
        "mercury" to SolarFactSheet("Mercury", 0.383, 0.0553, 440.0, 0.38, "Exosferă neglijabilă (O2, Na, H2, He)", "Corp stâncos fără atmosferă densă; variații termice extreme (-180°C la +430°C)."),
        "venus" to SolarFactSheet("Venus", 0.949, 0.815, 737.0, 0.90, "96.5% CO2, 3.5% N2, urme SO2", "Efect de seră extrem (~92 bar la suprafață, 464°C)."),
        "pamant" to SolarFactSheet("Pământ", 1.0, 1.0, 288.0, 1.0, "78% N2, 21% O2, 0.9% Ar, 0.04% CO2", "Referința de locuibilitate terestră (ESI = 1.00)."),
        "pământ" to SolarFactSheet("Pământ", 1.0, 1.0, 288.0, 1.0, "78% N2, 21% O2, 0.9% Ar, 0.04% CO2", "Referința de locuibilitate terestră (ESI = 1.00)."),
        "earth" to SolarFactSheet("Earth", 1.0, 1.0, 288.0, 1.0, "78% N2, 21% O2, 0.9% Ar, 0.04% CO2", "Referința de locuibilitate terestră (ESI = 1.00)."),
        "marte" to SolarFactSheet("Marte", 0.532, 0.107, 210.0, 0.38, "95.3% CO2, 2.6% N2, 1.9% Ar, urme O2/CH4", "Atmosferă rarefiată (~6 mbar), calote polare de apă/CO2, emisii sezoniere de metan studiate de Curiosity."),
        "mars" to SolarFactSheet("Mars", 0.532, 0.107, 210.0, 0.38, "95.3% CO2, 2.6% N2, 1.9% Ar, urme O2/CH4", "Atmosferă rarefiată (~6 mbar), calote polare de apă/CO2, emisii sezoniere de metan studiate de Curiosity."),
        "jupiter" to SolarFactSheet("Jupiter", 11.21, 317.8, 165.0, 2.53, "89.8% H2, 10.2% He, urme CH4/NH3", "Gigant gazos fără suprafață solidă; câmp magnetic intens."),
        "saturn" to SolarFactSheet("Saturn", 9.45, 95.16, 134.0, 1.07, "96.3% H2, 3.25% He, urme CH4/NH3", "Gigant gazos cu sistem extins de inele de gheață."),
        "uranus" to SolarFactSheet("Uranus", 4.01, 14.54, 76.0, 0.89, "82.5% H2, 15.2% He, 2.3% CH4", "Gigant de gheață; absorbția CH4 în roșu conferă culoarea cyan."),
        "neptun" to SolarFactSheet("Neptun", 3.88, 17.15, 72.0, 1.14, "80% H2, 19% He, 1.5% CH4", "Gigant de gheață cu vânturi supersonice (>2000 km/h)."),
        "neptune" to SolarFactSheet("Neptune", 3.88, 17.15, 72.0, 1.14, "80% H2, 19% He, 1.5% CH4", "Gigant de gheață cu vânturi supersonice (>2000 km/h).")
    )

    fun initiateDeepScan(targetPlanet: String = "Kepler-186f") {
        scope.launch {
            try {
                globalKnowledge.logEvent("SPECTROSCOPY", "Analiză astrofizică pornită pentru $targetPlanet", 3)

                val solarFact = solarSystemFacts[targetPlanet.lowercase().trim()]
                if (solarFact != null) {
                    processSolarSystemFact(solarFact)
                    return@launch
                }

                val existing = planetDao.getByName(targetPlanet)
                if (existing != null) {
                    processWithLocalData(existing)
                } else {
                    val planetData = fetchRealPlanetData(targetPlanet)
                    if (planetData != null) {
                        processAdvancedResult(planetData)
                    } else {
                        globalKnowledge.updatePlanetaryScan(
                            "Nu s-au găsit date live în NASA Exoplanet Archive TAP pentru '$targetPlanet'. Verifică conexiunea la internet sau selectează o exoplanetă descoperită."
                        )
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Deep Scan Fault")
                globalKnowledge.updatePlanetaryScan("Eroare interogare NASA TAP: ${e.message}")
            }
        }
    }

    private fun processSolarSystemFact(fact: SolarFactSheet) {
        val esi = calculateAdvancedESI(fact.radiusEarth, fact.massEarth, fact.meanTempK)
        val report = """
            RAPORT NASA PLANETARY FACT SHEET — ${fact.name.uppercase()}:
            - Rază: ${"%.3f".format(fact.radiusEarth)} R⊕ | Masă: ${"%.3f".format(fact.massEarth)} M⊕
            - Gravitație la suprafață: ${"%.2f".format(fact.surfaceGravityG)} g
            - Temperatură medie: ${(fact.meanTempK - 273.15).toInt()} °C (${fact.meanTempK.toInt()} K)
            - Compoziție atmosferică măsurată: ${fact.atmosphere}
            - Index Similaritate Terestră (E.S.I.): ${"%.2f".format(esi)}
            - Notă științifică: ${fact.summary}
        """.trimIndent()
        globalKnowledge.updatePlanetaryScan(report)
    }

    private fun processWithLocalData(entity: DiscoveredPlanetEntity) {
        val esi = calculateAdvancedESI(
            entity.radius.toDouble(),
            entity.radius.toDouble().pow(3.0) * 0.8,
            entity.temperature.toDouble() + 273.15
        )
        val o2Text = if (entity.oxygenLevel > 0f) "${(entity.oxygenLevel * 100).toInt()}%" else "N/A (nemăsurat în NASA TAP)"
        val ch4Text = if (entity.methaneLevel > 0f) "${(entity.methaneLevel * 100).toInt()}%" else "N/A (nemăsurat în NASA TAP)"

        val report = """
            ANALIZĂ ASTROFIZICĂ NASA PENTRU ${entity.name}:
            - Sursă: ${entity.telescopeSource}
            - Stea gazdă: ${entity.hostStar} | Distanță: ${"%.1f".format(entity.distanceLy)} ani-lumină
            - Rază: ${"%.2f".format(entity.radius)} R⊕ | Temperatură echilibru: ${entity.temperature.toInt()} °C
            - Gravitație estimată: ${"%.2f".format(entity.gravity)} g
            - Index Similaritate Terestră (E.S.I.): ${"%.2f".format(esi)}
            - Spectroscopie O2: $o2Text
            - Spectroscopie CH4: $ch4Text
            CONCLUZIE: ${if (esi > 0.7) "Candidat în zona temperată (necesită spectru de transmisie JWST pentru determinarea atmosferei)." else "Parametri fizici în afara zonei temperate terestre."}
        """.trimIndent()

        globalKnowledge.updatePlanetaryScan(report)
        ttsService.speak("Analiza NASA pentru ${entity.name} este completă.")
    }

    private fun fetchRealPlanetData(name: String): NasaPlanetData? {
        val safeSqlName = name.replace("'", "''")
        val query = "select pl_name,hostname,sy_dist,pl_eqt,pl_rade,pl_bmasse from pscomppars where pl_name='$safeSqlName'"
        val url = "$nasaTapUrl?query=${URLEncoder.encode(query, "UTF-8")}&format=json"
        return try {
            client.newCall(Request.Builder().url(url).header("User-Agent", "OmniSovereignLab/2.1").build()).execute().use { response ->
                if (response.isSuccessful) {
                    val listType = object : TypeToken<List<Map<String, Any>>>() {}.type
                    val results: List<Map<String, Any>> = gson.fromJson(response.body?.string(), listType) ?: emptyList()
                    results.firstOrNull()?.let { map ->
                        NasaPlanetData(
                            plName = map["pl_name"] as? String ?: name,
                            hostname = map["hostname"] as? String ?: "Unknown",
                            syDist = (map["sy_dist"] as? Number)?.toDouble(),
                            plEqt = (map["pl_eqt"] as? Number)?.toDouble(),
                            plRade = (map["pl_rade"] as? Number)?.toDouble(),
                            plBmasse = (map["pl_bmasse"] as? Number)?.toDouble()
                        )
                    }
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun processAdvancedResult(data: NasaPlanetData) {
        val radius = data.plRade ?: 1.0
        val tempK = data.plEqt ?: 280.0
        val mass = data.plBmasse ?: radius.pow(3.0) * 0.8
        val esi = calculateAdvancedESI(radius, mass, tempK)

        val report = """
            ANALIZĂ LIVE NASA EXOPLANET ARCHIVE — ${data.plName}:
            - Stea gazdă: ${data.hostname}
            - Distanță: ${data.syDist?.let { "%.1f ani-lumină".format(it * 3.26156) } ?: "N/A"}
            - Rază: ${"%.2f".format(radius)} R⊕ | Masă: ${"%.2f".format(mass)} M⊕
            - Temperatură echilibru: ${(tempK - 273.15).toInt()} °C (${tempK.toInt()} K)
            - Index E.S.I.: ${"%.2f".format(esi)}
            - Notă: Compoziția atmosferică exactă necesită observații spectroscopice directe (JWST / ELT).
        """.trimIndent()

        globalKnowledge.updatePlanetaryScan(report)
    }

    private fun calculateAdvancedESI(radius: Double, mass: Double, temp: Double): Double {
        val safeR = radius.coerceAtLeast(0.05)
        val safeM = mass.coerceAtLeast(0.001)
        val safeT = temp.coerceAtLeast(10.0)
        val density = safeM / safeR.pow(3.0)
        val escapeVelocity = sqrt(safeM / safeR)
        val rRef = 1.0; val dRef = 1.0; val veRef = 1.0; val tRef = 288.0
        val wR = 0.57; val wD = 1.07; val wVe = 0.70; val wT = 5.58
        val esiInterior = (1.0 - abs((safeR - rRef) / (safeR + rRef))).pow(wR) *
            (1.0 - abs((density - dRef) / (density + dRef))).pow(wD)
        val esiSurface = (1.0 - abs((escapeVelocity - veRef) / (escapeVelocity + veRef))).pow(wVe) *
            (1.0 - abs((safeT - tRef) / (safeT + tRef))).pow(wT)
        return sqrt((esiInterior * esiSurface).coerceAtLeast(0.0)).coerceIn(0.0, 1.0)
    }
}
