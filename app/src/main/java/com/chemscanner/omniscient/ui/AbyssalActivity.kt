package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.material.icons.filled.Waves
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
import com.chemscanner.omniscient.ui.viewmodels.AbyssalViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class AbyssalActivity : AppCompatActivity() {
    private val viewModel: AbyssalViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AbyssalScreen(viewModel, onBack = { finish() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AbyssalScreen(viewModel: AbyssalViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "abyssal")
    val sonarSweep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart),
        label = "sonar"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ABYSSAL DESCENT", color = Color(0xFF00B8D4), fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("FIZICĂ HIDROSTATICĂ & BATIMETRIE", color = Color.White.copy(0.6f), fontSize = 9.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("abyssal_back_button")) {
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
            // 1. Bathymetric Profile Visualizer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF002433), Color(0xFF00070B))))
                    .border(1.dp, Color(0xFF00B8D4).copy(0.35f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                AbyssalSonarCanvas(
                    depth = uiState.currentDepth.toFloat(),
                    maxDepth = uiState.selectedZone?.maxDepth?.toFloat() ?: 10935f,
                    sonarSweep = sonarSweep
                )

                Column(modifier = Modifier.align(Alignment.TopStart).padding(14.dp)) {
                    Text(
                        uiState.selectedZone?.name ?: "",
                        color = Color.Cyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        uiState.telemetry?.pelagicZone ?: "",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 10.sp
                    )
                }

                Column(modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    Text("ADÂNCIME CURENTĂ", color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${uiState.currentDepth.toInt()} m / ${uiState.selectedZone?.maxDepth?.toInt() ?: 0} m",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            // 2. Depth Control Slider
            val maxDepthFloat = uiState.selectedZone?.maxDepth?.toFloat() ?: 10935f
            Column {
                Text(
                    "CONTROL ADÂNCIME COBORÂRE: ${uiState.currentDepth.toInt()} m",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
                Slider(
                    value = uiState.currentDepth.toFloat().coerceIn(0f, maxDepthFloat),
                    onValueChange = { viewModel.updateDepth(it.toDouble()) },
                    valueRange = 0f..maxDepthFloat,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF00B8D4),
                        activeTrackColor = Color(0xFF00B8D4)
                    ),
                    modifier = Modifier.testTag("abyssal_depth_slider")
                )
            }

            // 3. Trench Selection
            Text("SELECTARE FOSĂ OCEANICĂ (GEBCO/NOAA)", color = Color(0xFF00B8D4), fontSize = 11.sp, fontWeight = FontWeight.Black)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                uiState.zones.forEach { zone ->
                    val isSelected = uiState.selectedZone?.id == zone.id
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.selectZone(zone) }
                            .testTag("trench_chip_${zone.id}"),
                        color = if (isSelected) Color(0xFF00B8D4) else Color.White.copy(0.06f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isSelected) Color.Cyan else Color.White.copy(0.15f))
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                zone.name.substringBefore(" "),
                                color = if (isSelected) Color.Black else Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 4. Exact Physics Telemetry Cards
            uiState.telemetry?.let { t ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AbyssalStatCard("PRESIUNE", "${"%.1f".format(t.pressureAtm)} ATM", Color(0xFFFF5252), Modifier.weight(1f))
                    AbyssalStatCard("PRESIUNE SI", "${"%.1f".format(t.pressureMpa)} MPa", Color(0xFFFFB74D), Modifier.weight(1f))
                    AbyssalStatCard("TEMP", "${"%.2f".format(t.temperatureC)} °C", Color.Cyan, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AbyssalStatCard("SUNET (MACKENZIE)", "${"%.1f".format(t.soundSpeedMs)} m/s", Color(0xFF69F0AE), Modifier.weight(1f))
                    AbyssalStatCard("SALINITATE", "${"%.1f".format(t.salinityPsu)} PSU", Color(0xFF80DEEA), Modifier.weight(1f))
                    AbyssalStatCard("LUMINĂ", if (t.sunlightPercent < 0.01) "0% (AFOTIC)" else "${"%.1f".format(t.sunlightPercent)}%", Color(0xFFFFF59D), Modifier.weight(1f))
                }
            }

            // 5. Grounded Oceanographic AI Analysis
            Button(
                onClick = { viewModel.performAbyssalAnalysis() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("abyssal_analyze_button"),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B8D4), contentColor = Color.Black),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isAnalyzing
            ) {
                if (uiState.isAnalyzing) {
                    CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Waves, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("ANALIZĂ OCEANOGRAFICĂ AI", fontWeight = FontWeight.Black)
                }
            }

            if (uiState.abyssalIntel != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White.copy(0.05f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF00B8D4).copy(0.3f))
                ) {
                    Text(
                        text = uiState.abyssalIntel!!,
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
fun AbyssalSonarCanvas(depth: Float, maxDepth: Float, sonarSweep: Float) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val ratio = (depth / maxDepth.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val probeY = h * (0.15f + 0.72f * ratio)
        val center = Offset(w * 0.5f, probeY)

        // Depth zone horizontal grid lines
        for (i in 1..4) {
            val y = h * (i / 5f)
            drawLine(
                color = Color(0xFF00B8D4).copy(alpha = 0.14f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
        }

        // Expanding sonar ping wave around current probe depth
        val pingRadius = (minOf(w, h) * 0.42f) * sonarSweep
        drawCircle(
            color = Color.Cyan.copy(alpha = (1f - sonarSweep) * 0.45f),
            radius = pingRadius,
            center = center,
            style = Stroke(width = 2f)
        )

        // Active depth indicator line & probe marker
        drawLine(
            color = Color.Cyan.copy(alpha = 0.7f),
            start = Offset(0f, probeY),
            end = Offset(w, probeY),
            strokeWidth = 2f
        )
        drawCircle(color = Color.Cyan, radius = 6f, center = center)
    }
}

@Composable
fun AbyssalStatCard(label: String, value: String, accent: Color, modifier: Modifier) {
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
