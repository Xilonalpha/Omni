package com.chemscanner.omniscient.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chemscanner.omniscient.ui.viewmodels.AstroMechViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.log10

@AndroidEntryPoint
class AstroMechActivity : AppCompatActivity(), SensorEventListener {

    private val viewModel: AstroMechViewModel by viewModels()
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var magnetometer: Sensor? = null

    private val gravityValues = FloatArray(3)
    private val geomagneticValues = FloatArray(3)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnetometer = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        setContent {
            AstroMechScreen(
                viewModel = viewModel,
                onBack = { finish() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        accelerometer?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        magnetometer?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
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
            val orientationValues = FloatArray(3)
            SensorManager.getOrientation(rotationMatrix, orientationValues)
            viewModel.updateDeviceOrientation(
                azimuth = Math.toDegrees(orientationValues[0].toDouble()).toFloat(),
                pitch = Math.toDegrees(orientationValues[1].toDouble()).toFloat()
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AstroMechScreen(
    viewModel: AstroMechViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "ASTROMECH KEPLER LAB",
                            color = Color.Cyan,
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 2.sp,
                                fontWeight = FontWeight.Black
                            )
                        )
                        Text(
                            if (uiState.isBlackHoleMode) "SINGULARITATE: r_s = ${"%.2f".format(uiState.schwarzschildRadiusKm)} km"
                            else "MECANICĂ KEPLERIANĂ (T² = a³/M★)",
                            color = if (uiState.isBlackHoleMode) Color.Magenta else Color(0xFF00E676),
                            fontSize = 9.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleSkySync() }) {
                        Icon(
                            Icons.Default.Explore,
                            contentDescription = "Busolă Sky-Sync",
                            tint = if (uiState.isSkySyncEnabled) Color(0xFF00E676) else Color.White.copy(0.5f)
                        )
                    }
                    IconButton(onClick = { viewModel.syncWithRealDiscovery() }) {
                        Icon(Icons.Default.Sync, contentDescription = "Sync NASA", tint = Color.Cyan)
                    }
                    IconButton(onClick = { viewModel.toggleBlackHole() }) {
                        Icon(
                            if (uiState.isBlackHoleMode) Icons.Default.BrightnessLow else Icons.Default.BrightnessHigh,
                            contentDescription = "Mod Gaură Neagră",
                            tint = if (uiState.isBlackHoleMode) Color.Magenta else Color.Cyan
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF020408))
            )
        },
        containerColor = Color(0xFF020408)
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Scenario selector
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.scenarios) { sc ->
                    FilterChip(
                        selected = uiState.currentScenarioId == sc.id,
                        onClick = { viewModel.selectScenario(sc.id) },
                        label = { Text(sc.title, fontSize = 10.sp) }
                    )
                }
            }

            // ORBITAL VIEWPORT
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val baseOrbitScaleDp = (maxWidth / 6.2f).coerceAtMost(maxHeight / 6.2f)

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val orbitRadiusPx = baseOrbitScaleDp.toPx()

                    withTransform({
                        if (uiState.isSkySyncEnabled) {
                            rotate(degrees = -uiState.deviceAzimuth, pivot = center)
                        }
                    }) {
                        // Subtle starfield
                        for (i in 0..80) {
                            drawCircle(
                                Color.White.copy(alpha = 0.25f + (i % 4) * 0.12f),
                                radius = 1.2f,
                                center = Offset(size.width * ((i * 0.173f) % 1f), size.height * ((i * 0.827f) % 1f))
                            )
                        }

                        // Black hole horizon ring (visual scaled logarithmically)
                        if (uiState.isBlackHoleMode) {
                            val rsVis = (16f + uiState.stellarMassSolar * 1.4f).coerceAtMost(56f)
                            drawCircle(
                                brush = Brush.sweepGradient(listOf(Color.Transparent, Color.Magenta.copy(0.45f), Color.Transparent)),
                                radius = rsVis * 2.1f,
                                center = center
                            )
                            drawCircle(Color.Cyan.copy(0.25f), radius = rsVis * 1.5f, center = center, style = Stroke(1.2f))
                            drawCircle(Color.Black, radius = rsVis, center = center)
                        }

                        // Planetary orbit rings
                        uiState.activeBodies.filter { it.type == "Planet" }.forEach { body ->
                            val isSel = uiState.selectedBody?.name == body.name
                            drawCircle(
                                color = if (isSel) Color.Cyan.copy(0.4f) else Color.Cyan.copy(0.12f),
                                radius = (body.visualOrbitRadius * orbitRadiusPx).toFloat(),
                                center = center,
                                style = Stroke(if (isSel) 2f else 1f)
                            )
                        }

                        // Selected planet trail
                        if (uiState.planetTrail.size > 2) {
                            val path = Path()
                            path.moveTo(
                                center.x + uiState.planetTrail[0].first * orbitRadiusPx,
                                center.y + uiState.planetTrail[0].second * orbitRadiusPx
                            )
                            uiState.planetTrail.forEach { (tx, ty) ->
                                path.lineTo(center.x + tx * orbitRadiusPx, center.y + ty * orbitRadiusPx)
                            }
                            drawPath(path, Color.Cyan.copy(0.35f), style = Stroke(width = 2f))
                        }
                    }
                }

                // Celestial bodies & probes
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(rotationZ = if (uiState.isSkySyncEnabled) -uiState.deviceAzimuth else 0f),
                    contentAlignment = Alignment.Center
                ) {
                    uiState.activeBodies.forEach { body ->
                        val color = when (body.color) {
                            "Orange" -> Color(0xFFFFA000)
                            "Gray" -> Color.Gray
                            "Yellow" -> Color(0xFFFFEB3B)
                            "Cyan" -> Color.Cyan
                            "Red" -> Color(0xFFFF5252)
                            "Brown" -> Color(0xFFBCAAA4)
                            "Gold" -> Color(0xFFFFD700)
                            "LightBlue" -> Color(0xFF81D4FA)
                            "Blue" -> Color(0xFF2979FF)
                            "Magenta" -> Color.Magenta
                            else -> Color.White
                        }
                        val sizeDp = if (body.type == "Star") {
                            if (uiState.isBlackHoleMode) 22.dp else 30.dp
                        } else {
                            (7.0 + (log10((body.mass / 1e23).coerceAtLeast(1.0)) * 2.2)).coerceIn(7.0, 20.0).dp
                        }

                        Box(
                            modifier = Modifier
                                .offset(
                                    x = (body.x * baseOrbitScaleDp.value).dp,
                                    y = (body.y * baseOrbitScaleDp.value).dp
                                )
                                .size(sizeDp)
                                .clip(CircleShape)
                                .background(
                                    if (body.type == "Star" && uiState.isBlackHoleMode) Brush.radialGradient(listOf(Color.Black, Color.Magenta))
                                    else Brush.radialGradient(listOf(color, color.copy(alpha = 0.65f)))
                                )
                                .border(
                                    width = if (uiState.selectedBody?.name == body.name) 2.dp else 1.dp,
                                    color = if (uiState.selectedBody?.name == body.name) Color.White else Color.White.copy(0.25f),
                                    shape = CircleShape
                                )
                                .clickable { viewModel.selectBody(body) }
                        )
                    }

                    uiState.activeProbes.forEach { probe ->
                        Box(
                            modifier = Modifier
                                .offset(
                                    x = (probe.visualX * baseOrbitScaleDp.value).dp,
                                    y = (probe.visualY * baseOrbitScaleDp.value).dp
                                )
                                .size(8.dp)
                                .background(if (probe.isHohmannTransfer) Color.Yellow else Color(0xFF00E676), CircleShape)
                                .border(1.dp, Color.White, CircleShape)
                        )
                    }
                }
            }

            // BOTTOM KEPLER TELEMETRY & CONTROLS
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.lastDiscoveryBanner?.let { banner ->
                    Surface(
                        color = Color.Cyan.copy(0.12f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.5.dp, Color.Cyan.copy(0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(banner, color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp))
                    }
                }

                // Selected planet & latest probe telemetry
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val sel = uiState.selectedBody
                    AstroTelemetryItem(
                        label = sel?.name?.uppercase() ?: "CORP",
                        value = if (sel != null && sel.semiMajorAxisAu > 0) "${"%.2f".format(sel.semiMajorAxisAu)} AU" else "STEA",
                        color = Color.Cyan
                    )
                    AstroTelemetryItem(
                        label = "VITEZĂ ORBITALĂ",
                        value = "${"%.1f".format(sel?.orbitalVelocityKmS ?: 0.0)} km/s",
                        color = Color(0xFF00E676)
                    )
                    AstroTelemetryItem(
                        label = "PERIOADĂ T",
                        value = "${"%.2f".format(sel?.periodYears ?: 0.0)} ani",
                        color = Color.Magenta
                    )
                }

                uiState.activeProbes.lastOrNull()?.let { p ->
                    Text(
                        "${p.name} • e=${"%.3f".format(p.eccentricity)} • Δv vis-viva = ${"%.2f".format(p.deltaVKmS)} km/s",
                        color = Color.Yellow,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF0A0F18),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color.Cyan.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "MASĂ STEARĂ: ${"%.2f".format(uiState.stellarMassSolar)} M☉  (r_s = ${"%.2f".format(uiState.schwarzschildRadiusKm)} km)",
                            color = Color.White.copy(0.85f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = uiState.stellarMassSolar,
                            onValueChange = { viewModel.updateStellarMass(it) },
                            valueRange = 0.1f..20.0f,
                            colors = SliderDefaults.colors(thumbColor = Color.Cyan, activeTrackColor = Color.Cyan)
                        )
                        Text(
                            "SCARĂ TIMP: ${"%.1f".format(uiState.timeScale)}×  (Timp simulat: ${"%.2f".format(uiState.simElapsedYears)} ani)",
                            color = Color.White.copy(0.75f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = uiState.timeScale,
                            onValueChange = { viewModel.updateTimeScale(it) },
                            valueRange = 0.1f..10.0f,
                            colors = SliderDefaults.colors(thumbColor = Color.Magenta, activeTrackColor = Color.Magenta)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.launchProbe(false) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Cyan, contentColor = Color.Black)
                            ) {
                                Text("ORBITĂ 1 AU", fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                            Button(
                                onClick = { viewModel.launchProbe(true) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Yellow, contentColor = Color.Black)
                            ) {
                                Text("HOHMANN 1→1.52", fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AstroTelemetryItem(label: String, value: String, color: Color) {
    Column {
        Text(label, color = color.copy(0.8f), fontSize = 8.sp, fontWeight = FontWeight.Black)
        Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
    }
}
