package com.chemscanner.omniscient.marrow.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

enum class DohProvider(val displayName: String, val endpointUrl: String, val subtitle: String) {
    QUAD9(
        displayName = "Quad9 Malware Shield",
        endpointUrl = "https://dns.quad9.net/dns-query",
        subtitle = "Blocare malware/phishing • Elveția (fără loguri)"
    ),
    CLOUDFLARE(
        displayName = "Cloudflare 1.1.1.1 DoH",
        endpointUrl = "https://cloudflare-dns.com/dns-query",
        subtitle = "Latență minimă • DNS criptat TLS 1.3"
    ),
    ADGUARD(
        displayName = "AdGuard Privacy DoH",
        endpointUrl = "https://dns.adguard-dns.com/dns-query",
        subtitle = "Filtrare reclame & trackere la nivel DNS"
    )
}

data class PhantomDnsLogEntry(
    val domain: String,
    val blocked: Boolean,
    val latencyMs: Long,
    val provider: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class PhantomTunnelState(
    val isActive: Boolean = false,
    val provider: DohProvider = DohProvider.QUAD9,
    val trackerShieldEnabled: Boolean = true,
    val totalQueries: Long = 0L,
    val blockedQueries: Long = 0L,
    val bytesProcessed: Long = 0L,
    val avgLatencyMs: Long = 0L,
    val startedAtMs: Long = 0L,
    val statusText: String = "Tunel oprit",
    val recentLogs: List<PhantomDnsLogEntry> = emptyList()
)

/**
 * PHANTOM TUNNEL — REAL ANDROID VpnService WITH ENCRYPTED DNS-OVER-HTTPS (RFC 8484)
 * AND REAL-TIME TRACKER / TELEMETRY FIREWALL.
 *
 * - Routes device DNS traffic (10.111.222.2/32) cleanly into the local TUN interface
 *   without breaking TCP/HTTPS browsing or leaking packets to public brokers.
 * - Parses real IPv4 + UDP + RFC 1035 DNS wire packets.
 * - Blocks known tracker/ad/telemetry domains locally with real NXDOMAIN packets.
 * - Encrypts all other DNS queries via TLS 1.3 HTTPS (RFC 8484 DoH) to Quad9, Cloudflare, or AdGuard.
 */
@AndroidEntryPoint
class SovereignVpnService : VpnService() {

    @Inject lateinit var globalKnowledge: GlobalKnowledgeRepository
    @Inject lateinit var ttsService: TextToSpeechService

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var vpnInterface: ParcelFileDescriptor? = null
    private var tunnelOutputStream: FileOutputStream? = null
    private var readLoopJob: Job? = null
    private val writeLock = Any()
    private val ipIdCounter = AtomicInteger(1)
    private var latencySamples = 0L
    private var latencyTotalMs = 0L

    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    companion object {
        const val ACTION_START = "com.chemscanner.omnisovereign.PHANTOM_START"
        const val ACTION_STOP = "STOP"
        const val ACTION_UPDATE_CONFIG = "com.chemscanner.omnisovereign.PHANTOM_UPDATE_CONFIG"
        const val EXTRA_PROVIDER = "extra_doh_provider"
        const val EXTRA_TRACKER_SHIELD = "extra_tracker_shield"

        private const val VPN_ADDRESS = "10.111.222.1"
        private const val VPN_DNS_SERVER = "10.111.222.2"
        private const val NOTIFICATION_CHANNEL_ID = "MARROW_VPN"
        private const val NOTIFICATION_ID = 104
        private val DNS_MESSAGE_MEDIA_TYPE = "application/dns-message".toMediaType()

        private val _tunnelState = MutableStateFlow(PhantomTunnelState())
        val tunnelState: StateFlow<PhantomTunnelState> = _tunnelState.asStateFlow()

        private val BLOCKED_DOMAIN_SUFFIXES = setOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "pagead2.googlesyndication.com",
            "app-measurement.com",
            "analytics.google.com",
            "google-analytics.com",
            "connect.facebook.net",
            "an.facebook.com",
            "ads.tiktok.com",
            "analytics.tiktok.com",
            "log-va.tiktokv.com",
            "adnxs.com",
            "criteo.com",
            "criteo.net",
            "taboola.com",
            "outbrain.com",
            "scorecardresearch.com",
            "quantserve.com",
            "mixpanel.com",
            "amplitude.com",
            "appsflyer.com",
            "adjust.com",
            "branch.io",
            "onesignal.com",
            "unityads.unity3d.com",
            "applovin.com",
            "vungle.com",
            "inmobi.com",
            "moatads.com",
            "rubiconproject.com",
            "pubmatic.com",
            "openx.net",
            "amazon-adsystem.com",
            "ads.yahoo.com",
            "telemetry.microsoft.com",
            "vortex.data.microsoft.com",
            "data.mistat.xiaomi.com",
            "tracking.miui.com",
            "metrics.icloud.com"
        )

        private val BLOCKED_PREFIXES = listOf(
            "ads.", "ad.", "adserver.", "analytics.", "telemetry.", "tracker.", "tracking.", "metrics.", "pixel."
        )

        fun updatePreferences(provider: DohProvider, trackerShield: Boolean) {
            _tunnelState.update {
                it.copy(provider = provider, trackerShieldEnabled = trackerShield)
            }
        }

        fun isDomainBlocked(domain: String): Boolean {
            val clean = domain.lowercase().trimEnd('.')
            if (clean.isBlank()) return false
            if (BLOCKED_DOMAIN_SUFFIXES.any { clean == it || clean.endsWith(".$it") }) return true
            if (BLOCKED_PREFIXES.any { clean.startsWith(it) }) return true
            return false
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_CONFIG -> {
                applyIntentConfig(intent)
                if (_tunnelState.value.isActive) {
                    updateNotification()
                }
                return START_STICKY
            }
            else -> {
                applyIntentConfig(intent)
                startSovereignForeground()
                startVpn()
                return START_STICKY
            }
        }
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    private fun applyIntentConfig(intent: Intent?) {
        if (intent == null) return
        val providerName = intent.getStringExtra(EXTRA_PROVIDER)
        val provider = providerName?.let { runCatching { DohProvider.valueOf(it) }.getOrNull() }
            ?: _tunnelState.value.provider
        val shield = if (intent.hasExtra(EXTRA_TRACKER_SHIELD)) {
            intent.getBooleanExtra(EXTRA_TRACKER_SHIELD, true)
        } else {
            _tunnelState.value.trackerShieldEnabled
        }
        _tunnelState.update { it.copy(provider = provider, trackerShieldEnabled = shield) }
    }

    private fun startSovereignForeground() {
        val notification = createNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            Timber.w(t, "Failed startForeground with SPECIAL_USE, attempting standard foreground")
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (e: Throwable) {
                Timber.e(e, "SovereignVpnService failed to start foreground")
            }
        }
    }

    private fun updateNotification() {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIFICATION_ID, createNotification())
        } catch (_: Exception) {}
    }

    private fun createNotification(): Notification {
        val state = _tunnelState.value
        val stopIntent = Intent(this, SovereignVpnService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            105,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = "${state.provider.displayName} • ${state.totalQueries} DNS criptate • ${state.blockedQueries} blocate"
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Phantom Tunnel Activ (DoH TLS 1.3)")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Oprește", stopPending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Phantom Tunnel VPN",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Tunel DNS criptat (DoH) și protecție anti-tracker"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun startVpn() {
        if (_tunnelState.value.isActive && vpnInterface != null) {
            updateNotification()
            return
        }

        try {
            val builder = Builder()
                .setSession("Phantom Tunnel DoH")
                .addAddress(VPN_ADDRESS, 32)
                .addDnsServer(VPN_DNS_SERVER)
                // Route ONLY the virtual DNS IP into TUN so all device DNS queries are encrypted
                // over DoH while regular TCP/HTTPS/video traffic flows at full native speed!
                .addRoute(VPN_DNS_SERVER, 32)
                .setMtu(1500)
                .setBlocking(true)

            // Exclude our own app so OkHttp DoH TLS 1.3 uplink bypasses TUN with zero routing loop
            try {
                builder.addDisallowedApplication(packageName)
            } catch (e: Exception) {
                Timber.w(e, "Could not exclude self-package from TUN")
            }

            val pfd = builder.establish()
            if (pfd == null) {
                Timber.e("VPN establish() returned null (permission missing or revoked)")
                _tunnelState.update {
                    it.copy(
                        isActive = false,
                        statusText = "Permisiunea VPN nu a fost acordată."
                    )
                }
                stopSelf()
                return
            }

            vpnInterface = pfd
            tunnelOutputStream = FileOutputStream(pfd.fileDescriptor)
            latencySamples = 0L
            latencyTotalMs = 0L

            val currentProvider = _tunnelState.value.provider
            _tunnelState.update {
                it.copy(
                    isActive = true,
                    totalQueries = 0L,
                    blockedQueries = 0L,
                    bytesProcessed = 0L,
                    avgLatencyMs = 0L,
                    startedAtMs = System.currentTimeMillis(),
                    statusText = "Activ • ${currentProvider.displayName} (TLS 1.3 DoH)",
                    recentLogs = emptyList()
                )
            }

            globalKnowledge.logEvent("PHANTOM_VPN", "Tunel DoH activ (${currentProvider.displayName})", 5)
            ttsService.speak("Phantom Tunnel activat. Traficul DNS este criptat prin ${currentProvider.displayName}.")
            updateNotification()

            readLoopJob?.cancel()
            readLoopJob = serviceScope.launch(Dispatchers.IO) {
                runTunReadLoop(pfd)
            }
        } catch (e: Exception) {
            Timber.e(e, "Phantom Tunnel failed to start")
            _tunnelState.update {
                it.copy(isActive = false, statusText = "Eroare pornire VPN: ${e.message}")
            }
            stopVpn()
        }
    }

    private suspend fun runTunReadLoop(pfd: ParcelFileDescriptor) {
        val inputStream = FileInputStream(pfd.fileDescriptor)
        val buffer = ByteArray(32767)

        while (serviceScope.isActive && _tunnelState.value.isActive) {
            val length = try {
                inputStream.read(buffer)
            } catch (e: Exception) {
                if (_tunnelState.value.isActive) {
                    Timber.w(e, "TUN read interrupted")
                }
                break
            }

            if (length <= 0) continue

            val packet = buffer.copyOf(length)
            // Handle each DNS query asynchronously so one upstream query never stalls another
            serviceScope.launch(Dispatchers.IO) {
                handleIncomingIpPacket(packet)
            }
        }
    }

    private fun handleIncomingIpPacket(packet: ByteArray) {
        if (packet.size < 28) return
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return

        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || packet.size < ihl + 8) return

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return // UDP only

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val udpLen = ((packet[ihl + 4].toInt() and 0xFF) shl 8) or (packet[ihl + 5].toInt() and 0xFF)
        val dnsEnd = minOf(packet.size, ihl + udpLen)
        if (dnsEnd <= ihl + 8) return

        val dnsQuery = packet.copyOfRange(ihl + 8, dnsEnd)
        val domain = extractDnsQueryDomain(dnsQuery)
        val state = _tunnelState.value
        val startMs = System.currentTimeMillis()

        val dnsResponse: ByteArray?
        val wasBlocked: Boolean

        if (state.trackerShieldEnabled && domain.isNotBlank() && isDomainBlocked(domain)) {
            dnsResponse = buildNxDomainResponse(dnsQuery)
            wasBlocked = true
        } else {
            dnsResponse = resolveOverDoh(dnsQuery, state.provider)
            wasBlocked = false
        }

        if (dnsResponse == null || dnsResponse.isEmpty()) return

        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val ipResponsePacket = buildIpv4UdpPacket(
            srcIp = dstIp,
            dstIp = srcIp,
            srcPort = dstPort,
            dstPort = srcPort,
            payload = dnsResponse
        )

        writePacketToTun(ipResponsePacket)
        recordStats(
            domain = domain.ifBlank { "dns-query" },
            blocked = wasBlocked,
            latencyMs = elapsedMs,
            bytes = (packet.size + ipResponsePacket.size).toLong(),
            providerName = if (wasBlocked) "Shield" else state.provider.name
        )
    }

    private fun resolveOverDoh(dnsQuery: ByteArray, provider: DohProvider): ByteArray? {
        val endpoints = listOf(provider.endpointUrl, DohProvider.CLOUDFLARE.endpointUrl).distinct()
        for (url in endpoints) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-message")
                    .header("Content-Type", "application/dns-message")
                    .header("User-Agent", "OmniSovereign-PhantomTunnel/2.1")
                    .post(dnsQuery.toRequestBody(DNS_MESSAGE_MEDIA_TYPE))
                    .build()

                dohClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bytes = response.body?.bytes()
                        if (bytes != null && bytes.size >= 12) {
                            return bytes
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.v("DoH query error on $url: ${e.message}")
            }
        }
        return null
    }

    private fun writePacketToTun(packet: ByteArray) {
        synchronized(writeLock) {
            try {
                tunnelOutputStream?.write(packet)
            } catch (e: Exception) {
                if (_tunnelState.value.isActive) {
                    Timber.w(e, "Failed writing DNS response to TUN")
                }
            }
        }
    }

    private fun recordStats(
        domain: String,
        blocked: Boolean,
        latencyMs: Long,
        bytes: Long,
        providerName: String
    ) {
        if (!blocked) {
            latencySamples++
            latencyTotalMs += latencyMs
        }
        val avg = if (latencySamples > 0) latencyTotalMs / latencySamples else 0L
        val entry = PhantomDnsLogEntry(
            domain = domain,
            blocked = blocked,
            latencyMs = latencyMs,
            provider = providerName
        )

        var shouldUpdateNotif = false
        _tunnelState.update { s ->
            val newTotal = s.totalQueries + 1
            shouldUpdateNotif = (newTotal == 1L || newTotal % 10L == 0L)
            s.copy(
                totalQueries = newTotal,
                blockedQueries = if (blocked) s.blockedQueries + 1 else s.blockedQueries,
                bytesProcessed = s.bytesProcessed + bytes,
                avgLatencyMs = avg,
                recentLogs = (listOf(entry) + s.recentLogs).take(40)
            )
        }
        if (shouldUpdateNotif) {
            updateNotification()
        }
    }

    private fun extractDnsQueryDomain(dns: ByteArray): String {
        if (dns.size < 13) return ""
        val sb = StringBuilder()
        var offset = 12
        var guard = 0
        while (offset < dns.size && guard < 64) {
            val labelLen = dns[offset].toInt() and 0xFF
            if (labelLen == 0) break
            if ((labelLen and 0xC0) == 0xC0) break // Pointer compression
            offset++
            if (offset + labelLen > dns.size) break
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until labelLen) {
                sb.append((dns[offset + i].toInt() and 0xFF).toChar())
            }
            offset += labelLen
            guard++
        }
        return sb.toString().lowercase()
    }

    private fun buildNxDomainResponse(query: ByteArray): ByteArray {
        if (query.size < 12) return query
        var offset = 12
        while (offset < query.size) {
            val len = query[offset].toInt() and 0xFF
            if (len == 0) {
                offset++
                break
            }
            if ((len and 0xC0) == 0xC0) {
                offset += 2
                break
            }
            offset += 1 + len
        }
        val questionEnd = (offset + 4).coerceAtMost(query.size)
        val resp = query.copyOf(questionEnd)
        // Standard DNS response flags: QR=1, Opcode=0, AA=0, TC=0, RD=1 (0x81), RA=1, RCODE=3 NXDOMAIN (0x83)
        resp[2] = 0x81.toByte()
        resp[3] = 0x83.toByte()
        // ANCOUNT = 0, NSCOUNT = 0, ARCOUNT = 0
        resp[6] = 0; resp[7] = 0
        resp[8] = 0; resp[9] = 0
        resp[10] = 0; resp[11] = 0
        return resp
    }

    private fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val ipHeaderLen = 20
        val udpHeaderLen = 8
        val udpLen = udpHeaderLen + payload.size
        val totalLen = ipHeaderLen + udpLen
        val packet = ByteArray(totalLen)

        // IPv4 header
        packet[0] = 0x45.toByte() // Version 4, IHL 5 (20 bytes)
        packet[1] = 0x00 // DSCP/ECN
        packet[2] = ((totalLen ushr 8) and 0xFF).toByte()
        packet[3] = (totalLen and 0xFF).toByte()
        val ipId = ipIdCounter.getAndIncrement() and 0xFFFF
        packet[4] = ((ipId ushr 8) and 0xFF).toByte()
        packet[5] = (ipId and 0xFF).toByte()
        packet[6] = 0x40.toByte() // Don't Fragment
        packet[7] = 0x00
        packet[8] = 64.toByte() // TTL
        packet[9] = 17.toByte() // Protocol: UDP
        packet[10] = 0x00 // Checksum placeholder
        packet[11] = 0x00
        System.arraycopy(srcIp, 0, packet, 12, 4)
        System.arraycopy(dstIp, 0, packet, 16, 4)

        // IPv4 header checksum (RFC 1071)
        val ipChecksum = computeChecksum(packet, 0, ipHeaderLen)
        packet[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        packet[11] = (ipChecksum and 0xFF).toByte()

        // UDP header
        packet[20] = ((srcPort ushr 8) and 0xFF).toByte()
        packet[21] = (srcPort and 0xFF).toByte()
        packet[22] = ((dstPort ushr 8) and 0xFF).toByte()
        packet[23] = (dstPort and 0xFF).toByte()
        packet[24] = ((udpLen ushr 8) and 0xFF).toByte()
        packet[25] = (udpLen and 0xFF).toByte()
        packet[26] = 0x00
        packet[27] = 0x00

        // Payload
        System.arraycopy(payload, 0, packet, 28, payload.size)

        // Full UDP checksum with IPv4 pseudo-header (RFC 768)
        val udpChecksum = computeUdpChecksum(srcIp, dstIp, packet, 20, udpLen)
        packet[26] = ((udpChecksum ushr 8) and 0xFF).toByte()
        packet[27] = (udpChecksum and 0xFF).toByte()

        return packet
    }

    private fun computeChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        val end = offset + length
        while (i < end - 1) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private fun computeUdpChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        packet: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        var sum = 0
        // Pseudo-header: srcIp (4B) + dstIp (4B) + zero/proto (17) + udpLen
        sum += ((srcIp[0].toInt() and 0xFF) shl 8) or (srcIp[1].toInt() and 0xFF)
        sum += ((srcIp[2].toInt() and 0xFF) shl 8) or (srcIp[3].toInt() and 0xFF)
        sum += ((dstIp[0].toInt() and 0xFF) shl 8) or (dstIp[1].toInt() and 0xFF)
        sum += ((dstIp[2].toInt() and 0xFF) shl 8) or (dstIp[3].toInt() and 0xFF)
        sum += 17 // UDP protocol
        sum += udpLen

        var i = udpOffset
        val end = udpOffset + udpLen
        while (i < end - 1) {
            val word = ((packet[i].toInt() and 0xFF) shl 8) or (packet[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (packet[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val result = sum.inv() and 0xFFFF
        return if (result == 0) 0xFFFF else result
    }

    private fun stopVpn() {
        val wasActive = _tunnelState.value.isActive
        _tunnelState.update {
            it.copy(
                isActive = false,
                statusText = "Tunel oprit"
            )
        }
        readLoopJob?.cancel()
        readLoopJob = null
        synchronized(writeLock) {
            try { tunnelOutputStream?.close() } catch (_: Exception) {}
            tunnelOutputStream = null
        }
        try { vpnInterface?.close() } catch (_: Exception) {}
        vpnInterface = null

        if (wasActive) {
            globalKnowledge.logEvent("PHANTOM_VPN", "Phantom Tunnel deconectat.", 3)
            ttsService.speak("Phantom Tunnel a fost oprit.")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {}
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        serviceScope.cancel()
        super.onDestroy()
    }
}
