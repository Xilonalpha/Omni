package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.CosmicAlert
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.VeraRubinAlertService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

data class VeraRubinUiState(
    val latestAlert: CosmicAlert? = null,
    val alertHistory: List<CosmicAlert> = emptyList(),
    val isScanning: Boolean = false,
    val localVisibility: String = "Așteptare alertă Fink...",
    val statusMessage: String = "Flux Fink Broker (ZTF/Rubin)"
)

@HiltViewModel
class VeraRubinViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val alertService: VeraRubinAlertService
) : ViewModel() {

    private val _uiState = MutableStateFlow(VeraRubinUiState())
    val uiState: StateFlow<VeraRubinUiState> = _uiState.asStateFlow()

    init {
        observeAlerts()
        triggerManualScan()
    }

    private fun observeAlerts() {
        viewModelScope.launch {
            globalKnowledge.latestCosmicAlert.collectLatest { alert ->
                if (alert.objectId.isNotBlank() && alert.objectId != "NONE") {
                    val vis = calculateRealTimeVisibility(
                        raDeg = alert.ra,
                        decDeg = alert.dec,
                        obsLatDeg = globalKnowledge.latitude.value,
                        obsLonDeg = globalKnowledge.longitude.value
                    )
                    _uiState.update {
                        it.copy(
                            latestAlert = alert,
                            localVisibility = vis
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            globalKnowledge.cosmicAlertHistory.collectLatest { history ->
                _uiState.update { it.copy(alertHistory = history.reversed().take(20)) }
            }
        }
    }

    fun selectAlert(alert: CosmicAlert) {
        val vis = calculateRealTimeVisibility(
            raDeg = alert.ra,
            decDeg = alert.dec,
            obsLatDeg = globalKnowledge.latitude.value,
            obsLonDeg = globalKnowledge.longitude.value
        )
        _uiState.update { it.copy(latestAlert = alert, localVisibility = vis) }
    }

    fun triggerManualScan() {
        if (_uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, statusMessage = "Interogare live Fink Broker API...") }
            val fetched = alertService.fetchNow()
            _uiState.update {
                it.copy(
                    isScanning = false,
                    statusMessage = if (fetched > 0) {
                        "Fink Broker LIVE: $fetched alerte astronomice recepționate"
                    } else {
                        "Fink Broker indisponibil momentan (verifică internetul)"
                    }
                )
            }
        }
    }

    /**
     * Exact Alt-Azimuth calculation using real Greenwich Mean Sidereal Time (GMST)
     * from current UTC Unix timestamp and observer coordinates.
     */
    private fun calculateRealTimeVisibility(
        raDeg: Double,
        decDeg: Double,
        obsLatDeg: Double,
        obsLonDeg: Double
    ): String {
        val unixSeconds = System.currentTimeMillis() / 1000.0
        val jd = unixSeconds / 86400.0 + 2440587.5
        val d = jd - 2451545.0
        // GMST in degrees (USNO approximate formula accurate to <0.1°)
        val gmstDeg = ((280.46061837 + 360.98564736629 * d) % 360.0 + 360.0) % 360.0
        val lstDeg = ((gmstDeg + obsLonDeg) % 360.0 + 360.0) % 360.0
        val haRad = Math.toRadians(((lstDeg - raDeg + 540.0) % 360.0) - 180.0)

        val latRad = Math.toRadians(obsLatDeg)
        val decRad = Math.toRadians(decDeg)

        val sinAlt = (sin(latRad) * sin(decRad) + cos(latRad) * cos(decRad) * cos(haRad)).coerceIn(-1.0, 1.0)
        val altRad = asin(sinAlt)
        val altDeg = Math.toDegrees(altRad)

        val denom = (cos(altRad) * cos(latRad)).coerceAtLeast(1e-6)
        val cosAz = ((sin(decRad) - sin(altRad) * sin(latRad)) / denom).coerceIn(-1.0, 1.0)
        var azDeg = Math.toDegrees(acos(cosAz))
        if (sin(haRad) > 0) azDeg = 360.0 - azDeg

        return if (altDeg > 0.0) {
            "VIZIBIL ACUM • Alt ${"%.1f".format(altDeg)}° • Az ${"%.0f".format(azDeg)}°"
        } else {
            "SUB ORIZONT • Alt ${"%.1f".format(altDeg)}° • Az ${"%.0f".format(azDeg)}°"
        }
    }
}
