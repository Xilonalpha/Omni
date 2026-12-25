package com.chemscanner.omniscient.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class ScannerPlusActivity : AppCompatActivity() {

    @Inject lateinit var geminiService: GeminiService
    @Inject lateinit var ttsService: TextToSpeechService
    @Inject lateinit var globalKnowledge: GlobalKnowledgeRepository

    private var imageCapture: ImageCapture? = null
    private var selectedPersona = "Nikola Tesla"
    private var selectedLanguage = "ro"
    private var hasCameraPermission = mutableStateOf(false)
    private var isAnalyzing = mutableStateOf(false)
    private var analysisResult = mutableStateOf<String?>(null)

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission.value = granted
        if (!granted) {
            Toast.makeText(this, "Permisiunea pentru cameră este necesară.", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchVoiceIntent()
        } else {
            Toast.makeText(this, "Permisiunea microfon este necesară pentru comenzi vocale.", Toast.LENGTH_SHORT).show()
        }
    }

    private val speechLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val spokenText = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            spokenText?.let { analyzeEnvironment(it) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val camGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasCameraPermission.value = camGranted
        if (!camGranted) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        setContent {
            ScannerPlusScreen(
                hasCameraPermission = hasCameraPermission.value,
                isAnalyzing = isAnalyzing.value,
                analysisText = analysisResult.value,
                onDismissAnalysis = { analysisResult.value = null },
                onPersonaChange = { selectedPersona = it },
                onLanguageChange = { selectedLanguage = it },
                onVoiceClick = { startVoiceRecognition() },
                onAnalyzeClick = { analyzeEnvironment("Analizează detaliat și obiectiv ceea ce apare în imagine.") },
                onBack = { finish() },
                onImageCaptureReady = { imageCapture = it }
            )
        }
    }

    private fun startVoiceRecognition() {
        val hasAudio = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasAudio) {
            launchVoiceIntent()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun launchVoiceIntent() {
        val languageCode = when (selectedLanguage) {
            "ro" -> "ro-RO"
            "en" -> "en-US"
            "it" -> "it-IT"
            "fr" -> "fr-FR"
            else -> "ro-RO"
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Întreabă despre imagine...")
        }
        try {
            speechLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Recunoașterea vocală nu este disponibilă pe acest dispozitiv.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun analyzeEnvironment(userSpeech: String) {
        val capture = imageCapture
        if (capture == null) {
            Toast.makeText(this, "Camera se inițializează, încearcă în 1 secundă.", Toast.LENGTH_SHORT).show()
            return
        }
        if (isAnalyzing.value) return
        isAnalyzing.value = true

        capture.takePicture(ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bitmap = imageProxyToBitmap(image)
                image.close()
                if (bitmap == null) {
                    isAnalyzing.value = false
                    analysisResult.value = "Nu s-a putut decoda cadrul capturat de cameră."
                    return
                }
                lifecycleScope.launch {
                    try {
                        val langName = when (selectedLanguage) {
                            "ro" -> "ROMÂNĂ"
                            "en" -> "ENGLISH"
                            "it" -> "ITALIANO"
                            "fr" -> "FRANÇAIS"
                            else -> "ROMÂNĂ"
                        }
                        val systemContext = """
                            Ești $selectedPersona și analizezi o fotografie reală.
                            1. Identifică precis obiectele, textul, plantele, produsele sau activitățile vizibile.
                            2. Nu inventa detalii care nu se văd clar; dacă ceva e neclar, spune deschis.
                            3. Răspunde exclusiv în limba $langName.
                            Cerința utilizatorului: "$userSpeech".
                        """.trimIndent()

                        val analysis = geminiService.analyzeImageWithPersona(bitmap, systemContext, selectedPersona)
                        analysisResult.value = analysis
                        ttsService.speak(analysis, selectedLanguage)
                        globalKnowledge.logEvent("SCAN_PLUS", "Analiză vizuală ($selectedPersona) completă.", 4)
                    } catch (e: Exception) {
                        Timber.e(e, "ScannerPlus vision analysis failed")
                        analysisResult.value = "Eroare analiză vizuală: ${e.localizedMessage ?: "verifică conexiunea la internet"}"
                    } finally {
                        isAnalyzing.value = false
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                Timber.e(exception, "ScannerPlus capture error")
                isAnalyzing.value = false
                analysisResult.value = "Eroare captură cameră: ${exception.localizedMessage}"
            }
        })
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
        return try {
            val buffer = image.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val rotation = image.imageInfo.rotationDegrees
            if (rotation == 0) {
                raw
            } else {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            }
        } catch (e: Exception) {
            Timber.e(e, "imageProxyToBitmap failed")
            null
        }
    }

    override fun onDestroy() {
        ttsService.stop()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerPlusScreen(
    hasCameraPermission: Boolean,
    isAnalyzing: Boolean,
    analysisText: String?,
    onDismissAnalysis: () -> Unit,
    onPersonaChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onAnalyzeClick: () -> Unit,
    onBack: () -> Unit,
    onImageCaptureReady: (ImageCapture) -> Unit
) {
    var persona by remember { mutableStateOf("Nikola Tesla") }
    var selectedLang by remember { mutableStateOf("ro") }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val personas = listOf("Nikola Tesla", "Albert Einstein", "Marie Curie", "Leonardo da Vinci", "Henri Coandă", "Ana Aslan")
    val languages = listOf("ro" to "RO", "en" to "EN", "it" to "IT", "fr" to "FR")

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }.also { previewView ->
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                            val imageCapture = ImageCapture.Builder().build()
                            onImageCaptureReady(imageCapture)
                            try {
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageCapture
                                )
                            } catch (e: Exception) {
                                Timber.e(e, "ScannerPlus camera bind error")
                            }
                        }, ContextCompat.getMainExecutor(context))
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Se așteaptă permisiunea camerei...", color = Color.White, fontSize = 14.sp)
            }
        }

        WorldMeshOverlay()
        ScannerHUD()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("scanner_plus_back")
                        .background(Color.Black.copy(0.5f), CircleShape)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("XILON OMNISCIENT PLUS", color = Color.Cyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        if (isAnalyzing) "ANALIZĂ VIZUALĂ ÎN CURS..." else "CAMERA VISION ACTIVE",
                        color = if (isAnalyzing) Color.Yellow else Color.Green,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                HudDataWindow("MODE", if (isAnalyzing) "BUSY" else "READY")
                HudDataWindow("LANG", selectedLang.uppercase())
            }

            if (isAnalyzing) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    color = Color.Black.copy(0.75f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Cyan, strokeWidth = 2.dp)
                        Text("$persona analizează cadrul...", color = Color.White, fontSize = 13.sp)
                    }
                }
            }

            if (analysisText != null) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = Color.Black.copy(0.82f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .border(1.dp, Color.Cyan.copy(0.45f), RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Analiză ($persona):", color = Color.Cyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            IconButton(onClick = onDismissAnalysis, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Închide", tint = Color.Gray, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            Text(analysisText, color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Text("LANGUAGE:", color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            LazyRow(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(languages) { (code, label) ->
                    FilterChip(
                        selected = selectedLang == code,
                        onClick = { selectedLang = code; onLanguageChange(code) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color.Yellow, selectedLabelColor = Color.Black)
                    )
                }
            }

            Text("MENTOR:", color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            LazyRow(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(personas) { p ->
                    FilterChip(
                        selected = persona == p,
                        onClick = { persona = p; onPersonaChange(p) },
                        label = { Text(p.split(" ").last(), fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color.Cyan, selectedLabelColor = Color.Black)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Button(
                        onClick = onAnalyzeClick,
                        enabled = !isAnalyzing && hasCameraPermission,
                        modifier = Modifier
                            .size(65.dp)
                            .testTag("scanner_plus_analyze")
                            .border(2.dp, Color.Cyan.copy(0.4f), CircleShape),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Default.Analytics, contentDescription = "Analizează imaginea", modifier = Modifier.size(28.dp), tint = Color.White)
                    }
                    Text("ANALYZE", color = Color.Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(32.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Button(
                        onClick = onVoiceClick,
                        enabled = !isAnalyzing && hasCameraPermission,
                        modifier = Modifier
                            .size(80.dp)
                            .testTag("scanner_plus_voice")
                            .border(2.dp, Color.White.copy(0.4f), CircleShape),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red.copy(alpha = 0.85f))
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Întrebare vocală", modifier = Modifier.size(36.dp), tint = Color.White)
                    }
                    Text("XILON VOICE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
fun HudDataWindow(label: String, value: String) {
    Column(
        modifier = Modifier
            .background(Color.Black.copy(0.5f), RoundedCornerShape(4.dp))
            .border(0.5.dp, Color.Cyan.copy(0.5f), RoundedCornerShape(4.dp))
            .padding(6.dp)
    ) {
        Text(label, color = Color.Cyan, fontSize = 7.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun WorldMeshOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "mesh")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.05f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(3000), RepeatMode.Reverse),
        label = "alpha"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val step = 80f
        for (i in 0..(size.width / step).toInt()) {
            drawLine(Color.Cyan.copy(alpha = alpha), Offset(i * step, 0f), Offset(i * step, size.height), 1f)
        }
        for (i in 0..(size.height / step).toInt()) {
            drawLine(Color.Cyan.copy(alpha = alpha), Offset(0f, i * step), Offset(size.width, i * step), 1f)
        }
    }
}

@Composable
fun ScannerHUD() {
    val infiniteTransition = rememberInfiniteTransition(label = "hud")
    val scanY by infiniteTransition.animateFloat(
        initialValue = 0.1f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Reverse),
        label = "line"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(Color.Cyan.copy(alpha = 0.1f), radius = 120f, style = Stroke(width = 1f))
        drawLine(
            brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Cyan, Color.Transparent)),
            start = Offset(0f, size.height * scanY),
            end = Offset(size.width, size.height * scanY),
            strokeWidth = 2f,
            alpha = 0.6f
        )
    }
}
