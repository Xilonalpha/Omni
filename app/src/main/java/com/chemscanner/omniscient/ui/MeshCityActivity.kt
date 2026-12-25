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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.MeshCityViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.roundToInt

@AndroidEntryPoint
class MeshCityActivity : AppCompatActivity() {

    private val viewModel: MeshCityViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MeshCityScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeshCityScreen(
    viewModel: MeshCityViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "AKASHA SPATIAL MAP",
                            color = Color(0xFF00B0FF),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            uiState.currentSector,
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.centerView() }) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Centrare", tint = Color(0xFF00B0FF))
                    }
                    IconButton(onClick = { viewModel.refreshRealNodes() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reîncarcă", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF05080D))
            )
        },
        containerColor = Color(0xFF05080D)
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        viewModel.movePlayer(Offset(-dragAmount.x, -dragAmount.y))
                    }
                }
        ) {
            val widthPx = constraints.maxWidth.toFloat()
            val heightPx = constraints.maxHeight.toFloat()
            val density = LocalDensity.current
            val scale = uiState.worldScale

            // 1. REAL COORDINATE GRID & CONCENTRIC DATA RINGS
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 90f * scale
                val centerX = size.width / 2f - uiState.playerPosition.x * scale
                val centerY = size.height / 2f - uiState.playerPosition.y * scale

                val offsetX = ((centerX % step) + step) % step
                val offsetY = ((centerY % step) + step) % step

                var x = offsetX
                while (x < size.width) {
                    drawLine(Color(0xFF00B0FF).copy(alpha = 0.10f), Offset(x, 0f), Offset(x, size.height), 1f)
                    x += step
                }
                var y = offsetY
                while (y < size.height) {
                    drawLine(Color(0xFF00B0FF).copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y), 1f)
                    y += step
                }

                // Concentric rings: Molecules (165), Exoplanets (315), Telemetry (430)
                val origin = Offset(centerX, centerY)
                drawCircle(Color(0xFF00E5FF).copy(alpha = 0.18f), radius = 165f * scale, center = origin, style = Stroke(1.5f))
                drawCircle(Color(0xFFE040FB).copy(alpha = 0.18f), radius = 315f * scale, center = origin, style = Stroke(1.5f))
                drawCircle(Color(0xFFFFAB40).copy(alpha = 0.15f), radius = 430f * scale, center = origin, style = Stroke(1.2f))
            }

            // 2. REAL DATA NODES FROM ROOM & SYSTEM TELEMETRY
            uiState.activeObjects.forEach { obj ->
                val nodeColor = when (obj.type) {
                    "MOLECULE" -> Color(0xFF00E5FF)
                    "EXOPLANET" -> Color(0xFFE040FB)
                    else -> Color(0xFFFFAB40)
                }
                val isSelected = uiState.selectedObject?.id == obj.id
                val nodeDp = (if (isSelected) 46.dp else 36.dp) * scale.coerceIn(0.7f, 1.3f)
                val halfNodePx = with(density) { (nodeDp / 2).toPx() }

                val screenX = (obj.position.x - uiState.playerPosition.x) * scale + widthPx / 2f - halfNodePx
                val screenY = (obj.position.y - uiState.playerPosition.y) * scale + heightPx / 2f - halfNodePx

                if (screenX in -120f..(widthPx + 120f) && screenY in -120f..(heightPx + 120f)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .offset { IntOffset(screenX.roundToInt(), screenY.roundToInt()) }
                            .clickable { viewModel.interactWithObject(obj) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(nodeDp)
                                .background(nodeColor.copy(alpha = if (isSelected) 0.45f else 0.18f), RoundedCornerShape(8.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) Color.White else nodeColor,
                                    shape = RoundedCornerShape(8.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = obj.type.take(3),
                                color = Color.White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Text(
                            text = obj.title.take(14),
                            color = nodeColor,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // 3. ORIGIN RETICLE
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(14.dp)
                    .background(Color.White.copy(alpha = 0.85f), CircleShape)
                    .border(2.dp, Color(0xFF00B0FF), CircleShape)
            )

            // 4. EMPTY STATE IF NO REAL DATA SAVED YET
            if (!uiState.isLoading && uiState.activeObjects.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    color = Color(0xFF0B131E).copy(alpha = 0.92f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF00B0FF).copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("NICIUN NOD REAL ÎNREGISTRAT", color = Color(0xFF00B0FF), fontWeight = FontWeight.Black, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Harta afișează exclusiv moleculele scanate, exoplanetele salvate și telemetria reală a aplicației. Scanează o substanță sau o exoplanetă pentru a popula sectorul.",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // 5. TOP LEGEND / COUNTERS
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp),
                color = Color(0xFF0B131E).copy(alpha = 0.85f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("MOL: ${uiState.moleculeCount}", color = Color(0xFF00E5FF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("EXO: ${uiState.planetCount}", color = Color(0xFFE040FB), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("EV: ${uiState.eventCount}", color = Color(0xFFFFAB40), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            // 6. BOTTOM HUD & NODE INSPECTOR
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                uiState.selectedObject?.let { selected ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF0B131E).copy(alpha = 0.95f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF00B0FF).copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(selected.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
                                    Text(selected.subtitle, color = Color(0xFF00E5FF), fontSize = 10.sp)
                                }
                                IconButton(onClick = { viewModel.dismissSelection() }) {
                                    Icon(Icons.Default.Close, contentDescription = "Închide", tint = Color.White)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(selected.details, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, lineHeight = 16.sp)
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF0B131E).copy(alpha = 0.9f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "PAN X:${uiState.playerPosition.x.toInt()}  Y:${uiState.playerPosition.y.toInt()}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text("ZOOM: ${"%.2f".format(uiState.worldScale)}×", color = Color.Gray, fontSize = 9.sp)
                        }
                        Slider(
                            value = uiState.worldScale,
                            onValueChange = { viewModel.modulateScale(it) },
                            valueRange = 0.4f..2.0f,
                            modifier = Modifier.width(160.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF00B0FF),
                                activeTrackColor = Color(0xFF00B0FF)
                            )
                        )
                    }
                }
            }
        }
    }
}
