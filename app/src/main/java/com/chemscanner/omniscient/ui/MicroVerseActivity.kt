package com.chemscanner.omniscient.ui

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.marrow.repository.MicroVerseRepository
import com.chemscanner.omniscient.ui.viewmodels.MicroVerseViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MicroVerseActivity : AppCompatActivity() {

    private val viewModel: MicroVerseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MicroVerseScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MicroVerseScreen(
    viewModel: MicroVerseViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val structure = uiState.currentStructure
    val selectedOrg = uiState.selectedOrganelle
    val accent = if (uiState.isFluorescenceMode) Color(0xFFFF4081) else Color(0xFF1DE9B6)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "MICROVERSE ATLAS",
                            color = accent,
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "${structure?.diameterLabel ?: "—"} • MĂRIRE ${uiState.currentZoom.toInt()}×",
                            color = Color.White.copy(0.65f),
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
                    IconButton(onClick = { viewModel.toggleFluorescenceMode() }) {
                        Icon(
                            Icons.Default.FilterVintage,
                            contentDescription = "Fluorescență",
                            tint = if (uiState.isFluorescenceMode) Color(0xFFFF4081) else Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF040A09))
            )
        },
        containerColor = Color(0xFF040A09)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. SPECIMEN SELECTOR
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.cellStructures) { cell ->
                    FilterChip(
                        selected = cell.id == structure?.id,
                        onClick = { viewModel.selectStructure(cell) },
                        label = { Text(cell.name, fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }

            // 2. INTERACTIVE CELL MICROSCOPY STAGE
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .background(Color(0xFF091412), RoundedCornerShape(18.dp))
                    .border(1.dp, accent.copy(0.35f), RoundedCornerShape(18.dp))
                    .pointerInput(structure?.id) {
                        detectTapGestures { tap ->
                            if (size.width > 0 && size.height > 0) {
                                viewModel.inspectNormalizedPoint(
                                    tap.x / size.width.toFloat(),
                                    tap.y / size.height.toFloat()
                                )
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val cellRadius = size.minDimension * 0.42f

                    // Cell boundary by real biological morphology
                    when (structure?.type) {
                        MicroVerseRepository.CellType.EUKARYOTIC -> {
                            if (structure.id == "plant_cell") {
                                val pad = size.minDimension * 0.08f
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.08f),
                                    topLeft = Offset(pad, pad),
                                    size = Size(size.width - pad * 2, size.height - pad * 2),
                                    cornerRadius = CornerRadius(28f, 28f)
                                )
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.65f),
                                    topLeft = Offset(pad, pad),
                                    size = Size(size.width - pad * 2, size.height - pad * 2),
                                    cornerRadius = CornerRadius(28f, 28f),
                                    style = Stroke(width = 5f)
                                )
                            } else {
                                drawCircle(accent.copy(alpha = 0.08f), radius = cellRadius, center = c)
                                drawCircle(accent.copy(alpha = 0.6f), radius = cellRadius, center = c, style = Stroke(3f))
                            }
                        }
                        MicroVerseRepository.CellType.PROKARYOTIC -> {
                            val w = size.width * 0.72f
                            val h = size.height * 0.44f
                            drawRoundRect(
                                color = accent.copy(alpha = 0.09f),
                                topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(h / 2f, h / 2f)
                            )
                            drawRoundRect(
                                color = accent.copy(alpha = 0.65f),
                                topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(h / 2f, h / 2f),
                                style = Stroke(3.5f)
                            )
                        }
                        else -> {
                            drawCircle(accent.copy(alpha = 0.1f), radius = cellRadius * 0.85f, center = c)
                            drawCircle(accent.copy(alpha = 0.7f), radius = cellRadius * 0.85f, center = c, style = Stroke(3f))
                        }
                    }

                    // Render real organelles in normalized coordinates
                    structure?.organelleSpecs?.forEach { org ->
                        val orgCenter = Offset(org.normX * size.width, org.normY * size.height)
                        val orgRadius = org.normRadius * size.minDimension
                        val isSel = selectedOrg?.name == org.name
                        val orgColor = if (isSel) Color.Yellow else accent
                        drawCircle(orgColor.copy(alpha = if (isSel) 0.42f else 0.22f), radius = orgRadius, center = orgCenter)
                        drawCircle(orgColor, radius = orgRadius, center = orgCenter, style = Stroke(if (isSel) 3f else 1.5f))
                    }

                    // Crosshair at active probe
                    val p = Offset(uiState.probeNormPos.x * size.width, uiState.probeNormPos.y * size.height)
                    drawLine(Color.White.copy(0.6f), Offset(p.x - 14f, p.y), Offset(p.x + 14f, p.y), 1.5f)
                    drawLine(Color.White.copy(0.6f), Offset(p.x, p.y - 14f), Offset(p.x, p.y + 14f), 1.5f)
                }

                // Scale bar overlay
                val scaleBarLabel = when {
                    uiState.currentZoom >= 8000f -> "50 nm"
                    uiState.currentZoom >= 2000f -> "0.5 µm"
                    uiState.currentZoom >= 800f -> "2 µm"
                    else -> "5 µm"
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(scaleBarLabel, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Box(modifier = Modifier.width(56.dp).height(2.dp).background(Color.White))
                }
            }

            // 3. ORGANELLE QUICK CHIPS
            structure?.organelleSpecs?.let { specs ->
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(specs) { org ->
                        FilterChip(
                            selected = selectedOrg?.name == org.name,
                            onClick = { viewModel.selectOrganelle(org) },
                            label = { Text(org.name, fontSize = 10.sp) }
                        )
                    }
                }
            }

            // 4. SELECTED ORGANELLE DETAILS
            selectedOrg?.let { org ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF0A1715),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(0.35f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(org.name.uppercase(), color = accent, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            Text(org.typicalSize, color = Color.Yellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(org.function, color = Color.White.copy(0.88f), fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }

            // 5. MAGNIFICATION SLIDER
            Column {
                Text(
                    "MĂRIRE MICROSCOP: ${uiState.currentZoom.toInt()}× (${if (uiState.currentZoom > 1500f) "SEM / TEM Electronic" else "Optic"})",
                    color = Color.White.copy(0.75f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = uiState.currentZoom,
                    onValueChange = { viewModel.updateZoom(it) },
                    valueRange = 100f..20000f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }

            // 6. AI SEM/TEM ANALYSIS OUTPUT
            if (uiState.aiCellAnalysis != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF0A1715),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(0.45f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("ANALIZĂ ULTRASTRUCTURALĂ (AI):", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.height(6.dp))
                        Text(uiState.aiCellAnalysis!!, color = Color.White, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }

            Button(
                onClick = { viewModel.analyzeSelectedWithAi() },
                enabled = !uiState.isAiAnalyzing,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)
            ) {
                if (uiState.isAiAnalyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Biotech, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("ANALIZĂ SEM/TEM ORGANIT SELECTAT", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }
        }
    }
}
