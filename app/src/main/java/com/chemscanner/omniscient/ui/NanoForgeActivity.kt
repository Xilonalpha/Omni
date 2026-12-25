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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Science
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.NanoForgeViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class NanoForgeActivity : AppCompatActivity() {

    private val viewModel: NanoForgeViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NanoForgeScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NanoForgeScreen(
    viewModel: NanoForgeViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val symbolPaint = remember {
        Paint().apply {
            color = android.graphics.Color.BLACK
            textAlign = Paint.Align.CENTER
            textSize = 28f
            isFakeBoldText = true
            isAntiAlias = true
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "NANO-FORGE MATERIALS LAB",
                            color = Color(0xFF00E5FF),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "PROPRIETĂȚI CRC/IUPAC + LEGĂTURI + NOTAR SHA-256",
                            color = Color(0xFFFFD740),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("nanoforge_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF05090F))
            )
        },
        containerColor = Color(0xFF05090F)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. CRC/IUPAC ELEMENT PALETTE
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.availableElements.forEach { elem ->
                    val selected = uiState.selectedAtomType == elem.name
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectAtomType(elem.name) },
                        label = {
                            Text(
                                "${elem.symbol} • ${elem.name}",
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Black else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.06f),
                            labelColor = Color.White,
                            selectedContainerColor = Color(elem.colorInt).copy(alpha = 0.35f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            // 2. LIVE MATERIALS TELEMETRY STRIP
            Surface(
                color = Color(0xFF0D1420),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        NanoStat("Atomi / Leg.", "${uiState.atoms.size} / ${uiState.bonds.size}", Color.Cyan)
                        NanoStat("Masă Medie", "${"%.1f".format(uiState.avgAtomicMassU)} u", Color.White)
                        NanoStat("Duritate", "${"%.1f".format(uiState.hardness)} Mohs", Color(0xFFFFD740))
                        NanoStat("Cond. IACS", "${"%.1f".format(uiState.conductivity)}%", Color(0xFF69F0AE))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        NanoStat("Topire", "${uiState.thermalResistance.toInt()} K", Color(0xFFFF8A65))
                        NanoStat("Densitate", "${"%.2f".format(uiState.densityGCm3)} g/cm³", Color(0xFFB388FF))
                        NanoStat("Conectivitate", "${(uiState.stabilityIndex * 100).toInt()}%", Color.Cyan)
                    }
                }
            }

            // 3. INTERACTIVE ATOMIC LATTICE CANVAS
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF090E17))
                    .border(1.dp, Color.Cyan.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            viewModel.addAtom(offset)
                        }
                    }
                    .testTag("nanoforge_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Subtle lattice grid
                    val step = 48f
                    var x = step
                    while (x < size.width) {
                        drawLine(Color.White.copy(alpha = 0.05f), Offset(x, 0f), Offset(x, size.height), 1f)
                        x += step
                    }
                    var y = step
                    while (y < size.height) {
                        drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, y), Offset(size.width, y), 1f)
                        y += step
                    }

                    // Draw real proximity bonds
                    uiState.bonds.forEach { bond ->
                        drawLine(
                            color = Color.Cyan.copy(alpha = 0.7f),
                            start = bond.from,
                            end = bond.to,
                            strokeWidth = 4f
                        )
                    }

                    // Draw placed atoms + chemical symbol
                    uiState.atoms.forEach { atom ->
                        drawCircle(
                            color = Color(atom.color),
                            radius = 24f,
                            center = atom.position
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            atom.symbol,
                            atom.position.x,
                            atom.position.y + 10f,
                            symbolPaint
                        )
                    }
                }

                if (uiState.atoms.isEmpty()) {
                    Text(
                        "Atinge grila pentru a plasa atomi (${uiState.selectedAtomType})",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // 4. CONTROLS ROW
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.undoLastAtom() },
                    enabled = uiState.atoms.isNotEmpty(),
                    modifier = Modifier.height(48.dp).testTag("nanoforge_undo_btn"),
                    border = BorderStroke(1.dp, Color.Gray),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Anulează ultimul atom", tint = Color.White)
                }
                OutlinedButton(
                    onClick = { viewModel.clearForge() },
                    enabled = uiState.atoms.isNotEmpty(),
                    modifier = Modifier.height(48.dp).testTag("nanoforge_clear_btn"),
                    border = BorderStroke(1.dp, Color(0xFFFF5252)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Golește rețeaua", tint = Color(0xFFFF5252))
                }
                Button(
                    onClick = { viewModel.runStressTest() },
                    enabled = uiState.atoms.isNotEmpty() && !uiState.isTesting,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("nanoforge_analyze_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (uiState.isTesting) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("ANALIZĂ & SALVARE AI", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }

            if (uiState.savedNotaryHash != null) {
                Surface(
                    color = Color(0xFF00E676).copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF00E676).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Salvat în Room DB • Notar SHA-256: ${uiState.savedNotaryHash!!.take(16)}...",
                        color = Color(0xFF69F0AE),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (uiState.aiMaterialReport != null) {
                Surface(
                    color = Color(0xFF0E1622),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.aiMaterialReport!!,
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
private fun NanoStat(label: String, value: String, color: Color) {
    Column {
        Text(label, color = Color.Gray, fontSize = 9.sp)
        Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
    }
}
