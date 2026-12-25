package com.chemscanner.omniscient.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.NeuroBioViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class NeuroBioActivity : AppCompatActivity() {

    private val viewModel: NeuroBioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NeuroBioScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeuroBioScreen(
    viewModel: NeuroBioViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var requestText by remember { mutableStateOf("") }
    val amber = Color(0xFFFFAB40)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "NEURO-BIO ARCHITECT",
                            color = amber,
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        val neuron = uiState.currentNeuron
                        Text(
                            if (neuron != null) "${neuron.region} • V_rest = -70 mV • Complexitate ${neuron.synapseComplexity}/10"
                            else "MODELARE CIRCUITE NEURONALE",
                            color = Color.White.copy(0.6f),
                            fontSize = 9.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF0A0806))
            )
        },
        containerColor = Color(0xFF0A0806)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("SELECTEAZĂ MODEL NEURONAL", color = Color.White.copy(0.65f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(uiState.availableNeurons) { neuron ->
                    val isSelected = uiState.currentNeuron?.id == neuron.id
                    Surface(
                        onClick = { viewModel.selectNeuron(neuron) },
                        color = if (isSelected) amber.copy(0.20f) else Color.White.copy(0.05f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isSelected) amber else Color.White.copy(0.16f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp).width(120.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Adjust, contentDescription = null, tint = if (isSelected) amber else Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(neuron.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("${neuron.type} • ${neuron.region}", color = Color.White.copy(0.55f), fontSize = 8.sp, maxLines = 1)
                        }
                    }
                }
            }

            // Experiment presets
            if (uiState.experiments.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.experiments) { exp ->
                        AssistChip(
                            onClick = { requestText = "${exp.title}: ${exp.objective}" },
                            label = { Text(exp.title, fontSize = 10.sp, color = Color.White) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = requestText,
                onValueChange = { requestText = it },
                label = { Text("Obiectiv circuit neuronal (ex. Plasticitate LTP hipocampală)", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = amber,
                    unfocusedBorderColor = Color.White.copy(0.22f),
                    cursorColor = amber,
                    focusedLabelColor = amber,
                    unfocusedLabelColor = Color.White.copy(0.55f)
                ),
                textStyle = TextStyle(color = Color.White, fontSize = 12.sp)
            )

            // Status / Export feedback
            uiState.statusMessage?.let { msg ->
                Text(msg, color = Color(0xFF00E676), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }

            // Generated blueprint area
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    uiState.isGenerating -> {
                        Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = amber)
                            Spacer(Modifier.height(12.dp))
                            Text("PROIECTARE CIRCUIT SINAPTIC...", color = amber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    uiState.aiNeuralDesign != null -> {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = Color(0xFF14100B),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, amber.copy(0.35f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp).verticalScroll(rememberScrollState())) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Architecture, contentDescription = null, tint = amber, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "BLUEPRINT SINAPTIC (${uiState.notaryHash?.take(8) ?: "LOCAL"})",
                                        color = amber,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(uiState.aiNeuralDesign!!, color = Color.White, fontSize = 12.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                    else -> {
                        Icon(
                            Icons.Default.Hub,
                            contentDescription = null,
                            tint = Color.White.copy(0.08f),
                            modifier = Modifier.size(120.dp).align(Alignment.Center)
                        )
                    }
                }
            }

            // Action Buttons (Generate + REAL A4 PDF Export)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { viewModel.generateNeuralNetwork(requestText) },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = amber),
                    enabled = !uiState.isGenerating && requestText.isNotBlank()
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = Color.Black)
                    Spacer(Modifier.width(8.dp))
                    Text("GENEREAZĂ CIRCUIT", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }

                if (uiState.isExportReady) {
                    IconButton(
                        onClick = {
                            viewModel.exportCurrentDesign { file ->
                                val msg = if (file != null) "PDF exportat: ${file.name}" else "Export PDF eșuat."
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .background(Color.White.copy(0.12f), RoundedCornerShape(14.dp))
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF", tint = Color.White)
                    }
                }
            }
        }
    }
}
