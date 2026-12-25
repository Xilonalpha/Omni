package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

data class FallingParticle(
    val id: Long,
    val x: Float,
    val y: Float,
    val type: ParticleType,
    val speed: Float
)

enum class ParticleType { STABLE, UNSTABLE, BONUS }

data class GameUiState(
    val particles: List<FallingParticle> = emptyList(),
    val score: Int = 0,
    val highScore: Int = 0,
    val stability: Int = 100,
    val isGameOver: Boolean = false,
    val multiplier: Float = 1.0f,
    val gameActive: Boolean = false
)

@HiltViewModel
class ParticleGameViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private var gameJob: Job? = null
    private var particleIdCounter = 0L

    fun startGame() {
        val prevBest = _uiState.value.highScore
        _uiState.value = GameUiState(
            gameActive = true,
            isGameOver = false,
            stability = 100,
            highScore = prevBest
        )
        globalKnowledge.logEvent("GAME", "Atomic Stabilizer started.", importance = 2)

        gameJob?.cancel()
        gameJob = viewModelScope.launch {
            var lastSpawnTime = 0L
            while (_uiState.value.gameActive && !_uiState.value.isGameOver) {
                val currentTime = System.currentTimeMillis()
                val spawnIntervalMs = (950f / _uiState.value.multiplier).toLong().coerceAtLeast(320L)

                if (currentTime - lastSpawnTime > spawnIntervalMs) {
                    spawnParticle()
                    lastSpawnTime = currentTime
                }

                updateParticles()
                delay(16) // ~60 FPS
            }
        }
    }

    private fun spawnParticle() {
        val type = when (Random.nextInt(10)) {
            in 0..5 -> ParticleType.STABLE
            in 6..8 -> ParticleType.UNSTABLE
            else -> ParticleType.BONUS
        }

        val newParticle = FallingParticle(
            id = particleIdCounter++,
            x = 0.08f + Random.nextFloat() * 0.84f,
            y = -0.05f,
            type = type,
            speed = (0.005f + Random.nextFloat() * 0.007f) * _uiState.value.multiplier
        )

        _uiState.update { it.copy(particles = it.particles + newParticle) }
    }

    private fun updateParticles() {
        _uiState.update { state ->
            val updated = state.particles.map { it.copy(y = it.y + it.speed) }
            val (missed, remaining) = updated.partition { it.y > 1.05f }
            val missedStableCount = missed.count { it.type == ParticleType.STABLE }

            if (missedStableCount > 0) {
                val newStability = (state.stability - missedStableCount * 15).coerceAtLeast(0)
                val newScore = (state.score - missedStableCount * 5).coerceAtLeast(0)
                val gameOver = newStability <= 0
                val best = maxOf(state.highScore, newScore)
                if (gameOver) {
                    globalKnowledge.updateHighScore(best)
                }
                state.copy(
                    particles = if (gameOver) emptyList() else remaining,
                    score = newScore,
                    highScore = best,
                    stability = newStability,
                    isGameOver = gameOver,
                    gameActive = !gameOver
                )
            } else {
                state.copy(particles = remaining)
            }
        }
    }

    fun onParticleClick(id: Long) {
        val particle = _uiState.value.particles.find { it.id == id } ?: return

        _uiState.update { state ->
            val newScore = when (particle.type) {
                ParticleType.STABLE -> state.score + 10
                ParticleType.UNSTABLE -> (state.score - 20).coerceAtLeast(0)
                ParticleType.BONUS -> state.score + 50
            }
            val newStability = when (particle.type) {
                ParticleType.STABLE -> state.stability
                ParticleType.UNSTABLE -> (state.stability - 25).coerceAtLeast(0)
                ParticleType.BONUS -> (state.stability + 10).coerceAtMost(100)
            }
            val gameOver = newStability <= 0
            val best = maxOf(state.highScore, newScore)
            if (gameOver) {
                globalKnowledge.updateHighScore(best)
            }
            val newMultiplier = (1.0f + (newScore / 400f)).coerceAtMost(3.5f)

            state.copy(
                particles = if (gameOver) emptyList() else state.particles.filter { it.id != id },
                score = newScore,
                highScore = best,
                stability = newStability,
                multiplier = newMultiplier,
                isGameOver = gameOver,
                gameActive = !gameOver
            )
        }
    }

    fun stopGame() {
        gameJob?.cancel()
        gameJob = null
        val best = maxOf(_uiState.value.highScore, _uiState.value.score)
        _uiState.update { it.copy(gameActive = false, particles = emptyList(), highScore = best) }
        globalKnowledge.updateHighScore(best)
    }

    override fun onCleared() {
        super.onCleared()
        stopGame()
    }
}
