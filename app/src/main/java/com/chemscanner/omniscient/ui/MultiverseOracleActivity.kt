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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoMode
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.MultiverseOracleViewModel
import com.chemscanner.omniscient.ui.viewmodels.TimelineBranch
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MultiverseOracleActivity : AppCompatActivity() {

    private val viewModel: MultiverseOracleViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MultiverseOracleScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiverseOracleScreen(
    viewModel: MultiverseOracleViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "oraclePulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "pulse"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "MULTIVERSE ORACLE",
                            color = Color(0xFF7C4DFF),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            text = uiState.dominantProbability?.let {
                                "SCENARIU DOMINANT AI: ${(it * 100).toInt()}%"
                            } ?: "ANALIZOR SCENARII DECIZIONALE AI",
                            color = Color.Cyan,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("oracle_back_button")) {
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
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. DECISION TREE VISUALIZER
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF05020C))
                    .border(1.dp, Color(0xFF7C4DFF).copy(0.28f), RoundedCornerShape(22.dp))
            ) {
                TimelineCanvas(
                    timelines = uiState.activeTimelines,
                    progress = if (uiState.isCalculating) 0.5f else 1.0f,
                    pulse = pulse
                )

                if (!uiState.isCalculating && uiState.activeTimelines.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.AutoMode,
                            contentDescription = null,
                            tint = Color(0xFF7C4DFF).copy(0.6f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            uiState.statusMessage,
                            color = Color.Gray,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // 2. PARSED SCENARIO CARDS
            if (uiState.activeTimelines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.activeTimelines.forEach { branch ->
                        Surface(
                            color = Color(branch.color).copy(alpha = 0.08f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(branch.color).copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = branch.title,
                                        color = Color(branch.color),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = branch.description,
                                        color = Color.LightGray,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "${(branch.probability * 100).toInt()}%",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
            }

            // 3. FULL AI REPORT (NON-TRUNCATED)
            if (uiState.errorMessage != null) {
                Surface(
                    color = Color(0xFF2B0B0E),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.errorMessage!!,
                        color = Color(0xFFFF8A80),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else if (!uiState.aiOracleReport.isNullOrBlank()) {
                Surface(
                    color = Color.White.copy(0.05f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF7C4DFF).copy(0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "SINTEZĂ DECIZIONALĂ ANA",
                            color = Color.Cyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = uiState.aiOracleReport!!,
                                color = Color.LightGray,
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        }
                    }
                }
            }

            // 4. DECISION INPUT & ACTION
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF0A0812),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, Color(0xFF7C4DFF).copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        "NOD DECIZIONAL",
                        color = Color.Cyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = uiState.userDecision,
                        onValueChange = { viewModel.onDecisionInput(it) },
                        placeholder = { Text("Ex: Ce se întâmplă dacă schimb domeniul de activitate?", color = Color.Gray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("oracle_decision_input"),
                        textStyle = TextStyle(color = Color.White, fontWeight = FontWeight.Medium),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF7C4DFF),
                            unfocusedBorderColor = Color.DarkGray,
                            cursorColor = Color(0xFF7C4DFF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !uiState.isCalculating,
                        maxLines = 4
                    )

                    Spacer(Modifier.height(14.dp))

                    Button(
                        onClick = { viewModel.executeMultiverseScan() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("oracle_scan_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF)),
                        shape = RoundedCornerShape(12.dp),
                        enabled = uiState.userDecision.isNotBlank() && !uiState.isCalculating
                    ) {
                        if (uiState.isCalculating) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text("ANALIZEAZĂ SCENARIILE", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineCanvas(timelines: List<TimelineBranch>, progress: Float, pulse: Float) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val centerX = w * 0.16f
        val centerY = h * 0.5f

        drawCircle(Color.White, radius = 6f, center = Offset(centerX, centerY))

        if (progress > 0f && timelines.isNotEmpty()) {
            val count = timelines.size
            timelines.forEachIndexed { index, branch ->
                val branchColor = Color(branch.color)
                val normalizedOffset = if (count == 1) 0f else (index.toFloat() / (count - 1) - 0.5f)
                val targetY = centerY + normalizedOffset * (h * 0.65f)
                val endX = centerX + (w * 0.68f * progress)

                val path = Path().apply {
                    moveTo(centerX, centerY)
                    val controlX = centerX + (w * 0.32f)
                    quadraticTo(controlX, targetY, endX, targetY)
                }

                drawPath(
                    path = path,
                    color = branchColor.copy(alpha = (0.75f * pulse).coerceIn(0f, 1f)),
                    style = Stroke(width = (3f + 5f * branch.probability))
                )

                if (progress >= 1.0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(branchColor, Color.Transparent),
                            center = Offset(endX, targetY),
                            radius = (26f + 24f * branch.probability) * pulse
                        ),
                        radius = (26f + 24f * branch.probability) * pulse,
                        center = Offset(endX, targetY),
                        alpha = 0.45f
                    )
                    drawCircle(Color.White, radius = 4.5f, center = Offset(endX, targetY))
                }
            }
        }
    }
}
