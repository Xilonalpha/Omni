package com.chemscanner.omniscient.ui.compose.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.marrow.repository.PharmaGenome

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PharmaGenomeScreen(
    state: PharmaGenome,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onSearch: (String) -> Unit,
    onBack: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("PHARMA GENOME", color = Color.Cyan, fontWeight = FontWeight.Black, fontSize = 15.sp)
                        Text("OPEN TARGETS PLATFORM v4", color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("pharma_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Black)
            )
        },
        containerColor = Color(0xFF0A0A0A)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0A0A))
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pharma_search_input"),
                label = { Text("Nume medicament (ex: Aspirin, Ibuprofen, Metformin)", color = Color.Gray) },
                singleLine = true,
                enabled = !isLoading,
                trailingIcon = {
                    IconButton(
                        onClick = { onSearch(searchQuery) },
                        enabled = !isLoading && searchQuery.isNotBlank(),
                        modifier = Modifier.testTag("pharma_search_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.Cyan, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Search, contentDescription = "Caută", tint = Color.Cyan)
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Cyan,
                    unfocusedBorderColor = Color.DarkGray,
                    cursorColor = Color.Cyan,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                "Date publice Open Targets Platform (ChEMBL / FDA FAERS) — exclusiv în scop educațional și de cercetare, nu recomandare medicală.",
                color = Color(0xFFFFB74D),
                fontSize = 11.sp,
                lineHeight = 15.sp
            )

            Spacer(modifier = Modifier.height(18.dp))

            if (errorMessage != null) {
                Surface(
                    color = Color(0xFF2B0B0E),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = Color(0xFFFF8A80),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (state.drugName.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF14181C)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = state.drugName.uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.Yellow,
                            fontWeight = FontWeight.Black
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.DarkGray)

                        Text(
                            text = "Profil clinic: ${state.precisionDosage}",
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Indice semnale FAERS: ${(state.toxicityRisk * 100).toInt()}%",
                            color = if (state.toxicityRisk > 0.5f) Color(0xFFFF8A80) else Color(0xFF00E676),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Text("GENE ȚINTĂ VERIFICATE (HGNC):", fontWeight = FontWeight.Bold, color = Color.Cyan, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        if (state.targetGenes.isEmpty()) {
                            Text("• Nicio genă țintă indexată", color = Color.Gray, fontSize = 13.sp)
                        } else {
                            state.targetGenes.forEach { gene ->
                                Text("• $gene", color = Color.LightGray, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text("MECANISME DE ACȚIUNE:", fontWeight = FontWeight.Bold, color = Color.Cyan, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        state.interactions.forEach { moa ->
                            Text("• $moa", color = Color.LightGray, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
                        }
                    }
                }
            } else if (!isLoading && errorMessage == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Introduceți un medicament pentru interogare live Open Targets.", color = Color.Gray, fontSize = 14.sp)
                }
            }
        }
    }
}
