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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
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
import com.chemscanner.omniscient.ui.viewmodels.RadarSatBlip
import com.chemscanner.omniscient.ui.viewmodels.SovereignEmisarViewModel
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@AndroidEntryPoint
class EmisarActivity : AppCompatActivity() {
    private val viewModel: SovereignEmisarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            EmisarScreen(viewModel, onBack = { finish() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmisarScreen(viewModel: SovereignEmisarViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing)),
        label = "sweep"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("EMISAR // SAR FUSION", fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text(
                            "${uiState.currentSector} • ${uiState.locationSource}",
                            color = Color.LightGray,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("emisar_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color(0xFF00E676)
                )
            )
        },
        containerColor = Color.Black
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp)
        ) {
            // 1. REAL CELESTRAK SAR RADAR VISUALIZER
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF001408))
                    .border(1.dp, Color(0xFF00E676).copy(0.3f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                RadarCanvas(sweepAngle = sweepAngle, blips = uiState.trackedBlips)

                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                ) {
                    Text(
                        "SAT: ${uiState.satelliteName}",
                        color = Color(0xFF00E676),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        "NORAD: ${uiState.noradId}",
                        color = Color.LightGray,
                        fontSize = 9.sp
                    )
                    Text(
                        "ALT: ${if (uiState.orbitAltitudeKm > 0) String.format(Locale.US, "%.1f KM", uiState.orbitAltitudeKm) else "N/A"}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        "NODURI SAR: ${uiState.trackedBlips.size}",
                        color = Color.Cyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "EPOCH: ${uiState.tleEpoch}",
                        color = Color.Gray,
                        fontSize = 8.sp
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // 2. REAL TELEMETRY GRID
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmisarTelemetryCard(
                    "VITEZĂ ORBITALĂ",
                    if (uiState.velocityKms > 0) String.format(Locale.US, "%.2f KM/S", uiState.velocityKms) else "N/A",
                    Modifier.weight(1f)
                )
                EmisarTelemetryCard(
                    "SURSE LIVE",
                    "${(uiState.dataLinkQuality * 100).toInt()}%",
                    Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmisarTelemetryCard(
                    "METEO SECTOR",
                    uiState.temperatureC?.let {
                        String.format(Locale.US, "%.1f°C • %d%% RH", it, uiState.humidityPct ?: 0)
                    } ?: "N/A",
                    Modifier.weight(1f)
                )
                EmisarTelemetryCard(
                    "COPERNICUS AQI",
                    uiState.europeanAqi?.let {
                        "AQI $it • PM2.5 ${String.format(Locale.US, "%.1f", uiState.pm25 ?: 0.0)}"
                    } ?: "N/A",
                    Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))

            // 3. LIVE GEOSPATIAL BRIEFING
            Text(
                "RAPORT GEOSPAȚIAL REAL (CELESTRAK + COPERNICUS)",
                color = Color(0xFF00E676),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                color = Color.White.copy(0.05f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF00E676).copy(0.18f))
            ) {
                LazyColumn(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.errorMessage != null) {
                        item {
                            Text(
                                uiState.errorMessage!!,
                                color = Color(0xFFFF8A80),
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    } else if (uiState.terrainBriefing.isEmpty()) {
                        item {
                            Text(
                                uiState.statusMessage,
                                color = Color.Gray,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    } else {
                        items(uiState.terrainBriefing) { entry ->
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.Radar,
                                    contentDescription = null,
                                    tint = Color(0xFF00E676),
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(14.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = entry,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 4. ACTION BUTTON
            Button(
                onClick = { viewModel.initiateSarScan() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("emisar_scan_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF00E676),
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isScanning
            ) {
                if (uiState.isScanning) {
                    CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.SatelliteAlt, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("SINCRONIZEAZĂ TELEMETRIA SAR", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
fun RadarCanvas(sweepAngle: Float, blips: List<RadarSatBlip>) {
    Canvas(modifier = Modifier.size(190.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f

        drawCircle(Color(0xFF00E676).copy(0.16f), radius = radius, style = Stroke(1.2f))
        drawCircle(Color(0xFF00E676).copy(0.16f), radius = radius * 0.66f, style = Stroke(1.2f))
        drawCircle(Color(0xFF00E676).copy(0.16f), radius = radius * 0.33f, style = Stroke(1.2f))

        drawArc(
            brush = Brush.sweepGradient(listOf(Color.Transparent, Color(0xFF00E676).copy(0.45f))),
            startAngle = sweepAngle - 35f,
            sweepAngle = 35f,
            useCenter = true,
            size = size
        )

        // Plot ONLY real tracked CelesTrak radar satellites (zero hardcoded fake blips)
        blips.forEach { blip ->
            val rad = Math.toRadians(blip.angleDeg.toDouble())
            val bx = center.x + (radius * blip.normalizedRadius * cos(rad)).toFloat()
            val by = center.y + (radius * blip.normalizedRadius * sin(rad)).toFloat()
            drawCircle(
                color = Color(0xFF00E5FF),
                radius = 4.5f,
                center = Offset(bx, by)
            )
        }
    }
}

@Composable
fun EmisarTelemetryCard(label: String, value: String, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFF00E676).copy(0.22f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
    }
}
