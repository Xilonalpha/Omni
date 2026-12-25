package com.chemscanner.omniscient.ui

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.HeliosSyncService
import com.chemscanner.omniscient.marrow.services.LiFiService
import com.chemscanner.omniscient.marrow.services.QuantumIotBridge
import com.chemscanner.omniscient.marrow.services.ShadowMeshService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Sovereign Mesh E2E Encrypted Chat Activity (AES-256-GCM over TLS MQTT + Optional LiFi / Helios).
 */
@AndroidEntryPoint
class SovereignMeshActivity : ComponentActivity() {

    @Inject lateinit var shadowMesh: ShadowMeshService
    @Inject lateinit var globalKnowledge: GlobalKnowledgeRepository
    @Inject lateinit var iotBridge: QuantumIotBridge
    @Inject lateinit var lifiService: LiFiService
    @Inject lateinit var heliosSync: HeliosSyncService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shadowMesh.activateShadowMesh("USER_INTERACTION_CHAT")
        setContent {
            SovereignMeshScreen(shadowMesh, globalKnowledge, iotBridge, lifiService, heliosSync) { finish() }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        shadowMesh.deactivateShadowMesh()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SovereignMeshScreen(
    shadowMesh: ShadowMeshService,
    globalKnowledge: GlobalKnowledgeRepository,
    iotBridge: QuantumIotBridge,
    lifiService: LiFiService,
    heliosSync: HeliosSyncService,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val events by globalKnowledge.events.collectAsState()
    val activeSecret by globalKnowledge.activeSovereignSecret.collectAsState()
    val isLiFiActive by lifiService.isLinkActive.collectAsState()
    val meshStatus by globalKnowledge.shadowMeshStatus.collectAsState()

    var messageText by remember { mutableStateOf("") }
    var sovereignSecret by remember { mutableStateOf(activeSecret) }
    var transferProgress by remember { mutableFloatStateOf(0f) }
    var heliosEnabled by remember { mutableStateOf(false) }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            if (sovereignSecret.length >= 4) {
                scope.launch {
                    val packets = withContext(Dispatchers.IO) {
                        shadowMesh.broadcastSovereignFile(selectedUri, sovereignSecret) { progress ->
                            transferProgress = progress / 100f
                        }
                    }
                    withContext(Dispatchers.IO) {
                        packets.forEach { p -> iotBridge.publishSignal("sci_os/v6/phantom/delta", p) }
                    }
                    transferProgress = 0f
                    globalKnowledge.logEvent("MESH_SEND", "Fișier trimis (${packets.size} fragmente AES-GCM): ${selectedUri.lastPathSegment}", 3)
                    Toast.makeText(context, "Fișier criptat și transmis (${packets.size} pachete)", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, "Introdu un secret de minim 4 caractere mai întâi.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(sovereignSecret) {
        globalKnowledge.updateSovereignSecret(sovereignSecret)
    }

    val meshMessages = events.filter {
        it.module == "DECRYPTOR" || it.module == "MESH_SEND" || it.module == "MESH_RECEIVE" ||
            it.module == "FILE_TRANSFER" || it.module == "LIFI_SEND" || it.module == "HELIOS" || it.module == "ANR_RELAY"
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SOVEREIGN MESH AES-256", color = Color.Cyan, fontSize = 15.sp, fontWeight = FontWeight.Black)
                        val displayStatus = if (meshStatus.isDarkRelayActive) "ONLINE [${meshStatus.encryptionLevel}]" else "STANDBY"
                        Text(displayStatus, color = if (meshStatus.isDarkRelayActive) Color.Green else Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White) }
                },
                actions = {
                    IconButton(
                        onClick = {
                            heliosEnabled = !heliosEnabled
                            heliosSync.initiateHeliosLink(heliosEnabled)
                        },
                        modifier = Modifier.background(if (heliosEnabled) Color(0xFFFFD600).copy(0.2f) else Color.Transparent, CircleShape)
                    ) {
                        Icon(Icons.Default.WbSunny, contentDescription = "Helios Relay", tint = if (heliosEnabled) Color(0xFFFFD600) else Color.Gray)
                    }
                    IconButton(
                        onClick = { lifiService.toggleOpticalLink(!isLiFiActive) },
                        modifier = Modifier.background(if (isLiFiActive) Color.Yellow.copy(0.2f) else Color.Transparent, CircleShape)
                    ) {
                        Icon(Icons.Default.FlashlightOn, contentDescription = "LiFi Optical", tint = if (isLiFiActive) Color.Yellow else Color.Gray)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Black.copy(0.9f))
            )
        },
        bottomBar = {
            Surface(color = Color.Black.copy(0.95f), modifier = Modifier.imePadding().navigationBarsPadding()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (transferProgress > 0f && transferProgress < 1f) {
                        LinearProgressIndicator(
                            progress = { transferProgress },
                            modifier = Modifier.fillMaxWidth().height(3.dp).padding(bottom = 8.dp),
                            color = Color.Cyan,
                            trackColor = Color.DarkGray
                        )
                    }

                    TextField(
                        value = sovereignSecret,
                        onValueChange = { sovereignSecret = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Secret comun AES-256 (min 4 caractere)...", color = Color.Gray, fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = Color.Cyan, modifier = Modifier.size(16.dp)) },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFF151E28),
                            unfocusedContainerColor = Color(0xFF0D141C),
                            cursorColor = Color.Cyan,
                            focusedTextColor = Color.Yellow,
                            unfocusedTextColor = Color.Yellow
                        ),
                        shape = RoundedCornerShape(8.dp),
                        singleLine = true
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { fileLauncher.launch("*/*") },
                            modifier = Modifier.background(Color.DarkGray.copy(0.3f), CircleShape)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Atașează fișier", tint = Color.Cyan)
                        }

                        Spacer(Modifier.width(8.dp))

                        TextField(
                            value = messageText,
                            onValueChange = { messageText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Mesaj criptat AES-GCM...", color = Color.Gray) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.DarkGray.copy(0.2f),
                                unfocusedContainerColor = Color.DarkGray.copy(0.15f),
                                cursorColor = Color.Cyan,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (messageText.isNotBlank() && sovereignSecret.length >= 4) {
                                    shadowMesh.sendSovereignMessage(
                                        text = messageText,
                                        secret = sovereignSecret,
                                        useLiFi = isLiFiActive,
                                        useHelios = heliosEnabled
                                    )
                                    messageText = ""
                                }
                            },
                            enabled = sovereignSecret.length >= 4 && messageText.isNotBlank(),
                            modifier = Modifier.background(
                                if (sovereignSecret.length >= 4 && messageText.isNotBlank()) Color.Cyan.copy(0.2f) else Color.Gray.copy(0.2f),
                                CircleShape
                            )
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Trimite",
                                tint = if (sovereignSecret.length >= 4 && messageText.isNotBlank()) Color.Cyan else Color.Gray
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF020405), Color(0xFF0A1015))))
                .padding(padding)
        ) {
            if (meshMessages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Introdu același Secret AES-256 pe două telefoane pentru mesaje criptate end-to-end prin MQTT TLS.",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    reverseLayout = true
                ) {
                    items(meshMessages.reversed()) { msg ->
                        MeshMessageBubble(msg)
                    }
                }
            }
        }
    }
}

