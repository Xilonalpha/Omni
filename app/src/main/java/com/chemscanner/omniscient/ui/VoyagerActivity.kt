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
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CenterAlignedTopAppBar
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.marrow.services.VoyagerDirectLink
import com.chemscanner.omniscient.ui.viewmodels.VoyagerProbeSnapshot
import com.chemscanner.omniscient.ui.viewmodels.VoyagerViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class VoyagerActivity : AppCompatActivity() {

    @Inject lateinit var voyagerLink: VoyagerDirectLink
    private val viewModel: VoyagerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voyagerLink.igniteGhostLink()
        setContent {
            VoyagerScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }

    override fun onDestroy() {
        voyagerLink.severGhostLink()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoyagerScreen(
    viewModel: VoyagerViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "voyager")
    val signalPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3500, easing = LinearEasing), RepeatMode.Restart),
        label = "pulse"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "VOYAGER INTERSTELLAR DSN",
                            color = Color(0xFF00E5FF),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(uiState.kernelStatus, color = Color.White.copy(0.65f), fontSize = 9.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("voyager_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Black)
            )
        },
        containerColor = Color.Black
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 0.22f)
                val maxR = size.minDimension * 0.55f
                for (i in 0..2) {
                    val phase = (signalPulse + i * 0.33f) % 1f
                    drawCircle(
                        color = Color(0xFF00E5FF).copy(alpha = (1f - phase) * 0.22f),
                        radius = maxR * phase,
                        center = center,
                        style = Stroke(2f)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.SettingsInputAntenna,
                            contentDescription = "Antenă Deep Space Network",
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("MISIUNILE VOYAGER 1 & 2", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                        Text(
                            "Antene NASA DSN active global: ${uiState.activeDsnCount}",
                            color = Color.Cyan,
                            fontSize = 11.sp
                        )
                    }
                }

                VoyagerProbeCard(uiState.voyager1)
                VoyagerProbeCard(uiState.voyager2)

                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun VoyagerProbeCard(probe: VoyagerProbeSnapshot) {
    val isLiveLocked = probe.liveDsnSignal != null
    val owltFormatted = formatOwlt(probe.owltSeconds)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (isLiveLocked) Color(0xFF69F0AE).copy(alpha = 0.6f) else Color(0xFF00E5FF).copy(alpha = 0.3f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(probe.name.uppercase(), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Wifi,
                        contentDescription = null,
                        tint = if (isLiveLocked) Color(0xFF69F0AE) else Color(0xFFFFB74D),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (isLiveLocked) "LIVE DSN: ${probe.liveDsnSignal!!.antenna}" else "EFEMERIDĂ JPL (Fără antenă DSN acum)",
                        color = if (isLiveLocked) Color(0xFF69F0AE) else Color(0xFFFFB74D),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VoyagerStat("DISTANȚĂ", "${"%.4f".format(probe.distanceKm / 1e9)} mld km", Modifier.weight(1f))
                VoyagerStat("UNITĂȚI ASTR.", "${"%.2f".format(probe.distanceAu)} AU", Modifier.weight(1f))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VoyagerStat("TIMP LUMINĂ (OWLT)", owltFormatted, Modifier.weight(1f))
                VoyagerStat(
                    "SEMNAL DSN",
                    probe.liveDsnSignal?.let { "${"%.1f".format(it.signalPowerDbm)} dBm (${it.band})" } ?: "N/A (neorientat)",
                    Modifier.weight(1f)
                )
            }

            Text(
                text = "Viteză heliocentrică: ${"%.3f".format(probe.velocityKmS)} km/s",
                color = Color.Gray,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun VoyagerStat(label: String, value: String, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.4f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, color = Color(0xFF00E5FF), fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

private fun formatOwlt(totalSeconds: Double): String {
    val secs = totalSeconds.toLong().coerceAtLeast(0L)
    val h = secs / 3600
    val m = (secs % 3600) / 60
    val s = secs % 60
    return "%02dh %02dm %02ds".format(h, m, s)
}
