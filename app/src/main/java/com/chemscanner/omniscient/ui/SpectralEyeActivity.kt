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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.SpectralEyeViewModel
import com.chemscanner.omniscient.ui.viewmodels.SpectralWave
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.PI
import kotlin.math.sin

@AndroidEntryPoint
class SpectralEyeActivity : AppCompatActivity() {

    private val viewModel: SpectralEyeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SpectralEyeScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpectralEyeScreen(
    viewModel: SpectralEyeViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "spectrum")
    val waveOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2 * PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing)),
        label = "offset"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "SPECTRAL EYE SENSORS",
                            color = Color(0xFF00E676),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            text = "SENZORI HARDWARE: ${uiState.activeSensors} • ${uiState.anomalyStatus}",
                            color = if (uiState.detectedAnomalies > 0) Color(0xFFFF5252) else Color.Cyan,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("spectral_back_button")) {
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. LIVE HARDWARE OSCILLOSCOPE
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF010502))
                    .border(1.dp, Color(0xFF00E676).copy(0.25f), RoundedCornerShape(24.dp))
            ) {
                SpectralCanvas(uiState.waves, waveOffset)

                Column(modifier = Modifier.padding(18.dp)) {
                    SpectralTelemetryRow(
                        "MAGNETOMETRU",
                        if (uiState.hasMagnetometer) "${"%.1f".format(uiState.emfMicroTesla)} µT" else "INDISPONIBIL",
                        if (uiState.emfMicroTesla > 85f) Color(0xFFFF5252) else Color.Cyan
                    )
                    SpectralTelemetryRow(
                        "VIBRAȚIE",
                        if (uiState.hasAccelerometer) "${"%.3f".format(uiState.vibrationG)} g" else "INDISPONIBIL",
                        Color(0xFFB388FF)
                    )
                    SpectralTelemetryRow(
                        "LUMINĂ",
                        if (uiState.hasLightSensor) "${"%.0f".format(uiState.lightLux)} lx" else "INDISPONIBIL",
                        Color(0xFFFFD54F)
                    )
                    if (uiState.pressureHpa != null) {
                        SpectralTelemetryRow(
                            "BAROMETRU",
                            "${"%.1f".format(uiState.pressureHpa)} hPa",
                            Color(0xFF80CBC4)
                        )
                    }
                    SpectralTelemetryRow(
                        "REȚEA",
                        buildString {
                            append(uiState.networkTransport)
                            if (uiState.networkBandwidthMbps > 0) append(" (${uiState.networkBandwidthMbps} Mbps)")
                            uiState.networkPingMs?.let { append(" • ${it}ms") }
                        },
                        Color(0xFF00E676)
                    )
                }
            }

            // 2. LIVE METRIC CHIPS + CROSS-SENSOR AI AUDIT PANEL
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF0A0D0B),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Color(0xFF00E676).copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Waves, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "TELEMETRIE SENZORI ÎN TIMP REAL",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Text(
                        "Date citite direct de pe senzorii hardware ai telefonului (magnetometru 3-axe, accelerometru, senzor lumină, barometru) și latența reală a rețelei.",
                        color = Color.LightGray,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )

                    Spacer(Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.waves.forEach { wave ->
                            Surface(
                                color = Color(wave.color).copy(0.12f),
                                border = BorderStroke(1.dp, Color(wave.color).copy(0.5f)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = wave.label.ifBlank { wave.type },
                                    color = Color(wave.color),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (uiState.errorMessage != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(uiState.errorMessage!!, color = Color(0xFFFF8A80), fontSize = 12.sp)
                    }

                    if (!uiState.anomalyReport.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = Color.White.copy(0.05f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                        ) {
                            Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                Text(
                                    text = uiState.anomalyReport!!,
                                    color = Color.LightGray,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Button(
                        onClick = { viewModel.performCrossSensorAudit() },
                        enabled = !uiState.isAnalyzing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF00E676),
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("spectral_audit_button")
                    ) {
                        if (uiState.isAnalyzing) {
                            CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Analytics, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("AUDIT AI CROSS-SENZOR", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpectralCanvas(waves: List<SpectralWave>, offset: Float) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        waves.forEachIndexed { index, wave ->
            val color = Color(wave.color)
            val centerY = h * (0.36f + index * 0.16f)

            val path = Path()
            path.moveTo(0f, centerY)

            val amplitude = (42f * wave.intensity).coerceAtMost(h * 0.14f)
            val freqFactor = 0.01f * wave.frequency.coerceIn(0.3f, 4.0f)

            var x = 0f
            while (x <= w) {
                val y = centerY + sin(x * freqFactor + offset + index) * amplitude
                path.lineTo(x, y)
                x += 10f
            }

            drawPath(
                path = path,
                color = color.copy(alpha = 0.55f),
                style = Stroke(width = 2.5f)
            )

            for (i in 0..6) {
                val px = ((offset * 80f + i * (w / 7f)) % w)
                val py = centerY + sin(px * freqFactor + offset + index) * amplitude
                drawCircle(color, radius = 3.5f, center = Offset(px, py), alpha = 0.7f)
            }
        }
    }
}

@Composable
fun SpectralTelemetryRow(label: String, value: String, color: Color) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text("$label: ", color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = color, fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}
