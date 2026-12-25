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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FlashOn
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
import com.chemscanner.omniscient.ui.viewmodels.Particle
import com.chemscanner.omniscient.ui.viewmodels.QuantumColliderViewModel
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@AndroidEntryPoint
class QuantumColliderActivity : AppCompatActivity() {
    private val viewModel: QuantumColliderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            QuantumColliderScreen(viewModel, onBack = { finish() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuantumColliderScreen(viewModel: QuantumColliderViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "particles")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing)),
        label = "rotate"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("LHC PARTICLE SIMULATOR", color = Color(0xFF7C4DFF), fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                        Text(
                            text = if (uiState.isLhcOperational) {
                                "CERN VISTARS LIVE: ${String.format(Locale.US, "%.2f", uiState.realLhcEnergyTev)} TeV"
                            } else {
                                "SIMULATOR EDUCAȚIONAL PDG • CERN VISTARS OFFLINE"
                            },
                            color = if (uiState.isLhcOperational) Color(0xFF00E676) else Color(0xFFFFB74D),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("collider_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                actions = {
                    if (uiState.discoveredParticules.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearLog() }, modifier = Modifier.testTag("collider_clear_button")) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Șterge istoric", tint = Color.Gray)
                        }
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
                .padding(14.dp)
        ) {
            // 1. COLLISION CHAMBER VISUALIZER
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.radialGradient(listOf(Color(0xFF1A0033), Color.Black)))
                    .border(1.dp, Color(0xFF7C4DFF).copy(0.35f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                CollisionCanvas(rotation, uiState.isColliding)

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (uiState.lastDiscovery != null) {
                        Text(
                            text = uiState.lastDiscovery!!,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 2. REALISTIC ENERGY CONTROL (0.05 TeV -> 13.6 TeV LHC Run 3)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PhysicsCard("ENERGIE √s", String.format(Locale.US, "%.2f TeV", uiState.selectedEnergyTev), Color.Cyan, Modifier.weight(1f))
                PhysicsCard("COLIZIUNI", "${uiState.totalCollisions}", Color(0xFF00E676), Modifier.weight(1f))
                PhysicsCard("MODEL", "PDG SM", Color(0xFFCE93D8), Modifier.weight(1f))
            }

            Spacer(Modifier.height(10.dp))

            Surface(
                color = Color.White.copy(0.04f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ENERGIE FASCICUL PROTON-PROTON (0.05 – 13.6 TeV)", color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(String.format(Locale.US, "%.2f TeV", uiState.selectedEnergyTev), color = Color.Cyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                    Slider(
                        value = uiState.selectedEnergyTev,
                        onValueChange = { viewModel.updateEnergyTev(it) },
                        valueRange = 0.05f..13.6f,
                        enabled = !uiState.isColliding,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF7C4DFF),
                            activeTrackColor = Color(0xFF7C4DFF)
                        )
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // 3. STANDARD MODEL EVENT FEED
            Text("EVENIMENTE MODEL STANDARD (DATE PDG REALE)", color = Color(0xFF7C4DFF), fontSize = 11.sp, fontWeight = FontWeight.Black)
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                color = Color.White.copy(0.05f),
                shape = RoundedCornerShape(16.dp)
            ) {
                LazyColumn(modifier = Modifier.padding(12.dp)) {
                    if (uiState.discoveredParticules.isEmpty()) {
                        item {
                            Text(
                                "Selectați energia √s și inițiați o simulare p-p. Pragurile cinematice și masele (GeV/c²) sunt valorile reale măsurate (Particle Data Group).",
                                color = Color.Gray,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                    items(uiState.discoveredParticules.reversed()) { particle ->
                        ParticleItem(particle)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 4. TRIGGER BUTTON
            Button(
                onClick = { viewModel.triggerCollision() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("collider_trigger_button"),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF), contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isColliding
            ) {
                if (uiState.isColliding) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.FlashOn, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("SIMULEAZĂ COLIZIUNE PROTON-PROTON", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
fun CollisionCanvas(rotation: Float, isColliding: Boolean) {
    Canvas(modifier = Modifier.size(180.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 3f

        drawCircle(Color(0xFF7C4DFF).copy(0.25f), radius = radius, style = Stroke(2.dp.toPx()))
        drawCircle(Color(0xFF7C4DFF).copy(0.12f), radius = radius * 1.45f, style = Stroke(1.dp.toPx()))

        if (isColliding) {
            val rad = Math.toRadians(rotation.toDouble()).toFloat()
            drawCircle(
                color = Color.Cyan,
                radius = 6f,
                center = Offset(center.x + cos(rad) * radius, center.y + sin(rad) * radius)
            )
            drawCircle(
                color = Color.Magenta,
                radius = 6f,
                center = Offset(center.x + cos(-rad) * radius, center.y + sin(-rad) * radius)
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Color.White.copy(0.5f), Color.Transparent)),
                radius = 22f,
                center = Offset(center.x + radius, center.y)
            )
        }
    }
}

@Composable
fun ParticleItem(particle: Particle) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .padding(vertical = 6.dp)
            .fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(Color(0xFF00E676))
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${particle.name} (${particle.symbol}) • ${particle.discoveryYear}",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Masă: ${particle.massGev} GeV/c² | Sarcină: ${particle.charge} | Spin: ${particle.spin}",
                color = Color.Cyan,
                fontSize = 10.sp
            )
            Text(
                "Canal dezintegrare: ${particle.decayChannel}",
                color = Color.LightGray,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun PhysicsCard(label: String, value: String, accent: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(0.25f))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = accent.copy(0.8f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}
