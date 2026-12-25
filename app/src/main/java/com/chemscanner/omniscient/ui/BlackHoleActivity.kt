package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.BlackHoleViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@AndroidEntryPoint
class BlackHoleActivity : AppCompatActivity() {
    private val viewModel: BlackHoleViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BlackHoleScreen(viewModel, onBack = { finish() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlackHoleScreen(viewModel: BlackHoleViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "singularity")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "rotate"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SINGULARITY LAB", color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("RELATIVITATE GENERALĂ SCHWARZSCHILD", color = Color(0xFFFF7043), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("black_hole_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Black)
            )
        },
        containerColor = Color.Black
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Schwarzschild Visualizer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.radialGradient(listOf(Color(0xFF1F0600), Color.Black)))
                    .border(1.dp, Color(0xFFFF5722).copy(0.3f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                SingularityCanvas(
                    rotation = rotation,
                    dilation = uiState.timeDilation.toFloat(),
                    distanceRatioRs = uiState.distanceRatioRs.toFloat()
                )

                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("DILATARE TEMPORALĂ dτ/dt = √(1 - r_s/r)", color = Color.Gray, fontSize = 9.sp)
                    Text(
                        "${"%.5f".format(uiState.timeDilation)}  (v_esc = ${"%.2f".format((uiState.observer?.escapeVelocityFractionC ?: 0.0) * 100)}% c)",
                        color = Color.Cyan,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp
                    )
                }
            }

            // 2. Real Astrophysical Presets
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "10 M☉" to 10.0,
                    "Cygnus X-1 (21.2)" to 21.2,
                    "GW150914 (62)" to 62.0
                ).forEach { (label, presetMass) ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.updateMass(presetMass) },
                        color = Color.White.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFFF7043).copy(alpha = 0.35f))
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. Exact GR Metrics
            uiState.metrics?.let { metrics ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SingularityCard("ORIZONT r_s", "${"%.2f".format(metrics.schwarzschildRadiusKm)} km", Color(0xFFFF5252), Modifier.weight(1f))
                    SingularityCard("TEMP. HAWKING", "${"%.2E".format(metrics.hawkingTemperatureK)} K", Color(0xFFFFD54F), Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SingularityCard("ENTROPIE S_BH", "${"%.2E".format(metrics.entropy)} J/K", Color(0xFFCE93D8), Modifier.weight(1f))
                    SingularityCard("EVAPORARE", "${"%.2E".format(metrics.evaporationTimeYears)} ani", Color(0xFF69F0AE), Modifier.weight(1f))
                }
            }

            uiState.observer?.let { obs ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SingularityCard("DISTANȚĂ r", "${"%.1f".format(obs.rKm)} km (${"%.2f".format(obs.distanceRatioRs)} r_s)", Color.Cyan, Modifier.weight(1f))
                    SingularityCard("FORȚĂ MAREICĂ", "${"%.2E".format(obs.tidalAccelerationGPerMeter)} g/m", Color(0xFFFF8A65), Modifier.weight(1f))
                }
                Text(
                    text = "Regim orbital: ${obs.orbitalRegime}",
                    color = Color(0xFFFFB74D),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // 4. Mass & Observer Distance Sliders
            Column {
                Text("MASĂ STELARĂ: ${"%.1f".format(uiState.currentMass)} M☉", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                Slider(
                    value = uiState.currentMass.toFloat(),
                    onValueChange = { viewModel.updateMass(it.toDouble()) },
                    valueRange = 1f..100f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFFF5252), activeTrackColor = Color(0xFFFF5252)),
                    modifier = Modifier.testTag("black_hole_mass_slider")
                )

                Text(
                    "DISTANȚĂ OBSERVATOR: ${"%.2f".format(uiState.distanceRatioRs)} r_s",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
                Slider(
                    value = uiState.distanceRatioRs.toFloat(),
                    onValueChange = { viewModel.updateDistanceRatio(it.toDouble()) },
                    valueRange = 1.05f..20f,
                    colors = SliderDefaults.colors(thumbColor = Color.Cyan, activeTrackColor = Color.Cyan),
                    modifier = Modifier.testTag("black_hole_distance_slider")
                )
            }

            // 5. Relativistic AI Briefing
            Button(
                onClick = { viewModel.requestAiDeepAnalysis() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("black_hole_ai_button"),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isAiAnalyzing
            ) {
                if (uiState.isAiAnalyzing) {
                    CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Psychology, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("ANALIZĂ RELATIVISTĂ AI", fontWeight = FontWeight.Black)
                }
            }

            if (uiState.aiAnalysis != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White.copy(0.05f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFFFD54F).copy(0.35f))
                ) {
                    Text(
                        text = uiState.aiAnalysis!!,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun SingularityCanvas(rotation: Float, dilation: Float, distanceRatioRs: Float) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height * 0.44f)
        val baseRadius = minOf(size.width, size.height) * 0.16f

        // Strong gravitational redshift intensity rises as dilation approaches 0 near the horizon
        val redshiftStrength = (1f - dilation).coerceIn(0.05f, 0.95f)
        val warpFactor = 1f + redshiftStrength * 0.55f

        // Accretion disk particles
        for (i in 1..24) {
            val angle = (rotation + i * 15f) * (PI.toFloat() / 180f)
            val dist = (baseRadius * 1.9f + i * 2.2f) * warpFactor
            drawCircle(
                color = Color(0xFFFF6D00).copy(alpha = (0.18f + redshiftStrength * 0.45f).coerceAtMost(0.85f)),
                radius = 2.4f + redshiftStrength * 1.5f,
                center = Offset(center.x + cos(angle) * dist, center.y + sin(angle) * dist * 0.34f)
            )
        }

        // Photon sphere ring (1.5 r_s)
        drawCircle(
            color = Color(0xFFFFD54F).copy(alpha = 0.35f + redshiftStrength * 0.4f),
            radius = baseRadius * 1.5f,
            center = center,
            style = Stroke(width = 1.5f)
        )

        // Observer orbit marker (mapped cleanly from 1.05..20 r_s)
        val normDist = ((distanceRatioRs - 1f) / 19f).coerceIn(0f, 1f)
        val obsRadius = baseRadius * (1.12f + normDist * 1.95f)
        val obsAngle = (rotation * 0.5f) * (PI.toFloat() / 180f)
        drawCircle(
            color = Color.Cyan.copy(alpha = 0.3f),
            radius = obsRadius,
            center = center,
            style = Stroke(width = 1f)
        )
        drawCircle(
            color = Color.Cyan,
            radius = 5f,
            center = Offset(center.x + cos(obsAngle) * obsRadius, center.y + sin(obsAngle) * obsRadius)
        )

        // Event Horizon Glow + Schwarzschild Shadow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFAB40).copy(alpha = 0.35f * warpFactor), Color.Transparent),
                center = center,
                radius = baseRadius * 1.7f
            ),
            radius = baseRadius * 1.7f,
            center = center
        )
        drawCircle(color = Color.Black, radius = baseRadius, center = center)
        drawCircle(
            color = Color.White.copy(alpha = 0.45f + redshiftStrength * 0.45f),
            radius = baseRadius,
            center = center,
            style = Stroke(width = 1.8f)
        )
    }
}

@Composable
fun SingularityCard(label: String, value: String, accent: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(0.28f))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Color.Gray, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(value, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
        }
    }
}
