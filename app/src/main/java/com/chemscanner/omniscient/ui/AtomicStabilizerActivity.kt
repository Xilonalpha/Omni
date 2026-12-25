package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.ParticleGameViewModel
import com.chemscanner.omniscient.ui.viewmodels.ParticleType
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class AtomicStabilizerActivity : AppCompatActivity() {

    private val viewModel: ParticleGameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AtomicStabilizerScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtomicStabilizerScreen(
    viewModel: ParticleGameViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "ATOMIC STABILIZER",
                        color = Color.Cyan,
                        style = MaterialTheme.typography.labelLarge.copy(
                            letterSpacing = 2.sp,
                            fontWeight = FontWeight.Black
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("game_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                actions = {
                    if (uiState.gameActive) {
                        IconButton(onClick = { viewModel.stopGame() }, modifier = Modifier.testTag("game_stop")) {
                            Icon(Icons.Default.Stop, contentDescription = "Oprește jocul", tint = Color(0xFFFF5252))
                        }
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
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // HUD Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GameStat("SCORE", "${uiState.score}", Color.White)
                GameStat("STABILITY", "${uiState.stability}%", if (uiState.stability > 40) Color(0xFF00E676) else Color(0xFFFF5252))
                GameStat("MULT", "x${"%.1f".format(uiState.multiplier)}", Color.Cyan)
                GameStat("BEST", "${uiState.highScore}", Color(0xFFFFD700))
            }

            LinearProgressIndicator(
                progress = { (uiState.stability / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = if (uiState.stability > 40) Color(0xFF00E676) else Color(0xFFFF5252),
                trackColor = Color.White.copy(alpha = 0.12f)
            )

            // Responsive Game Field using BoxWithConstraints
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF020508))
                    .border(1.dp, Color.Cyan.copy(0.25f), RoundedCornerShape(24.dp))
            ) {
                val particleSize = 48.dp
                val usableWidth = (maxWidth - particleSize).coerceAtLeast(1.dp)
                val usableHeight = (maxHeight - particleSize).coerceAtLeast(1.dp)

                if (!uiState.gameActive) {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (uiState.isGameOver) {
                            Text(
                                "REACTOR INSTABIL • GAME OVER",
                                color = Color(0xFFFF5252),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "Scor final: ${uiState.score} • Record: ${uiState.highScore}",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Surface(
                                color = Color.White.copy(alpha = 0.05f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    "Atinge atomii H (Cyan +10) și Au (Aur +50, +10% stabilitate).\nEvită U (Roșu -25% stabilitate) și nu lăsa atomii H să cadă!",
                                    color = Color(0xFFC8DCE8),
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        Button(
                            onClick = { viewModel.startGame() },
                            modifier = Modifier.height(48.dp).testTag("game_start_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(if (uiState.isGameOver) Icons.Default.Refresh else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (uiState.isGameOver) "JOACĂ DIN NOU" else "START STABILIZATION", fontWeight = FontWeight.Black)
                        }
                    }
                }

                uiState.particles.forEach { particle ->
                    val color = when (particle.type) {
                        ParticleType.STABLE -> Color.Cyan
                        ParticleType.UNSTABLE -> Color(0xFFFF5252)
                        ParticleType.BONUS -> Color(0xFFFFD700)
                    }
                    val xOffset = usableWidth * particle.x.coerceIn(0f, 1f)
                    val yOffset = usableHeight * particle.y.coerceIn(0f, 1f)

                    Box(
                        modifier = Modifier
                            .offset(x = xOffset, y = yOffset)
                            .size(particleSize)
                            .clip(CircleShape)
                            .background(color.copy(0.22f))
                            .border(1.5.dp, color, CircleShape)
                            .clickable { viewModel.onParticleClick(particle.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (particle.type) {
                                ParticleType.STABLE -> "H"
                                ParticleType.UNSTABLE -> "U"
                                ParticleType.BONUS -> "Au"
                            },
                            color = color,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GameStat(label: String, value: String, valueColor: Color = Color.White) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(value, color = valueColor, fontSize = 20.sp, fontWeight = FontWeight.Black)
    }
}
