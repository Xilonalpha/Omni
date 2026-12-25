package com.chemscanner.omniscient.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Source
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chemscanner.omniscient.marrow.utils.ImageProcessing
import com.chemscanner.omniscient.ui.viewmodels.MicroFishUiState
import com.chemscanner.omniscient.ui.viewmodels.MicroFishViewModel
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber

@AndroidEntryPoint
class MicroFishActivity : ComponentActivity() {
    private val viewModel: MicroFishViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MicroFishScreen(viewModel, onBack = { finish() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MicroFishScreen(viewModel: MicroFishViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasCameraPermission = granted }
    )

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                val bitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }
                if (bitmap != null) {
                    viewModel.processMicroscopeImage(ImageProcessing.resizeBitmap(bitmap, 1024))
                } else {
                    Toast.makeText(context, "Imaginea nu a putut fi citită", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Timber.e(e, "MicroFish gallery load failed")
                Toast.makeText(context, "Eroare la încărcarea imaginii", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val imageCapture = remember { ImageCapture.Builder().build() }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "MICRO-FISH GENOMIC SCANNER",
                        color = Color(0xFF8BC34A),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("microfish_back_button")) {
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
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // 1. REAL CAMERA VIEWPORT
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0A0D0A))
                    .border(1.dp, Color(0xFF8BC34A).copy(0.35f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (hasCameraPermission) {
                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                try {
                                    val cameraProvider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(previewView.surfaceProvider)
                                    }
                                    cameraProvider.unbindAll()
                                    cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageCapture
                                    )
                                } catch (e: Exception) {
                                    Timber.e(e, "MicroFish camera bind failed")
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color(0xFF8BC34A), modifier = Modifier.size(38.dp))
                        Text(
                            "Acordați acces la cameră sau încărcați o imagine microscopică din galerie.",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8BC34A), contentColor = Color.Black)
                        ) {
                            Text("PERMITERE CAMERĂ", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (uiState.isScanning) ScanningMicroscopeOverlay()
            }

            Spacer(Modifier.height(16.dp))

            if (uiState.error != null) {
                Surface(
                    color = Color(0xFF2B0B0E),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.error!!,
                        color = Color(0xFFFF8A80),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            if (uiState.result != null) {
                GenomicResultPanel(uiState)
                if (!uiState.analysisReport.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White.copy(0.05f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = uiState.analysisReport!!,
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                if (!uiState.realDnaSequence.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    RealDnaPanel(uiState.ncbiDefinition, uiState.realDnaSequence!!)
                }
            } else if (uiState.error == null) {
                InfoPanel()
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    imageCapture.takePicture(
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                try {
                                    val bitmap = ImageProcessing.imageProxyToBitmap(image)
                                    viewModel.processMicroscopeImage(ImageProcessing.resizeBitmap(bitmap, 1024))
                                } catch (e: Exception) {
                                    Timber.e(e, "MicroFish frame decode error")
                                    Toast.makeText(context, "Eroare decodare imagine", Toast.LENGTH_SHORT).show()
                                } finally {
                                    image.close()
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                Toast.makeText(context, "Eșec captură optică: ${exception.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("microfish_scan_button"),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8BC34A), contentColor = Color.Black),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isScanning && hasCameraPermission
            ) {
                if (uiState.isScanning) {
                    CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.QueryStats, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("SCANEAZĂ SPECIMEN CU CAMERA", fontWeight = FontWeight.Black)
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                enabled = !uiState.isScanning,
                border = BorderStroke(1.dp, Color(0xFF8BC34A).copy(0.55f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("microfish_gallery_button")
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color(0xFF8BC34A))
                Spacer(Modifier.width(10.dp))
                Text("ÎNCARCĂ IMAGINE DIN GALERIE", color = Color.White, fontWeight = FontWeight.Bold)
            }

            if (uiState.result != null || uiState.error != null) {
                TextButton(
                    onClick = { viewModel.resetScanner() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("RESETEAZĂ SCANNERUL", color = Color.Gray)
                }
            }
        }
    }
}

@Composable
fun RealDnaPanel(definition: String?, sequence: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF0D1B0D),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF8BC34A).copy(0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Source, contentDescription = null, tint = Color(0xFF8BC34A), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(8.dp))
                Text("NCBI GENBANK FASTA (SECVENȚĂ REALĂ)", color = Color(0xFF8BC34A), fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
            if (!definition.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(definition, color = Color.LightGray, fontSize = 11.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = sequence,
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 14.sp,
                modifier = Modifier
                    .background(Color.Black.copy(0.55f), RoundedCornerShape(6.dp))
                    .padding(8.dp)
            )
        }
    }
}

@Composable
fun ScanningMicroscopeOverlay() {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.45f)), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Color(0xFF8BC34A))
    }
}

@Composable
fun GenomicResultPanel(uiState: MicroFishUiState) {
    val result = uiState.result ?: return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White.copy(0.05f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFF8BC34A).copy(0.28f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("SPECIE: ${result.speciesName.uppercase()}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ResultStat("STARE", result.healthStatus, Color(0xFF8BC34A))
                ResultStat("ÎNCREDERE VIZUALĂ", "${(result.confidence * 100).toInt()}%", Color.Cyan)
            }
            if (!result.anomalyDescription.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text("Observație: ${result.anomalyDescription}", color = Color(0xFFFFD54F), fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
fun ResultStat(label: String, value: String, color: Color) {
    Column {
        Text(label, color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
fun InfoPanel() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White.copy(0.04f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("ANALIZĂ VIZUALĂ + REFERINȚĂ NCBI GENBANK", color = Color(0xFF8BC34A), fontSize = 10.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(4.dp))
            Text(
                "Identifică vizual specimenul fotografiat prin AI și interoghează baza reală NIH NCBI GenBank pentru secvența FASTA corespunzătoare.",
                color = Color.LightGray,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}
