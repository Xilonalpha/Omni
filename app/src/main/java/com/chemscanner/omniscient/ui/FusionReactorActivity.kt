package com.chemscanner.omniscient.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PowerSettingsNew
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.FusionReactorViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.cos
import kotlin.math.sin

@AndroidEntryPoint
class FusionReactorActivity : AppCompatActivity() {

    private val viewModel: FusionReactorViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FusionReactorScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FusionReactorScreen(
    viewModel: FusionReactorViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "tokamak")
    val plasmaPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing)),
        label = "plasma_phase"
    )

    val statusColor = when {
        !uiState.isReactorActive -> Color.Gray
        uiState.plasmaBetaPercent > 4.2 -> Color(0xFFFF5252)
        uiState.qFactor >= 1.0 -> Color(0xFF69F0AE)
        else -> Color(0xFFFFAB40)
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "TOKAMAK D-T LAWSON SIMULATOR",
                            color = Color(0xFFFF9100),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "SCALĂ ITER (V=840 m³, P_aux=50 MW) • TROYON β",
                            color = Color.Cyan.copy(alpha = 0.8f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("fusion_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF07060A))
            )
        },
        containerColor = Color(0xFF07060A)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. TOKAMAK PLASMA TORUS CANVAS
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(195.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF100C16))
                    .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            ) {
                TokamakPlasmaCanvas(
                    phase = plasmaPhase,
                    isActive = uiState.isReactorActive,
                    tempMK = uiState.plasmaTempMK,
                    stability = uiState.magneticStability
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = uiState.reactorStatus,
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Text(
                    text = "Q = ${"%.2f".format(uiState.qFactor)}",
                    color = statusColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                )
            }

            // 2. LAWSON & MHD TELEMETRY CARD
            Surface(
                color = Color(0xFF12101B),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        FusionStat("Putere Fuziune", "${"%.1f".format(uiState.fusionPowerMW)} MW", Color(0xFFFF9100))
                        FusionStat("β Plasmă", "${"%.2f".format(uiState.plasmaBetaPercent)}%", if (uiState.plasmaBetaPercent > 3.5) Color(0xFFFF5252) else Color.Cyan)
                        FusionStat("τ_E Confinare", "${"%.2f".format(uiState.confinementTimeSec)} s", Color(0xFF69F0AE))
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        FusionStat(
                            "Produs Triplu n·T·τ_E",
                            "${"%.2e".format(uiState.tripleProductKeVSm3)} keV·s/m³",
                            Color(0xFFFFD740)
                        )
                        FusionStat(
                            "Stabilitate MHD",
                            "${(uiState.magneticStability * 100).toInt()}%",
                            statusColor
                        )
                    }
                }
            }

            // 3. REAL PHYSICAL CONTROL SLIDERS
            Surface(
                color = Color(0xFF10131F),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FusionSliderRow(
                        label = "Câmp Toroidal B₀",
                        valueText = "${"%.2f".format(uiState.magneticFieldTesla)} T",
                        value = uiState.magneticFieldTesla,
                        range = 2.0f..12.0f,
                        accent = Color.Cyan,
                        onChange = { viewModel.updateMagneticField(it) }
                    )
                    FusionSliderRow(
                        label = "Temperatură Plasmă T",
                        valueText = "${"%.0f".format(uiState.plasmaTempMK)} MK",
                        value = uiState.plasmaTempMK,
                        range = 10.0f..250.0f,
                        accent = Color(0xFFFF9100),
                        onChange = { viewModel.updatePlasmaTemp(it) }
                    )
                    FusionSliderRow(
                        label = "Densitate Electronică n_e",
                        valueText = "${"%.2f".format(uiState.electronDensity1e20)}×10²⁰ m⁻³",
                        value = uiState.electronDensity1e20,
                        range = 0.3f..2.0f,
                        accent = Color(0xFFB388FF),
                        onChange = { viewModel.updateDensity(it) }
                    )
                }
            }

            // 4. IGNITE & AI DIAGNOSTIC BUTTONS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { viewModel.toggleReactor() },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("fusion_toggle_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isReactorActive) Color(0xFFFF5252) else Color(0xFFFF9100),
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (uiState.isReactorActive) "OPRIRE" else "PORNIRE D-T",
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = { viewModel.performQuantumDiagnostic() },
                    enabled = !uiState.isDiagnosing,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("fusion_diag_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (uiState.isDiagnosing) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("DIAGNOSTIC AI", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }

            // 5. AI DIAGNOSTIC REPORT
            if (uiState.aiDiagnostic != null) {
                Surface(
                    color = Color(0xFF141120),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF9100).copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.aiDiagnostic!!,
                        color = Color(0xFFE2E8F0),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FusionStat(label: String, value: String, color: Color) {
    Column {
        Text(label, color = Color.Gray, fontSize = 10.sp)
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun FusionSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.LightGray, fontSize = 12.sp)
            Text(valueText, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
    }
}

@Composable
private fun TokamakPlasmaCanvas(phase: Float, isActive: Boolean, tempMK: Float, stability: Float) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = minOf(size.width, size.height) * 0.36f
        val innerR = outerR * 0.45f

        // Toroidal field coils
        for (i in 0 until 12) {
            val angle = Math.toRadians(i * 30.0)
            val start = Offset(
                center.x + (innerR * 0.85f * cos(angle)).toFloat(),
                center.y + (innerR * 0.85f * sin(angle)).toFloat()
            )
            val end = Offset(
                center.x + (outerR * 1.15f * cos(angle)).toFloat(),
                center.y + (outerR * 1.15f * sin(angle)).toFloat()
            )
            drawLine(Color.White.copy(alpha = 0.14f), start, end, strokeWidth = 3f)
        }

        // Plasma glow ring
        val plasmaRadius = (outerR + innerR) / 2f
        val heatFraction = ((tempMK - 10f) / 240f).coerceIn(0f, 1f)
        val plasmaColor = if (!isActive) {
            Color.DarkGray
        } else {
            Color(
                red = 1f,
                green = (0.35f + 0.55f * (1f - heatFraction)).coerceIn(0.2f, 0.9f),
                blue = (0.15f + 0.85f * heatFraction).coerceIn(0.15f, 1f)
            )
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, plasmaColor.copy(alpha = if (isActive) 0.35f else 0.08f), Color.Transparent),
                center = center,
                radius = outerR * 1.15f
            ),
            radius = outerR * 1.15f,
            center = center
        )

        drawCircle(
            color = plasmaColor.copy(alpha = if (isActive) 0.9f else 0.25f),
            radius = plasmaRadius,
            center = center,
            style = Stroke(width = if (isActive) 18f else 8f)
        )

        // Orbiting deuterium/tritium ions along helical field lines
        if (isActive) {
            val wobble = (1f - stability) * 14f
            for (k in 0 until 10) {
                val deg = phase + k * 36f
                val rad = Math.toRadians(deg.toDouble())
                val r = plasmaRadius + sin(rad * 4.0).toFloat() * wobble
                val pos = Offset(
                    center.x + (r * cos(rad)).toFloat(),
                    center.y + (r * sin(rad)).toFloat()
                )
                drawCircle(Color.White, radius = 3.5f, center = pos)
            }
        }
    }
}
