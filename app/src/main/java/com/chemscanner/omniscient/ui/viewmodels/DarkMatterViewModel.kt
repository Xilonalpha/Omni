package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import com.google.gson.JsonParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Verified galaxy cluster / gravitational lens target (NASA/IPAC NED + Planck 2018 ΛCDM).
 */
data class GravitationalAnomaly(
    val id: String,
    val starSystem: String,
    val nedQuery: String,
    val ra: Double,
    val dec: Double,
    val redshiftLens: Double,
    val massSolar14: Double, // Mass in units of 10^14 M_sun
    val magnitude: Float,    // Einstein radius in arcseconds (normalized visual weight)
    val einsteinRadiusArcsec: Double,
    val isLiveNedVerified: Boolean = false
)

data class DarkMatterUiState(
    val anomalies: List<GravitationalAnomaly> = emptyList(),
    val selectedCluster: GravitationalAnomaly? = null,
    val sourceRedshift: Double = 2.0,
    // Planck 2018 TT,TE,EE+lowE+lensing published cosmological parameters
    val omegaLambda: Double = 0.685,
    val omegaDarkMatter: Double = 0.265,
    val omegaBaryon: Double = 0.049,
    val hubbleConstant: Double = 67.4, // km/s/Mpc
    val isScanning: Boolean = false,
    val isAnalyzingAi: Boolean = false,
    val dataSourceLabel: String = "Planck 2018 ΛCDM + Catalog Lentile Gravitaționale",
    val detectionLog: String = "Selectează un roi de galaxii și apasă INTEROGARE NED pentru a verifica coordonatele live NASA/IPAC și raza inelului Einstein."
)

/**
 * DARK MATTER & GRAVITATIONAL LENSING LAB.
 * Uses published Planck 2018 ΛCDM cosmological parameters, live NASA/IPAC NED object lookup,
 * and relativistic Einstein ring radius physics: theta_E = sqrt((4GM/c^2) * D_LS / (D_L * D_S)).
 */