@Composable
fun MeshMessageBubble(event: com.chemscanner.omniscient.marrow.repository.SystemEvent) {
    val isIncoming = event.module == "DECRYPTOR" || event.module == "MESH_RECEIVE" || event.module == "FILE_TRANSFER" || event.module == "ANR_RELAY"
    val isFile = event.module == "FILE_TRANSFER" || event.description.contains("Fișier trimis")
    val isLiFi = event.module == "LIFI_SEND" || event.module == "HELIOS"

    val bubbleColor = when {
        isFile -> Color(0xFF1B3A3B)
        isIncoming -> Color(0xFF0B1A25)
        else -> Color(0xFF1A1025)
    }
    val borderColor = when {
        isFile -> Color.Green.copy(0.6f)
        isIncoming -> Color.Cyan.copy(0.4f)
        else -> Color.Magenta.copy(0.4f)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isIncoming) Alignment.Start else Alignment.End
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = when {
                        event.module == "HELIOS" -> "HELIOS RELAY"
                        isLiFi -> "OPTICAL LIFI"
                        isFile -> "ENCRYPTED FILE (AES-GCM)"
                        isIncoming -> "PRIMIT • DECRIPTAT AES-256"
                        else -> "TRIMIS • AES-256-GCM"
                    },
                    color = borderColor,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(Modifier.height(4.dp))

                val displayData = when {
                    event.description.contains("Payload: ") -> event.description.substringAfter("Payload: ")
                    event.description.contains("Deciphered: ") -> event.description.substringAfter("Deciphered: ")
                    event.description.contains("Broadcast: ") -> event.description.substringAfter("Broadcast: ")
                    else -> event.description
                }

                Text(
                    text = displayData,
                    color = Color.White,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
