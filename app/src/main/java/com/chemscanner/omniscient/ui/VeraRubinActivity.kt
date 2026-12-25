package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Radar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.VeraRubinAlertService
import com.chemscanner.omniscient.ui.viewmodels.VeraRubinViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class VeraRubinActivity : AppCompatActivity() {

    @Inject lateinit var veraRubinService: VeraRubinAlertService
    @Inject lateinit var globalKnowledge: GlobalKnowledgeRepository
    private val viewModel: VeraRubinViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        veraRubinService.startAlertStream()
        setContent {
            VeraRubinScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }

    override fun onDestroy() {
        if (!globalKnowledge.serviceState.value.isVeraRubinActive) {
            veraRubinService.stopAlertStream()
        }
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VeraRubinScreen(
    viewModel: VeraRubinViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "vera")
    val scanY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart),
        label = "scan"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "VERA RUBIN / FINK BROKER",
                            color = Color(0xFFFFD600),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(uiState.statusMessage, color = Color(0xFF69F0AE), fontSize = 9.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vera_rubin_back_button")) {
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
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Sky Map Canvas with Real RA/DEC Markers
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, Color.White.copy(0.15f), RoundedCornerShape(20.dp))
                    .background(Color(0xFF06080D)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Equatorial sky grid
                    for (i in 1..3) {
                        drawLine(Color.White.copy(0.06f), Offset(0f, size.height * i / 4f), Offset(size.width, size.height * i / 4f), 1f)
                        drawLine(Color.White.copy(0.06f), Offset(size.width * i / 4f, 0f), Offset(size.width * i / 4f, size.height), 1f)
                    }

                    // Sweep line
                    drawLine(
                        Color(0xFFFFD600).copy(0.28f),
                        Offset(0f, size.height * scanY),
                        Offset(size.width, size.height * scanY),
                        strokeWidth = 2f
                    )

                    // All live alerts on sky map
                    uiState.alertHistory.forEach { item ->
                        val x = ((item.ra % 360.0).toFloat() / 360f).coerceIn(0.03f, 0.97f) * size.width
                        val y = (((90.0 - item.dec) / 180.0).toFloat()).coerceIn(0.05f, 0.95f) * size.height
                        val isSelected = item.objectId == uiState.latestAlert?.objectId
                        drawCircle(
                            color = if (isSelected) Color.Red else Color(0xFFFFD600).copy(alpha = 0.65f),
                            radius = if (isSelected) 7f else 3.5f,
                            center = Offset(x, y)
                        )
                        if (isSelected) {
                            drawCircle(Color.Red.copy(0.35f), radius = 18f, center = Offset(x, y), style = Stroke(1.5f))
                        }
                    }
                }

                if (uiState.latestAlert == null) {
                    Text(
                        if (uiState.isScanning) "INTEROGARE FINK BROKER..." else "NICIO ALERTĂ RECEPȚIONATĂ ÎNCĂ",
                        color = Color.White.copy(0.45f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }

            // 2. Active Transient Telemetry + Real Alt/Az Visibility
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White.copy(0.05f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFFFFD600).copy(0.3f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TRANZIENT SELECTAT (FINK LIVE)", color = Color(0xFFFFD600), fontSize = 10.sp, fontWeight = FontWeight.Black)

                        Button(
                            onClick = { viewModel.triggerManualScan() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFFD600).copy(alpha = 0.2f),
                                contentColor = Color(0xFFFFD600)
                            ),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("vera_rubin_manual_scan_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            enabled = !uiState.isScanning
                        ) {
                            if (uiState.isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Color(0xFFFFD600), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("SCANARE LIVE", fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    uiState.latestAlert?.let { alert ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            InfoItem("OBJECT ID", alert.objectId)
                            InfoItem("CLASIFICARE", alert.type)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            InfoItem("RA (J2000)", "${"%.4f".format(alert.ra)}°")
                            InfoItem("DEC (J2000)", "${"%.4f".format(alert.dec)}°")
                            InfoItem("MAGNITUDINE", "%.2f".format(alert.magnitude))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = uiState.localVisibility,
                            color = if (uiState.localVisibility.startsWith("VIZIBIL")) Color(0xFF69F0AE) else Color(0xFFFFB74D),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } ?: Text(
                        "Apasă SCANARE LIVE pentru a prelua alerte reale din Fink Broker.",
                        color = Color.White.copy(0.6f),
                        fontSize = 11.sp
                    )
                }
            }

            // 3. Scrollable List of Real Fink Transient Alerts
            Text("ALERTE RECENTE (${uiState.alertHistory.size})", color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(uiState.alertHistory, key = { it.objectId }) { item ->
                    val isSelected = item.objectId == uiState.latestAlert?.objectId
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { viewModel.selectAlert(item) },
                        color = if (isSelected) Color(0xFFFFD600).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isSelected) Color(0xFFFFD600) else Color.White.copy(alpha = 0.08f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.objectId, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(item.type, color = Color.Cyan, fontSize = 10.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Mag ${"%.2f".format(item.magnitude)}", color = Color(0xFFFFD600), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text("RA ${"%.1f".format(item.ra)}° DEC ${"%.1f".format(item.dec)}°", color = Color.Gray, fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoItem(label: String, value: String) {
    Column {
        Text(label, color = Color.White.copy(0.45f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
    }
}
