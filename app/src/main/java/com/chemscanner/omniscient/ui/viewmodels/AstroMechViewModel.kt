package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.data.dao.DiscoveredPlanetDao
import com.chemscanner.omniscient.marrow.repository.AstroMechRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class ActiveProbe(
    val id: Int,
    val name: String,
    val isHohmannTransfer: Boolean,
    val semiMajorAu: Double,
    val eccentricity: Double,
    val deltaVKmS: Double,
    var angle: Double = 0.0,
    var visualX: Double = 0.0,
    var visualY: Double = 0.0
)

data class SimCelestialBody(
    val name: String,
    val mass: Double,
    val radius: Double,
    val color: String,
    val type: String,
    val semiMajorAxisAu: Double,
    val visualOrbitRadius: Double,
    var x: Double = 0.0,
    var y: Double = 0.0,
    var angle: Double = 0.0,
    var orbitalVelocityKmS: Double = 0.0,
    var periodYears: Double = 0.0
)

data class AstroMechUiState(
    val scenarios: List<AstroMechRepository.AstroScenario> = emptyList(),
    val currentScenarioId: String = "real_solar_system",
    val isBlackHoleMode: Boolean = false,
    val stellarMassSolar: Float = 1.0f,         // Real Solar Masses (M_sun)
    val timeScale: Float = 1.0f,                // Sim years per 10 seconds
    val planetTrail: List<Pair<Float, Float>> = emptyList(),
    val schwarzschildRadiusKm: Double = 2.953,  // Exact GR: 2GM/c² = 2.95325 * M_sun km
    val activeBodies: List<SimCelestialBody> = emptyList(),
    val activeProbes: List<ActiveProbe> = emptyList(),
    val selectedBody: SimCelestialBody? = null,
    val simElapsedYears: Double = 0.0,
    val lastDiscoveryBanner: String? = null,
    val deviceAzimuth: Float = 0f,
    val isSkySyncEnabled: Boolean = false
)

/**
 * REAL KEPLERIAN ORBITAL MECHANICS ENGINE.
 * Uses exact NASA JPL semi-major axes (AU), Kepler's 3rd Law (T = √(a³/M★)),
 * vis-viva equation v = 29.7847 * √(M★ * (2/r - 1/a)) km/s,
 * and exact Schwarzschild radius r_s = 2.95325 * (M★/M☉) km.
 */
