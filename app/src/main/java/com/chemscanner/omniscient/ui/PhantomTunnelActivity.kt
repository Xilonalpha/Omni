package com.chemscanner.omniscient.ui

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.marrow.services.DohProvider
import com.chemscanner.omniscient.marrow.services.PhantomDnsLogEntry
import com.chemscanner.omniscient.marrow.services.PhantomTunnelState
import com.chemscanner.omniscient.marrow.services.SovereignVpnService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@AndroidEntryPoint
class PhantomTunnelActivity : AppCompatActivity() {

    private var pendingStartProvider: DohProvider = DohProvider.QUAD9
    private var pendingTrackerShield: Boolean = true

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            launchVpnService(pendingStartProvider, pendingTrackerShield)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by SovereignVpnService.tunnelState.collectAsState()
            PhantomTunnelScreen(
                state = state,
                onBack = { finish() },
                onToggleVpn = {
                    if (state.isActive) {
                        stopVpnService()
                    } else {
                        requestAndStartVpn(state.provider, state.trackerShieldEnabled)
                    }
                },
                onSelectProvider = { provider ->
                    SovereignVpnService.updatePreferences(provider, state.trackerShieldEnabled)
                    if (state.isActive) {
                        val updateIntent = Intent(this, SovereignVpnService::class.java).apply {
                            action = SovereignVpnService.ACTION_UPDATE_CONFIG
                            putExtra(SovereignVpnService.EXTRA_PROVIDER, provider.name)
                            putExtra(SovereignVpnService.EXTRA_TRACKER_SHIELD, state.trackerShieldEnabled)
                        }
                        startService(updateIntent)
                    }
                },
                onToggleTrackerShield = { enabled ->
                    SovereignVpnService.updatePreferences(state.provider, enabled)
                    if (state.isActive) {
                        val updateIntent = Intent(this, SovereignVpnService::class.java).apply {
                            action = SovereignVpnService.ACTION_UPDATE_CONFIG
                            putExtra(SovereignVpnService.EXTRA_PROVIDER, state.provider.name)
                            putExtra(SovereignVpnService.EXTRA_TRACKER_SHIELD, enabled)
                        }
                        startService(updateIntent)
                    }
                }
            )
        }
    }

    private fun requestAndStartVpn(provider: DohProvider, trackerShield: Boolean) {
        pendingStartProvider = provider
        pendingTrackerShield = trackerShield
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            launchVpnService(provider, trackerShield)
        }
    }

    private fun launchVpnService(provider: DohProvider, trackerShield: Boolean) {
        val intent = Intent(this, SovereignVpnService::class.java).apply {
            action = SovereignVpnService.ACTION_START
            putExtra(SovereignVpnService.EXTRA_PROVIDER, provider.name)
            putExtra(SovereignVpnService.EXTRA_TRACKER_SHIELD, trackerShield)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopVpnService() {
        val intent = Intent(this, SovereignVpnService::class.java).apply {
            action = SovereignVpnService.ACTION_STOP
        }
        startService(intent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhantomTunnelScreen(
    state: PhantomTunnelState,
    onBack: () -> Unit,
    onToggleVpn: () -> Unit,
    onSelectProvider: (DohProvider) -> Unit,
    onToggleTrackerShield: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    val accent = if (state.isActive) Color(0xFF00E676) else Color(0xFFFFD700)
    val bgBrush = Brush.verticalGradient(listOf(Color(0xFF05080D), Color(0xFF0A131C)))

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "PHANTOM TUNNEL",
                        color = accent,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                        fontSize = 15.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("phantom_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF05080D))
            )
        },
        containerColor = Color(0xFF05080D)
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Primary VPN Status & Connect/Disconnect Card
            item {
                Spacer(Modifier.height(4.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1A24)),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            modifier = Modifier.size(64.dp),
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.5.dp, accent)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.VpnLock,
                                    contentDescription = "Status tunel VPN",
                                    tint = accent,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (state.isActive) "TUNEL CRIPTAT ACTIV" else "TUNEL DECONECTAT",
                            color = accent,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = state.statusText,
                            color = Color(0xFFB0BEC5),
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "VPN Android real (TUN 10.111.222.1) • Criptează interogările DNS prin TLS 1.3 (RFC 8484 DoH) și blochează trackerele local, fără a încetini internetul.",
                            color = Color(0xFF78909C),
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )

                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onToggleVpn,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("phantom_toggle_vpn_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isActive) Color(0xFFD32F2F) else Color(0xFF00E676),
                                contentColor = if (state.isActive) Color.White else Color.Black
                            )
                        ) {
                            Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.isActive) "OPREȘTE PHANTOM TUNNEL" else "ACTIVEAZĂ PHANTOM TUNNEL",
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp
                            )
                        }
                    }
                }
            }

            // 2. Real Live Counters
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PhantomStatBox(
                        label = "DNS CRIPTATE",
                        value = "${state.totalQueries}",
                        accent = Color(0xFF00E5FF),
                        modifier = Modifier.weight(1f)
                    )
                    PhantomStatBox(
                        label = "BLOCATE",
                        value = "${state.blockedQueries}",
                        accent = Color(0xFFFF5252),
                        modifier = Modifier.weight(1f)
                    )
                    PhantomStatBox(
                        label = "LATENȚĂ DoH",
                        value = if (state.avgLatencyMs > 0) "${state.avgLatencyMs} ms" else "—",
                        accent = Color(0xFFFFD700),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. DoH Upstream Provider Selector & Tracker Shield Toggle
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1A24)),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "SERVER DNS CRIPTAT (DoH TLS 1.3)",
                                color = Color(0xFF00E5FF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                        Spacer(Modifier.height(10.dp))

                        DohProvider.entries.forEach { provider ->
                            val selected = state.provider == provider
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectProvider(provider) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .testTag("doh_provider_${provider.name.lowercase()}"),
                                label = {
                                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                        Text(
                                            text = provider.displayName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (selected) Color.Black else Color.White
                                        )
                                        Text(
                                            text = provider.subtitle,
                                            fontSize = 11.sp,
                                            color = if (selected) Color(0xFF1B1B1B) else Color(0xFF90A4AE)
                                        )
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF00E5FF),
                                    containerColor = Color(0xFF162430)
                                )
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("Scut Anti-Tracker & Reclame", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(
                                        "Blochează local domenii de tracking/telemetrie cu răspuns NXDOMAIN real",
                                        color = Color(0xFF90A4AE),
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = state.trackerShieldEnabled,
                                onCheckedChange = onToggleTrackerShield,
                                modifier = Modifier.testTag("phantom_tracker_shield_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = Color(0xFF00E676)
                                )
                            )
                        }
                    }
                }
            }

            // 4. Live Self-Test Button (real RFC 8484 DoH verification)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1A24)),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (!isTesting) {
                                    isTesting = true
                                    scope.launch {
                                        testResult = runRealDohDiagnostic(state.provider)
                                        isTesting = false
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("phantom_test_doh_button"),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF00E5FF))
                                Spacer(Modifier.width(10.dp))
                                Text("Se testează conexiunea DoH...", color = Color(0xFF00E5FF))
                            } else {
                                Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = Color(0xFF00E5FF))
                                Spacer(Modifier.width(8.dp))
                                Text("VERIFICĂ REAL CONEXIUNEA DoH", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold)
                            }
                        }

                        if (testResult != null) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = testResult!!,
                                color = Color(0xFFE0F7FA),
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // 5. Real-time Intercepted DNS Traffic Log
            item {
                Text(
                    text = "TRAFIC DNS REAL INTERCEPTAT (${state.recentLogs.size})",
                    color = Color(0xFFFFD700),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.2.sp
                )
            }

            if (state.recentLogs.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0F1A24),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f))
                    ) {
                        Text(
                            text = if (state.isActive) {
                                "Tunelul este activ. Deschide browserul sau orice aplicație pentru a vedea interogările DNS reale criptate în timp real."
                            } else {
                                "Apasă ACTIVEAZĂ PHANTOM TUNNEL pentru a porni tunelul VPN Android și criptarea DNS-over-HTTPS."
                            },
                            color = Color(0xFF90A4AE),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(state.recentLogs) { entry ->
                    PhantomDnsLogRow(entry)
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun PhantomStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0F1A24),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = Color(0xFF90A4AE), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(value, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun PhantomDnsLogRow(entry: PhantomDnsLogEntry) {
    val timeStr = remember(entry.timestampMs) {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(entry.timestampMs))
    }
    val statusColor = if (entry.blocked) Color(0xFFFF5252) else Color(0xFF00E676)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0E1822),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (entry.blocked) Icons.Default.Block else Icons.Default.CheckCircle,
                contentDescription = if (entry.blocked) "Blocat" else "Criptat",
                tint = statusColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.domain,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "$timeStr • ${if (entry.blocked) "BLOCAT (NXDOMAIN)" else "DoH ${entry.provider} • ${entry.latencyMs} ms"}",
                    color = statusColor,
                    fontSize = 10.sp
                )
            }
        }
    }
}

