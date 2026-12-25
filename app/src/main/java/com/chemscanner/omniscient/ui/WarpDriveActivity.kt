package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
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
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PowerSettingsNew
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
import com.chemscanner.omniscient.ui.viewmodels.WarpDriveViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class WarpDriveActivity : AppCompatActivity() {
    private val viewModel: WarpDriveViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WarpDriveScreen(viewModel, onBack = { finish() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarpDriveScreen(viewModel: WarpDriveViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "warp_field")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(animation = tween(1300), repeatMode = RepeatMode.Reverse),
        label = "pulse"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ALCUBIERRE METRIC LAB", color = Color(0xFFCE93D8), fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                        Text("SIMULATOR TEORETIC RELATIVITATE GENERALĂ (1994)", color = Color.White.copy(0.6f), fontSize = 9.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("warp_back_button")) {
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Alcubierre Metric Curvature Visualizer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF120022), Color.Black)))
                    .border(1.dp, Color(0xFFBA68C8).copy(0.35f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                WarpBubbleCanvas(uiState.isFieldActive, uiState.velocityMultipleC, pulse)
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (uiState.isFieldActive) "MODEL METRIC ACTIV: ${"%.2f".format(uiState.velocityMultipleC)} c" else "MODEL TEORETIC ÎN STANDBY",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp
                    )
                }
            }

            // 2. Verified Gaia/Hipparcos Stellar Target Selector
            Text("ȚINTĂ STELARĂ (GAIA DR3 / HIPPARCOS)", color = Color(0xFFCE93D8), fontSize = 10.sp, fontWeight = FontWeight.Black)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.targets.forEach { star ->
                    val isSelected = uiState.selectedTarget?.name == star.name
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.selectTarget(star) },
                        color = if (isSelected) Color(0xFFBA68C8) else Color.White.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isSelected) Color.Cyan else Color.White.copy(alpha = 0.15f))
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(star.name, color = if (isSelected) Color.Black else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("${"%.2f".format(star.distanceLy)} ly", color = if (isSelected) Color.Black.copy(0.75f) else Color.Gray, fontSize = 9.sp)
                        }
                    }
                }
            }

            // 3. Theoretical Metric Energy & Transit Metrics
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WarpMetricCard("VITEZĂ COORD.", "${"%.2f".format(uiState.velocityMultipleC)} c", Color.Cyan, Modifier.weight(1f))
                WarpMetricCard(
                    "DURATĂ",
                    if (uiState.coordinateTravelDays > 365.25) "${"%.2f".format(uiState.coordinateTravelDays / 365.25)} ani" else "${"%.0f".format(uiState.coordinateTravelDays)} zile",
                    Color(0xFF69F0AE),
                    Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WarpMetricCard("ENERGIE EXOTICĂ", "${"%.2E".format(uiState.negativeEnergyJoules)} J", Color(0xFFFF8A65), Modifier.weight(1f))
                WarpMetricCard("ECHIV. MASE JUPITER", "${"%.2E".format(uiState.equivalentJupiterMasses)} M_J", Color(0xFFFFD54F), Modifier.weight(1f))
            }

            // 4. Metric Parameter Sliders
            Column {
                Text("VITEZĂ BULĂ v_s / c: ${"%.2f".format(uiState.velocityMultipleC)} c", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Slider(
                    value = uiState.velocityMultipleC,
                    onValueChange = { viewModel.setVelocityC(it) },
                    valueRange = 0.1f..10.0f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFBA68C8), activeTrackColor = Color(0xFFBA68C8)),
                    modifier = Modifier.testTag("warp_velocity_slider")
                )

                Text("RAZĂ BULĂ R: ${uiState.bubbleRadiusMeters.toInt()} m", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Slider(
                    value = uiState.bubbleRadiusMeters,
                    onValueChange = { viewModel.setBubbleRadius(it) },
                    valueRange = 10f..200f,
                    colors = SliderDefaults.colors(thumbColor = Color.Cyan, activeTrackColor = Color.Cyan)
                )

                Text("GROSIME PERETE Δ: ${"%.1f".format(uiState.wallThicknessMeters)} m", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Slider(
                    value = uiState.wallThicknessMeters,
                    onValueChange = { viewModel.setWallThickness(it) },
                    valueRange = 0.5f..20f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFFFD54F), activeTrackColor = Color(0xFFFFD54F))
                )
            }

            // 5. Action Buttons
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { viewModel.toggleWarpField() },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("warp_toggle_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isFieldActive) Color.Red.copy(0.85f) else Color(0xFFBA68C8),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(if (uiState.isFieldActive) Icons.Default.PowerSettingsNew else Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (uiState.isFieldActive) "OPREȘTE MODEL" else "SIMULEAZĂ BULĂ", fontWeight = FontWeight.Black, fontSize = 11.sp)
                }

                Button(
                    onClick = { viewModel.performMetricAnalysis() },
                    enabled = !uiState.isAnalyzingAi,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("warp_ai_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (uiState.isAnalyzingAi) {
                        CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ANALIZĂ GR AI", fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }

            if (uiState.flightLog != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White.copy(0.05f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFBA68C8).copy(0.35f))
                ) {
                    Text(
                        text = uiState.flightLog!!,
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
fun WarpBubbleCanvas(isActive: Boolean, factor: Float, pulse: Float) {
    Canvas(modifier = Modifier.size(180.dp)) {
        val center = Offset(size.width / 2f, size.height * 0.45f)
        val radius = size.minDimension * 0.24f

        if (isActive) {
            val scale = (factor / 10f).coerceIn(0.1f, 1.0f)
            for (i in 1..5) {
                drawCircle(
                    color = Color(0xFFBA68C8).copy(alpha = 0.45f / i),
                    radius = radius * (1f + i * 0.25f * scale) * pulse,
                    center = center,
                    style = Stroke(2f)
                )
            }
            drawCircle(
                brush = Brush.radialGradient(listOf(Color.White, Color(0xFFBA68C8), Color.Transparent), center = center, radius = radius * 0.7f),
                radius = radius * 0.7f,
                center = center
            )
        } else {
            drawCircle(Color.Gray.copy(0.25f), radius = radius, center = center, style = Stroke(1.5f))
        }
    }
}

@Composable
fun WarpMetricCard(label: String, value: String, accent: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(0.28f))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = accent.copy(0.8f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}
