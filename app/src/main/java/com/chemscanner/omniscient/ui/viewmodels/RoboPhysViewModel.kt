package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.RoboPhysRepository
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.HapticFeedbackService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RoboPhysViewModel @Inject constructor(
    private val roboPhysRepository: RoboPhysRepository,
    private val geminiService: GeminiService,
    private val hapticService: HapticFeedbackService
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoboPhysUiState())
    val uiState: StateFlow<RoboPhysUiState> = _uiState.asStateFlow()

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        val components = roboPhysRepository.getComponents()
        val challenges = roboPhysRepository.getChallenges()
        _uiState.update {
            it.copy(
                availableComponents = components,
                challenges = challenges,
                currentChallenge = challenges.firstOrNull()
            )
        }
        recalculatePhysics()
    }

    fun addComponentToRobot(component: RoboPhysRepository.RobotComponent) {
        val currentRobot = _uiState.value.robotDesign + component
        if (component.mass >= 1.0f) hapticService.heavyImpact() else hapticService.lightTick()
        _uiState.update { it.copy(robotDesign = currentRobot) }
        recalculatePhysics()
    }

    fun removeComponentAt(index: Int) {
        val current = _uiState.value.robotDesign
        if (index !in current.indices) return
        val updated = current.toMutableList().apply { removeAt(index) }
        hapticService.lightTick()
        _uiState.update { it.copy(robotDesign = updated) }
        recalculatePhysics()
    }

    private fun recalculatePhysics() {
        val design = _uiState.value.robotDesign
        val challenge = _uiState.value.currentChallenge
        val gravity = challenge?.gravityMs2 ?: 9.81f
        val surfaceMu = challenge?.surfaceMu ?: 0.12f

        if (design.isEmpty()) {
            _uiState.update {
                it.copy(
                    totalRobotMass = 0f,
                    totalTorqueNm = 0f,
                    driveForceN = 0f,
                    frictionForceN = 0f,
                    maxAccelMs2 = 0f,
                    isStabilityValid = true,
                    stabilityMessage = "Adaugă un șasiu, minim 2 roți și cel puțin 1 motor."
                )
            }
            return
        }

        val totalMass = design.sumOf { it.mass.toDouble() }.toFloat()
        val wheelList = design.filter { it.type == RoboPhysRepository.ComponentType.WHEEL }
        val motorList = design.filter { it.type == RoboPhysRepository.ComponentType.MOTOR }
        val chassisCount = design.count { it.type == RoboPhysRepository.ComponentType.CHASSIS }

        // Real Newtonian rigid-body traction & rolling resistance:
        // N = m * g
        // F_friction = μ_eff * m * g
        // F_drive = Σ(τ_motor) / r_wheel_avg  (only transmitted if wheels > 0)
        // a_max = (F_drive - F_friction) / m
        val totalTorqueNm = motorList.sumOf { (it.torque ?: 0f).toDouble() }.toFloat()
        val avgWheelRadiusM = if (wheelList.isNotEmpty()) {
            wheelList.map { it.wheelRadiusM }.average().toFloat().coerceAtLeast(0.03f)
        } else 0.06f

        val wheelMu = if (wheelList.isNotEmpty()) wheelList.map { it.friction }.average().toFloat() else 0.45f
        val effectiveMu = (surfaceMu + wheelMu * 0.35f)
        val normalForceN = totalMass * gravity
        val frictionForceN = normalForceN * effectiveMu
        val driveForceN = if (wheelList.isNotEmpty() && motorList.isNotEmpty()) totalTorqueNm / avgWheelRadiusM else 0f
        val netForceN = (driveForceN - frictionForceN).coerceAtLeast(0f)
        val maxAccelMs2 = if (totalMass > 0f) netForceN / totalMass else 0f

        val issues = mutableListOf<String>()
        if (chassisCount == 0) issues.add("Lipsește șasiul structural")
        if (wheelList.size < 2) issues.add("Minim 2 roți necesare (${wheelList.size} prezente)")
        if (motorList.isEmpty()) issues.add("Niciun motor de tracțiune montat")
        if (totalMass > 6.0f && wheelList.size < 4) issues.add("Masă >6 kg necesită ≥4 roți")
        if (motorList.isNotEmpty() && wheelList.isNotEmpty() && driveForceN <= frictionForceN) {
            issues.add("Cuplu insuficient pentru a învinge frecarea (${"%.1f".format(frictionForceN)} N)")
        }

        val isStable = issues.isEmpty()
        if (!isStable && _uiState.value.isStabilityValid) {
            hapticService.heavyImpact()
        }

        _uiState.update {
            it.copy(
                totalRobotMass = totalMass,
                totalTorqueNm = totalTorqueNm,
                driveForceN = driveForceN,
                frictionForceN = frictionForceN,
                maxAccelMs2 = maxAccelMs2,
                isStabilityValid = isStable,
                stabilityMessage = if (isStable) {
                    "Configurație stabilă (a_max = ${"%.2f".format(maxAccelMs2)} m/s² la g = $gravity m/s²)."
                } else {
                    issues.joinToString(" • ")
                }
            )
        }
    }

    fun optimizeDesignWithAi() {
        val state = _uiState.value
        val designNames = state.robotDesign.groupingBy { it.name }.eachCount()
            .entries.joinToString(", ") { "${it.value}× ${it.key}" }
        val challenge = state.currentChallenge

        val prompt = """
            Ești inginer de robotică mecanică. Analizează această configurație reală pentru misiunea "${challenge?.title ?: "Rover"}":
            - Componente: $designNames
            - Masă totală: ${"%.2f".format(state.totalRobotMass)} kg
            - Gravitație: ${challenge?.gravityMs2 ?: 9.81f} m/s²
            - Cuplu total motoare: ${"%.1f".format(state.totalTorqueNm)} N·m
            - Forță tracțiune: ${"%.1f".format(state.driveForceN)} N vs Frecare rulare: ${"%.1f".format(state.frictionForceN)} N
            - Accelerație maximă calculată: ${"%.2f".format(state.maxAccelMs2)} m/s²
            - Stare stabilitate: ${state.stabilityMessage}
            
            Oferă 2-3 recomandări tehnice concrete în română pentru optimizarea raportului cuplu/masă și autonomiei.
        """.trimIndent()

        _uiState.update { it.copy(isAiOptimizing = true) }
        hapticService.lightTick()

        viewModelScope.launch {
            try {
                val suggestion = geminiService.generateContent(prompt, "ROBO ENGINEER")
                _uiState.update { it.copy(aiOptimizationSuggestion = suggestion, isAiOptimizing = false) }
                hapticService.lightTick()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAiOptimizing = false,
                        aiOptimizationSuggestion = "Eroare analiză AI: ${e.message ?: "verifică conexiunea"}."
                    )
                }
            }
        }
    }

    fun selectChallenge(challenge: RoboPhysRepository.RoboChallenge) {
        _uiState.update { it.copy(currentChallenge = challenge) }
        hapticService.lightTick()
        recalculatePhysics()
    }

    fun clearDesign() {
        _uiState.update { it.copy(robotDesign = emptyList(), aiOptimizationSuggestion = null) }
        hapticService.lightTick()
        recalculatePhysics()
    }
}

data class RoboPhysUiState(
    val availableComponents: List<RoboPhysRepository.RobotComponent> = emptyList(),
    val challenges: List<RoboPhysRepository.RoboChallenge> = emptyList(),
    val currentChallenge: RoboPhysRepository.RoboChallenge? = null,
    val robotDesign: List<RoboPhysRepository.RobotComponent> = emptyList(),
    val totalRobotMass: Float = 0f,
    val totalTorqueNm: Float = 0f,
    val driveForceN: Float = 0f,
    val frictionForceN: Float = 0f,
    val maxAccelMs2: Float = 0f,
    val isStabilityValid: Boolean = true,
    val stabilityMessage: String = "",
    val isAiOptimizing: Boolean = false,
    val aiOptimizationSuggestion: String? = null
)
