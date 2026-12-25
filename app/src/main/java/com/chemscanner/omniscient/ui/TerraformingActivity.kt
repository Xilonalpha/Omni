package com.chemscanner.omniscient.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Eco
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.TerraformingViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class TerraformingActivity : AppCompatActivity() {

    private val viewModel: TerraformingViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TerraformingScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerraformingScreen(
    viewModel: TerraformingViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val habColor = when {
        uiState.habitabilityIndex >= 0.70f -> Color(0xFF69F0AE)
        uiState.habitabilityIndex >= 0.35f -> Color(0xFFFFD740)
        else -> Color(0xFFFF7043)
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "CLIMATOLOGIE & TERRAFORMING",
                            color = Color(0xFF69F0AE),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "MODEL RADIATIV STEFAN-BOLTZMANN + EFECT SERĂ τ_IR",
                            color = Color.Cyan.copy(alpha = 0.8f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("terraforming_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF04080D))
            )
        },
        containerColor = Color(0xFF04080D)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. WORLD PRESETS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.presets.forEach { preset ->
                    FilterChip(
                        selected = uiState.selectedPresetId == preset.id,
                        onClick = { viewModel.selectPreset(preset.id) },
                        label = { Text(preset.name, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.06f),
                            labelColor = Color.White,
                            selectedContainerColor = Color(0xFF69F0AE).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFF69F0AE)
                        )
                    )
                }
            }

            // 2. PLANET VISUALIZATION CANVAS
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(185.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF070F19))
                    .border(1.dp, habColor.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            ) {
                PlanetClimateCanvas(
                    tempC = uiState.averageTemperature,
                    vegetation = uiState.vegetationProgress,
                    o2Fraction = uiState.atmosphere.oxygen,
                    pressureBar = uiState.pressureBar
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Text(uiState.planetName, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    Text(
                        "Flux: ${uiState.solarFluxWm2.toInt()} W/m²",
                        color = Color.Cyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                ) {
                    Text(
                        text = "HABITABILITATE ${(uiState.habitabilityIndex * 100).toInt()}%",
                        color = habColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // 3. EXACT RADIATIVE TELEMETRY + STRICTLY CONSERVED GAS MIX (O2 + CO2 + N2 = 100%)
            Surface(
                color = Color(0xFF0C1520),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ClimateStat("T_echilibru", "${"%.1f".format(uiState.equilibriumTempC)} °C", Color.Cyan)
                        ClimateStat("T_suprafață", "${"%.1f".format(uiState.averageTemperature)} °C", habColor)
                        ClimateStat("Presiune", "${"%.3f".format(uiState.pressureBar)} bar", Color(0xFFFFD740))
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ClimateStat("O₂", "${"%.1f".format(uiState.atmosphere.oxygen * 100)}%", Color(0xFF69F0AE))
                        ClimateStat("CO₂", "${"%.1f".format(uiState.atmosphere.co2 * 100)}%", Color(0xFFFF8A65))
                        ClimateStat("N₂", "${"%.1f".format(uiState.atmosphere.nitrogen * 100)}%", Color(0xFF80D8FF))
                        ClimateStat("Biomasă", "${(uiState.vegetationProgress * 100).toInt()}%", Color(0xFFA5D6A7))
                    }
                }
            }

            // 4. RADIATIVE & ATMOSPHERIC SLIDERS
            Surface(
                color = Color(0xFF0B111C),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ClimateSlider(
                        label = "Albedo Planetar (A)",
                        valueText = "${"%.2f".format(uiState.albedo)}",
                        value = uiState.albedo,
                        range = 0.05f..0.85f,
                        accent = Color.Cyan,
                        onChange = { viewModel.updateAlbedo(it) }
                    )
                    ClimateSlider(
                        label = "Adâncime Optică Seră (τ_IR)",
                        valueText = "${"%.2f".format(uiState.greenhouseTau)}",
                        value = uiState.greenhouseTau,
                        range = 0.0f..10.0f,
                        accent = Color(0xFFFF8A65),
                        onChange = { viewModel.updateGreenhouseTau(it) }
                    )
                    ClimateSlider(
                        label = "Presiune Atmosferică (bar)",
                        valueText = "${"%.2f".format(uiState.pressureBar)} bar",
                        value = uiState.pressureBar,
                        range = 0.006f..5.0f,
                        accent = Color(0xFFFFD740),
                        onChange = { viewModel.updatePressureBar(it) }
                    )
                }
            }

            // 5. PHOTOSYNTHESIS STEP & AI PLANETARY ANALYSIS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { viewModel.applyPhotosyntheticStep() },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("terraforming_photo_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF69F0AE), contentColor = Color.Black),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Eco, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("CO₂ → O₂", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
                Button(
                    onClick = { viewModel.requestAiPlanetaryAnalysis() },
                    enabled = !uiState.isProcessing,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                        .testTag("terraforming_ai_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (uiState.isProcessing) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("ANALIZĂ CLIMĂ AI", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }

            if (uiState.aiPlanetaryReport != null) {
                Surface(
                    color = Color(0xFF0C1722),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF69F0AE).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.aiPlanetaryReport!!,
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
private fun ClimateStat(label: String, value: String, color: Color) {
    Column {
        Text(label, color = Color.Gray, fontSize = 10.sp)
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun ClimateSlider(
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
private fun PlanetClimateCanvas(
    tempC: Float,
    vegetation: Float,
    o2Fraction: Float,
    pressureBar: Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) * 0.36f

        // Atmospheric halo scaled by pressure and O2
        val atmAlpha = (pressureBar / 1.5f).coerceIn(0.08f, 0.55f)
        val atmColor = if (o2Fraction > 0.12f) Color(0xFF40C4FF) else Color(0xFFFFAB40)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(atmColor.copy(alpha = atmAlpha), Color.Transparent),
                center = center,
                radius = radius * 1.45f
            ),
            radius = radius * 1.45f,
            center = center
        )

        // Surface color reacts honestly to temperature & biomass
        val baseColor = when {
            tempC < -25f -> Color(0xFF90A4AE)  // Frozen / Martian dust-ice
            tempC > 65f -> Color(0xFFD84315)   // Runaway greenhouse heat
            vegetation > 0.35f -> Color(0xFF2E7D32)
            else -> Color(0xFFB75D3A)          // Arid rocky planet
        }
        val oceanHighlight = if (tempC in 0f..45f && pressureBar >= 0.15f) {
            Color(0xFF0288D1).copy(alpha = 0.7f)
        } else {
            baseColor
        }

        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(oceanHighlight, baseColor, Color(0xFF1A1A1A)),
                start = Offset(center.x - radius, center.y - radius),
                end = Offset(center.x + radius, center.y + radius)
            ),
            radius = radius,
            center = center
        )

        // Polar ice cap if cold or temperate
        if (tempC < 24f) {
            drawCircle(
                color = Color.White.copy(alpha = ((24f - tempC) / 60f).coerceIn(0.15f, 0.75f)),
                radius = radius * 0.25f,
                center = Offset(center.x, center.y - radius * 0.68f)
            )
        }
    }
}
