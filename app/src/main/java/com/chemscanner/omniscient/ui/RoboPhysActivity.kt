package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.RoboPhysViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class RoboPhysActivity : AppCompatActivity() {

    private val viewModel: RoboPhysViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RoboPhysScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoboPhysScreen(
    viewModel: RoboPhysViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "ROBOPHYS KINETICS",
                            color = Color(0xFF00B0FF),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            if (uiState.robotDesign.isEmpty()) "ASAMBLARE ROVER"
                            else if (uiState.isStabilityValid) "DINAMICĂ VALIDĂ"
                            else "AVERTISMENT STABILITATE",
                            color = if (uiState.isStabilityValid) Color(0xFF00E676) else Color(0xFFFF5252),
                            fontSize = 9.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.clearDesign() }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Golește", tint = Color.White.copy(0.75f))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF060A10))
            )
        },
        containerColor = Color(0xFF060A10)
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 36.dp.toPx()
                for (i in 0..(size.width / step).toInt()) {
                    drawLine(Color.Cyan.copy(alpha = 0.06f), Offset(i * step, 0f), Offset(i * step, size.height))
                }
                for (i in 0..(size.height / step).toInt()) {
                    drawLine(Color.Cyan.copy(alpha = 0.06f), Offset(0f, i * step), Offset(size.width, i * step))
                }
            }

            Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(scrollState)) {
                Text("MEDIU GRAVITAȚIONAL / MISIUNE", color = Color.White.copy(0.6f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.challenges) { challenge ->
                        val isSelected = uiState.currentChallenge?.id == challenge.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.selectChallenge(challenge) },
                            label = { Text(challenge.title, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF00B0FF),
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                // REAL NEWTONIAN TELEMETRY STRIP
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF0C1420),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF00B0FF).copy(0.25f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            RoboMetric("MASĂ", "${"%.2f".format(uiState.totalRobotMass)} kg", Color.White)
                            RoboMetric("CUPLU", "${"%.1f".format(uiState.totalTorqueNm)} N·m", Color.Cyan)
                            RoboMetric("TRACȚIUNE", "${"%.1f".format(uiState.driveForceN)} N", Color(0xFF00E676))
                            RoboMetric("FRECARE", "${"%.1f".format(uiState.frictionForceN)} N", Color(0xFFFFAB40))
                            RoboMetric("a_max", "${"%.2f".format(uiState.maxAccelMs2)} m/s²", Color.Magenta)
                        }
                        if (uiState.stabilityMessage.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                uiState.stabilityMessage,
                                color = if (uiState.isStabilityValid) Color(0xFF00E676) else Color(0xFFFF5252),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // ASSEMBLY AREA (Tap component to remove)
                Box(
                    modifier = Modifier
                        .heightIn(min = 150.dp, max = 230.dp)
                        .fillMaxWidth()
                        .border(1.dp, Color.White.copy(0.14f), RoundedCornerShape(16.dp))
                        .background(Color.White.copy(0.03f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.robotDesign.isEmpty()) {
                        Text(
                            "APASĂ PE COMPONENTELE DE MAI JOS PENTRU ASAMBLARE",
                            color = Color.White.copy(0.35f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            uiState.robotDesign.forEachIndexed { idx, component ->
                                Surface(
                                    onClick = { viewModel.removeComponentAt(idx) },
                                    modifier = Modifier.fillMaxWidth(0.85f),
                                    color = Color(0xFF00B0FF).copy(0.16f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFF00B0FF).copy(0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${idx + 1}. ${component.name} (${component.mass} kg)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Icon(Icons.Default.Close, contentDescription = "Elimină", tint = Color.White.copy(0.7f), modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text("COMPONENTE DISPONIBILE (APASĂ PENTRU ADĂUGARE)", color = Color.White.copy(0.6f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.availableComponents) { component ->
                        Surface(
                            modifier = Modifier
                                .width(114.dp)
                                .clickable { viewModel.addComponentToRobot(component) },
                            color = Color.White.copy(0.06f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(0.14f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    when (component.type.name) {
                                        "WHEEL" -> Icons.Default.SettingsInputComponent
                                        "SENSOR" -> Icons.Default.Visibility
                                        "ARM" -> Icons.Default.PrecisionManufacturing
                                        "MOTOR" -> Icons.Default.ElectricBolt
                                        else -> Icons.Default.Memory
                                    },
                                    contentDescription = null,
                                    tint = Color(0xFF00B0FF),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(component.name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Text(
                                    buildString {
                                        append("${component.mass} kg")
                                        component.torque?.let { append(" • ${it} N·m") }
                                    },
                                    color = Color.White.copy(0.6f),
                                    fontSize = 8.sp
                                )
                            }
                        }
                    }
                }

                if (uiState.aiOptimizationSuggestion != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        color = Color(0xFF00B0FF).copy(0.10f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF00B0FF).copy(0.35f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("ANALIZĂ INGINERIE AI:", color = Color(0xFF00B0FF), fontSize = 10.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.height(4.dp))
                            Text(uiState.aiOptimizationSuggestion!!, color = Color.White, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                    }
                }

                Button(
                    onClick = { viewModel.optimizeDesignWithAi() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF)),
                    enabled = uiState.robotDesign.isNotEmpty() && !uiState.isAiOptimizing
                ) {
                    if (uiState.isAiOptimizing) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = Color.Black)
                        Spacer(Modifier.width(8.dp))
                        Text("OPTIMIZARE KINETICĂ AI", color = Color.Black, fontWeight = FontWeight.Black)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun RoboMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.White.copy(0.55f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Text(value, color = color, fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}
