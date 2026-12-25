package com.chemscanner.omniscient.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.PixelCopy
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.ui.ar.ARMode
import com.chemscanner.omniscient.ui.ar.InteractionMode
import com.chemscanner.omniscient.ui.ar.ObjectRenderer
import com.chemscanner.omniscient.ui.viewmodels.ARViewModel
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Session
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class ARActivity : AppCompatActivity(), SensorEventListener {

    @Inject lateinit var globalKnowledge: GlobalKnowledgeRepository

    private val arViewModel: ARViewModel by viewModels()
    private var objectRenderer: ObjectRenderer? = null
    private var activeSurfaceView: SurfaceView? = null
    private var arSession: Session? = null
    private var isResumed = false

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var magnetometer: Sensor? = null
    private val gravityValues = FloatArray(3)
    private val geomagneticValues = FloatArray(3)

    private val choreographer: Choreographer by lazy { Choreographer.getInstance() }
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isResumed) return
            choreographer.postFrameCallback(this)
            val renderer = objectRenderer ?: return
            renderer.renderFallback(frameTimeNanos)
        }
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            tryInitArSessionSafe()
        } else {
            Toast.makeText(this, "Permisiunea camerei este necesară pentru scanare AR.", Toast.LENGTH_SHORT).show()
        }
    }

    // Real camera capture for Bio-Optical spectral analysis (zero fake blue bitmap)
    private val takePicturePreviewLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            arViewModel.analyzeRealCameraFrame(bitmap)
        } else {
            Toast.makeText(this, "Captură anulată.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnetometer = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        val hasCamera = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            tryInitArSessionSafe()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        setContent {
            ARCoreSkyScreen(
                globalKnowledge = globalKnowledge,
                viewModel = arViewModel,
                onBack = { finish() },
                onScanRequest = { performRealCameraSpectralScan() },
                onCaptureRequest = { captureRealSurfaceAndNotarize() },
                onSurfaceAvailable = { surfaceView ->
                    activeSurfaceView = surfaceView
                    if (objectRenderer == null) {
                        val renderer = ObjectRenderer(this@ARActivity, surfaceView)
                        objectRenderer = renderer
                        arViewModel.attachRenderer(renderer)
                    }
                }
            )
        }
    }

    private fun tryInitArSessionSafe() {
        if (arSession != null) return
        try {
            val availability = ArCoreApk.getInstance().checkAvailability(this)
            if (availability.isSupported) {
                arSession = Session(this)
            }
        } catch (t: Throwable) {
            Timber.w(t, "ARCore session unavailable, running pure 3D Filament fallback")
            arSession = null
        }
    }

    private fun performRealCameraSpectralScan() {
        val hasCamera = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCamera) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        try {
            takePicturePreviewLauncher.launch(null)
        } catch (e: Exception) {
            Toast.makeText(this, "Camera indisponibilă: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun captureRealSurfaceAndNotarize() {
        val surfaceView = activeSurfaceView
        if (surfaceView == null || surfaceView.width <= 0 || surfaceView.height <= 0) {
            Toast.makeText(this, "Suprafața 3D nu este pregătită încă.", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val bitmap = createBitmap(surfaceView.width, surfaceView.height, Bitmap.Config.ARGB_8888)
            try {
                PixelCopy.request(
                    surfaceView,
                    bitmap,
                    { result ->
                        if (result == PixelCopy.SUCCESS) {
                            arViewModel.captureARScreenshot(bitmap)
                            Toast.makeText(this, "Cadru real capturat și notarizat SHA-256.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "PixelCopy eșuat (cod $result).", Toast.LENGTH_SHORT).show()
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
            } catch (e: Exception) {
                Toast.makeText(this, "Captură indisponibilă: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "Captura PixelCopy necesită Android 7.0+.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        accelerometer?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        magnetometer?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        try {
            arSession?.resume()
        } catch (t: Throwable) {
            Timber.w(t, "ARSession resume skipped")
        }
        choreographer.postFrameCallback(frameCallback)
    }

    override fun onPause() {
        super.onPause()
        isResumed = false
        sensorManager?.unregisterListener(this)
        choreographer.removeFrameCallback(frameCallback)
        try {
            arSession?.pause()
        } catch (t: Throwable) {
            Timber.w(t, "ARSession pause skipped")
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, gravityValues, 0, 3)
        } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, geomagneticValues, 0, 3)
        }
        val rotationMatrix = FloatArray(9)
        if (SensorManager.getRotationMatrix(rotationMatrix, null, gravityValues, geomagneticValues)) {
            val orientation = FloatArray(3)
            SensorManager.getOrientation(rotationMatrix, orientation)
            val az = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
            val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
            arViewModel.updateDeviceOrientation(az, pitch)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        isResumed = false
        choreographer.removeFrameCallback(frameCallback)
        objectRenderer?.onSurfaceDestroyed()
        objectRenderer = null
        activeSurfaceView = null
        try {
            arSession?.close()
        } catch (_: Throwable) {
        }
        arSession = null
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ARCoreSkyScreen(
    globalKnowledge: GlobalKnowledgeRepository,
    viewModel: ARViewModel,
    onBack: () -> Unit,
    onScanRequest: () -> Unit,
    onCaptureRequest: () -> Unit,
    onSurfaceAvailable: (SurfaceView) -> Unit
) {
    val currentMode by viewModel.currentMode.observeAsState(ARMode.STRUCTURE)
    val interactionMode by viewModel.interactionMode.observeAsState(InteractionMode.ROTATE)
    val telemetry by viewModel.telemetry.collectAsState()
    val orbits by globalKnowledge.orbits.collectAsState()
    val spectralColor by globalKnowledge.spectralHexColor.collectAsState()

    val currentColor = remember(spectralColor) {
        try {
            Color(spectralColor.toColorInt())
        } catch (_: Exception) {
            Color.Cyan
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { context ->
                SurfaceView(context).apply {
                    onSurfaceAvailable(this)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color.Transparent, currentColor.copy(alpha = 0.14f)),
                        radius = 1500f
                    )
                )
        )

        // Real compass-referenced Sky Guardian satellite overlay
        if (currentMode == ARMode.SATELLITES) {
            if (orbits.isEmpty()) {
                Surface(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.4f))
                ) {
                    Text(
                        "Niciun satelit în memorie. Deschide Starlink Tracker sau Observatory 2026 pentru a sincroniza TLE live CelesTrak.",
                        color = Color.White,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                orbits.take(15).forEach { sat ->
                    SatelliteArNode(
                        name = sat.name,
                        satAzimuth = sat.azimuth,
                        satElevation = sat.elevation,
                        deviceAzimuth = telemetry.deviceAzimuthDeg,
                        devicePitch = telemetry.devicePitchDeg
                    )
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.background(Color.Black.copy(0.55f), CircleShape)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("MARROW AR VISION", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Text(
                        "MOD: $currentMode | AZ: ${telemetry.deviceAzimuthDeg.toInt()}° | HEX: $spectralColor",
                        color = currentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Real Spectral Analysis Result Card
            telemetry.lastSpectralAnalysis?.let { analysis ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 190.dp)
                        .padding(bottom = 12.dp),
                    color = Color.Black.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, currentColor.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(12.dp).verticalScroll(rememberScrollState())) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ANALIZĂ SPECTRALĂ REALĂ ($spectralColor)", color = currentColor, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            IconButton(onClick = { viewModel.clearAnalysis() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Închide", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(analysis, color = Color.White, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
            }

            telemetry.statusMessage?.let { status ->
                Text(
                    status,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                InteractionChip(
                    selected = interactionMode == InteractionMode.ROTATE,
                    icon = Icons.AutoMirrored.Filled.RotateRight,
                    onClick = { viewModel.setInteractionMode(InteractionMode.ROTATE) }
                )
                Spacer(Modifier.width(8.dp))
                InteractionChip(
                    selected = interactionMode == InteractionMode.TRANSLATE,
                    icon = Icons.Default.OpenWith,
                    onClick = { viewModel.setInteractionMode(InteractionMode.TRANSLATE) }
                )
                Spacer(Modifier.width(8.dp))
                InteractionChip(
                    selected = interactionMode == InteractionMode.SCALE,
                    icon = Icons.Default.ZoomOutMap,
                    onClick = { viewModel.setInteractionMode(InteractionMode.SCALE) }
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Button(
                    onClick = onScanRequest,
                    enabled = !telemetry.isScanning,
                    colors = ButtonDefaults.buttonColors(containerColor = currentColor.copy(alpha = 0.85f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    if (telemetry.isScanning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                    } else {
                        Icon(Icons.Default.Camera, contentDescription = null, tint = Color.Black)
                        Spacer(Modifier.width(4.dp))
                        Text("SCAN CAMERĂ", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                Button(
                    onClick = onCaptureRequest,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                        .border(1.dp, Color.White.copy(0.35f), RoundedCornerShape(12.dp))
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Text("NOTARIZEAZĂ", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                FilterChip(
                    selected = currentMode == ARMode.STRUCTURE,
                    onClick = { viewModel.setARMode(ARMode.STRUCTURE) },
                    label = { Text("MOLECULAR") },
                    leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                Spacer(Modifier.width(8.dp))
                FilterChip(
                    selected = currentMode == ARMode.SATELLITES,
                    onClick = { viewModel.setARMode(ARMode.SATELLITES) },
                    label = { Text("SKY GUARDIAN (${orbits.size})") },
                    leadingIcon = { Icon(Icons.Default.SatelliteAlt, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
        }
    }
}

@Composable
fun InteractionChip(selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .background(if (selected) Color.Cyan.copy(alpha = 0.65f) else Color.Black.copy(alpha = 0.5f), CircleShape)
            .border(1.dp, if (selected) Color.Cyan else Color.White.copy(alpha = 0.2f), CircleShape)
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Color.Black else Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SatelliteArNode(
    name: String,
    satAzimuth: Float,
    satElevation: Float,
    deviceAzimuth: Float,
    devicePitch: Float
) {
    // Project satellite azimuth/elevation relative to real device heading and pitch
    var deltaAz = ((satAzimuth - deviceAzimuth + 540f) % 360f) - 180f
    if (deltaAz < -180f) deltaAz += 360f
    val xOffsetDp = (deltaAz * 2.2f).coerceIn(-170f, 170f)
    val yOffsetDp = (-(satElevation + devicePitch) * 2.2f).coerceIn(-220f, 220f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset(x = xOffsetDp.dp, y = yOffsetDp.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.size(7.dp).background(Color.Cyan, CircleShape))
            Text(name, color = Color.Cyan, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
    }
}
