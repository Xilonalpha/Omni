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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.chemscanner.omniscient.marrow.services.Exoplanet2026Item
import com.chemscanner.omniscient.marrow.services.LigoWaveEvent
import com.chemscanner.omniscient.marrow.services.RomanObservationItem
import com.chemscanner.omniscient.marrow.services.Satellite2026Item
import com.chemscanner.omniscient.ui.viewmodels.Observatory2026ViewModel
import com.chemscanner.omniscient.ui.viewmodels.ObservatoryTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Observatory2026Screen(
    onBack: () -> Unit,
    viewModel: Observatory2026ViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val snap = state.snapshot

    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF030710), Color(0xFF0A1426), Color(0xFF040812))
    )
    val accentCyan = Color(0xFF00E5FF)
    val accentGold = Color(0xFFFFD54F)
    val accentGreen = Color(0xFF00E676)
    val accentViolet = Color(0xFFB388FF)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "OBSERVATOR REAL 2026",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            "NASA Roman • LIGO GWOSC • CelesTrak 2026",
                            color = accentCyan.copy(alpha = 0.85f),
                            fontSize = 10.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("obs2026_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Înapoi",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshLiveTelemetry() },
                        modifier = Modifier.testTag("obs2026_refresh_button")
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Reîmprospătează date reale",
                            tint = accentCyan
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = Color(0xFF030710)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(padding)
                .navigationBarsPadding()
        ) {
            // LIVE VERIFIED DATA BANNER
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp),
                color = accentGreen.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, accentGreen.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Verified,
                        contentDescription = "Date reale verificate",
                        tint = accentGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (snap.lastSyncUtc != null)
                            "100% API-uri oficiale (0 date simulate) • Sync: ${snap.lastSyncUtc}"
                        else
                            "Se interoghează serverele NASA, LIGO/GWOSC și CelesTrak...",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 11.sp
                    )
                }
            }

            // TABS
            val tabs = ObservatoryTab.entries
            TabRow(
                selectedTabIndex = tabs.indexOf(state.selectedTab),
                containerColor = Color.Transparent,
                contentColor = accentCyan,
                indicator = { tabPositions ->
                    val idx = tabs.indexOf(state.selectedTab)
                    if (idx in tabPositions.indices) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[idx]),
                            color = accentCyan
                        )
                    }
                }
            ) {
                tabs.forEach { tab ->
                    Tab(
                        selected = state.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        modifier = Modifier.testTag("obs2026_tab_${tab.name.lowercase()}"),
                        text = {
                            Text(
                                tab.title,
                                fontSize = 12.sp,
                                fontWeight = if (state.selectedTab == tab) FontWeight.Black else FontWeight.Medium,
                                color = if (state.selectedTab == tab) accentCyan else Color.White.copy(alpha = 0.65f)
                            )
                        }
                    )
                }
            }

            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = accentCyan)
                        Text(
                            "Preluare telemetrie reală din NASA, LIGO și NORAD/CelesTrak...",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (snap.errors.isNotEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFF5252).copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.4f))
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        snap.errors.joinToString("\n"),
                                        color = Color(0xFFFFCDD2),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    when (state.selectedTab) {
                        ObservatoryTab.ROMAN_2026 -> {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF0E1B30),
                                    border = BorderStroke(1.dp, accentGold.copy(alpha = 0.4f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "NANCY GRACE ROMAN SPACE TELESCOPE (NASA • 2026)",
                                            color = accentGold,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                        Text(
                                            "Orbită Halo L2 (~1.5 mil. km) • Oglindă 2.4m • Wide Field Instrument 300 MP (câmp vizual 100× Hubble) + Coronagraf exoplanete. Date live din NASA Images API, Spaceflight News și NASA Exoplanet Archive.",
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }

                            if (snap.romanNews.isNotEmpty()) {
                                item { SectionTitle("RAPOARTE LIVE MISIUNE ROMAN (SPACEFLIGHT NEWS API)", accentCyan) }
                                items(snap.romanNews, key = { "news_${it.id}" }) { item ->
                                    RomanCard(item, accentGold) {
                                        viewModel.analyzeRealTelemetryWithAi(
                                            item.title,
                                            "Sursă: ${item.source} (${item.dateUtc}). Rezumat oficial: ${item.description}"
                                        )
                                    }
                                }
                            }

                            if (snap.romanMedia.isNotEmpty()) {
                                item { SectionTitle("ARHIVA OFICIALĂ NASA IMAGES — ROMAN", accentGold) }
                                items(snap.romanMedia, key = { "media_${it.id}" }) { item ->
                                    RomanCard(item, accentCyan) {
                                        viewModel.analyzeRealTelemetryWithAi(
                                            item.title,
                                            "NASA ID: ${item.id}, Dată: ${item.dateUtc}. Descriere NASA: ${item.description}"
                                        )
                                    }
                                }
                            }

                            if (snap.recentExoplanets.isNotEmpty()) {
                                item { SectionTitle("EXOPLANETE CONFIRMATE 2025–2026 (NASA CALTECH TAP API)", accentGreen) }
                                items(snap.recentExoplanets, key = { "exo_${it.planetName}" }) { exo ->
                                    ExoplanetCard(exo, accentGreen) {
                                        viewModel.analyzeRealTelemetryWithAi(
                                            "Exoplaneta ${exo.planetName}",
                                            "Stea gazdă: ${exo.hostStar}, An confirmare: ${exo.discoveryYear}, Metodă: ${exo.method}, Perioadă orbitală: ${exo.orbitalPeriodDays ?: "N/A"} zile, Rază: ${exo.radiusEarth ?: "N/A"} R_Earth, Distanță: ${exo.distanceParsecs ?: "N/A"} pc."
                                        )
                                    }
                                }
                            }

                            if (snap.romanMedia.isEmpty() && snap.romanNews.isEmpty() && snap.recentExoplanets.isEmpty()) {
                                item { EmptyRealDataState("Nu au putut fi încărcate date live NASA Roman. Verifică conexiunea la internet și apasă Reîmprospătează.") }
                            }
                        }

                        ObservatoryTab.LIGO_WAVES -> {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF14112B),
                                    border = BorderStroke(1.dp, accentViolet.copy(alpha = 0.45f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "LIGO / VIRGO / KAGRA — UNDE GRAVITAȚIONALE REALE",
                                            color = accentViolet,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                        Text(
                                            "Detecții reale preluate direct din LIGO GraceDB (superevenimente publice O4+) și catalogul oficial GWOSC (Gravitational Wave Open Science Center). Fără evenimente simulate.",
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }

                            if (snap.ligoEvents.isNotEmpty()) {
                                items(snap.ligoEvents, key = { "ligo_${it.id}" }) { ev ->
                                    LigoEventCard(ev, accentViolet) {
                                        viewModel.analyzeRealTelemetryWithAi(
                                            "Eveniment LIGO ${ev.id}",
                                            "API: ${ev.sourceApi}, UTC: ${ev.utcTime}, Catalog: ${ev.catalogOrCategory}, Instrumente: ${ev.instruments}, M1=${ev.mass1Solar ?: "N/A"} M☉, M2=${ev.mass2Solar ?: "N/A"} M☉, Distanță=${ev.distanceMpc ?: "N/A"} Mpc, SNR=${ev.snr ?: "N/A"}, FAR=${ev.falseAlarmRateHz ?: "N/A"} Hz, Etichete=${ev.labels}"
                                        )
                                    }
                                }
                            } else {
                                item { EmptyRealDataState("Nicio detecție LIGO nu a putut fi descărcată momentan de pe GraceDB/GWOSC. Nicio dată falsă nu a fost afișată.") }
                            }
                        }

                        ObservatoryTab.SATELLITES_2026 -> {
                            if (snap.satellites2026.isNotEmpty()) {
                                item { SectionTitle("SATELIȚI LANSATI RECENT ÎN 2026 (CELESTRAK / NORAD GP)", accentCyan) }
                                items(snap.satellites2026, key = { "s26_${it.noradCatId}_${it.name}" }) { sat ->
                                    SatelliteCard(sat, accentCyan) {
                                        viewModel.analyzeRealTelemetryWithAi(
                                            "Satelit ${sat.name}",
                                            "NORAD ID: ${sat.noradCatId}, Designator internațional: ${sat.internationalDesignator}, Epoch: ${sat.epochUtc}, Înclinație: ${"%.2f".format(sat.inclinationDeg)}°, Altitudine calculată Kepler: ${"%.1f".format(sat.approxAltitudeKm)} km, Perioadă: ${"%.1f".format(sat.periodMinutes)} min."
                                        )
                                    }
                                }
                            }

                            if (snap.scienceSatellites.isNotEmpty()) {
                                item { SectionTitle("SATELIȚI ȘTIINȚIFICI ACTIVI PE ORBITĂ (CELESTRAK SCIENCE)", accentGreen) }
                                items(snap.scienceSatellites, key = { "sci_${it.noradCatId}_${it.name}" }) { sat ->
                                    SatelliteCard(sat, accentGreen) {
                                        viewModel.analyzeRealTelemetryWithAi(
                                            "Satelit Științific ${sat.name}",
                                            "NORAD ID: ${sat.noradCatId}, Designator: ${sat.internationalDesignator}, Epoch: ${sat.epochUtc}, Înclinație: ${"%.2f".format(sat.inclinationDeg)}°, Altitudine aprox: ${"%.1f".format(sat.approxAltitudeKm)} km, Perioadă: ${"%.1f".format(sat.periodMinutes)} min."
                                        )
                                    }
                                }
                            }

                            if (snap.satellites2026.isEmpty() && snap.scienceSatellites.isEmpty()) {
                                item { EmptyRealDataState("Nu s-au putut prelua elementele orbitale NORAD de pe CelesTrak. Verifică internetul și reîncearcă.") }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

    if (state.aiAnalysisTitle != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissAiAnalysis() },
            containerColor = Color(0xFF0C1726),
            title = {
                Text(
                    state.aiAnalysisTitle ?: "Analiză AI",
                    color = accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black
                )
            },
            text = {
                if (state.isAnalyzingWithAi) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = accentCyan, strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Analizez datele reale cu motorul AI activ...", color = Color.White, fontSize = 12.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.aiProviderUsed.isNotBlank()) {
                            Text(
                                "Motor: ${state.aiProviderUsed}",
                                color = accentGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            state.aiAnalysisBody ?: "",
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissAiAnalysis() }) {
                    Text("Închide", color = accentCyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun SectionTitle(title: String, color: Color) {
    Text(
        text = title,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 1.1.sp,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun EmptyRealDataState(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Text(
            text = message,
            color = Color(0xFFAEC0D0),
            fontSize = 12.sp,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun RomanCard(
    item: RomanObservationItem,
    accent: Color,
    onAnalyze: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0C1624),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!item.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.imageUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
            Text(item.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("${item.source} • ${item.dateUtc}", color = accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            if (item.description.isNotBlank()) {
                Text(item.description, color = Color(0xFFB5C7D8), fontSize = 12.sp, lineHeight = 16.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAnalyze) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Analizează cu AI", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ExoplanetCard(
    exo: Exoplanet2026Item,
    accent: Color,
    onAnalyze: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0B191B),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Public, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(exo.planetName, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${exo.discoveryYear}", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Black)
            }
            Text("Stea gazdă: ${exo.hostStar} • Metodă: ${exo.method}", color = Color(0xFFAED8C6), fontSize = 11.sp)
            val metrics = buildList {
                exo.orbitalPeriodDays?.let { add("Perioadă: ${"%.2f".format(it)} zile") }
                exo.radiusEarth?.let { add("Rază: ${"%.2f".format(it)} R⊕") }
                exo.distanceParsecs?.let { add("Distanță: ${"%.1f".format(it)} pc") }
            }.joinToString(" • ")
            if (metrics.isNotBlank()) {
                Text(metrics, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAnalyze) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Analiză AI", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LigoEventCard(
    ev: LigoWaveEvent,
    accent: Color,
    onAnalyze: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        color = Color(0xFF131126),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(ev.id, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                Text(ev.catalogOrCategory, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text("${ev.sourceApi} • ${ev.utcTime}", color = Color(0xFFC5B4FF), fontSize = 11.sp)
            Text("Detectori: ${ev.instruments}", color = Color(0xFFAAB7C8), fontSize = 11.sp)

            val physicsLine = buildList {
                if (ev.mass1Solar != null && ev.mass2Solar != null) {
                    add("Mase: ${"%.1f".format(ev.mass1Solar)} + ${"%.1f".format(ev.mass2Solar)} M☉")
                }
                ev.distanceMpc?.let { add("Distanță: ${"%.0f".format(it)} Mpc") }
                ev.snr?.let { add("SNR: ${"%.1f".format(it)}") }
                ev.falseAlarmRateHz?.let { add("FAR: ${"%.2e".format(it)} Hz") }
            }.joinToString(" • ")

            if (physicsLine.isNotBlank()) {
                Text(physicsLine, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
            if (ev.labels.isNotBlank()) {
                Text("Etichete: ${ev.labels}", color = Color(0xFF9EAAC0), fontSize = 10.sp)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAnalyze) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Explică cu AI", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SatelliteCard(
    sat: Satellite2026Item,
    accent: Color,
    onAnalyze: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0B1622),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(sat.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("NORAD ${sat.noradCatId}", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
            Text(
                "COSPAR: ${sat.internationalDesignator} • Epoch: ${sat.epochUtc}",
                color = Color(0xFFA0BCD0),
                fontSize = 11.sp
            )
            Text(
                "Altitudine: ~${"%.0f".format(sat.approxAltitudeKm)} km • Înclinație: ${"%.2f".format(sat.inclinationDeg)}° • Perioadă: ${"%.1f".format(sat.periodMinutes)} min",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 11.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAnalyze) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Analiză Orbitală AI", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