@HiltViewModel
class AstroMechViewModel @Inject constructor(
    private val astroRepo: AstroMechRepository,
    private val planetDao: DiscoveredPlanetDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(AstroMechUiState())
    val uiState: StateFlow<AstroMechUiState> = _uiState.asStateFlow()

    companion object {
        private const val EARTH_ORBITAL_SPEED_KM_S = 29.7847
        private const val SOLAR_SCHWARZSCHILD_KM = 2.95325
    }

    init {
        val scenarios = astroRepo.getScenarios()
        _uiState.update { it.copy(scenarios = scenarios) }
        loadScenario(scenarios.first())
        startOrbitalSimulation()
    }

    fun selectScenario(scenarioId: String) {
        val sc = _uiState.value.scenarios.find { it.id == scenarioId } ?: return
        loadScenario(sc)
    }

    private fun loadScenario(sc: AstroMechRepository.AstroScenario) {
        val maxAu = sc.bodies.maxOfOrNull { it.semiMajorAxisAu }?.coerceAtLeast(0.05) ?: 30.0
        val minAu = sc.bodies.filter { it.semiMajorAxisAu > 0 }.minOfOrNull { it.semiMajorAxisAu } ?: 0.01
        val simBodies = sc.bodies.mapIndexed { idx, body ->
            val visRadius = if (body.type == "Star" || body.semiMajorAxisAu <= 0.0) {
                0.0
            } else {
                // Smooth logarithmic radial mapping for readable on-screen orbits
                val logNorm = (ln(body.semiMajorAxisAu / minAu + 1.0) / ln(maxAu / minAu + 1.0))
                0.45 + logNorm * 2.15
            }
            val startAngle = (idx * 1.15) % (2.0 * PI)
            val mStar = sc.initialGravity.toDouble().coerceAtLeast(0.05)
            val periodYr = if (body.semiMajorAxisAu > 0) sqrt(body.semiMajorAxisAu.pow(3) / mStar) else 0.0
            val speedKmS = if (body.semiMajorAxisAu > 0) EARTH_ORBITAL_SPEED_KM_S * sqrt(mStar / body.semiMajorAxisAu) else 0.0
            SimCelestialBody(
                name = body.name,
                mass = body.mass,
                radius = body.radius,
                color = body.color,
                type = body.type,
                semiMajorAxisAu = body.semiMajorAxisAu,
                visualOrbitRadius = visRadius,
                angle = startAngle,
                x = cos(startAngle) * visRadius,
                y = sin(startAngle) * visRadius,
                orbitalVelocityKmS = speedKmS,
                periodYears = periodYr
            )
        }
        _uiState.update {
            it.copy(
                currentScenarioId = sc.id,
                stellarMassSolar = sc.initialGravity,
                timeScale = sc.initialTimeScale,
                schwarzschildRadiusKm = sc.initialGravity * SOLAR_SCHWARZSCHILD_KM,
                activeBodies = simBodies,
                selectedBody = simBodies.find { b -> b.name == "Pământ" } ?: simBodies.getOrNull(1),
                activeProbes = emptyList(),
                planetTrail = emptyList(),
                simElapsedYears = 0.0
            )
        }
    }

    fun updateDeviceOrientation(azimuth: Float, pitch: Float) {
        if (_uiState.value.isSkySyncEnabled) {
            _uiState.update { it.copy(deviceAzimuth = azimuth) }
        }
    }

    fun toggleSkySync() {
        _uiState.update {
            val next = !it.isSkySyncEnabled
            it.copy(isSkySyncEnabled = next, deviceAzimuth = if (next) it.deviceAzimuth else 0f)
        }
    }

    fun syncWithRealDiscovery() {
        viewModelScope.launch {
            val discovered = planetDao.getDiscoveredPlanets().firstOrNull().orEmpty()
            val planet = discovered.firstOrNull()
            if (planet == null) {
                _uiState.update {
                    it.copy(lastDiscoveryBanner = "Nicio exoplanetă salvată încă — scanează una în ExoPlanet Surveyor.")
                }
                return@launch
            }
            // Insert real discovered exoplanet into the simulation around its host star
            val estAu = (planet.temperature.toDouble().coerceIn(50.0, 2000.0)).let { t ->
                // Equilibrium approximation a ≈ (278 / T_eq)^2 AU for solar-like flux
                (278.0 / t).pow(2).coerceIn(0.02, 15.0)
            }
            val mStar = _uiState.value.stellarMassSolar.toDouble().coerceAtLeast(0.08)
            val periodYr = sqrt(estAu.pow(3) / mStar)
            val speedKmS = EARTH_ORBITAL_SPEED_KM_S * sqrt(mStar / estAu)
            val visRadius = (0.5 + (ln(estAu + 1.0) / ln(31.0)) * 2.1).coerceIn(0.45, 2.6)

            val exoBody = SimCelestialBody(
                name = planet.name,
                mass = 5.972e24 * planet.radius.toDouble().pow(3),
                radius = 6371.0 * planet.radius,
                color = "Magenta",
                type = "Planet",
                semiMajorAxisAu = estAu,
                visualOrbitRadius = visRadius,
                angle = 0.8,
                x = cos(0.8) * visRadius,
                y = sin(0.8) * visRadius,
                orbitalVelocityKmS = speedKmS,
                periodYears = periodYr
            )
            val filtered = _uiState.value.activeBodies.filterNot { it.name == planet.name }
            _uiState.update {
                it.copy(
                    activeBodies = filtered + exoBody,
                    selectedBody = exoBody,
                    lastDiscoveryBanner = "NASA SYNC: ${planet.name} (Host: ${planet.hostStar}, T=${planet.temperature.toInt()} K, a≈${"%.2f".format(estAu)} AU)"
                )
            }
        }
    }

    private fun startOrbitalSimulation() {
        viewModelScope.launch {
            while (true) {
                delay(24)
                val state = _uiState.value
                // 0.024s real time -> simulated years scaled smoothly by timeScale
                val dtYears = 0.0025 * state.timeScale
                val mStar = state.stellarMassSolar.toDouble().coerceAtLeast(0.05)

                val updatedBodies = state.activeBodies.map { body ->
                    if (body.type == "Star" || body.semiMajorAxisAu <= 0.0) {
                        body
                    } else {
                        val periodYr = sqrt(body.semiMajorAxisAu.pow(3) / mStar).coerceAtLeast(1e-4)
                        val omega = (2.0 * PI) / periodYr
                        val newAngle = (body.angle + omega * dtYears) % (2.0 * PI)
                        val speedKmS = EARTH_ORBITAL_SPEED_KM_S * sqrt(mStar / body.semiMajorAxisAu)
                        body.copy(
                            angle = newAngle,
                            x = cos(newAngle) * body.visualOrbitRadius,
                            y = sin(newAngle) * body.visualOrbitRadius,
                            orbitalVelocityKmS = speedKmS,
                            periodYears = periodYr
                        )
                    }
                }

                val updatedProbes = state.activeProbes.map { probe ->
                    val periodYr = sqrt(probe.semiMajorAu.pow(3) / mStar).coerceAtLeast(0.05)
                    val omega = (2.0 * PI) / periodYr
                    val newAngle = (probe.angle + omega * dtYears) % (2.0 * PI)
                    // Kepler ellipse r(θ) = a(1 - e²) / (1 + e cos θ)
                    val rAu = probe.semiMajorAu * (1.0 - probe.eccentricity.pow(2)) /
                        (1.0 + probe.eccentricity * cos(newAngle))
                    val visR = (0.45 + (ln(rAu.coerceAtLeast(0.01) / 0.387 + 1.0) / ln(30.047 / 0.387 + 1.0)) * 2.15)
                        .coerceIn(0.35, 2.7)
                    probe.copy(
                        angle = newAngle,
                        visualX = cos(newAngle) * visR,
                        visualY = sin(newAngle) * visR
                    )
                }

                val refBody = updatedBodies.find { it.name == state.selectedBody?.name }
                    ?: updatedBodies.find { it.type == "Planet" }
                val trail = state.planetTrail.toMutableList()
                refBody?.let {
                    if (trail.size >= 90) trail.removeAt(0)
                    trail.add(it.x.toFloat() to it.y.toFloat())
                }

                _uiState.update {
                    it.copy(
                        activeBodies = updatedBodies,
                        activeProbes = updatedProbes,
                        selectedBody = refBody,
                        planetTrail = trail,
                        simElapsedYears = it.simElapsedYears + dtYears
                    )
                }
            }
        }
    }

    fun selectBody(body: SimCelestialBody) {
        _uiState.update { it.copy(selectedBody = body, planetTrail = emptyList()) }
    }

    fun toggleBlackHole() {
        _uiState.update { it.copy(isBlackHoleMode = !it.isBlackHoleMode) }
    }

    fun updateStellarMass(massSolar: Float) {
        val clamped = massSolar.coerceIn(0.1f, 20.0f)
        _uiState.update {
            it.copy(
                stellarMassSolar = clamped,
                schwarzschildRadiusKm = clamped * SOLAR_SCHWARZSCHILD_KM
            )
        }
    }

    fun updateTimeScale(value: Float) {
        _uiState.update { it.copy(timeScale = value.coerceIn(0.1f, 10.0f)) }
    }

    /**
     * Launches a real orbital probe using vis-viva equation:
     * - Circular 1.0 AU Earth-like orbit, OR
     * - Earth (1.0 AU) -> Mars (1.524 AU) Hohmann transfer ellipse (a = 1.262 AU, e = 0.2076).
     */
    fun launchProbe(isHohmannTransfer: Boolean) {
        val mStar = _uiState.value.stellarMassSolar.toDouble().coerceAtLeast(0.05)
        val r1 = 1.0
        val r2 = if (isHohmannTransfer) 1.524 else 1.0
        val a = (r1 + r2) / 2.0
        val e = (r2 - r1) / (r2 + r1)

        // Vis-viva exact Δv for Hohmann injection + insertion (km/s)
        val vCirc1 = EARTH_ORBITAL_SPEED_KM_S * sqrt(mStar / r1)
        val vPeri = EARTH_ORBITAL_SPEED_KM_S * sqrt(mStar * (2.0 / r1 - 1.0 / a))
        val vApo = EARTH_ORBITAL_SPEED_KM_S * sqrt(mStar * (2.0 / r2 - 1.0 / a))
        val vCirc2 = EARTH_ORBITAL_SPEED_KM_S * sqrt(mStar / r2)
        val totalDeltaV = if (isHohmannTransfer) (vPeri - vCirc1) + (vCirc2 - vApo) else 0.0

        val id = _uiState.value.activeProbes.size + 1
        val probe = ActiveProbe(
            id = id,
            name = if (isHohmannTransfer) "Hohmann #$id (1→1.52 AU)" else "Sondă Circulară #$id (1 AU)",
            isHohmannTransfer = isHohmannTransfer,
            semiMajorAu = a,
            eccentricity = e,
            deltaVKmS = totalDeltaV
        )
        _uiState.update { it.copy(activeProbes = (it.activeProbes + probe).takeLast(6)) }
    }

    fun clearProbes() {
        _uiState.update { it.copy(activeProbes = emptyList()) }
    }
}
