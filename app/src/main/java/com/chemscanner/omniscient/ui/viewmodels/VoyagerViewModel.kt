package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.DsnSignal
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.VoyagerDirectLink
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VoyagerProbeSnapshot(
    val name: String,
    val distanceKm: Double,
    val distanceAu: Double,
    val owltSeconds: Double,
    val velocityKmS: Double,
    val liveDsnSignal: DsnSignal? = null
)

data class VoyagerUiState(
    val voyager1: VoyagerProbeSnapshot = VoyagerProbeSnapshot(
        name = "Voyager 1",
        distanceKm = VoyagerDirectLink.computeEphemerisDistanceKm(true),
        distanceAu = VoyagerDirectLink.computeEphemerisDistanceKm(true) / VoyagerDirectLink.AU_KM,
        owltSeconds = VoyagerDirectLink.computeEphemerisDistanceKm(true) / VoyagerDirectLink.SPEED_OF_LIGHT_KM_S,
        velocityKmS = VoyagerDirectLink.VGR1_VELOCITY_KM_S
    ),
    val voyager2: VoyagerProbeSnapshot = VoyagerProbeSnapshot(
        name = "Voyager 2",
        distanceKm = VoyagerDirectLink.computeEphemerisDistanceKm(false),
        distanceAu = VoyagerDirectLink.computeEphemerisDistanceKm(false) / VoyagerDirectLink.AU_KM,
        owltSeconds = VoyagerDirectLink.computeEphemerisDistanceKm(false) / VoyagerDirectLink.SPEED_OF_LIGHT_KM_S,
        velocityKmS = VoyagerDirectLink.VGR2_VELOCITY_KM_S
    ),
    val activeDsnCount: Int = 0,
    val kernelStatus: String = "Sincronizare NASA DSN..."
)

@HiltViewModel
class VoyagerViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(VoyagerUiState())
    val uiState: StateFlow<VoyagerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            while (isActive) {
                val signals = globalKnowledge.dsnSignals.value
                val vgr1Dsn = signals.find {
                    it.spacecraft.equals("VGR1", ignoreCase = true) ||
                        it.spacecraft.contains("Voyager 1", ignoreCase = true)
                }
                val vgr2Dsn = signals.find {
                    it.spacecraft.equals("VGR2", ignoreCase = true) ||
                        it.spacecraft.contains("Voyager 2", ignoreCase = true)
                }

                val v1Dist = vgr1Dsn?.rangeKm?.takeIf { it > 1e9 }
                    ?: VoyagerDirectLink.computeEphemerisDistanceKm(isVoyager1 = true)
                val v2Dist = vgr2Dsn?.rangeKm?.takeIf { it > 1e9 }
                    ?: VoyagerDirectLink.computeEphemerisDistanceKm(isVoyager1 = false)

                _uiState.update {
                    VoyagerUiState(
                        voyager1 = VoyagerProbeSnapshot(
                            name = "Voyager 1",
                            distanceKm = v1Dist,
                            distanceAu = v1Dist / VoyagerDirectLink.AU_KM,
                            owltSeconds = v1Dist / VoyagerDirectLink.SPEED_OF_LIGHT_KM_S,
                            velocityKmS = VoyagerDirectLink.VGR1_VELOCITY_KM_S,
                            liveDsnSignal = vgr1Dsn
                        ),
                        voyager2 = VoyagerProbeSnapshot(
                            name = "Voyager 2",
                            distanceKm = v2Dist,
                            distanceAu = v2Dist / VoyagerDirectLink.AU_KM,
                            owltSeconds = v2Dist / VoyagerDirectLink.SPEED_OF_LIGHT_KM_S,
                            velocityKmS = VoyagerDirectLink.VGR2_VELOCITY_KM_S,
                            liveDsnSignal = vgr2Dsn
                        ),
                        activeDsnCount = signals.size,
                        kernelStatus = globalKnowledge.kernelStatus.value
                    )
                }
                delay(1000L)
            }
        }
    }
}
