package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.ChineseSatelliteData
import com.chemscanner.omniscient.marrow.repository.EuropeanSatelliteData
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.OrbitalObject
import com.chemscanner.omniscient.marrow.repository.RussianSatelliteData
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-National CelesTrak TLE Constellation Filter (BeiDou/CSS/Yaogan, GLONASS/Kosmos, Galileo/Sentinel).
 * Reports only real tracked orbital elements from CelesTrak TLEs — no hardcoded encryption/health percentages.
 */
@Singleton
class ChineseSatelliteService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val xilonProf: XilonProfManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var isMonitoring = false
    private var monitoringJob: Job? = null

    fun updateServiceStatus(active: Boolean) {
        if (active) {
            startMonitoring()
        } else {
            stopMonitoring()
        }
    }

    fun startMonitoring() {
        if (isMonitoring) return
        isMonitoring = true

        monitoringJob = scope.launch {
            globalKnowledge.logEvent("ORBITAL_INT", "CelesTrak Multi-Constellation TLE Filter Active.", 4)

            globalKnowledge.orbits.collectLatest { allOrbits ->
                if (allOrbits.isNotEmpty()) {
                    processRealCnsaData(allOrbits)
                    processRealRussianData(allOrbits)
                    processRealEuropeanData(allOrbits)
                }
            }
        }
    }

    private fun processRealCnsaData(allOrbits: List<OrbitalObject>) {
        val beidouSats = allOrbits.filter { it.name.contains("BEIDOU", ignoreCase = true) }
        val tiangong = allOrbits.find { it.name.contains("TIANGONG", ignoreCase = true) || it.name.contains("CSS", ignoreCase = true) }
        val yaoganCount = allOrbits.count { it.name.contains("YAOGAN", ignoreCase = true) }
        val gaofenCount = allOrbits.count { it.name.contains("GAOFEN", ignoreCase = true) }

        val total = beidouSats.size + yaoganCount + gaofenCount + (if (tiangong != null) 1 else 0)
        val latestBeidou = beidouSats.maxByOrNull { it.timestamp }

        val data = ChineseSatelliteData(
            activeSats = total,
            lastBeidouCoordinate = if (latestBeidou != null)
                "LAT ${"%.2f".format(latestBeidou.latitude)} | LON ${"%.2f".format(latestBeidou.longitude)}"
            else "NO TLE LOCK",
            gaofenResolution = "$gaofenCount Gaofen TLEs",
            yaoganIntelligence = if (yaoganCount > 0) "$yaoganCount Yaogan tracked (CelesTrak)" else "0 tracked",
            tiangongStatus = if (tiangong != null) "CSS @ ${tiangong.altitude.toInt()} km" else "Not in TLE window",
            signalEncryption = if (total > 0) (beidouSats.size.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        )
        globalKnowledge.updateChineseData(data)
    }

    private fun processRealRussianData(allOrbits: List<OrbitalObject>) {
        val kosmosSats = allOrbits.filter { it.name.contains("KOSMOS", ignoreCase = true) || it.name.contains("COSMOS", ignoreCase = true) }
        val glonassSats = allOrbits.filter { it.name.contains("GLONASS", ignoreCase = true) }

        val total = kosmosSats.size + glonassSats.size
        val latestObj = (glonassSats + kosmosSats).maxByOrNull { it.timestamp }
        val avgAltKm = if (glonassSats.isNotEmpty()) glonassSats.map { it.altitude }.average().toInt() else 0

        val data = RussianSatelliteData(
            activeSats = total,
            lastKosmosCoordinate = if (latestObj != null)
                "LAT ${"%.2f".format(latestObj.latitude)} | LON ${"%.2f".format(latestObj.longitude)}"
            else "NO TLE LOCK",
            glonassPrecision = "${glonassSats.size} GLONASS (${avgAltKm} km)",
            militaryStatus = "${kosmosSats.size} Kosmos TLEs (CelesTrak)",
            signalHealth = if (glonassSats.isNotEmpty()) (glonassSats.size / 24f).coerceIn(0f, 1f) else 0f
        )
        globalKnowledge.updateRussianData(data)
    }

    private fun processRealEuropeanData(allOrbits: List<OrbitalObject>) {
        val galileoSats = allOrbits.filter { it.name.contains("GSAT", ignoreCase = true) || it.name.contains("GALILEO", ignoreCase = true) }
        val sentinelSats = allOrbits.filter { it.name.contains("SENTINEL", ignoreCase = true) }

        val total = galileoSats.size + sentinelSats.size
        val latestGalileo = galileoSats.maxByOrNull { it.timestamp }
        val avgAltKm = if (galileoSats.isNotEmpty()) galileoSats.map { it.altitude }.average().toInt() else 0

        val data = EuropeanSatelliteData(
            activeSats = total,
            lastGalileoCoordinate = if (latestGalileo != null)
                "LAT ${"%.2f".format(latestGalileo.latitude)} | LON ${"%.2f".format(latestGalileo.longitude)}"
            else "NO TLE LOCK",
            prsStatus = "${galileoSats.size} Galileo TLEs (${avgAltKm} km)",
            copernicusLink = "${sentinelSats.size} Sentinel TLEs (CelesTrak)",
            signalHealth = if (galileoSats.isNotEmpty()) (galileoSats.size / 24f).coerceIn(0f, 1f) else 0f
        )
        globalKnowledge.updateEuropeanData(data)
    }

    fun stopMonitoring() {
        isMonitoring = false
        monitoringJob?.cancel()
        monitoringJob = null
    }
}
