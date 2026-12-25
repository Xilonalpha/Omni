package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Hub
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.AIConsciousnessViewModel
import com.chemscanner.omniscient.ui.viewmodels.NeuralLink
import com.chemscanner.omniscient.ui.viewmodels.NeuralNode
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class AIConsciousnessActivity : AppCompatActivity() {

    private val viewModel: AIConsciousnessViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AIConsciousnessScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AIConsciousnessScreen(
    viewModel: AIConsciousnessViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "consciousness")
    val brainPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
        label = "pulse"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "AI TELEMETRY & CORE LAB",
                            color = Color(0xFFFFEB3B),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            uiState.activeBackendLabel,
                            color = Color.Cyan,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ai_core_back_button")) {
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
            // 1. Normalized Responsive Module Activity Graph
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF070703))
                    .border(1.dp, Color(0xFFFFEB3B).copy(0.28f), RoundedCornerShape(22.dp))
            ) {
                NeuralNetworkCanvas(uiState.nodes, uiState.links, brainPulse)

                Column(modifier = Modifier.align(Alignment.TopStart).padding(14.dp)) {
                    Text("STARE NUCLEU:", color = Color(0xFFFFEB3B), fontSize = 9.sp, fontWeight = FontWeight.Black)
                    Text(
                        uiState.activeThoughtStream,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // 2. Real Device & App Telemetry Cards
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TelemetryCard("SCANĂRI ROOM", "${uiState.totalScansCount}", Color.Cyan, Modifier.weight(1f))
                TelemetryCard("EVENIMENTE", "${uiState.totalEventsCount}", Color(0xFFFFEB3B), Modifier.weight(1f))
                TelemetryCard("MEMORIE JVM", "${uiState.heapUsedMb}/${uiState.heapMaxMb} MB", Color(0xFF69F0AE), Modifier.weight(1f))
            }

            // 3. Real Module Activity Breakdown
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White.copy(alpha = 0.04f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFFFEB3B).copy(alpha = 0.22f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ACTIVITATE REALĂ PE DOMENII (EVENIMENTE LOGATE)", color = Color(0xFFFFEB3B), fontSize = 9.sp, fontWeight = FontWeight.Black)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.nodes.take(3).forEach { node ->
                            Text(
                                "${node.label}: ${node.eventCount}",
                                color = Color.LightGray,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.nodes.drop(3).forEach { node ->
                            Text(
                                "${node.label}: ${node.eventCount}",
                                color = Color.LightGray,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 4. Action Buttons
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { viewModel.evolveNetwork() },
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("ai_core_audit_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFEB3B), contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !uiState.isEvolving && !uiState.isSingularityProcessing
                ) {
                    if (uiState.isEvolving) {
                        CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("AUDIT SISTEM", fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }

                Button(
                    onClick = { viewModel.initiateSingularityConvergence() },
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("ai_core_synthesis_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !uiState.isEvolving && !uiState.isSingularityProcessing
                ) {
                    if (uiState.isSingularityProcessing) {
                        CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SINTEZĂ SCANĂRI", fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }

            // 5. Scrollable AI Diagnostics / Synthesis Report
            val reportText = uiState.existenceReport ?: uiState.aiPhilosophyReport
            if (reportText != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White.copy(0.05f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFFFEB3B).copy(alpha = 0.3f))
                ) {
                    Text(
                        text = reportText,
                        color = Color.White.copy(alpha = 0.92f),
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
private fun TelemetryCard(label: String, value: String, accent: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Color.Gray, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun NeuralNetworkCanvas(nodes: List<NeuralNode>, links: List<NeuralLink>, pulse: Float) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        fun toScreen(norm: Offset): Offset = Offset(norm.x * w, norm.y * h)

        links.forEach { link ->
            val fromNode = nodes.getOrNull(link.fromId)
            val toNode = nodes.getOrNull(link.toId)
            if (fromNode != null && toNode != null) {
                drawLine(
                    color = Color(0xFFFFEB3B).copy(alpha = (0.18f + 0.35f * link.strength).coerceAtMost(0.75f)),
                    start = toScreen(fromNode.position),
                    end = toScreen(toNode.position),
                    strokeWidth = 2f
                )
            }
        }

        nodes.forEach { node ->
            val pos = toScreen(node.position)
            val glowRadius = (26f + 24f * node.activation) * pulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFEB3B).copy(alpha = 0.35f * node.activation), Color.Transparent),
                    center = pos,
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = pos
            )
            drawCircle(
                color = if (node.eventCount > 0) Color.Cyan else Color.White,
                radius = 5.5f + node.activation * 2.5f,
                center = pos
            )
        }
    }
}
