package com.chemscanner.omniscient.ui.compose.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chemscanner.omniscient.marrow.services.CernOpenDataRecord
import com.chemscanner.omniscient.ui.viewmodels.CernViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CernMonitoringScreen(
    viewModel: CernViewModel = hiltViewModel(),
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val infiniteTransition = rememberInfiniteTransition(label = "lhc_pulse")

    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
        label = "pulse"
    )

    val statusColor = when {
        uiState.isStableBeams -> Color(0xFF00E676)
        uiState.openDataRecords.isNotEmpty() || uiState.isVistarsReachable -> Color.Cyan
        else -> Color(0xFFFFB74D)
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("CERN LHC & OPEN DATA", fontWeight = FontWeight.Black, letterSpacing = 1.5.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("cern_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi")
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        containerColor = Color.Black
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Brush.verticalGradient(listOf(Color.Black, Color(0xFF0A0515))))
                .padding(16.dp)
        ) {
            // LHC & Open Data Status Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White.copy(0.05f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, statusColor.copy(0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                                .graphicsLayer(alpha = if (uiState.isMonitoring) pulseAlpha else 0.6f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                uiState.isStableBeams -> "LHC STABLE BEAMS"
                                uiState.openDataRecords.isNotEmpty() -> "CERN OPEN DATA CONECTAT"
                                uiState.isMonitoring -> "SINCRONIZARE ACTIVĂ"
                                else -> "STANDBY"
                            },
                            color = statusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(uiState.lhcStatus, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }

            Spacer(Modifier.height(12.dp))

            // Metrics Row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard(
                    label = "ENERGIE LHC (VISTARS)",
                    value = if (uiState.beamEnergy > 0.0) String.format(Locale.US, "%.2f TeV", uiState.beamEnergy) else "N/A",
                    icon = Icons.Default.Bolt,
                    color = Color.Cyan,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "CERN OPEN DATA",
                    value = if (uiState.openDataTotalCount > 0) "${uiState.openDataTotalCount} seturi" else "N/A",
                    icon = Icons.Default.Dataset,
                    color = Color(0xFFCE93D8),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Controls
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.toggleMonitoring(!uiState.isMonitoring) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cern_toggle_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isMonitoring) Color(0xFFC62828) else Color(0xFF2E7D32)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(if (uiState.isMonitoring) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (uiState.isMonitoring) "OPREȘTE LINK" else "START CERN LINK", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { viewModel.runManualAnalysis() },
                    enabled = !uiState.isAnalyzing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cern_analyze_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (uiState.isAnalyzing) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Science, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ANALIZĂ AI", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (!uiState.manualAnalysisReport.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Cyan.copy(0.08f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.Cyan.copy(0.35f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("SINTEZĂ AI CERN", color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 160.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = uiState.manualAnalysisReport!!,
                                color = Color.White,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Real CERN Open Data Feed + Event Log
            Text(
                text = if (uiState.openDataRecords.isNotEmpty()) {
                    "SETURI PUBLICE RECENTE (OPENDATA.CERN.CH)"
                } else {
                    "JURNAL EVENIMENTE CERN"
                },
                color = Color.Gray,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.openDataRecords.isNotEmpty()) {
                    items(uiState.openDataRecords) { rec ->
                        OpenDataRecordCard(rec)
                    }
                } else if (uiState.events.isEmpty()) {
                    item {
                        Text(
                            "Apăsați START CERN LINK pentru a prelua seturile de date publice LHC de pe opendata.cern.ch.",
                            color = Color.Gray,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    items(uiState.events) { event ->
                        EventCard(event.description, event.importance, active = uiState.isMonitoring)
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenDataRecordCard(record: CernOpenDataRecord) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White.copy(0.05f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.5.dp, Color.Cyan.copy(0.25f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(record.experiment, color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text(
                    text = buildString {
                        if (record.collisionEnergy != "N/A") append("${record.collisionEnergy} • ")
                        append(record.datePublished.ifBlank { "#${record.id}" })
                    },
                    color = Color(0xFFCE93D8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(record.title, color = Color.White, fontSize = 12.sp, lineHeight = 17.sp)
            if (record.doi.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text("DOI: ${record.doi}", color = Color.Gray, fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun MetricCard(label: String, value: String, icon: ImageVector, color: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.5.dp, color.copy(0.25f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.height(6.dp))
            Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
            Text(label, color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun EventCard(description: String, importance: Int, active: Boolean = true) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White.copy(if (active) 0.05f else 0.02f),
        shape = RoundedCornerShape(8.dp),
        border = if (active && importance >= 4) BorderStroke(0.5.dp, Color.Red.copy(0.3f)) else null
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(if (active) 6.dp else 4.dp)
                    .clip(CircleShape)
                    .background(if (importance >= 4) Color.Red else Color.Cyan)
                    .graphicsLayer(alpha = if (active) 1f else 0.5f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                description,
                color = if (active) Color.White else Color.White.copy(0.4f),
                fontSize = 11.sp,
                fontWeight = if (active && importance >= 4) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}
