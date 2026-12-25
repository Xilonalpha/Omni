package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.ColonyShip
import com.chemscanner.omniscient.ui.viewmodels.GalaxyMigrationViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class GalaxyMigrationActivity : AppCompatActivity() {

    private val viewModel: GalaxyMigrationViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GalaxyMigrationScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalaxyMigrationScreen(
    viewModel: GalaxyMigrationViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val selected = uiState.selectedDestination

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "INTERSTELLAR TRANSIT LAB",
                            color = Color(0xFF4FC3F7),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "RELATIVITATE RESTRÂNSĂ • EXOPLANETE NASA",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 9.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("galaxy_back_button")) {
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
            // 1. Selected Mission Relativistic Summary
            if (selected != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White.copy(0.05f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFF4FC3F7).copy(0.35f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(selected.destination.uppercase(), color = Color(0xFF4FC3F7), fontSize = 18.sp, fontWeight = FontWeight.Black)
                        Text(
                            "${"%.2f".format(selected.distanceLy)} ani-lumină • ${selected.sourceLabel}",
                            color = Color.Gray,
                            fontSize = 11.sp
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TransitMetric("TIMP PĂMÂNT", "${"%.1f".format(selected.earthTimeYears)} ani", Color.White, Modifier.weight(1f))
                            TransitMetric("TIMP BORD", "${"%.1f".format(selected.shipTimeYears)} ani", Color(0xFF69F0AE), Modifier.weight(1f))
                            TransitMetric("LORENTZ γ", "%.3f".format(selected.lorentzGamma), Color.Cyan, Modifier.weight(1f))
                        }
                        TransitMetric(
                            "ENERGIE CINETICĂ RELATIVISTĂ (E_k = (γ-1)mc²)",
                            "${"%.2f".format(selected.kineticEnergyEj)} EJ  (~${"%.1f".format(selected.kineticEnergyEj / 600.0)} ani consum global Terra)",
                            Color(0xFFFFD54F),
                            Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 2. Real Physics Sliders (Cruise Velocity β & Payload Mass)
            Column {
                Text(
                    "VITEZĂ CROAZIERĂ: ${"%.2f".format(uiState.cruiseVelocityC)} c (${(uiState.cruiseVelocityC * 299792.458).toInt()} km/s)",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
                Slider(
                    value = uiState.cruiseVelocityC,
                    onValueChange = { viewModel.updateCruiseVelocity(it) },
                    valueRange = 0.05f..0.90f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF4FC3F7), activeTrackColor = Color(0xFF4FC3F7)),
                    modifier = Modifier.testTag("galaxy_velocity_slider")
                )

                Text(
                    "MASĂ SONDĂ / NAVĂ: ${uiState.payloadMassTons.toInt()} tone metrice",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
                Slider(
                    value = uiState.payloadMassTons,
                    onValueChange = { viewModel.updatePayloadMass(it) },
                    valueRange = 10f..10000f,
                    colors = SliderDefaults.colors(thumbColor = Color.Cyan, activeTrackColor = Color.Cyan),
                    modifier = Modifier.testTag("galaxy_mass_slider")
                )
            }

            // 3. Real Exoplanet Targets List
            Text("DESTINAȚII EXOPLANETARE REALE", color = Color.Cyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
            Text(uiState.dataSourceNote, color = Color.Gray, fontSize = 10.sp)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.activeShips.forEach { ship ->
                    ShipCard(
                        ship = ship,
                        isSelected = ship.id == selected?.id,
                        onSelect = { viewModel.selectDestination(ship) }
                    )
                }
            }

            // 4. AI Feasibility Analysis Button
            Button(
                onClick = { viewModel.generateExpansionDirective() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("galaxy_analyze_button"),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4FC3F7), contentColor = Color.Black),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isAnalyzingExpansion && selected != null
            ) {
                if (uiState.isAnalyzingExpansion) {
                    CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Psychology, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("ANALIZĂ FEZABILITATE MISIUNE AI", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }

            if (uiState.missionDirective != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White.copy(0.05f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF4FC3F7).copy(0.3f))
                ) {
                    Text(
                        text = uiState.missionDirective!!,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TransitMetric(label: String, value: String, accent: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.4f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, color = Color.Gray, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(value, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun ShipCard(ship: ColonyShip, isSelected: Boolean, onSelect: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelect() },
        color = if (isSelected) Color(0xFF4FC3F7).copy(0.14f) else Color.White.copy(0.03f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isSelected) Color(0xFF4FC3F7) else Color.White.copy(0.1f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(ship.destination, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("${"%.2f".format(ship.distanceLy)} ani-lumină • ${ship.sourceLabel}", color = Color.Gray, fontSize = 10.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${"%.1f".format(ship.shipTimeYears)} ani bord", color = Color(0xFF69F0AE), fontSize = 11.sp, fontWeight = FontWeight.Black)
                Text("${"%.1f".format(ship.earthTimeYears)} ani Terra", color = Color.Cyan, fontSize = 9.sp)
            }
        }
    }
}
