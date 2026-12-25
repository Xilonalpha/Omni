package com.chemscanner.omniscient.ui

import android.content.Context
import android.graphics.Paint
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.BioDigitalSurgeonViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class BioDigitalSurgeonActivity : AppCompatActivity() {

    private val viewModel: BioDigitalSurgeonViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BioDigitalSurgeonScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BioDigitalSurgeonScreen(
    viewModel: BioDigitalSurgeonViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val labelPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 26f
            isAntiAlias = true
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "SIMULATOR IMUNOLOGIE CELULARĂ",
                            color = Color(0xFF69F0AE),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "MOD EDUCAȚIONAL • APĂRARE IMUNITARĂ & NANOVECTORI",
                            color = Color.Cyan.copy(alpha = 0.8f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("bio_surgeon_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF040B0A))
            )
        },
        containerColor = Color(0xFF040B0A)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // HONEST EDUCATIONAL BANNER
            Surface(
                color = Color(0xFF69F0AE).copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFF69F0AE).copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Simulare interactivă educațională — atinge țintele (viruși, bacterii, celule atipice) pentru a trimite vectori imunitari. Nu efectuează diagnostic medical real.",
                    color = Color(0xFFB9F6CA),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }

            // TELEMETRY STRIP
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Color(0xFF0C1816),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("ȚINTE NEUTRALIZATE", color = Color.Gray, fontSize = 10.sp)
                        Text(
                            "${uiState.neutralizedCount} / ${uiState.totalInitialPathogens}",
                            color = Color(0xFF69F0AE),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
                Surface(
                    color = Color(0xFF0C1816),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("INTEGRITATE CELULARĂ", color = Color.Gray, fontSize = 10.sp)
                        Text(
                            "${(uiState.cellIntegrity * 100).toInt()}%",
                            color = Color.Cyan,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            // NORMALIZED-COORDINATE INTERACTIVE CELLULAR CANVAS
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF081414))
                    .border(1.dp, Color(0xFF69F0AE).copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { tap ->
                            if (size.width > 0 && size.height > 0) {
                                viewModel.deployNanobots(
                                    Offset(
                                        x = tap.x / size.width.toFloat(),
                                        y = tap.y / size.height.toFloat()
                                    )
                                )
                            }
                        }
                    }
                    .testTag("bio_surgeon_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = minOf(size.width, size.height) * 0.42f
                    // Stylized cellular membrane rings
                    drawCircle(
                        color = Color(0xFF00E5FF).copy(alpha = 0.08f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 3f)
                    )
                    drawCircle(
                        color = Color(0xFF69F0AE).copy(alpha = 0.06f),
                        radius = radius * 0.55f,
                        center = center,
                        style = Stroke(width = 2f)
                    )

                    // Pathogens at exact normalized positions
                    uiState.pathogens.forEach { p ->
                        val pos = Offset(p.normPos.x * size.width, p.normPos.y * size.height)
                        val color = when (p.type) {
                            "VIRUS" -> Color(0xFFFF5252)
                            "BACTERIA" -> Color(0xFFFFAB40)
                            else -> Color(0xFFE040FB)
                        }
                        drawCircle(color = color.copy(alpha = 0.25f), radius = 34f, center = pos)
                        drawCircle(color = color, radius = 16f, center = pos)
                        drawContext.canvas.nativeCanvas.drawText(
                            p.label,
                            pos.x,
                            pos.y + 46f,
                            labelPaint
                        )
                    }

                    // Deployed immune / therapeutic vectors
                    uiState.nanobots.forEach { bot ->
                        val pos = Offset(bot.normPos.x * size.width, bot.normPos.y * size.height)
                        drawCircle(color = Color.Cyan.copy(alpha = 0.35f), radius = 18f, center = pos)
                        drawCircle(color = Color(0xFF69F0AE), radius = 7f, center = pos)
                    }
                }

                if (uiState.pathogens.isEmpty()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Text(
                            "Toate țintele au fost neutralizate!",
                            color = Color(0xFF69F0AE),
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // ACTIONS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.resetSimulation() },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("bio_surgeon_reset_btn"),
                    border = BorderStroke(1.dp, Color.Cyan),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.Cyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("RESETARE VAL", color = Color.Cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Button(
                    onClick = { viewModel.requestEducationalSummary() },
                    enabled = !uiState.isGeneratingReport,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                        .testTag("bio_surgeon_ai_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF69F0AE), contentColor = Color.Black),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (uiState.isGeneratingReport) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("IMUNOLOGIE AI", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }

            if (uiState.aiMedicalReport != null) {
                Surface(
                    color = Color(0xFF0C1A18),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF69F0AE).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.aiMedicalReport!!,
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