@HiltViewModel
class DarkMatterViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val geminiService: GeminiService,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(DarkMatterUiState())
    val uiState: StateFlow<DarkMatterUiState> = _uiState.asStateFlow()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private var scanJob: Job? = null

    private data class KnownClusterSeed(
        val id: String,
        val name: String,
        val nedQuery: String,
        val ra: Double,
        val dec: Double,
        val zLens: Double,
        val mass14Solar: Double
    )

    // Real published gravitational lensing galaxy clusters (HST/JWST/Chandra/NED)
    private val clusterSeeds = listOf(
        KnownClusterSeed("ABELL-1689", "Abell 1689", "ABELL 1689", 197.8729, -1.3411, 0.1832, 13.0),
        KnownClusterSeed("BULLET", "Bullet Cluster (1E 0657-56)", "1E 0657-558", 104.6296, -55.9469, 0.2960, 15.0),
        KnownClusterSeed("ABELL-2218", "Abell 2218", "ABELL 2218", 248.9542, 66.2125, 0.1756, 6.5),
        KnownClusterSeed("EL-GORDO", "El Gordo (ACT-CL J0102)", "ACT-CL J0102-4915", 15.7346, -49.2658, 0.8700, 21.0),
        KnownClusterSeed("SMACS-0723", "SMACS 0723 (JWST Deep Field)", "SMACS J0723.3-7327", 110.8375, -73.4547, 0.3900, 8.4)
    )

    init {
        rebuildCatalogWithSourceZ(_uiState.value.sourceRedshift, liveOverrides = emptyMap())
    }

    private fun rebuildCatalogWithSourceZ(
        zSource: Double,
        liveOverrides: Map<String, Triple<Double, Double, Double?>>
    ) {
        val currentSelectedId = _uiState.value.selectedCluster?.id
        val items = clusterSeeds.map { seed ->
            val live = liveOverrides[seed.id]
            val ra = live?.first ?: seed.ra
            val dec = live?.second ?: seed.dec
            val zLens = live?.third?.takeIf { it > 0.001 } ?: seed.zLens
            val effectiveZSource = zSource.coerceAtLeast(zLens + 0.15)
            val thetaArcsec = computeEinsteinRadiusArcsec(
                massSolar14 = seed.mass14Solar,
                zLens = zLens,
                zSource = effectiveZSource
            )
            GravitationalAnomaly(
                id = seed.id,
                starSystem = seed.name,
                nedQuery = seed.nedQuery,
                ra = ra,
                dec = dec,
                redshiftLens = zLens,
                massSolar14 = seed.mass14Solar,
                magnitude = (thetaArcsec / 35.0).toFloat().coerceIn(0.35f, 1.8f),
                einsteinRadiusArcsec = thetaArcsec,
                isLiveNedVerified = live != null
            )
        }
        val selected = items.find { it.id == currentSelectedId } ?: items.firstOrNull()
        _uiState.update {
            it.copy(
                anomalies = items,
                selectedCluster = selected,
                sourceRedshift = zSource
            )
        }
    }

    fun selectCluster(cluster: GravitationalAnomaly) {
        val minZ = (cluster.redshiftLens + 0.15).coerceAtLeast(1.0)
        val adjustedZ = _uiState.value.sourceRedshift.coerceAtLeast(minZ)
        _uiState.update {
            it.copy(
                selectedCluster = cluster,
                sourceRedshift = adjustedZ
            )
        }
        if (adjustedZ != _uiState.value.sourceRedshift) {
            updateSourceRedshift(adjustedZ)
        }
    }

    fun updateSourceRedshift(newZSource: Double) {
        val clamped = newZSource.coerceIn(0.4, 6.0)
        val existingLive = _uiState.value.anomalies
            .filter { it.isLiveNedVerified }
            .associate { it.id to Triple(it.ra, it.dec, it.redshiftLens as Double?) }
        rebuildCatalogWithSourceZ(clamped, existingLive)
    }

    /**
     * Queries live NASA/IPAC Extragalactic Database (NED) for real coordinates & redshifts
     * of the lensing clusters, then computes real Einstein ring angles under Planck 2018 ΛCDM.
     */
    fun initiateResonance() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    detectionLog = "Interogare live NASA/IPAC NED (Caltech) pentru roiurile de lentile gravitaționale..."
                )
            }

            val liveMap = mutableMapOf<String, Triple<Double, Double, Double?>>()
            var successCount = 0

            withContext(Dispatchers.IO) {
                for (seed in clusterSeeds) {
                    val result = queryNasaNed(seed.nedQuery)
                    if (result != null) {
                        liveMap[seed.id] = result
                        successCount++
                    }
                }
            }

            rebuildCatalogWithSourceZ(_uiState.value.sourceRedshift, liveMap)
            val active = _uiState.value.selectedCluster

            val sourceLabel = if (successCount > 0) {
                "LIVE NASA/IPAC NED ($successCount/${clusterSeeds.size} verificate) • Planck 2018 ΛCDM"
            } else {
                "Offline — Coordonate de catalog HST/NED • Planck 2018 ΛCDM"
            }

            val summary = if (active != null) {
                buildString {
                    appendLine("Țintă activă: ${active.starSystem}")
                    appendLine("Coordonate J2000: RA ${"%.4f".format(active.ra)}°, DEC ${"%.4f".format(active.dec)}°")
                    appendLine("Redshift lentilă z_L = ${"%.4f".format(active.redshiftLens)} | Sursă z_S = ${"%.2f".format(_uiState.value.sourceRedshift)}")
                    appendLine("Masă totală (materie întunecată + barionică): ~${"%.1f".format(active.massSolar14)} × 10¹⁴ M☉")
                    appendLine("Rază inel Einstein calculată θ_E = ${"%.2f".format(active.einsteinRadiusArcsec)} arcsec")
                    if (successCount == 0) {
                        appendLine("Notă: Serverul NASA/IPAC NED nu a răspuns; s-au folosit valorile astronomice publicate.")
                    }
                }.trim()
            } else {
                "Nicio țintă selectată."
            }

            _uiState.update {
                it.copy(
                    isScanning = false,
                    dataSourceLabel = sourceLabel,
                    detectionLog = summary
                )
            }

            globalKnowledge.logEvent(
                "DARK_MATTER",
                "NED Lensing sync ($successCount/${clusterSeeds.size} live) | θ_E=${active?.einsteinRadiusArcsec?.let { "%.1f".format(it) } ?: "N/A"}\"",
                3
            )
        }
    }

    fun requestAiLensAnalysis() {
        val target = _uiState.value.selectedCluster ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingAi = true) }
            val state = _uiState.value
            val prompt = """
                [ANALIZĂ ASTROFIZICĂ - LENTILĂ GRAVITAȚIONALĂ]
                Roi de galaxii: ${target.starSystem}
                Coordonate J2000: RA ${"%.4f".format(target.ra)}°, DEC ${"%.4f".format(target.dec)}° (${if (target.isLiveNedVerified) "Verificat live NASA/IPAC NED" else "Catalog NED"})
                Redshift lentilă z_L = ${"%.4f".format(target.redshiftLens)}, Redshift sursă z_S = ${"%.2f".format(state.sourceRedshift)}
                Masă estimată: ${"%.1f".format(target.massSolar14)} × 10¹⁴ M☉
                Rază Einstein calculată (Planck 2018 ΛCDM, H₀=67.4, Ω_m=0.315, Ω_Λ=0.685): ${"%.2f".format(target.einsteinRadiusArcsec)} arcsec

                Explică riguros științific, în limba română (fără pseudoștiință), cum demonstrează acest roi de galaxii prezența haloului de materie întunecată prin lentila gravitațională tare și slabă, și ce semnifică raza Einstein calculată.
            """.trimIndent()

            try {
                val analysis = geminiService.generateContent(prompt, "ANA - ASTROFIZICIAN")
                val isError = analysis.startsWith("Eroare", ignoreCase = true) ||
                    analysis.startsWith("Error", ignoreCase = true) ||
                    analysis.contains("API Key", ignoreCase = true)
                _uiState.update {
                    it.copy(
                        isAnalyzingAi = false,
                        detectionLog = analysis
                    )
                }
                if (!isError) {
                    notary.notarizeDiscovery(
                        "DARK_MATTER_LENS",
                        "Cluster:${target.starSystem}|zL:${target.redshiftLens}|thetaE:${"%.2f".format(target.einsteinRadiusArcsec)}arcsec"
                    )
                    ttsService.speak("Analiză astrofizică finalizată pentru ${target.starSystem}.")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzingAi = false,
                        detectionLog = "Eroare analiză AI: ${e.message ?: "necunoscută"}"
                    )
                }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        _uiState.update { it.copy(isScanning = false) }
        ttsService.stop()
    }

    override fun onCleared() {
        super.onCleared()
        scanJob?.cancel()
        ttsService.stop()
    }

    /**
     * Queries public NASA/IPAC Extragalactic Database (NED) ObjectLookup JSON endpoint.
     * Returns Triple(RA_deg, DEC_deg, Redshift?) on success or null on failure.
     */
    private fun queryNasaNed(objectName: String): Triple<Double, Double, Double?>? {
        return try {
            val encoded = URLEncoder.encode(objectName, "UTF-8")
            val url = "https://ned.ipac.caltech.edu/srs/ObjectLookup?name=$encoded&of=json"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "OmniSovereignLab-Android/1.0")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val root = JsonParser.parseString(body).asJsonObject
                val resultCode = root.get("ResultCode")?.asInt ?: return null
                if (resultCode != 3) return null // 3 = exact NED object match

                val preferred = root.getAsJsonObject("Preferred") ?: return null
                val pos = preferred.getAsJsonObject("Position") ?: return null
                val ra = pos.get("RA")?.asDouble ?: return null
                val dec = pos.get("Dec")?.asDouble ?: return null
                val redshift = preferred.getAsJsonObject("Redshift")
                    ?.get("Value")
                    ?.takeIf { !it.isJsonNull }
                    ?.asDouble
                Triple(ra, dec, redshift)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Flat ΛCDM (Planck 2018: H0=67.4 km/s/Mpc, Omega_m=0.315, Omega_Lambda=0.685)
     * Computes Einstein ring radius theta_E in arcseconds for a point/SIS-equivalent enclosed mass.
     */
    private fun computeEinsteinRadiusArcsec(
        massSolar14: Double,
        zLens: Double,
        zSource: Double
    ): Double {
        if (zSource <= zLens || zLens <= 0.0) return 0.0
        val h0 = 67.4 // km/s/Mpc
        val cKmS = 299792.458
        val dH_Mpc = cKmS / h0 // Hubble distance ~4447.96 Mpc

        val chiL = dH_Mpc * comovingIntegral(zLens)
        val chiS = dH_Mpc * comovingIntegral(zSource)
        if (chiL <= 0.0 || chiS <= chiL) return 0.0

        val dL_Mpc = chiL / (1.0 + zLens)
        val dS_Mpc = chiS / (1.0 + zSource)
        val dLS_Mpc = (chiS - chiL) / (1.0 + zSource)

        val mpcToMeters = 3.085677581e22
        val dL = dL_Mpc * mpcToMeters
        val dS = dS_Mpc * mpcToMeters
        val dLS = dLS_Mpc * mpcToMeters

        val g = 6.67430e-11
        val c = 299792458.0
        val mSolar = 1.98847e30
        val massKg = massSolar14 * 1e14 * mSolar

        val thetaRad = sqrt((4.0 * g * massKg / c.pow(2)) * (dLS / (dL * dS)))
        return thetaRad * (180.0 / Math.PI) * 3600.0
    }

    private fun comovingIntegral(zMax: Double, steps: Int = 80): Double {
        val omegaM = 0.315
        val omegaL = 0.685
        val dz = zMax / steps
        var sum = 0.0
        for (i in 0 until steps) {
            val zMid = (i + 0.5) * dz
            val ez = sqrt(omegaM * (1.0 + zMid).pow(3) + omegaL)
            sum += dz / ez
        }
        return sum
    }
}
