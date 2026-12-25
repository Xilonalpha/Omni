package com.chemscanner.omniscient.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.chemscanner.omniscient.marrow.data.models.ScanHistory
import com.chemscanner.omniscient.marrow.repository.MainRepository
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

/**
 * Displays the real molecular identification report and captured photo from Room / ScannerViewModel.
 */
@AndroidEntryPoint
class ChemicalDetailsActivity : AppCompatActivity() {

    @Inject lateinit var mainRepository: MainRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scanIdLong = intent.getStringExtra("SCAN_ID")?.toLongOrNull()
        val extraName = intent.getStringExtra("CHEMICAL_NAME")
        val extraFormula = intent.getStringExtra("CHEMICAL_FORMULA")
        val extraReport = intent.getStringExtra("CHEMICAL_REPORT")

        setContent {
            ChemicalDetailsScreen(
                scanId = scanIdLong,
                initialName = extraName,
                initialFormula = extraFormula,
                initialReport = extraReport,
                loadScan = { id -> mainRepository.getScanById(id) },
                onOpenHistory = { startActivity(Intent(this, HistoryActivity::class.java)) },
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChemicalDetailsScreen(
    scanId: Long?,
    initialName: String?,
    initialFormula: String?,
    initialReport: String?,
    loadScan: suspend (Long) -> ScanHistory?,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit
) {
    var scanRecord by remember { mutableStateOf<ScanHistory?>(null) }
    var isLoading by remember { mutableStateOf(scanId != null && initialReport.isNullOrBlank()) }

    LaunchedEffect(scanId) {
        if (scanId != null) {
            scanRecord = runCatching { loadScan(scanId) }.getOrNull()
            isLoading = false
        }
    }

    val displayName = scanRecord?.chemicalName?.ifBlank { null } ?: initialName ?: "Compus scanat"
    val displayFormula = scanRecord?.chemicalFormula?.ifBlank { null } ?: initialFormula ?: "N/A"
    val displayReport = scanRecord?.resultDescription?.ifBlank { null } ?: initialReport
        ?: "Nu există raport salvat pentru această scanare."
    val imagePath = scanRecord?.imagePath

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "RAPORT MOLECULAR",
                        color = Color.Cyan,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chem_details_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF04080E))
            )
        },
        containerColor = Color(0xFF04080E)
    ) { padding ->
        if (isLoading) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Color.Cyan)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF04080E), Color(0xFF0A1420))))
                    .padding(padding)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!imagePath.isNullOrBlank() && File(imagePath).exists()) {
                    item {
                        AsyncImage(
                            model = File(imagePath),
                            contentDescription = "Imagine scanată",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                }

                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0E1A26),
                        border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Science, contentDescription = null, tint = Color.Cyan)
                                Text(displayName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                            }
                            Text(
                                "Formulă moleculară: $displayFormula",
                                color = Color.Cyan,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Salvat automat în Arhiva Akasha${if (scanId != null) " (#$scanId)" else ""}",
                                color = Color(0xFF8FA6B8),
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0B141E),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "ANALIZĂ ȘI SIGURANȚĂ",
                                color = Color.Cyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = displayReport,
                                color = Color.White,
                                fontSize = 14.sp,
                                lineHeight = 22.sp
                            )
                        }
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = onOpenHistory,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("chem_details_history"),
                            border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, tint = Color.Cyan)
                            Spacer(Modifier.padding(4.dp))
                            Text("Arhiva Akasha", color = Color.Cyan, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onBack,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("chem_details_done"),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Înapoi", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}
