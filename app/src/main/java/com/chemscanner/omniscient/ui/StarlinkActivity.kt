package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.StarlinkMeshService
import com.chemscanner.omniscient.ui.viewmodels.StarlinkViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.sin

@AndroidEntryPoint
class StarlinkActivity : AppCompatActivity() {

    @Inject lateinit var starlinkService: StarlinkMeshService
    @Inject lateinit var globalKnowledge: GlobalKnowledgeRepository
    private val viewModel: StarlinkViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        starlinkService.startMeshAnalysis()
        setContent {
            StarlinkScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }

    override fun onDestroy() {
        if (!globalKnowledge.serviceState.value.isStarlinkActive) {
            starlinkService.stopMeshAnalysis()
        }
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarlinkScreen(
    viewModel: StarlinkViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "starlink")
    val orbitRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(40000, easing = LinearEasing), RepeatMode.Restart),
        label = "rotate"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "STARLINK ORBITAL TRACKER",
                            color = Color(0xFF00E5FF),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(uiState.statusText, color = Color.Cyan.copy(0.75f), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("starlink_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.Cyan)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshNow() },
                        enabled = !uiState.isRefreshing,
                        modifier = Modifier.testTag("starlink_refresh_button")
                    ) {
                        if (uiState.isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Cyan, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Actualizează", tint = Color.Cyan)
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent)
            )
        },
        containerColor = Color(0xFF020508)
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 1. Responsive Orbital Canvas (scaled to size.minDimension)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 0.46f)
                val minDim = size.minDimension
                val earthRadius = minDim * 0.24f
                val orbitRadius = minDim * 0.38f

                drawCircle(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF0D47A1).copy(0.32f), Color.Transparent),
                        center = center,
                        radius = minDim * 0.55f
                    ),
                    radius = minDim * 0.55f,
                    center = center
                )

                drawCircle(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF1565C0), Color(0xFF02060C)),
                        start = Offset(center.x - earthRadius, center.y - earthRadius),
                        end = Offset(center.x + earthRadius, center.y + earthRadius)
                    ),
                    radius = earthRadius,
                    center = center
                )

                drawCircle(
                    Color(0xFF4FC3F7).copy(0.25f),
                    radius = earthRadius * 1.05f,
                    center = center,
                    style = Stroke(3f)
                )

                drawCircle(
                    Color.White.copy(0.12f),
                    radius = orbitRadius,
                    center = center,
                    style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f))
                )

                rotate(orbitRotation, pivot = center) {
                    val satelliteCount = 8
                    val satellites = mutableListOf<Offset>()
                    for (i in 0 until satelliteCount) {
                        val angle = (i * 2.0 * Math.PI / satelliteCount)
                        val x = center.x + orbitRadius * cos(angle).toFloat()
                        val y = center.y + orbitRadius * sin(angle).toFloat()
                        val pos = Offset(x, y)
                        satellites.add(pos)
                        drawCircle(Color.Cyan, radius = 4f, center = pos)
                        drawCircle(Color.Cyan.copy(0.3f), radius = 8f * pulseScale, center = pos)
                    }

                    if (uiState.mesh.laserLinkActive) {
                        for (i in 0 until satelliteCount) {
                            val next = (i + 1) % satelliteCount
                            drawLine(
                                color = Color(0xFF00E5FF).copy(0.45f),
                                start = satellites[i],
                                end = satellites[next],
                                strokeWidth = 2f
                            )
                        }
                    }
                }
            }

            // 2. Real Telemetry HUD Overlay
            Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    CyberStat("SATELIȚI", "${uiState.mesh.activeNodes}", Color(0xFF00E5FF))
                    CyberStat("API RTT", if (uiState.mesh.networkLatencyMs > 0) "${uiState.mesh.networkLatencyMs} ms" else "—", Color(0xFFFFD600))
                    CyberStat("APERTURĂ", "${uiState.mesh.virtualApertureKm.toInt()} km", Color(0xFF00C853))
                }

                Spacer(Modifier.weight(1f))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Black.copy(0.75f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(Color.Cyan.copy(0.5f), Color.White.copy(0.1f))))
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (uiState.mesh.activeNodes > 0) Color(0xFF00E5FF).copy(0.15f) else Color.Red.copy(0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (uiState.mesh.activeNodes > 0) Icons.Default.Wifi else Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = if (uiState.mesh.activeNodes > 0) Color(0xFF00E5FF) else Color.Red,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ULTIMUL SATELIT RECEPȚIONAT", color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            Text(
                                uiState.mesh.lastSatelliteName,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                uiState.mesh.currentCoordinates,
                                color = Color.Cyan,
                                fontSize = 11.sp
                            )
                            LinearProgressIndicator(
                                progress = { uiState.mesh.signalCoherence.coerceIn(0f, 1f) },
                                modifier = Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp),
                                color = Color(0xFF00E5FF),
                                trackColor = Color.White.copy(0.1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CyberStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, color = color, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        Box(modifier = Modifier.width(22.dp).height(2.dp).background(color))
    }
}
