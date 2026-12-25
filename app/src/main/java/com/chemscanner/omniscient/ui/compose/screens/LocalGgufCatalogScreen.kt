package com.chemscanner.omniscient.ui.compose.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.chemscanner.omniscient.marrow.services.GgufModelDownloadState
import com.chemscanner.omniscient.marrow.services.GgufModelSpec
import com.chemscanner.omniscient.ui.viewmodels.LocalGgufCatalogViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalGgufCatalogScreen(
    onBack: () -> Unit,
    viewModel: LocalGgufCatalogViewModel = hiltViewModel()
) {
    val state by viewModel.runtimeState.collectAsState()
    val testState by viewModel.testState.collectAsState()
    val providerLabel by viewModel.activeProviderLabel.collectAsState()
    var testPrompt by remember { mutableStateOf("Explică pe scurt formula apei (H2O).") }

    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF04080E), Color(0xFF0B1522), Color(0xFF050A10))
    )
    val accentCyan = Color(0xFF00E5FF)
    val accentGreen = Color(0xFF00E676)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "CATALOG MODELE GGUF",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            "llama.cpp Nativ • 100% Gratuit Offline",
                            color = accentCyan.copy(alpha = 0.8f),
                            fontSize = 10.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("gguf_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Înapoi",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = Color(0xFF04080E)
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(padding)
                .navigationBarsPadding()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. GLOBAL TAKEOVER CONTROL CARD
                item {
                    val activeSpec = state.catalog.find { it.id == state.activeModelId }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = if (state.isTakeoverEnabled) accentGreen.copy(alpha = 0.12f) else Color(0xFF0F1B29),
                        border = BorderStroke(
                            1.dp,
                            if (state.isTakeoverEnabled) accentGreen.copy(alpha = 0.6f) else accentCyan.copy(alpha = 0.25f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Default.Memory,
                                        contentDescription = "Motor Local GGUF",
                                        tint = if (state.isTakeoverEnabled) accentGreen else accentCyan,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            "PREIA TOATE COMENZILE",
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.8.sp
                                        )
                                        Text(
                                            if (state.isTakeoverEnabled && activeSpec != null)
                                                "ACTIV: ${activeSpec.name} rulează local"
                                            else
                                                "Oprit • Se folosesc API-urile AI gratuite",
                                            color = if (state.isTakeoverEnabled) accentGreen else Color(0xFF9EB3C2),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Switch(
                                    checked = state.isTakeoverEnabled,
                                    onCheckedChange = { viewModel.toggleTakeover(it) },
                                    modifier = Modifier.testTag("gguf_takeover_switch"),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.Black,
                                        checkedTrackColor = accentGreen,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = Color.White.copy(alpha = 0.15f)
                                    )
                                )
                            }

                            Text(
                                text = state.statusMessage,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Motor curent: $providerLabel",
                                    color = accentCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (state.lastTokensPerSec > 0f) {
                                    Text(
                                        "${"%.1f".format(state.lastTokensPerSec)} tok/s",
                                        color = accentGreen,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (state.isLoadingModel) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = accentGreen,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Se încarcă modelul GGUF în memoria RAM...",
                                        color = accentGreen,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. LIVE TEST CONSOLE
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0C1622),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "TEST RAPID MOTOR AI ACTIV",
                                color = accentCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            OutlinedTextField(
                                value = testPrompt,
                                onValueChange = { testPrompt = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gguf_test_prompt_input"),
                                placeholder = { Text("Scrie o comandă de test...", color = Color.Gray) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = accentCyan,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f)
                                ),
                                maxLines = 2
                            )
                            Button(
                                onClick = { viewModel.runTestCommand(testPrompt) },
                                enabled = !testState.isRunningTest && testPrompt.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("gguf_test_run_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (state.isTakeoverEnabled) accentGreen else accentCyan,
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (testState.isRunningTest) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = Color.Black,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Se procesează...", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Testează Comanda Acum", fontWeight = FontWeight.Black)
                                }
                            }

                            testState.lastResponse?.let { reply ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color.Black.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "Răspuns (${testState.providerUsed}):",
                                            color = accentGreen,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            reply,
                                            color = Color.White.copy(alpha = 0.92f),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. SECTION HEADER
                item {
                    Text(
                        "MODELE MICI GGUF DISPONIBILE (HUGGINGFACE DIRECT)",
                        color = accentCyan.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                // 4. CATALOG CARDS
                items(state.catalog, key = { it.id }) { spec ->
                    val isDownloaded = spec.id in state.downloadedIds
                    val isActive = state.activeModelId == spec.id && state.isTakeoverEnabled
                    val downloadState = state.downloadStates[spec.id]
                    val localMb = state.downloadedSizesMb[spec.id]

                    GgufCatalogCard(
                        spec = spec,
                        isDownloaded = isDownloaded,
                        isActive = isActive,
                        localSizeMb = localMb,
                        downloadState = downloadState,
                        accentCyan = accentCyan,
                        accentGreen = accentGreen,
                        onDownload = { viewModel.downloadModel(spec.id) },
                        onCancel = { viewModel.cancelDownload(spec.id) },
                        onActivate = { viewModel.activateModel(spec.id) },
                        onDelete = { viewModel.deleteModel(spec.id) }
                    )
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun GgufCatalogCard(
    spec: GgufModelSpec,
    isDownloaded: Boolean,
    isActive: Boolean,
    localSizeMb: Long?,
    downloadState: GgufModelDownloadState?,
    accentCyan: Color,
    accentGreen: Color,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onActivate: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gguf_card_${spec.id}"),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0E1824),
        border = BorderStroke(
            1.dp,
            when {
                isActive -> accentGreen.copy(alpha = 0.75f)
                isDownloaded -> accentCyan.copy(alpha = 0.4f)
                else -> Color.White.copy(alpha = 0.08f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        spec.name,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${spec.family} • ${spec.parameters} • ${spec.quantization} • ~${localSizeMb ?: spec.approxSizeMb} MB",
                        color = accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isActive) accentGreen.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f)
                ) {
                    Text(
                        text = when {
                            isActive -> "ACTIV"
                            isDownloaded -> "LOCAL"
                            else -> "RAM ${spec.recommendedRamGb}GB+"
                        },
                        color = if (isActive) accentGreen else Color.White.copy(alpha = 0.75f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                spec.descriptionRo,
                color = Color(0xFFB0C4D4),
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            if (downloadState?.isDownloading == true) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val dlMb = downloadState.downloadedBytes / (1024f * 1024f)
                    val totMb = (downloadState.totalBytes / (1024f * 1024f)).coerceAtLeast(1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${"%.1f".format(dlMb)} / ${"%.0f".format(totMb)} MB (${(downloadState.progress * 100).toInt()}%)",
                            color = accentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${"%.2f".format(downloadState.speedMbPerSec)} MB/s",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                    LinearProgressIndicator(
                        progress = { downloadState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = accentCyan,
                        trackColor = Color.White.copy(alpha = 0.1f)
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gguf_cancel_${spec.id}"),
                        border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFFF5252))
                        Spacer(Modifier.width(6.dp))
                        Text("Anulează descărcarea", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                downloadState?.error?.let { err ->
                    Text(
                        "Eroare: $err",
                        color = Color(0xFFFF6E6E),
                        fontSize = 11.sp
                    )
                }

                if (isDownloaded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onActivate,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gguf_activate_${spec.id}"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isActive) accentGreen else accentCyan,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                if (isActive) Icons.Default.CheckCircle else Icons.Default.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (isActive) "Activ • Preia Comenzile" else "Activează Local",
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp
                            )
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("gguf_delete_${spec.id}"),
                            border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Șterge modelul",
                                tint = Color(0xFFFF5252)
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gguf_download_${spec.id}"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentCyan.copy(alpha = 0.18f),
                            contentColor = accentCyan
                        ),
                        border = BorderStroke(1.dp, accentCyan.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Descarcă Local (~${spec.approxSizeMb} MB)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
