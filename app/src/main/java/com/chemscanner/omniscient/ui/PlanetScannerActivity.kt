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
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.chemscanner.omniscient.ui.viewmodels.PlanetScannerViewModel
import com.planetscanner.app.data.models.Planet
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class PlanetScannerActivity : AppCompatActivity() {

    private val viewModel: PlanetScannerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val planetName = intent.getStringExtra("PLANET_DATA")
        if (planetName != null) {
            viewModel.loadSpecificPlanet(planetName)
        }

        setContent {
            PlanetScannerScreen(viewModel, onBack = { finish() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanetScannerScreen(viewModel: PlanetScannerViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "planet")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(animation = tween(2200), repeatMode = RepeatMode.Reverse),
        label = "pulse"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "PLANETARY ASTROPHYSICS SCANNER",
                        color = Color(0xFF4DB6AC),
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("planet_scanner_back_button")) {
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
            // 1. Target Selector (Discovered NASA Exoplanets + Solar System)
            if (uiState.availablePlanets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.availablePlanets.forEach { planet ->
                        val isSelected = uiState.detectedPlanet?.name == planet.name
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.selectPlanet(planet) },
                            color = if (isSelected) Color(0xFF4DB6AC) else Color.White.copy(alpha = 0.06f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isSelected) Color.Cyan else Color.White.copy(alpha = 0.15f))
                        ) {
                            Text(
                                text = planet.name,
                                color = if (isSelected) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // 2. Orbital Planet Visualizer (honest atmospheric glow — no fake green biosignature dots)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.radialGradient(listOf(Color(0xFF002B2B), Color.Black)))
                    .border(1.dp, Color(0xFF4DB6AC).copy(0.3f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                PlanetOrbitalCanvas(uiState.detectedPlanet, pulse)
                if (uiState.isLoading) {
                    CircularProgressIndicator(color = Color(0xFF4DB6AC))
                }
            }

            // 3. Planetary Data Panel
            val planet = uiState.detectedPlanet
            if (planet != null) {
                PlanetDataPanel(planet)

                // 4. Real NASA Fact Sheet / TAP Spectroscopy Query
                SpectroscopicPanel(
                    isProgress = uiState.isBiopsyInProgress,
                    onStart = { viewModel.runGeologicalBiopsy() }
                )

                if (uiState.aiBiopsyReport != null) {
                    BiosignatureReportPanel(uiState.aiBiopsyReport!!)

                    Button(
                        onClick = { viewModel.transmitDataToNasa() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("planet_notarize_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1976D2), contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !uiState.isTransmitting
                    ) {
                        if (uiState.isTransmitting) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text("NOTARIZEAZĂ RAPORT LOCAL (SHA-256)", fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }

                    if (uiState.transmissionHash != null) {
                        Text(
                            "HASH SHA-256 LOCAL: ${uiState.transmissionHash}",
                            color = Color.Cyan,
                            fontSize = 9.sp,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
            } else {
                Surface(color = Color.White.copy(0.05f), shape = RoundedCornerShape(16.dp)) {
                    Text(
                        "Nicio planetă selectată. Scanează o exoplanetă din Exo-Surveyor sau selectează una din lista de mai sus.",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun PlanetOrbitalCanvas(planet: Planet?, pulse: Float) {
    Canvas(modifier = Modifier.size(190.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.34f

        val bodyColor = when {
            planet == null -> Color.DarkGray
            planet.temperature > 150 -> Color(0xFFB71C1C)
            planet.temperature < -30 -> Color(0xFF1565C0)
            else -> Color(0xFF00695C)
        }

        drawCircle(
            brush = Brush.radialGradient(listOf(bodyColor.copy(alpha = 0.35f), Color.Transparent), center = center, radius = radius * 1.45f * pulse),
            radius = radius * 1.45f * pulse,
            center = center
        )
        drawCircle(color = bodyColor, radius = radius, center = center)
        drawCircle(Color(0xFF4DB6AC).copy(0.5f), radius = radius, center = center, style = Stroke(1.5f))
    }
}

@Composable
fun PlanetDataPanel(planet: Planet) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White.copy(0.05f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFF4DB6AC).copy(0.25f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Public, contentDescription = null, tint = Color(0xFF4DB6AC), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(planet.name.uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
            }

            Text(planet.summary, color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                PlanetStat("TIP", planet.type)
                PlanetStat("GRAVITAȚIE", "${"%.2f".format(planet.gravity)} g")
                PlanetStat("TEMP.", "${planet.temperature.toInt()} °C")
            }

            Spacer(Modifier.height(12.dp))
            Text("COMPOZIȚIE ATMOSFERICĂ CUNOSCUTĂ:", color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (planet.atmosphere.isEmpty()) {
                    Text("Nemăsurată încă (necesită spectru JWST)", color = Color(0xFFFFD54F), fontSize = 10.sp)
                } else {
                    planet.atmosphere.forEach { gas ->
                        Surface(color = Color(0xFF4DB6AC).copy(0.14f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                gas,
                                color = Color(0xFF4DB6AC),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlanetStat(label: String, value: String) {
    Column {
        Text(label, color = Color.Gray, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
fun SpectroscopicPanel(isProgress: Boolean, onStart: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF001A1A),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF4DB6AC).copy(0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("ANALIZĂ ASTROFIZICĂ & INDEX E.S.I. (NASA)", color = Color(0xFF4DB6AC), fontSize = 10.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(10.dp))

            if (isProgress) {
                LinearProgressIndicator(
                    color = Color(0xFF4DB6AC),
                    trackColor = Color.White.copy(0.08f),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Interogare NASA TAP / Fact Sheet...", color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
            } else {
                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("planet_spectroscopy_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4DB6AC), contentColor = Color.Black),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("CALCULEAZĂ PROFIL NASA & E.S.I.", fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
fun BiosignatureReportPanel(aiReport: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF061614),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFF4DB6AC).copy(0.4f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DoneAll, contentDescription = null, tint = Color(0xFF69F0AE), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "RAPORT ASTROFIZIC VERIFICAT",
                    color = Color(0xFF69F0AE),
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = Color.White.copy(0.1f))
            Spacer(Modifier.height(8.dp))
            Text(aiReport, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}
