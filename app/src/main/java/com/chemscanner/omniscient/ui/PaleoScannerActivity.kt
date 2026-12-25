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
import androidx.compose.material.icons.filled.AutoAwesome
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
import com.chemscanner.omniscient.ui.viewmodels.PaleoScannerViewModel
import com.chemscanner.omniscient.ui.viewmodels.RadiometricIsotope
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class PaleoScannerActivity : AppCompatActivity() {

    private val viewModel: PaleoScannerViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PaleoScannerScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaleoScannerScreen(
    viewModel: PaleoScannerViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentEra = uiState.eraData.getOrNull(uiState.currentEraIndex)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "ATLAS PALEONTOLOGIE & DATARE",
                            color = Color(0xFFFFCA28),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "STRATIGRAFIE ICS + GEOCARBSULF + IZOTOPI",
                            color = Color(0xFFA5D6A7),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("paleo_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF0A0906))
            )
        },
        containerColor = Color(0xFF0A0906)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. ICS GEOLOGICAL ERA SELECTOR
            Text(
                "PERIOADE GEOLOGICE (ICS)",
                color = Color(0xFFFFCA28),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.eraData.forEachIndexed { index, era ->
                    FilterChip(
                        selected = index == uiState.currentEraIndex,
                        onClick = { viewModel.changeEra(index) },
                        label = { Text(era.name, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.06f),
                            labelColor = Color.White,
                            selectedContainerColor = Color(0xFFFFCA28).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFFFCA28)
                        )
                    )
                }
            }

            // 2. SELECTED ERA DETAILS & PALEOATMOSPHERE
            if (currentEra != null) {
                Surface(
                    color = Color(0xFF15120B),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFFFFCA28).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(currentEra.name, color = Color(0xFFFFCA28), fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Text(
                                currentEra.intervalMa,
                                color = Color.Cyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Text(currentEra.description, color = Color(0xFFE5E7EB), fontSize = 13.sp, lineHeight = 18.sp)

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            PaleoMetric("O₂ Atmosferic", "${"%.1f".format(currentEra.o2Percent)}%", Color(0xFF81C784))
                            PaleoMetric("CO₂ (GEOCARBSULF)", "${currentEra.co2Ppm} ppm", Color(0xFFFF8A65))
                            PaleoMetric("T Medie Globală", "${"%.1f".format(currentEra.meanGlobalTempC)} °C", Color(0xFFFFCA28))
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        Text("Floră: ${currentEra.flora.joinToString(" • ")}", color = Color(0xFFA5D6A7), fontSize = 12.sp)
                        Text("Faună: ${currentEra.fauna.joinToString(" • ")}", color = Color(0xFFFFCC80), fontSize = 12.sp)
                        Surface(
                            color = Color.White.copy(alpha = 0.05f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Eveniment stratigrafic cheie: ${currentEra.keyEvent}",
                                color = Color.White,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            // 3. EXACT EXPONENTIAL RADIOMETRIC DATING CALCULATOR
            Surface(
                color = Color(0xFF0E141B),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "CALCULATOR DATARE RADIOMETRICĂ",
                        color = Color.Cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Text(
                        "Legea dezintegrării: t = −T½ · ln(N / N₀) / ln(2)",
                        color = Color.Gray,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RadiometricIsotope.entries.forEach { isotope ->
                            FilterChip(
                                selected = uiState.selectedIsotope == isotope,
                                onClick = { viewModel.selectIsotope(isotope) },
                                label = { Text(isotope.name, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color.White.copy(alpha = 0.06f),
                                    labelColor = Color.White,
                                    selectedContainerColor = Color.Cyan.copy(alpha = 0.25f),
                                    selectedLabelColor = Color.Cyan
                                )
                            )
                        }
                    }
                    Text(
                        uiState.selectedIsotope.label,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Izotop părinte rămas (N/N₀)", color = Color.LightGray, fontSize = 12.sp)
                        Text(
                            "${"%.1f".format(uiState.remainingParentPercent)}%",
                            color = Color.Cyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Slider(
                        value = uiState.remainingParentPercent,
                        onValueChange = { viewModel.updateParentPercent(it) },
                        valueRange = 0.5f..99.5f,
                        colors = SliderDefaults.colors(thumbColor = Color.Cyan, activeTrackColor = Color.Cyan)
                    )
                    Surface(
                        color = Color.Cyan.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("VÂRSTĂ CALCULATĂ:", color = Color.LightGray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                uiState.calculatedAgeText,
                                color = Color.Cyan,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // 4. AI PALEONTOLOGY REPORT BUTTON
            Button(
                onClick = { viewModel.startDeepScan() },
                enabled = !uiState.isScanning,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("paleo_report_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFCA28), contentColor = Color.Black),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (uiState.isScanning) {
                    CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("SINTEZĂ PALEONTOLOGICĂ AI", fontWeight = FontWeight.Black, fontSize = 12.sp)
            }

            if (uiState.aiHistoricalReport != null) {
                Surface(
                    color = Color(0xFF17130B),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFFFCA28).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.aiHistoricalReport!!,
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
private fun PaleoMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.Gray, fontSize = 10.sp)
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight.Black)
    }
}
