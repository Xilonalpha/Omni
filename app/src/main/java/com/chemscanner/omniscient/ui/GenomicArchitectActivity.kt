package com.chemscanner.omniscient.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.DNASequence
import com.chemscanner.omniscient.ui.viewmodels.GenomicArchitectViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@AndroidEntryPoint
class GenomicArchitectActivity : AppCompatActivity() {

    private val viewModel: GenomicArchitectViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GenomicArchitectScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenomicArchitectScreen(
    viewModel: GenomicArchitectViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var queryInput by remember { mutableStateOf("") }
    val selectedSeq = uiState.dnaSequences.getOrNull(uiState.selectedGeneIndex)

    val infiniteTransition = rememberInfiniteTransition(label = "dna_helix")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing)),
        label = "rotation"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "GENOMIC ARCHITECT (NCBI & CRISPR)",
                            color = Color(0xFFFF4081),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "LIVE NIH NCBI GENBANK + ANALIZĂ PAM SpCas9",
                            color = Color.Cyan.copy(alpha = 0.8f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("genomic_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF05080D))
            )
        },
        containerColor = Color(0xFF05080D)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. LIVE NCBI GENBANK SEARCH BAR
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = queryInput,
                    onValueChange = { queryInput = it },
                    placeholder = { Text("Ex: Homo sapiens TP53", color = Color.Gray, fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("genomic_search_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFFFF4081),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = { viewModel.searchAndAsimilate(queryInput) },
                    enabled = !uiState.isAnalyzing && queryInput.isNotBlank(),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("genomic_search_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4081), contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Caută NCBI")
                }
            }

            // QUICK REAL GENE PRESETS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.quickQueries.forEach { preset ->
                    FilterChip(
                        selected = uiState.currentOrganism.equals(preset, ignoreCase = true),
                        onClick = {
                            queryInput = preset
                            viewModel.searchAndAsimilate(preset)
                        },
                        label = { Text(preset, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.06f),
                            labelColor = Color.White,
                            selectedContainerColor = Color(0xFFFF4081).copy(alpha = 0.3f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            // 2. DNA HELIX VISUALIZER + STATUS
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0A111A))
                    .border(1.dp, Color(0xFFFF4081).copy(alpha = 0.3f), RoundedCornerShape(20.dp))
            ) {
                DnaHelixCanvas(rotation = rotation, sequence = selectedSeq)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                ) {
                    Text(
                        text = if (uiState.isAnalyzing || uiState.isCrisprActive) "PROCESARE ACTIVĂ" else "STATUS NCBI",
                        color = Color(0xFFFF4081),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = uiState.statusMessage,
                        color = Color.White,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (uiState.isAnalyzing || uiState.isCrisprActive) {
                    CircularProgressIndicator(
                        color = Color(0xFFFF4081),
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(14.dp)
                            .size(22.dp)
                    )
                }
            }

            // 3. REAL SEQUENCE METRICS CARD
            if (selectedSeq != null) {
                Surface(
                    color = Color(0xFF0D1724),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${selectedSeq.id} • ${selectedSeq.source}",
                            color = Color.Cyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = selectedSeq.geneFunction,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            GenomicMetricBadge("Lungime", "${selectedSeq.nucleotideData.length} bp", Color.Cyan)
                            GenomicMetricBadge("Conținut GC", "${"%.1f".format(selectedSeq.gcContentPercent)}%", Color(0xFFFF4081))
                            GenomicMetricBadge("Situri PAM", "${selectedSeq.pamSitePositions.size}", Color(0xFF69F0AE))
                            GenomicMetricBadge("Tm (20nt)", "${"%.0f".format(selectedSeq.meltingTempC)} °C", Color(0xFFFFD740))
                        }
                        Text(
                            text = "5'→3': ${selectedSeq.nucleotideData.take(96)}${if (selectedSeq.nucleotideData.length > 96) "..." else ""}",
                            color = Color.LightGray,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 15.sp
                        )
                    }
                }
            }

            // 4. LOADED SEQUENCES LIST
            if (uiState.dnaSequences.isNotEmpty()) {
                Text(
                    "SECVENȚE ASIMILATE (${uiState.dnaSequences.size})",
                    color = Color.Gray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 150.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(uiState.dnaSequences) { index, gene ->
                        GenomicSequenceRow(
                            gene = gene,
                            isSelected = uiState.selectedGeneIndex == index,
                            onClick = { viewModel.selectGene(index) }
                        )
                    }
                }
            }

            // 5. ACTIONS: BIOINFORMATICS ANALYSIS + CRISPR sgRNA DESIGN
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { viewModel.performArchitectAnalysis() },
                    enabled = selectedSeq != null && !uiState.isAnalyzing && !uiState.isCrisprActive,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("genomic_analyze_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Biotech, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ANALIZĂ AI", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
                Button(
                    onClick = { viewModel.applyCrispr() },
                    enabled = selectedSeq != null && !uiState.isAnalyzing && !uiState.isCrisprActive,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("genomic_crispr_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4081), contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("DESIGN sgRNA", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }

            // 6. AI ANALYSIS / CRISPR REPORT
            if (uiState.analysisResult != null) {
                Surface(
                    color = Color(0xFF0E1621),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF4081).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.analysisResult!!,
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
private fun GenomicMetricBadge(label: String, value: String, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.Gray, fontSize = 10.sp)
        Text(value, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun DnaHelixCanvas(rotation: Float, sequence: DNASequence?) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val centerY = h * 0.56f
        val amplitude = h * 0.28f
        val bases = sequence?.nucleotideData.orEmpty()
        val count = 26
        val stepX = w / (count + 1)

        for (i in 0 until count) {
            val x = (i + 1) * stepX
            val angle = i * 0.42f + Math.toRadians(rotation.toDouble()).toFloat()
            val y1 = centerY + sin(angle) * amplitude
            val y2 = centerY + sin(angle + PI.toFloat()) * amplitude
            val z1 = cos(angle)
            val z2 = cos(angle + PI.toFloat())

            val baseChar = bases.getOrNull(i % bases.length.coerceAtLeast(1))
            val strandColor1 = when (baseChar) {
                'G', 'C' -> Color(0xFFFF4081)
                'A', 'T' -> Color(0xFF00E5FF)
                else -> Color(0xFF7C4DFF)
            }
            val strandColor2 = when (baseChar) {
                'G', 'C' -> Color(0xFFFFD740)
                'A', 'T' -> Color(0xFF69F0AE)
                else -> Color(0xFF00B8D4)
            }

            drawLine(
                color = Color.White.copy(alpha = 0.16f),
                start = Offset(x, y1),
                end = Offset(x, y2),
                strokeWidth = 2f
            )
            drawCircle(
                color = strandColor1,
                radius = 5.5f + z1 * 2.5f,
                center = Offset(x, y1),
                alpha = (0.55f + z1 * 0.4f).coerceIn(0.2f, 1f)
            )
            drawCircle(
                color = strandColor2,
                radius = 5.5f + z2 * 2.5f,
                center = Offset(x, y2),
                alpha = (0.55f + z2 * 0.4f).coerceIn(0.2f, 1f)
            )
        }
    }
}

@Composable
private fun GenomicSequenceRow(gene: DNASequence, isSelected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        color = if (isSelected) Color(0xFFFF4081).copy(alpha = 0.15f) else Color.White.copy(alpha = 0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isSelected) Color(0xFFFF4081) else Color.White.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(gene.id, color = Color(0xFFFF4081), fontWeight = FontWeight.Black, fontSize = 11.sp)
                Text(
                    gene.geneFunction,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${gene.nucleotideData.length} bp • GC ${"%.1f".format(gene.gcContentPercent)}% • ${gene.pamSitePositions.size} PAM",
                    color = Color.Gray,
                    fontSize = 10.sp
                )
            }
            if (gene.isModified) {
                Icon(Icons.Default.Check, contentDescription = "sgRNA proiectat", tint = Color(0xFF69F0AE), modifier = Modifier.size(18.dp))
            }
        }
    }
}
