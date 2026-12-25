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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.HighVelocityLabViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class HighVelocityLabActivity : AppCompatActivity() {

    private val viewModel: HighVelocityLabViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HighVelocityLabScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HighVelocityLabScreen(
    viewModel: HighVelocityLabViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "stars")
    val starAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "alpha"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "RELATIVISTIC VELOCITY LAB",
                            color = Color.Cyan,
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(uiState.statusReport, color = Color.White.copy(0.65f), fontSize = 9.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("velocity_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.resetSimulation() }, modifier = Modifier.testTag("velocity_reset_button")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Resetează", tint = Color.Cyan)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Black.copy(0.85f))
            )
        },
        containerColor = Color.Black
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 1. Relativistic Starfield (forward blueshift tint rises with beta)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val beta = uiState.vehicle.betaC.toFloat().coerceIn(0f, 1f)
                val starColor = Color(
                    red = (1f - beta * 0.65f).coerceIn(0.3f, 1f),
                    green = (1f - beta * 0.2f).coerceIn(0.75f, 1f),
                    blue = 1f
                )
                val scrollPx = (uiState.distanceTraveledLy * 5000.0).toFloat()
                for (i in 0..55) {
                    val x = ((i * 197.3f) % size.width).coerceIn(0f, size.width)
                    val y = ((i * 313.7f + scrollPx) % size.height + size.height) % size.height
                    drawCircle(starColor, radius = 1.5f + beta * 1.2f, center = Offset(x, y), alpha = starAlpha)
                }
            }

            // 2. Relativistic Telemetry HUD & Controls
            Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HudStat("VITEZĂ (β = v/c)", "${"%.5f".format(uiState.vehicle.betaC)} c", Color.Cyan)
                    HudStat("LORENTZ (γ)", "%.4f".format(uiState.vehicle.lorentzFactor), Color(0xFFCE93D8))
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HudStat("DISTANȚĂ REALĂ", "${"%.4f".format(uiState.distanceTraveledLy)} ly", Color(0xFF69F0AE))
                    HudStat("DOPPLER BLUESHIFT", "${"%.2f".format(uiState.vehicle.dopplerBlueshift)}×", Color(0xFFFFD54F))
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HudStat("TIMP BORD (τ)", "${"%.1f".format(uiState.properTimeDays)} zile", Color.White)
                    HudStat("TIMP PĂMÂNT (t)", "${"%.1f".format(uiState.earthTimeDays)} zile", Color(0xFFFF8A65))
                }

                Spacer(Modifier.weight(1f))

                // Proper Acceleration Control + Time Compression Selector
                Text(
                    "ACCELERAȚIE PROPRIE a₀: ${"%.1f".format(uiState.vehicle.properAccelG)} g",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = uiState.vehicle.properAccelG,
                    onValueChange = { viewModel.setProperAccelerationG(it) },
                    valueRange = 0.5f..10.0f,
                    colors = SliderDefaults.colors(thumbColor = Color.Cyan, activeTrackColor = Color.Cyan),
                    modifier = Modifier.testTag("velocity_accel_slider")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "1 zi/s" to 1.0,
                        "30 zile/s" to 30.0,
                        "90 zile/s" to 90.0
                    ).forEach { (label, rate) ->
                        val isSel = uiState.daysPerRealSecond == rate
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.setTimeScale(rate, label) },
                            color = if (isSel) Color.Cyan else Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.4f))
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                                Text(label, color = if (isSel) Color.Black else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // 3. Flight Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.applySteering(-15f) },
                        modifier = Modifier.size(56.dp).background(Color.White.copy(0.1f), CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotește stânga", tint = Color.White)
                    }

                    Button(
                        onClick = { viewModel.toggleEngine() },
                        modifier = Modifier
                            .size(92.dp)
                            .border(2.dp, if (uiState.isEngineActive) Color.Red else Color.Cyan, CircleShape)
                            .testTag("velocity_ignite_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isEngineActive) Color.Red.copy(0.35f) else Color.Cyan.copy(0.3f)
                        )
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(if (uiState.isEngineActive) Icons.Default.Stop else Icons.Default.RocketLaunch, contentDescription = null)
                            Text(if (uiState.isEngineActive) "STOP" else "PORNEȘTE", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    IconButton(
                        onClick = { viewModel.applySteering(15f) },
                        modifier = Modifier.size(56.dp).background(Color.White.copy(0.1f), CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotește dreapta", tint = Color.White)
                    }
                }

                Spacer(Modifier.height(12.dp))
            }

            // 4. Rotatable Spacecraft Indicator
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 110.dp)
                    .size(100.dp),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isEngineActive) {
                    val scale by infiniteTransition.animateFloat(
                        initialValue = 0.9f,
                        targetValue = 1.35f,
                        animationSpec = infiniteRepeatable(tween(450), RepeatMode.Reverse),
                        label = "thrust"
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color.Cyan.copy(0.45f), Color.Transparent)),
                            radius = (size.minDimension / 2f) * scale
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.Navigation,
                    contentDescription = "Navă spațială",
                    modifier = Modifier
                        .size(44.dp)
                        .graphicsLayer(rotationZ = uiState.vehicle.heading),
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
fun HudStat(label: String, value: String, color: Color) {
    Column {
        Text(label, color = color.copy(alpha = 0.8f), fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
    }
}
