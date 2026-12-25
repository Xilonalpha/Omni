package com.chemscanner.omniscient.ui.compose.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chemscanner.omniscient.marrow.repository.AnalysisResult
import com.chemscanner.omniscient.ui.viewmodels.GreenChemistryViewModel
import com.chemscanner.omniscient.ui.viewmodels.PubChemRecord

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GreenChemistryScreen(
    viewModel: GreenChemistryViewModel,
    onBack: () -> Unit
) {
    val analysisResult by viewModel.analysisResult.collectAsStateWithLifecycle()
    val pubChemRecord by viewModel.pubChemRecord.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    var chemicalName by remember { mutableStateOf("") }

    val backgroundGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFF020502), Color(0xFF051005))
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "GREEN CHEMISTRY AUDIT",
                        color = Color.Cyan,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.5.sp
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("green_chem_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Black)
            )
        },
        containerColor = Color.Black
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundGradient)
                .padding(paddingValues)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Black.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("SUBSTANȚĂ CHIMICĂ (PUBCHEM + AUDIT ECO)", color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = chemicalName,
                            onValueChange = { chemicalName = it },
                            placeholder = { Text("ex: Benzene, Acetone, Ethanol, Aspirin...", color = Color.Gray) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("green_chem_input"),
                            textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Cyan,
                                unfocusedBorderColor = Color.DarkGray,
                                cursorColor = Color.Cyan,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = Color.White.copy(0.05f),
                                unfocusedContainerColor = Color.White.copy(0.05f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { viewModel.analyzeChemical(chemicalName) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("green_chem_analyze_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !isLoading && chemicalName.isNotBlank()
                        ) {
                            Text("RULEAZĂ AUDIT PUBCHEM & ECO", fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.Cyan)
                    }
                } else {
                    analysisResult?.let { result ->
                        ModernAnalysisContent(result, pubChemRecord)
                    }
                }
            }
        }
    }
}

@Composable
fun ModernAnalysisContent(result: AnalysisResult, pubChem: PubChemRecord?) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(96.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(Color.Cyan.copy(0.12f), style = Stroke(10f))
                        val score = result.sustainabilityScore.toFloat().coerceIn(0f, 10f)
                        drawArc(
                            color = when {
                                score >= 7f -> Color(0xFF00E676)
                                score >= 4f -> Color(0xFFFFD54F)
                                score > 0f -> Color(0xFFFF5252)
                                else -> Color.Gray
                            },
                            startAngle = -90f,
                            sweepAngle = score * 36f,
                            useCenter = false,
                            style = Stroke(width = 12f)
                        )
                    }
                    Text(
                        text = if (result.sustainabilityScore > 0.0) "${result.sustainabilityScore.toInt()}/10" else "N/A",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                Spacer(Modifier.width(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(result.chemicalName.uppercase(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text("SCOR SUSTENABILITATE CHIMIE VERDE", color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (pubChem != null) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF00E676).copy(0.08f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF00E676).copy(0.3f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Science, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("DATE VERIFICATE NIH PUBCHEM (CID ${pubChem.cid})", color = Color(0xFF00E676), fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                        Text("Formulă: ${pubChem.formula} • Masă molară: ${pubChem.molecularWeight} g/mol", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("IUPAC: ${pubChem.iupacName}", color = Color.LightGray, fontSize = 12.sp)
                        Text("SMILES: ${pubChem.smiles}", color = Color.Cyan, fontSize = 11.sp)
                        if (pubChem.xLogP != null || pubChem.tpsa != null) {
                            Text("XLogP: ${pubChem.xLogP ?: "N/A"} • TPSA: ${pubChem.tpsa ?: "N/A"} Å²", color = Color.Gray, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.Cyan.copy(0.06f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.Cyan.copy(0.25f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Assignment, contentDescription = null, tint = Color.Cyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("RAPORT ECOLOGIC ANA", color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = result.error ?: "Raport indisponibil.",
                        color = Color.LightGray,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }

        item {
            Text("ALTERNATIVE SUSTENABILE", color = Color.Cyan, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
        }

        if (result.greenAlternatives.isEmpty()) {
            item {
                Surface(
                    color = Color.Black.copy(0.8f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(0.12f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Nu au fost returnate alternative structurate. Consultați raportul de mai sus.",
                        color = Color.Gray,
                        modifier = Modifier.padding(16.dp),
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(result.greenAlternatives) { molecule ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Black.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF00E676).copy(alpha = 0.3f))
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Eco, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(molecule.smiles, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(molecule.justification, color = Color.LightGray, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }
        }
    }
}
