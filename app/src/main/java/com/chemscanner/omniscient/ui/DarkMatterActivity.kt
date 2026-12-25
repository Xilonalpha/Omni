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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.chemscanner.omniscient.ui.viewmodels.DarkMatterViewModel
import com.chemscanner.omniscient.ui.viewmodels.GravitationalAnomaly
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@AndroidEntryPoint
class DarkMatterActivity : AppCompatActivity() {

    private val viewModel: DarkMatterViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DarkMatterScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DarkMatterScreen(
    viewModel: DarkMatterViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "dark_matter")
    val flux by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing)),
        label = "flux"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "GRAVITATIONAL LENSING LAB",
                            color = Color(0xFFCE93D8),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "PLANCK 2018 ΛCDM • Ω_DM=${uiState.omegaDarkMatter} • Ω_Λ=${uiState.omegaLambda}",
                            color = Color.Cyan,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("dark_matter_back_button")) {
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
            // 1. Live Einstein Ring & Halo Visualizer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF06020C))
                    .border(1.dp, Color(0xFF9C27B0).copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            ) {
                DarkMatterFieldCanvas(
                    selected = uiState.selectedCluster,
                    anomalies = uiState.anomalies,
                    flux = flux
                )

                uiState.selectedCluster?.let { cluster ->
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(14.dp)
                    ) {
                        Text(
                            cluster.starSystem,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            "RA ${"%.3f".format(cluster.ra)}° • DEC ${"%.3f".format(cluster.dec)}°",
                            color = Color.Cyan,
                            fontSize = 10.sp
                        )
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(14.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("RAZĂ EINSTEIN θ_E", color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${"%.2f".format(cluster.einsteinRadiusArcsec)} arcsec",
                            color = Color(0xFFCE93D8),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            // 2. Data Source Badge
            Text(
                text = uiState.dataSourceLabel,
                color = Color.Cyan.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )

            // 3. Real Planck 2018 Cosmology Metrics
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CosmologyMetricTile("H₀ (PLANCK)", "${uiState.hubbleConstant} km/s/Mpc", Color.Cyan, Modifier.weight(1f))
                CosmologyMetricTile("MATERIE ÎNT.", "${"%.1f".format(uiState.omegaDarkMatter * 100)}%", Color(0xFFCE93D8), Modifier.weight(1f))
                CosmologyMetricTile("ENERGIE ÎNT.", "${"%.1f".format(uiState.omegaLambda * 100)}%", Color(0xFFFFB74D), Modifier.weight(1f))
            }

            // 4. Cluster Selector Chips
            Text("ROIURI DE LENTILĂ GRAVITAȚIONALĂ (NED/HST)", color = Color(0xFFCE93D8), fontSize = 11.sp, fontWeight = FontWeight.Black)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.anomalies.forEach { cluster ->
                    val isSelected = uiState.selectedCluster?.id == cluster.id
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.selectCluster(cluster) }
                            .testTag("cluster_chip_${cluster.id}"),
                        color = if (isSelected) Color(0xFF9C27B0) else Color.White.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isSelected) Color.Cyan else Color.White.copy(alpha = 0.15f))
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                cluster.starSystem.substringBefore(" ("),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "z=${"%.2f".format(cluster.redshiftLens)}${if (cluster.isLiveNedVerified) " • NED ✓" else ""}",
                                color = if (isSelected) Color.White.copy(0.9f) else Color.Gray,
                                fontSize = 9.sp
                            )
                        }
                    }
                }
            }

            // 5. Source Galaxy Redshift Slider
            val minZ = ((uiState.selectedCluster?.redshiftLens ?: 0.2) + 0.15).toFloat().coerceIn(0.4f, 5.5f)
            Column {
                Text(
                    "REDSHIFT GALAXIE SURSĂ (z_S): ${"%.2f".format(uiState.sourceRedshift)}",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = uiState.sourceRedshift.toFloat().coerceIn(minZ, 6.0f),
                    onValueChange = { viewModel.updateSourceRedshift(it.toDouble()) },
                    valueRange = minZ..6.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFFCE93D8),
                        activeTrackColor = Color(0xFF9C27B0)
                    ),
                    modifier = Modifier.testTag("dark_matter_z_slider")
                )
            }

            // 6. Action Buttons (Live NASA NED Lookup + Grounded AI Explanation)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { if (uiState.isScanning) viewModel.stopScan() else viewModel.initiateResonance() },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("dark_matter_ned_sync_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isScanning) Color.Red else Color(0xFF9C27B0),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (uiState.isScanning) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("STOP", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    } else {
                        Icon(Icons.Default.Grain, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SYNC NASA NED", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }

                Button(
                    onClick = { viewModel.requestAiLensAnalysis() },
                    enabled = !uiState.isAnalyzingAi && uiState.selectedCluster != null,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("dark_matter_ai_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Cyan,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (uiState.isAnalyzingAi) {
                        CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ANALIZĂ AI", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }
            }

            // 7. Report / Telemetry Log
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White.copy(alpha = 0.05f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF9C27B0).copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "RAPORT LENTILĂ GRAVITAȚIONALĂ",
                        color = Color(0xFFCE93D8),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = uiState.detectionLog,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CosmologyMetricTile(label: String, value: String, accent: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun DarkMatterFieldCanvas(
    selected: GravitationalAnomaly?,
    anomalies: List<GravitationalAnomaly>,
    flux: Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val center = Offset(w / 2f, h / 2f)
        val minDim = minOf(w, h)

        // Background field galaxies from catalog (scaled by RA/DEC)
        anomalies.forEach { cluster ->
            val x = ((cluster.ra / 360.0).toFloat().coerceIn(0.08f, 0.92f)) * w
            val y = (((cluster.dec + 90.0) / 180.0).toFloat().coerceIn(0.12f, 0.88f)) * h
            val isFocused = cluster.id == selected?.id
            drawCircle(
                color = if (isFocused) Color.Cyan else Color.White.copy(alpha = 0.25f),
                radius = if (isFocused) 4.5f else 2.5f,
                center = Offset(x, y)
            )
        }

        val scale = (selected?.magnitude ?: 1.0f).coerceIn(0.4f, 1.6f)
        val einsteinR = minDim * 0.22f * scale

        // Dark matter halo density gradient
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF9C27B0).copy(alpha = 0.35f),
                    Color(0xFF3F51B5).copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = center,
                radius = einsteinR * 1.7f
            ),
            radius = einsteinR * 1.7f,
            center = center
        )

        // Central luminous cluster core
        drawCircle(
            color = Color(0xFFFFE082).copy(alpha = 0.85f),
            radius = minDim * 0.04f,
            center = center
        )

        // Relativistic Einstein Ring (lensed background galaxy arcs)
        drawCircle(
            color = Color.Cyan.copy(alpha = 0.75f),
            radius = einsteinR,
            center = center,
            style = Stroke(width = 2.5f)
        )

        // Lensed shear arcs orbiting around Einstein radius
        for (i in 0 until 6) {
            val angleRad = (flux * 2.0 * PI) + (i * PI / 3.0)
            val px = center.x + cos(angleRad).toFloat() * einsteinR
            val py = center.y + sin(angleRad).toFloat() * einsteinR
            drawCircle(
                color = Color(0xFFCE93D8).copy(alpha = 0.75f),
                radius = 3.5f,
                center = Offset(px, py)
            )
        }
    }
}
