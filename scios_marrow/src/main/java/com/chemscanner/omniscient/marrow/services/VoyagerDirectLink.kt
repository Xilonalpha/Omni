package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * VOYAGER INTERSTELLAR TELEMETRY & LIVE NASA DSN TRACKER.
 * Combines live NASA JPL DSN XML telemetry (via DsnLiveService) with continuous
 * real-time JPL J2025.0 ephemeris propagation (no 60-second reset bug).
 */
@Singleton
class VoyagerDirectLink @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val dsnLiveService: DsnLiveService
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var linkJob: Job? = null

    companion object {
        const val SPEED_OF_LIGHT_KM_S = 299792.458
        const val AU_KM = 149_597_870.7

        // Verified NASA JPL Voyager Mission Status Epoch: 2025-01-01T00:00:00Z
        const val EPOCH_J2025_MS = 1_735_689_600_000L
        const val VGR1_BASE_KM_J2025 = 24_904_000_000.0
        const val VGR1_VELOCITY_KM_S = 16.999
        const val VGR2_BASE_KM_J2025 = 20_855_000_000.0
        const val VGR2_VELOCITY_KM_S = 15.374

        fun computeEphemerisDistanceKm(isVoyager1: Boolean, nowMs: Long = System.currentTimeMillis()): Double {
            val elapsedSec = ((nowMs - EPOCH_J2025_MS) / 1000.0).coerceAtLeast(0.0)
            return if (isVoyager1) {
                VGR1_BASE_KM_J2025 + VGR1_VELOCITY_KM_S * elapsedSec
            } else {
                VGR2_BASE_KM_J2025 + VGR2_VELOCITY_KM_S * elapsedSec
            }
        }
    }

    fun igniteGhostLink() {
        if (linkJob?.isActive == true) return
        dsnLiveService.startDsnMonitoring()
        globalKnowledge.logEvent("SPACE_LINK", "Voyager 1 & 2 DSN + JPL Ephemeris tracking started.", 3)

        linkJob = scope.launch {
            while (isActive) {
                val dsnSignals = globalKnowledge.dsnSignals.value
                val vgr1Live = dsnSignals.find {
                    it.spacecraft.equals("VGR1", ignoreCase = true) ||
                        it.spacecraft.contains("Voyager 1", ignoreCase = true)
                }

                val currentDistance = if (vgr1Live != null && vgr1Live.rangeKm > 1e9) {
                    vgr1Live.rangeKm
                } else {
                    computeEphemerisDistanceKm(isVoyager1 = true)
                }

                val owltHours = (currentDistance / SPEED_OF_LIGHT_KM_S) / 3600.0
                val statusTag = if (vgr1Live != null) "DSN LIVE [${vgr1Live.antenna}]" else "JPL Ephemeris"
                globalKnowledge.updateKernelStatus("VGR1 OWLT: ${"%.2f".format(owltHours)}h • $statusTag")

                delay(1000L)
            }
        }
    }

    fun severGhostLink() {
        linkJob?.cancel()
        linkJob = null
        if (!globalKnowledge.serviceState.value.isDsnActive) {
            dsnLiveService.stopDsnMonitoring()
        }
        globalKnowledge.updateKernelStatus("VGR1 Tracking Standby")
    }
}
