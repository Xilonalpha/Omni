package com.chemscanner.omniscient.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.NeuroModulatorViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class NeuroModulatorActivity : AppCompatActivity() {

    private val viewModel: NeuroModulatorViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NeuroModulatorScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeuroModulatorScreen(
    viewModel: NeuroModulatorViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val t = uiState.transmitters

    val profileColor = when {
        uiState.neuralEfficiency >= 0.75f -> Color(0xFF69F0AE)
        uiState.neuralEfficiency >= 0.50f -> Color(0xFFFFD740)
        else -> Color(0xFFFF5252)
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "ECHILIBRU SINAPTIC & NEUROFARMACOLOGIE",
                            color = Color(0xFFB388FF),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "MODEL EDUCAȚIONAL DOPAMINĂ • 5-HT • ACh • GABA",
                            color = Color.Cyan.copy(alpha = 0.8f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("neuromod_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF07060E))
            )
        },
        containerColor = Color(0xFF07060E)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. HOMEOSTASIS & E/I RATIO HEADER CARD
            Surface(
                color = Color(0xFF121022),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, profileColor.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("PROFIL SINAPTIC", color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(uiState.cognitiveProfile, color = profileColor, fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("RAPORT E/I", color = Color.Gray, fontSize = 10.sp)
                            Text(
                                "${"%.2f".format(uiState.eiRatio)}",
                                color = Color.Cyan,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Scor Homeostazie", color = Color.LightGray, fontSize = 12.sp)
                            Text(
                                "${(uiState.neuralEfficiency * 100).toInt()}%",
                                color = profileColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { uiState.neuralEfficiency },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = profileColor,
                            trackColor = Color.White.copy(alpha = 0.1f)
                        )
                    }
                }
            }

            // 2. OPTIONAL SCANNED PRECURSORS FROM ROOM HISTORY (INFORMATIONAL ONLY)
            if (uiState.scannedPrecursors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "PRECURSORI DETECTAȚI ÎN ARHIVA TA DE SCANĂRI:",
                        color = Color.Cyan.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.scannedPrecursors.forEach { precursor ->
                            AssistChip(
                                onClick = {},
                                label = { Text(precursor, color = Color.Cyan, fontSize = 11.sp) },
                                border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.4f))
                            )
                        }
                    }
                }
            }

            // 3. 4 NEUROTRANSMITTER SLIDERS
            Surface(
                color = Color(0xFF0F111E),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0xFFB388FF).copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeuroSliderRow(
                        label = "Dopamină (Căi D1/D2 — Motivație)",
                        value = t.dopamine,
                        accent = Color(0xFFFF4081),
                        onChange = { viewModel.updateDopamine(it) }
                    )
                    NeuroSliderRow(
                        label = "Serotonină (5-HT — Dispoziție & Homeostazie)",
                        value = t.serotonin,
                        accent = Color(0xFFFFD740),
                        onChange = { viewModel.updateSerotonin(it) }
                    )
                    NeuroSliderRow(
                        label = "Acetilcolină (nAChR — Atenție & Memorie)",
                        value = t.acetylcholine,
                        accent = Color(0xFF00E5FF),
                        onChange = { viewModel.updateAcetylcholine(it) }
                    )
                    NeuroSliderRow(
                        label = "GABA (GABA-A — Inhibiție Sinaptică)",
                        value = t.gaba,
                        accent = Color(0xFF69F0AE),
                        onChange = { viewModel.updateGaba(it) }
                    )
                }
            }

            // 4. AI NEUROPHARMACOLOGY ANALYSIS BUTTON
            Button(
                onClick = { viewModel.runNeuralOptimization() },
                enabled = !uiState.isModulating,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("neuromod_analyze_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB388FF), contentColor = Color.Black),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (uiState.isModulating) {
                    CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("ANALIZĂ NEUROFARMACOLOGICĂ AI", fontWeight = FontWeight.Black, fontSize = 12.sp)
            }

            if (uiState.aiNeuroReport != null) {
                Surface(
                    color = Color(0xFF131124),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFB388FF).copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.aiNeuroReport!!,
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
private fun NeuroSliderRow(
    label: String,
    value: Float,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 12.sp)
            Text(
                "${(value * 100).toInt()}%",
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0.05f..1.0f,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
    }
}
