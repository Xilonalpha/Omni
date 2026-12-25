package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.NeuroPhysViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class NeuroPhysActivity : AppCompatActivity() {

    private val viewModel: NeuroPhysViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NeuroPhysScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.resumeSensors()
    }

    override fun onPause() {
        super.onPause()
        viewModel.pauseSensors()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeuroPhysScreen(
    viewModel: NeuroPhysViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val imu = uiState.brainWaveState

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "KINETIC IMU & TREMOR LAB",
                            color = Color(0xFF00E5FF),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        val sensorLabel = buildString {
                            append(if (imu?.hasAccelerometer == true) "ACCEL: OK" else "ACCEL: N/A")
                            append(" • ")
                            append(if (imu?.hasGyroscope == true) "GYRO: OK" else "GYRO: N/A")
                        }
                        Text(sensorLabel, color = Color.White.copy(alpha = 0.65f), fontSize = 9.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.resetPeak() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset", tint = Color(0xFF00E5FF))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF060A10))
            )
        },
        containerColor = Color(0xFF060A10)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
        ) {
            Text("MODURI SENZORI FIZICI IMU", color = Color.White.copy(0.6f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(uiState.scenarios) { scenario ->
                    val isSelected = uiState.currentScenario?.id == scenario.id
                    Surface(
                        onClick = { viewModel.selectScenario(scenario) },
                        color = if (isSelected) Color(0xFF00E5FF).copy(0.18f) else Color.White.copy(0.05f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isSelected) Color(0xFF00E5FF) else Color.White.copy(0.15f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp).width(155.dp)) {
                            Text(scenario.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(scenario.physicsConcept, color = Color.White.copy(0.55f), fontSize = 9.sp, maxLines = 1)
                        }
                    }
                }
            }

            uiState.currentScenario?.let { sc ->
                Text(sc.description, color = Color.White.copy(0.75f), fontSize = 11.sp, lineHeight = 15.sp)
            }

            Spacer(Modifier.height(16.dp))

            // MAIN REAL IMU VISUALIZATION AREA
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF0B111B), RoundedCornerShape(20.dp))
                    .border(1.dp, Color.White.copy(0.1f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                when (uiState.currentScenario?.id) {
                    "stability_balance" -> {
                        // Real 2D gravity spirit level
                        Canvas(modifier = Modifier.size(220.dp)) {
                            val c = center
                            drawCircle(Color.White.copy(0.15f), radius = size.minDimension / 2f, center = c, style = Stroke(2f))
                            drawCircle(Color(0xFF00E5FF).copy(0.25f), radius = size.minDimension / 4f, center = c, style = Stroke(1.5f))
                            drawCircle(
                                color = if (uiState.isMentalControlActive) Color(0xFF00E676) else Color.White.copy(0.3f),
                                radius = 24.dp.toPx(),
                                center = c,
                                style = Stroke(2f)
                            )
                            drawLine(Color.White.copy(0.12f), Offset(c.x, 0f), Offset(c.x, size.height), 1f)
                            drawLine(Color.White.copy(0.12f), Offset(0f, c.y), Offset(size.width, c.y), 1f)
                        }
                        Box(
                            modifier = Modifier
                                .offset(x = uiState.objectPositionX.dp, y = uiState.objectPositionY.dp)
                                .size(34.dp)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            if (uiState.isMentalControlActive) Color(0xFF00E676) else Color(0xFF00E5FF),
                                            Color.Transparent
                                        )
                                    ),
                                    CircleShape
                                )
                                .border(
                                    2.dp,
                                    if (uiState.isMentalControlActive) Color(0xFF00E676) else Color.White,
                                    CircleShape
                                )
                        )
                        Text(
                            text = "X: ${"%.1f".format(imu?.tiltXDeg ?: 0f)}°   Y: ${"%.1f".format(imu?.tiltYDeg ?: 0f)}°",
                            color = Color.White.copy(0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
                        )
                    }

                    "tremor_analyzer" -> {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("ONDĂ LINEAR ACCEL RMS (m/s²)", color = Color(0xFF00E5FF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text("PEAK: ${"%.2f".format(uiState.peakTremorMs2)} m/s²", color = Color(0xFFFFAB40), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Canvas(modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 12.dp)) {
                                val data = uiState.tremorHistory
                                val maxVal = (data.maxOrNull() ?: 1f).coerceAtLeast(1.0f)
                                // 0.25 m/s² threshold line
                                val thrY = size.height - (0.25f / maxVal).coerceIn(0f, 1f) * size.height
                                drawLine(Color(0xFF00E676).copy(0.35f), Offset(0f, thrY), Offset(size.width, thrY), 1.5f)
                                if (data.size >= 2) {
                                    val path = Path()
                                    val dx = size.width / (data.size - 1).coerceAtLeast(1)
                                    data.forEachIndexed { idx, v ->
                                        val px = idx * dx
                                        val py = size.height - (v / maxVal).coerceIn(0f, 1f) * size.height
                                        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                    }
                                    drawPath(path, Color(0xFF00E5FF), style = Stroke(width = 3f))
                                }
                            }
                            Text(
                                "ACCEL RAW: X=${"%.2f".format(imu?.accelX ?: 0f)}  Y=${"%.2f".format(imu?.accelY ?: 0f)}  Z=${"%.2f".format(imu?.accelZ ?: 0f)} m/s²",
                                color = Color.White.copy(0.75f),
                                fontSize = 10.sp
                            )
                        }
                    }

                    "steadiness_hold" -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    progress = { uiState.mentalEnergyCharge },
                                    modifier = Modifier.size(170.dp),
                                    color = if (uiState.mentalEnergyCharge >= 1f) Color(0xFF00E676) else Color(0xFF00E5FF),
                                    trackColor = Color.White.copy(0.1f),
                                    strokeWidth = 10.dp
                                )
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "${"%.1f".format(uiState.steadinessHoldSec)}s / 10s",
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Text(
                                        "RECORD: ${"%.1f".format(uiState.bestHoldSec)}s",
                                        color = Color(0xFF00E5FF),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                if ((imu?.tremorRmsMs2 ?: 9f) < 0.25f) "STABIL (< 0.25 m/s² RMS)" else "MIȘCARE DETECTATĂ (${"%.2f".format(imu?.tremorRmsMs2 ?: 0f)} m/s²)",
                                color = if ((imu?.tremorRmsMs2 ?: 9f) < 0.25f) Color(0xFF00E676) else Color(0xFFFF5252),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    else -> {
                        Icon(Icons.Default.Sensors, contentDescription = null, tint = Color.White.copy(0.25f), modifier = Modifier.size(96.dp))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // REAL PHYSICAL IMU TELEMETRY HUD
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF0B111B),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(0.12f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeuroMetric(
                        label = "TREMOR RMS",
                        valueText = "${"%.2f".format(imu?.tremorRmsMs2 ?: 0f)} m/s²",
                        progress = ((imu?.tremorRmsMs2 ?: 0f) / 2.5f).coerceIn(0f, 1f),
                        color = Color(0xFFFFAB40)
                    )
                    NeuroMetric(
                        label = "GIROSCOP",
                        valueText = "${"%.2f".format(imu?.gyroMagnitudeRadS ?: 0f)} rad/s",
                        progress = ((imu?.gyroMagnitudeRadS ?: 0f) / 3.0f).coerceIn(0f, 1f),
                        color = Color(0xFFE040FB)
                    )
                    NeuroMetric(
                        label = "STABILITATE",
                        valueText = "${((imu?.alpha ?: 0f) * 100).toInt()}%",
                        progress = (imu?.alpha ?: 0f).coerceIn(0f, 1f),
                        color = Color(0xFF00E676)
                    )
                }
            }
        }
    }
}

@Composable
fun NeuroMetric(label: String, valueText: String, progress: Float, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = color.copy(0.85f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.width(84.dp).height(4.dp).clip(CircleShape),
            color = color,
            trackColor = color.copy(0.2f)
        )
        Spacer(Modifier.height(4.dp))
        Text(valueText, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}
