package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.TemporalPhysicsViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class TemporalPhysicsActivity : AppCompatActivity() {

    private val viewModel: TemporalPhysicsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TemporalPhysicsScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemporalPhysicsScreen(
    viewModel: TemporalPhysicsViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var earthYearsInput by remember { mutableStateOf("10") }
    val rel = uiState.relativisticState

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "RELATIVITATE & LORENTZ LAB",
                            color = Color.Magenta,
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "γ = 1 / √(1 - β²)  •  DILATARE TEMPORALĂ EXACTĂ",
                            color = Color.Cyan,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.explainRelativityWithAi("Dilatarea Timpului și Miuoni Atmosferici") },
                        enabled = !uiState.isAiExplaining
                    ) {
                        if (uiState.isAiExplaining) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.Magenta)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = "Explicație AI", tint = Color.Magenta)
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF06040A))
            )
        },
        containerColor = Color(0xFF06040A)
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Subtle Minkowski light-cone rings
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height * 0.35f)
                val beta = uiState.currentVelocityFraction.toFloat()
                for (i in 1..6) {
                    val r = (55 * i).dp.toPx() * (1f + beta * 0.45f)
                    drawCircle(
                        color = Color.Magenta.copy(alpha = 0.08f),
                        radius = r,
                        center = c,
                        style = Stroke(width = 1.5f)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Quick physics presets
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.puzzles) { puzzle ->
                        FilterChip(
                            selected = rel != null && kotlin.math.abs(rel.lorentzFactor - puzzle.targetGamma) < 0.05,
                            onClick = { viewModel.applyTargetGamma(puzzle.targetGamma) },
                            label = { Text("${puzzle.title} (γ=${puzzle.targetGamma.toInt()})", fontSize = 10.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = uiState.currentVelocityFraction >= 0.9998,
                            onClick = { viewModel.updateVelocity(0.9999) },
                            label = { Text("LHC 0.9999c (γ=70.7)", fontSize = 10.sp) }
                        )
                    }
                }

                // Main Lorentz Telemetry Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF100A18),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.Magenta.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "VITEZĂ RELATIVISTĂ: ${"%.4f".format(uiState.currentVelocityFraction * 100.0)}% c",
                            color = Color.Cyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black
                        )
                        Slider(
                            value = uiState.currentVelocityFraction.toFloat(),
                            onValueChange = { viewModel.updateVelocity(it.toDouble()) },
                            valueRange = 0f..0.9999f,
                            colors = SliderDefaults.colors(thumbColor = Color.Cyan, activeTrackColor = Color.Cyan)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TechResultItem("LORENTZ γ", "${"%.4f".format(rel?.lorentzFactor ?: 1.0)}", "×", Color.Magenta)
                            TechResultItem("CONTRACȚIE L/L₀", "${"%.2f".format((rel?.lengthContraction ?: 1.0) * 100.0)}%", "LUNGIME", Color.Cyan)
                            TechResultItem("ENERGIE / kg", "${"%.2f".format(uiState.kineticEnergyPerKgEJ)}", "EJ/kg", Color(0xFFFFAB40))
                        }
                    }
                }

                // Real Atmospheric Muon Decay Verification Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF0A121C),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("VERIFICARE EXPERIMENTALĂ: MIUONI ATMOSFERICI (τ₀ = 2.197 μs)", color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TechResultItem("DURATĂ VIAȚĂ τ", "${"%.2f".format(uiState.muonDilatedLifetimeUs)}", "μs", Color(0xFF00E676))
                            TechResultItem("DISTANȚĂ MEDIE", "${"%.2f".format(uiState.muonMeanFlightKm)}", "km", Color.Yellow)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (uiState.muonMeanFlightKm >= 15.0)
                                "La această viteză, miuonii generați la 15 km altitudine ajung la nivelul mării datorită dilatării timpului!"
                            else
                                "Fără dilatare relativistă (d = 0.66 km), miuonii ar dezintegra înainte de a atinge solul (15 km). Crește γ ≥ 23.",
                            color = Color.White.copy(0.75f),
                            fontSize = 11.sp
                        )
                    }
                }

                // Twin Paradox Exact Calculator
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF100A18),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.HourglassEmpty, contentDescription = null, tint = Color.Magenta, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("PARADOXUL GEMENILOR (Δτ = Δt / γ)", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = earthYearsInput,
                                onValueChange = { earthYearsInput = it },
                                label = { Text("Ani pe Pământ (Δt)", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontWeight = FontWeight.Bold),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Magenta,
                                    unfocusedBorderColor = Color.Gray
                                )
                            )
                            Button(
                                onClick = { viewModel.calculateTwinParadox(earthYearsInput.toDoubleOrNull() ?: 10.0) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Magenta, contentColor = Color.White)
                            ) {
                                Text("CALCULEAZĂ", fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }

                        uiState.twinParadoxResult?.let { res ->
                            Spacer(Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                TechResultItem("VÂRSTĂ CĂLĂTOR", "${"%.2f".format(res.travelerYears)}", "ANI PROPRII", Color.Cyan)
                                TechResultItem("DIFERENȚĂ TIMP", "+${"%.2f".format(res.ageDifference)}", "ANI PĂMÂNT", Color.Magenta)
                            }
                        }
                    }
                }

                // AI Explanation Output
                if (uiState.aiExplanation != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF0A121C),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color.Magenta.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("EXPLICAȚIE FIZICĂ RELATIVISTĂ (AI)", color = Color.Magenta, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.height(6.dp))
                            Text(uiState.aiExplanation!!, color = Color.White, fontSize = 12.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TechResultItem(label: String, value: String, unit: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = color, fontSize = 8.sp, fontWeight = FontWeight.Black)
        Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
        Text(unit, color = Color.Gray, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}
