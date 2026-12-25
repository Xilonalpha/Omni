package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/**
 * STOICHIOMETRY PRO v3.0
 * Deterministic IUPAC molar mass calculator (works 100% offline) + AI equation balancer.
 */
@AndroidEntryPoint
class StoichiometryActivity : AppCompatActivity() {

    @Inject lateinit var globalKnowledge: GlobalKnowledgeRepository
    @Inject lateinit var notary: BlockchainNotaryService
    @Inject lateinit var ttsService: TextToSpeechService
    @Inject lateinit var geminiService: GeminiService

    private val resultState = mutableStateOf<String?>(null)
    private val offlineMolarSummary = mutableStateOf<String?>(null)
    private val isCalculating = mutableStateOf(false)
    private val isNotarized = mutableStateOf(false)

    // Standard IUPAC atomic weights (g/mol)
    private val atomicWeights = mapOf(
        "H" to 1.008, "He" to 4.0026, "Li" to 6.94, "Be" to 9.0122, "B" to 10.81,
        "C" to 12.011, "N" to 14.007, "O" to 15.999, "F" to 18.998, "Ne" to 20.180,
        "Na" to 22.990, "Mg" to 24.305, "Al" to 26.982, "Si" to 28.085, "P" to 30.974,
        "S" to 32.06, "Cl" to 35.45, "Ar" to 39.948, "K" to 39.098, "Ca" to 40.078,
        "Ti" to 47.867, "Cr" to 51.996, "Mn" to 54.938, "Fe" to 55.845, "Co" to 58.933,
        "Ni" to 58.693, "Cu" to 63.546, "Zn" to 65.38, "Br" to 79.904, "Ag" to 107.868,
        "Sn" to 118.71, "I" to 126.904, "Ba" to 137.327, "Pt" to 195.084, "Au" to 196.967,
        "Hg" to 200.592, "Pb" to 207.2, "U" to 238.029
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StoichiometryProScreen(
                onBack = { finish() },
                onCalculate = { equation -> runCalculation(equation) }
            )
        }
    }

    private fun computeOfflineMolarMasses(rawEquation: String): String? {
        val tokens = rawEquation
            .replace("->", "=")
            .replace("→", "=")
            .split("+", "=", " ")
            .map { it.trim().trimStart { ch -> ch.isDigit() } }
            .filter { it.isNotBlank() && it[0].isUpperCase() }
            .distinct()

        val computed = tokens.mapNotNull { formula ->
            val mass = parseFormulaMolarMass(formula) ?: return@mapNotNull null
            String.format(Locale.US, "• %s = %.3f g/mol", formula, mass)
        }
        return if (computed.isNotEmpty()) computed.joinToString("\n") else null
    }

    private fun parseFormulaMolarMass(formula: String): Double? {
        val regex = Regex("""([A-Z][a-z]?)(\d*)""")
        val matches = regex.findAll(formula).toList()
        if (matches.isEmpty()) return null
        val reconstructed = matches.joinToString("") { it.value }
        if (reconstructed != formula) return null

        var total = 0.0
        for (m in matches) {
            val symbol = m.groupValues[1]
            val count = m.groupValues[2].toIntOrNull() ?: 1
            val weight = atomicWeights[symbol] ?: return null
            total += weight * count
        }
        return total
    }

    private fun runCalculation(rawEquation: String) {
        val equation = rawEquation.trim()
        if (equation.isBlank() || isCalculating.value) return

        offlineMolarSummary.value = computeOfflineMolarMasses(equation)
        isCalculating.value = true
        isNotarized.value = false

        lifecycleScope.launch {
            try {
                val prompt = """
                    Efectuează analiza stoechiometrică exactă pentru ecuația/formula: "$equation"
                    1. Echilibrează ecuația chimică (dacă este o reacție).
                    2. Calculează masele molare (g/mol) pentru fiecare specie.
                    3. Explică raportul molar și conservarea masei.
                    Răspunde concis și riguros în limba română.
                """.trimIndent()

                val result = geminiService.generateContent(prompt, "ANA - STOICHIOMETRY")
                if (result.isNotBlank() && !result.startsWith("Eroare", ignoreCase = true)) {
                    resultState.value = result.trim()
                    notary.notarizeDiscovery("STOICHIOMETRY", "Equation: $equation")
                    globalKnowledge.logEvent("STOICHIOMETRY", "Analiză stoechiometrică finalizată: $equation", 3)
                    isNotarized.value = true
                    ttsService.speak("Analiza stoechiometrică a fost finalizată.")
                } else {
                    resultState.value = result.ifBlank {
                        "Serviciul AI nu a răspuns. Masele molare IUPAC au fost calculate local mai sus."
                    }
                }
            } catch (e: Exception) {
                resultState.value = "Eroare la calcul AI: ${e.message ?: "Verificați conexiunea."}"
            } finally {
                isCalculating.value = false
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun StoichiometryProScreen(onBack: () -> Unit, onCalculate: (String) -> Unit) {
        var equation by remember { mutableStateOf("") }
        val scrollState = rememberScrollState()

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("STOICHIOMETRY PRO", color = Color.Cyan, fontWeight = FontWeight.Black, fontSize = 16.sp) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("stoich_back_button")) {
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
                    .padding(18.dp)
                    .verticalScroll(scrollState)
            ) {
                Surface(
                    color = Color.White.copy(0.05f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.Cyan.copy(0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("ECUAȚIE SAU FORMULĂ CHIMICĂ:", color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = equation,
                            onValueChange = { equation = it },
                            placeholder = { Text("ex: H2 + O2 = H2O sau H2SO4", color = Color.Gray) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .testTag("stoich_equation_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Cyan,
                                unfocusedBorderColor = Color.DarkGray,
                                unfocusedTextColor = Color.White,
                                focusedTextColor = Color.White,
                                cursorColor = Color.Cyan
                            )
                        )
                        Button(
                            onClick = { onCalculate(equation) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("stoich_calculate_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                            shape = RoundedCornerShape(10.dp),
                            enabled = !isCalculating.value && equation.isNotBlank()
                        ) {
                            if (isCalculating.value) {
                                CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Calculate, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("CALCULEAZĂ STOECHIOMETRIA", fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                if (offlineMolarSummary.value != null) {
                    Spacer(Modifier.height(16.dp))
                    Text("MASE MOLARE IUPAC (CALCUL LOCAL EXACT):", color = Color(0xFF00E676), fontSize = 10.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = Color(0xFF00E676).copy(0.08f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF00E676).copy(0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = offlineMolarSummary.value!!,
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (resultState.value != null) {
                    Text("ANALIZĂ ȘI ECHILIBRARE AI:", color = Color.Yellow, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = Color.DarkGray.copy(0.3f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color.White.copy(0.12f), RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(resultState.value!!, color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)

                            if (isNotarized.value) {
                                Spacer(Modifier.height(14.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("SALVAT ÎN REGISTRUL LOCAL", color = Color(0xFF00E676), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else if (offlineMolarSummary.value == null) {
                    Text(
                        "Introduceți o formulă sau ecuație chimică pentru calcul exact IUPAC al maselor molare și echilibrare.",
                        color = Color.Gray,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
            }
        }
    }
}
