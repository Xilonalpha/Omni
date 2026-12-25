package com.chemscanner.omniscient.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.Qubit
import com.chemscanner.omniscient.ui.viewmodels.QuantumHubViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class QuantumHubActivity : AppCompatActivity() {

    private val viewModel: QuantumHubViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            QuantumHubScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuantumHubScreen(
    viewModel: QuantumHubViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "QUANTUM STATEVECTOR LAB (4-QUBIT)",
                            color = Color(0xFF00E5FF),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "SIMULATOR UNITAR ψ ∈ ℂ¹⁶ • PORȚI H, X, Z, CNOT",
                            color = Color(0xFFB388FF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("quantum_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.resetProcessor() }, modifier = Modifier.testTag("quantum_reset_btn")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset registru", tint = Color.Cyan)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF05070E))
            )
        },
        containerColor = Color(0xFF05070E)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 4-QUBIT MARGINAL PROBABILITIES SELECTOR
            Text(
                "REGISTRU QUBIȚI (SELECTAT: q${uiState.selectedQubit})",
                color = Color.Cyan.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.qubits.forEach { qubit ->
                    QubitCard(
                        qubit = qubit,
                        isSelected = uiState.selectedQubit == qubit.id,
                        onClick = { viewModel.selectQubit(qubit.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2. UNITARY GATES CONTROLS
            Text(
                "PORȚI UNITARE PE q${uiState.selectedQubit}",
                color = Color(0xFFB388FF),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GateButton("H", Color(0xFF00E5FF), Modifier.weight(1f).testTag("gate_h")) { viewModel.applyHadamard() }
                GateButton("X", Color(0xFFFF4081), Modifier.weight(1f).testTag("gate_x")) { viewModel.applyPauliX() }
                GateButton("Z", Color(0xFFFFD740), Modifier.weight(1f).testTag("gate_z")) { viewModel.applyPauliZ() }
                GateButton("CNOT", Color(0xFFB388FF), Modifier.weight(1.2f).testTag("gate_cnot")) { viewModel.applyCnot() }
            }

            // 3. ENTANGLEMENT PRESETS & BORN MEASUREMENT
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.prepareBellState() },
                    modifier = Modifier.weight(1f).testTag("preset_bell"),
                    border = BorderStroke(1.dp, Color(0xFFB388FF)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("BELL |Φ+⟩", color = Color(0xFFB388FF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { viewModel.prepareGhzState() },
                    modifier = Modifier.weight(1f).testTag("preset_ghz"),
                    border = BorderStroke(1.dp, Color.Cyan),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("GHZ 4q", color = Color.Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { viewModel.measureAll() },
                    modifier = Modifier.weight(1.1f).testTag("quantum_measure_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676), contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("MĂSOARĂ", fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }

            if (uiState.lastMeasurementBits != null) {
                Surface(
                    color = Color(0xFF00E676).copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF00E676).copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "ULTIMUL COLAPS PROIECTIV BORN: |${uiState.lastMeasurementBits}⟩",
                        color = Color(0xFF69F0AE),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // 4. 16-STATE BORN PROBABILITY HISTOGRAM
            Surface(
                color = Color(0xFF0C1220),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "DISTRIBUȚIE PROBABILITĂȚI BORN |α|² (16 STĂRI)",
                        color = Color.Cyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                    val activeStates = uiState.basisProbabilities.filter { it.probability > 0.0005 }
                    activeStates.forEach { state ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "|${state.bitstring}⟩",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(52.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.07f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(state.probability.toFloat().coerceIn(0f, 1f))
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF00E5FF))
                                )
                            }
                            Text(
                                "${"%.1f".format(state.probability * 100)}%",
                                color = Color.Cyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(46.dp)
                            )
                        }
                    }
                }
            }

            // 5. GATE HISTORY LOG
            Surface(
                color = Color.White.copy(alpha = 0.04f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("ISTORIC CIRCUIT:", color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = uiState.gateLog.joinToString(" → "),
                        color = Color.LightGray,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            // 6. AI QUANTUM EXPLANATION
            Button(
                onClick = { viewModel.explainCircuitWithAi() },
                enabled = !uiState.isComputing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("quantum_explain_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF), contentColor = Color.White),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (uiState.isComputing) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("EXPLICĂ STAREA CUANTICĂ AI", fontWeight = FontWeight.Black, fontSize = 12.sp)
            }

            if (uiState.quantumAnalysis != null) {
                Surface(
                    color = Color(0xFF0F1326),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF7C4DFF).copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.quantumAnalysis!!,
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
private fun QubitCard(
    qubit: Qubit,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        isSelected -> Color(0xFF00E5FF)
        qubit.isEntangled -> Color(0xFFB388FF)
        else -> Color.White.copy(alpha = 0.14f)
    }
    Surface(
        modifier = modifier.clickable { onClick() },
        color = if (isSelected) Color(0xFF00E5FF).copy(alpha = 0.12f) else Color(0xFF0D1422),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "q${qubit.id}",
                color = if (isSelected) Color.Cyan else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "|0⟩ ${(qubit.prob0 * 100).toInt()}%",
                color = Color(0xFF80D8FF),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "|1⟩ ${(qubit.prob1 * 100).toInt()}%",
                color = Color(0xFFFF80AB),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            if (qubit.isEntangled) {
                Text("ENTANGLED", color = Color(0xFFB388FF), fontSize = 8.sp, fontWeight = FontWeight.Black)
            } else if (qubit.lastMeasured != null) {
                Text("M=${qubit.lastMeasured}", color = Color(0xFF69F0AE), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun GateButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color.copy(alpha = 0.2f), contentColor = color),
        border = BorderStroke(1.dp, color),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 6.dp)
    ) {
        Text(label, fontWeight = FontWeight.Black, fontSize = 13.sp)
    }
}
