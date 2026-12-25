package com.chemscanner.omniscient.marrow.services

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * REAL IMU KINETIC & MICRO-TREMOR SENSOR SERVICE v3.0.
 *
 * Uses physical Android Accelerometer + Gyroscope only while actively monitored
 * (no permanent SENSOR_DELAY_FASTEST battery drain in init).
 * Preserves BrainWaveState compatibility fields mapped honestly from physical IMU stability/jitter.
 */
@Singleton
class NeuroSensorService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val globalKnowledge: GlobalKnowledgeRepository
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val _brainState = MutableStateFlow(
        BrainWaveState(
            hasAccelerometer = accelSensor != null,
            hasGyroscope = gyroSensor != null
        )
    )
    val brainState: StateFlow<BrainWaveState> = _brainState.asStateFlow()

    @Volatile private var isMonitoring = false
    private var loopJob: Job? = null

    @Volatile private var ax = 0f
    @Volatile private var ay = 0f
    @Volatile private var az = 9.81f
    @Volatile private var gx = 0f
    @Volatile private var gy = 0f
    @Volatile private var gz = 0f

    // High-pass gravity estimator for linear micro-tremor
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 9.81f
    private val tremorWindow = ArrayDeque<Float>(30)
    private val windowLock = Any()

    data class BrainWaveState(
        val alpha: Float = 0.0f, // Stability index (1.0 = steady, 0.0 = high motion)
        val beta: Float = 0.0f,  // Normalized kinetic activity
        val gamma: Float = 0.0f, // High-frequency peak tremor ratio
        val delta: Float = 1.0f, // Low-motion baseline
        val coherence: Float = 0.0f,
        val commandX: Float = 0f, // Normalized tilt X (-1..1)
        val commandY: Float = 0f, // Normalized tilt Y (-1..1)
        // Real physical IMU telemetry
        val accelX: Float = 0f,
        val accelY: Float = 0f,
        val accelZ: Float = 9.81f,
        val gyroMagnitudeRadS: Float = 0f,
        val tremorRmsMs2: Float = 0f,
        val tiltXDeg: Float = 0f,
        val tiltYDeg: Float = 0f,
        val hasAccelerometer: Boolean = false,
        val hasGyroscope: Boolean = false,
        val isStreaming: Boolean = false
    )

    fun startMonitoring() {
        if (isMonitoring) return
        isMonitoring = true
        accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyroSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }

        loopJob?.cancel()
        loopJob = scope.launch {
            while (isActive && isMonitoring) {
                delay(50) // 20 Hz UI telemetry update

                val rms = synchronized(windowLock) {
                    if (tremorWindow.isEmpty()) 0f
                    else {
                        var sumSq = 0.0
                        for (v in tremorWindow) sumSq += v * v
                        sqrt(sumSq / tremorWindow.size).toFloat()
                    }
                }

                val gyroMag = sqrt((gx * gx + gy * gy + gz * gz).toDouble()).toFloat()

                // Real 2D tilt angle in degrees from gravity vector
                val tiltX = Math.toDegrees(atan2(-ax.toDouble(), az.toDouble())).toFloat().coerceIn(-90f, 90f)
                val tiltY = Math.toDegrees(atan2(ay.toDouble(), az.toDouble())).toFloat().coerceIn(-90f, 90f)

                val stability = (1.0f - (rms / 2.5f)).coerceIn(0f, 1f)
                val activity = (rms / 2.5f).coerceIn(0f, 1f)
                val angularActivity = (gyroMag / 3.0f).coerceIn(0f, 1f)

                val newState = BrainWaveState(
                    alpha = stability,
                    beta = activity,
                    gamma = angularActivity,
                    delta = (1.0f - angularActivity).coerceIn(0f, 1f),
                    coherence = stability,
                    commandX = (tiltX / 45f).coerceIn(-1f, 1f),
                    commandY = (tiltY / 45f).coerceIn(-1f, 1f),
                    accelX = ax,
                    accelY = ay,
                    accelZ = az,
                    gyroMagnitudeRadS = gyroMag,
                    tremorRmsMs2 = rms,
                    tiltXDeg = tiltX,
                    tiltYDeg = tiltY,
                    hasAccelerometer = accelSensor != null,
                    hasGyroscope = gyroSensor != null,
                    isStreaming = true
                )
                _brainState.value = newState

                globalKnowledge.updateBrainActivity(
                    com.chemscanner.omniscient.marrow.repository.BrainActivity(
                        alpha = stability,
                        beta = activity,
                        gamma = angularActivity,
                        delta = newState.delta,
                        focusScore = stability,
                        timestamp = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun stopMonitoring() {
        isMonitoring = false
        loopJob?.cancel()
        loopJob = null
        sensorManager.unregisterListener(this)
        _brainState.value = _brainState.value.copy(isStreaming = false)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                ax = event.values[0]
                ay = event.values[1]
                az = event.values[2]

                // Low-pass filter for gravity, high-pass residual = real linear acceleration / tremor
                val alphaFilter = 0.85f
                gravityX = alphaFilter * gravityX + (1f - alphaFilter) * ax
                gravityY = alphaFilter * gravityY + (1f - alphaFilter) * ay
                gravityZ = alphaFilter * gravityZ + (1f - alphaFilter) * az

                val linX = ax - gravityX
                val linY = ay - gravityY
                val linZ = az - gravityZ
                val linMag = sqrt((linX * linX + linY * linY + linZ * linZ).toDouble()).toFloat()

                synchronized(windowLock) {
                    if (tremorWindow.size >= 25) tremorWindow.removeFirst()
                    tremorWindow.addLast(linMag)
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                gx = event.values[0]
                gy = event.values[1]
                gz = event.values[2]
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    fun getBrainWaveStream() = _brainState
}
