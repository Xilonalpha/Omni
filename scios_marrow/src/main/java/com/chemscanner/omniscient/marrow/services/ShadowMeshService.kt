package com.chemscanner.omniscient.marrow.services

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.ShadowMeshStatus
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sovereign Mesh E2E Encrypted Messaging Service (AES-256-GCM over TLS MQTT).
 * Uses real AES-256-GCM with 96-bit random IV and rotating 5-minute SHA-256 window salt.
 * Removed fake ghost-node counters and decoy spam broadcasts.
 */
@Singleton
class ShadowMeshService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val blockchainNotary: BlockchainNotaryService,
    private val starlinkMesh: Lazy<StarlinkMeshService>,
    private val lifiService: Lazy<LiFiService>,
    private val heliosSync: Lazy<HeliosSyncService>,
    private val iotBridge: Lazy<QuantumIotBridge>,
    private val lensService: Lazy<SovereignLensService>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fastScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var isGhostModeActive = false

    private val keyAlias = "SOVEREIGN_RONAQCI_MASTER_KEY"
    private val androidKeystore = "AndroidKeyStore"
    private val localNodeTag = UUID.randomUUID().toString().take(8)

    private var quantumSalt = "Q_ENTANGLED_INITIAL_STATE"
    private val DATA_PREFIX = "RAW_DATA_L1_"

    private var atomicOffset = 0L
    private val fileTransferBuffer = mutableMapOf<String, MutableMap<Int, ByteArray>>()

    init {
        ensureMasterKeyExists()
        startQuantumKeyRotation()
        globalKnowledge.updateWorldMeshStatus("Mesh Standby")
    }

    fun secureAiPrompt(prompt: String): String {
        val sensitiveWords = listOf("NASA", "DNA", "Exoplanet", "XILON", "Location", "Sovereign")
        var secured = prompt
        sensitiveWords.forEach { word ->
            val dynamicToken = generateDynamicToken(word)
            secured = secured.replace(word, "[$dynamicToken]", ignoreCase = true)
        }
        return "[RONAQCI_DYNAMIC_CONTEXT_v9]\n$secured"
    }

    private fun generateDynamicToken(word: String): String {
        return try {
            val correctedTime = System.currentTimeMillis() + atomicOffset
            val timeWindow = correctedTime / 300_000
            val digest = MessageDigest.getInstance("SHA-256")
            val input = "SALT_${word}_$timeWindow"
            val hash = digest.digest(input.toByteArray())
            "X_" + Base64.encodeToString(hash, Base64.NO_WRAP)
                .filter { it.isLetterOrDigit() }
                .take(8)
                .uppercase()
        } catch (_: Exception) {
            "TOKEN_ERR"
        }
    }

    fun syncWithAtomicClock(satelliteEpochTime: Long) {
        val currentLocalTime = System.currentTimeMillis()
        atomicOffset = satelliteEpochTime - currentLocalTime
        val correctedTime = System.currentTimeMillis() + atomicOffset
        quantumSalt = calculateSaltForWindow(correctedTime / 300_000)
        globalKnowledge.logEvent("ATOMIC_SYNC", "Aligned window with orbital epoch. Offset: ${atomicOffset}ms", 4)
    }

    private fun ensureMasterKeyExists() {
        try {
            val keyStore = KeyStore.getInstance(androidKeystore).apply { load(null) }
            if (!keyStore.containsAlias(keyAlias)) {
                val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, androidKeystore)
                keyGenerator.init(
                    KeyGenParameterSpec.Builder(
                        keyAlias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                keyGenerator.generateKey()
            }
        } catch (e: Exception) {
            Timber.w(e, "ShadowMesh AndroidKeyStore init skipped")
        }
    }

    private fun startQuantumKeyRotation() {
        scope.launch {
            while (isActive) {
                val correctedTime = System.currentTimeMillis() + atomicOffset
                val timeWindow = correctedTime / 300_000L
                quantumSalt = calculateSaltForWindow(timeWindow)
                delay(60_000)
            }
        }
    }

    private fun calculateSaltForWindow(timeWindow: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest("RONAQCI_PHANTOM_SEED_$timeWindow".toByteArray())
        return Base64.encodeToString(hash, Base64.NO_WRAP).take(16)
    }

    private fun getSessionKey(sharedSecret: String, salt: String = quantumSalt): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-512")
        val keyBytes = digest.digest((sharedSecret + salt).toByteArray()).copyOf(32)
        return SecretKeySpec(keyBytes, "AES")
    }

    fun activateShadowMesh(reason: String) {
        if (isGhostModeActive) return
        isGhostModeActive = true
        globalKnowledge.updateShadowMesh(
            ShadowMeshStatus(
                ghostNodes = 1,
                encryptionLevel = "AES-256-GCM",
                isDarkRelayActive = true
            )
        )
        globalKnowledge.updateWorldMeshStatus("Mesh Active: AES-256-GCM TLS")
        globalKnowledge.logEvent("SHADOW_MESH", "AES-256-GCM Mesh Active ($reason).", 4)
    }

    fun sendSovereignMessage(text: String, secret: String, useLiFi: Boolean, useHelios: Boolean) {
        scope.launch {
            val taggedPlaintext = "NODE:$localNodeTag|$text"
            val encrypted = broadcastSovereignData(taggedPlaintext, secret)
            if (encrypted == "ERROR_ENCRYPTING") {
                globalKnowledge.logEvent("MESH_SEND", "Eroare criptare AES-256-GCM.", 5)
                return@launch
            }
            iotBridge.getOrNull()?.publishSignal("sci_os/v6/phantom/delta", encrypted)
            globalKnowledge.logEvent("MESH_SEND", "Payload: $text", 3)
            if (useLiFi) lifiService.getOrNull()?.transmitData(encrypted)
            if (useHelios) heliosSync.getOrNull()?.injectSignalIntoFlux(encrypted)
        }
    }

    fun broadcastSovereignData(payload: String, sharedSecret: String = "XILON_ALPHA"): String {
        return try {
            val sessionKey = getSessionKey(sharedSecret)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val iv = ByteArray(12).apply { SecureRandom().nextBytes(this) }
            cipher.init(Cipher.ENCRYPT_MODE, sessionKey, GCMParameterSpec(128, iv))
            val finalPayload = "[${System.currentTimeMillis() + atomicOffset}] $payload"
            val cipherText = cipher.doFinal(finalPayload.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
            DATA_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            Timber.e(e, "AES-GCM encrypt failed")
            "ERROR_ENCRYPTING"
        }
    }

    fun decryptAndHandle(payload: String) {
        if (!payload.startsWith(DATA_PREFIX)) return
        fastScope.launch {
            try {
                val sharedSecret = globalKnowledge.activeSovereignSecret.value
                if (sharedSecret.isBlank()) return@launch
                val base64Data = payload.substringAfter(DATA_PREFIX)
                val combined = Base64.decode(base64Data, Base64.NO_WRAP)
                if (combined.size <= 12) return@launch
                val iv = combined.copyOfRange(0, 12)
                val cipherText = combined.copyOfRange(12, combined.size)

                var decrypted: String? = null
                val currentTime = System.currentTimeMillis() + atomicOffset

                for (offset in listOf(0L, -300_000L, 300_000L)) {
                    try {
                        val sessionKey = getSessionKey(sharedSecret, calculateSaltForWindow((currentTime + offset) / 300_000L))
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                            init(Cipher.DECRYPT_MODE, sessionKey, GCMParameterSpec(128, iv))
                        }
                        decrypted = String(cipher.doFinal(cipherText), Charsets.UTF_8).substringAfter("] ")
                        break
                    } catch (_: Exception) {
                        continue
                    }
                }

                decrypted?.let { raw ->
                    if (raw.startsWith("RAW_CHUNK:")) {
                        handleFileChunk(raw.substringAfter("RAW_CHUNK:"))
                    } else if (raw.startsWith("NODE:$localNodeTag|")) {
                        // Ignore our own MQTT broker echo so sent messages aren't duplicated as incoming
                        return@launch
                    } else {
                        val cleanMessage = if (raw.startsWith("NODE:") && raw.contains("|")) {
                            raw.substringAfter("|")
                        } else {
                            raw
                        }
                        globalKnowledge.logEvent("DECRYPTOR", "Deciphered: $cleanMessage", 5)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun handleFileChunk(chunkInfo: String) {
        try {
            val parts = chunkInfo.split("|")
            if (parts.size < 6) return
            val fileId = parts[0]
            val fileName = parts[1].substringAfterLast('/').substringAfterLast('\\')
            val index = parts[2].toInt()
            val total = parts[3].toInt()
            val expectedChecksum = parts[4]
            val data = Base64.decode(parts[5], Base64.NO_WRAP)
            val chunks = fileTransferBuffer.getOrPut(fileId) { mutableMapOf() }
            chunks[index] = data
            if (chunks.size == total) assembleFile(fileId, fileName, total, expectedChecksum)
        } catch (_: Exception) {
        }
    }

    private fun assembleFile(fileId: String, fileName: String, total: Int, expectedChecksum: String) {
        scope.launch {
            try {
                val chunks = fileTransferBuffer[fileId] ?: return@launch
                val downloadsDir = File(context.getExternalFilesDir(null), "SovereignDownloads")
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val targetFile = File(downloadsDir, fileName)
                val fullData = ByteArray(chunks.values.sumOf { it.size })
                var currentPos = 0
                for (i in 0 until total) {
                    val chunk = chunks[i] ?: byteArrayOf()
                    System.arraycopy(chunk, 0, fullData, currentPos, chunk.size)
                    currentPos += chunk.size
                }
                val digest = MessageDigest.getInstance("SHA-256")
                val actualChecksum = Base64.encodeToString(digest.digest(fullData), Base64.NO_WRAP).take(8)
                if (actualChecksum == expectedChecksum) {
                    FileOutputStream(targetFile).use { it.write(fullData) }
                    globalKnowledge.logEvent("FILE_TRANSFER", "Fișier verificat SHA-256: $fileName", 5)
                    withContext(Dispatchers.Main) { ttsService.speak("Fișier primit și verificat: $fileName") }
                }
                fileTransferBuffer.remove(fileId)
            } catch (e: Exception) {
                Timber.e(e, "ShadowMesh file assemble failed")
            }
        }
    }

    fun deactivateShadowMesh() {
        isGhostModeActive = false
        globalKnowledge.updateShadowMesh(ShadowMeshStatus(ghostNodes = 0, isDarkRelayActive = false))
        globalKnowledge.updateWorldMeshStatus("Mesh Standby")
        globalKnowledge.purgeShadowHistory()
        globalKnowledge.logEvent("SHADOW_MESH", "AES-256-GCM Mesh retracted.", 3)
    }

    fun broadcastSovereignFile(uri: Uri, sharedSecret: String = "XILON_ALPHA", onProgress: (Int) -> Unit): List<String> {
        val packets = mutableListOf<String>()
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return emptyList()
            val fileId = "FILE_${System.currentTimeMillis().hashCode()}"
            val fileName = (uri.lastPathSegment ?: "data").substringAfterLast('/')
            val digest = MessageDigest.getInstance("SHA-256")
            val globalChecksum = Base64.encodeToString(digest.digest(bytes), Base64.NO_WRAP).take(8)
            val chunkSize = 32768
            val totalChunks = kotlin.math.ceil(bytes.size.toDouble() / chunkSize).toInt().coerceAtLeast(1)
            for (i in 0 until totalChunks) {
                val start = i * chunkSize
                val end = minOf(start + chunkSize, bytes.size)
                val chunkData = bytes.sliceArray(start until end)
                val payload = "$fileId|$fileName|$i|$totalChunks|$globalChecksum|${Base64.encodeToString(chunkData, Base64.NO_WRAP)}"
                packets.add(broadcastSovereignData("RAW_CHUNK:$payload", sharedSecret))
                onProgress(((i + 1).toFloat() / totalChunks * 100).toInt())
            }
        } catch (e: Exception) {
            Timber.e(e, "ShadowMesh file broadcast failed")
        }
        return packets
    }
}
