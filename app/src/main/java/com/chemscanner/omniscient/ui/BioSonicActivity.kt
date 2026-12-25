package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.BioSonicViewModel
import com.chemscanner.omniscient.ui.viewmodels.SoundWave
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.PI
import kotlin.math.sin

@AndroidEntryPoint
class BioSonicActivity : AppCompatActivity() {

    private val viewModel: BioSonicViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BioSonicScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BioSonicScreen(
    viewModel: BioSonicViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var moleculeInput by remember { mutableStateOf("Caffeine") }

    val infiniteTransition = rememberInfiniteTransition(label = "sonic")
    val waveAnim by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "wave"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "BIO-SONIC SYMPHONY",
                            color = Color(0xFF00BCD4),
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            "SONIFICARE SPECTRU IR • PCM 44.1 kHz",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 9.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("biosonic_back_button")) {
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
            // 1. Live Harmonic Wave Visualizer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF020B10))
                    .border(1.dp, Color(0xFF00BCD4).copy(0.35f), RoundedCornerShape(22.dp))
            ) {
                SonicWaveCanvas(uiState.activeWaves, if (uiState.isPlayingAudio) waveAnim else waveAnim * 0.25f)

                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = uiState.profile?.let { "${it.queryName} (${it.formula})" } ?: "SINTETIZATOR MOLECULAR",
                        color = Color(0xFF00BCD4),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = if (uiState.fundamentalHz > 0f)
                            "FUNDAMENTALĂ: ${"%.1f".format(uiState.fundamentalHz)} Hz • ${uiState.activeWaves.size} ARMONICI IR"
                        else
                            "Alege o moleculă pentru sinteză audio reală",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    uiState.profile?.let {
                        Text(
                            text = "${it.sourceLabel} • M = ${"%.2f".format(it.molecularWeight)} g/mol",
                            color = Color.Gray,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // 2. Quick Molecule Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Caffeine", "Water", "Dopamine", "Adenine", "Aspirin", "Ethanol").forEach { preset ->
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                moleculeInput = preset
                                viewModel.synthesizeMoleculeSound(preset)
                            },
                        color = Color.White.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF00BCD4).copy(alpha = 0.35f))
                    ) {
                        Text(
                            preset,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // 3. Molecule Input + Synthesize & Play/Stop Controls
            OutlinedTextField(
                value = moleculeInput,
                onValueChange = { moleculeInput = it },
                label = { Text("Moleculă (PubChem / IUPAC)", color = Color.Gray) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("biosonic_molecule_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF00BCD4),
                    unfocusedBorderColor = Color.DarkGray,
                    focusedLabelColor = Color(0xFF00BCD4),
                    unfocusedLabelColor = Color.Gray
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { viewModel.synthesizeMoleculeSound(moleculeInput) },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("biosonic_synthesize_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00BCD4), contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !uiState.isSynthesizing
                ) {
                    if (uiState.isSynthesizing) {
                        CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SINTETIZEAZĂ", fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = { viewModel.toggleAudioPlayback() },
                    enabled = uiState.activeWaves.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("biosonic_play_stop_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (uiState.isPlayingAudio) Color.Red else Color(0xFF00BCD4))
                ) {
                    Icon(
                        imageVector = if (uiState.isPlayingAudio) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (uiState.isPlayingAudio) "Oprește audio" else "Redă audio",
                        tint = if (uiState.isPlayingAudio) Color.Red else Color(0xFF00BCD4)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (uiState.isPlayingAudio) "STOP" else "REDĂ",
                        color = if (uiState.isPlayingAudio) Color.Red else Color(0xFF00BCD4),
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp
                    )
                }
            }

            // 4. Transposed IR Vibrational Spectrum Table
            if (uiState.activeWaves.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White.copy(alpha = 0.04f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF00BCD4).copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("MODURI VIBRAȚIONALE IR → AUDIO (OCTAVARE EXACTĂ)", color = Color(0xFF00BCD4), fontSize = 10.sp, fontWeight = FontWeight.Black)
                        uiState.activeWaves.forEach { wave ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(wave.modeLabel, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text(
                                    "${wave.irWavenumberCm1} cm⁻¹ → ${"%.1f".format(wave.frequencyHz)} Hz",
                                    color = Color.Cyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 5. AI Spectroscopy Report
            if (uiState.aiSonicReport != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White.copy(0.05f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF00BCD4).copy(alpha = 0.3f))
                ) {
                    Text(
                        text = uiState.aiSonicReport!!,
                        color = Color.White.copy(alpha = 0.9f),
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
fun SonicWaveCanvas(waves: List<SoundWave>, offset: Float) {
    val palette = listOf(
        Color(0xFF00E5FF),
        Color(0xFF69F0AE),
        Color(0xFFFFD54F),
        Color(0xFFCE93D8),
        Color(0xFFFF8A65)
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        if (waves.isEmpty()) {
            drawLine(
                color = Color(0xFF00BCD4).copy(alpha = 0.25f),
                start = Offset(0f, h * 0.62f),
                end = Offset(w, h * 0.62f),
                strokeWidth = 2f
            )
            return@Canvas
        }

        val baseY = h * 0.62f
        val maxAmpPx = h * 0.24f

        waves.forEachIndexed { index, wave ->
            val path = Path()
            val spatialFreq = (wave.frequencyHz / 220f) * 0.015f
            val amp = maxAmpPx * wave.amplitude * 0.7f
            path.moveTo(0f, baseY)
            var x = 0f
            while (x <= w) {
                val y = baseY + sin(x * spatialFreq + offset + wave.phase) * amp
                path.lineTo(x, y)
                x += 6f
            }
            drawPath(
                path = path,
                color = palette[index % palette.size].copy(alpha = 0.65f),
                style = Stroke(width = 2.2f)
            )
        }
    }
}