/**
 * Executes a real RFC 8484 DNS-over-HTTPS wire query for "nasa.gov" against the selected upstream
 * resolver and returns the actual measured TLS 1.3 round-trip latency and response code.
 */
private suspend fun runRealDohDiagnostic(provider: DohProvider): String = withContext(Dispatchers.IO) {
    val dnsQuery = byteArrayOf(
        0x1A, 0x2B, // Tx ID
        0x01, 0x00, // Standard recursive query
        0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, // 1 question
        0x04, 'n'.code.toByte(), 'a'.code.toByte(), 's'.code.toByte(), 'a'.code.toByte(),
        0x03, 'g'.code.toByte(), 'o'.code.toByte(), 'v'.code.toByte(),
        0x00,       // End of QNAME
        0x00, 0x01, // QTYPE = A
        0x00, 0x01  // QCLASS = IN
    )
    val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    val start = System.currentTimeMillis()
    return@withContext try {
        val req = Request.Builder()
            .url(provider.endpointUrl)
            .header("Accept", "application/dns-message")
            .header("Content-Type", "application/dns-message")
            .post(dnsQuery.toRequestBody("application/dns-message".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val ms = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            val body = resp.body?.bytes()
            if (resp.isSuccessful && body != null && body.size >= 12) {
                val rcode = body[3].toInt() and 0x0F
                val answers = ((body[6].toInt() and 0xFF) shl 8) or (body[7].toInt() and 0xFF)
                val ipStr = extractFirstIpv4Answer(body)
                "OK • ${provider.displayName}\nEndpoint: ${provider.endpointUrl}\nDomeniu test: nasa.gov -> ${ipStr ?: "răspuns valid ($answers înregistrări)"}\nRCODE=$rcode • Latență TLS 1.3: ${ms} ms • ${body.size} bytes"
            } else {
                "EROARE HTTP ${resp.code} de la ${provider.endpointUrl} (${ms} ms)"
            }
        }
    } catch (e: Exception) {
        "EROARE REȚEA: ${e.message ?: e.javaClass.simpleName}"
    }
}

private fun extractFirstIpv4Answer(dns: ByteArray): String? {
    if (dns.size < 16) return null
    var i = 12
    // Skip question
    while (i < dns.size) {
        val len = dns[i].toInt() and 0xFF
        if (len == 0) { i += 5; break }
        if ((len and 0xC0) == 0xC0) { i += 6; break }
        i += 1 + len
    }
    // Scan first A record (type 1, rdlength 4)
    while (i + 12 <= dns.size) {
        if ((dns[i].toInt() and 0xC0) == 0xC0) {
            i += 2
        } else {
            while (i < dns.size && (dns[i].toInt() and 0xFF) != 0) {
                i += 1 + (dns[i].toInt() and 0xFF)
            }
            i++
        }
        if (i + 10 > dns.size) break
        val type = ((dns[i].toInt() and 0xFF) shl 8) or (dns[i + 1].toInt() and 0xFF)
        val rdLen = ((dns[i + 8].toInt() and 0xFF) shl 8) or (dns[i + 9].toInt() and 0xFF)
        i += 10
        if (type == 1 && rdLen == 4 && i + 4 <= dns.size) {
            return "${dns[i].toInt() and 0xFF}.${dns[i + 1].toInt() and 0xFF}.${dns[i + 2].toInt() and 0xFF}.${dns[i + 3].toInt() and 0xFF}"
        }
        i += rdLen
    }
    return null
}
