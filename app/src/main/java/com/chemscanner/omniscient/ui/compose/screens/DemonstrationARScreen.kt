package com.chemscanner.omniscient.ui.compose.screens

import android.Manifest
import android.content.pm.PackageManager
import android.view.Choreographer
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chemscanner.omniscient.ui.ar.DemonstrationARRenderer
import com.chemscanner.omniscient.ui.viewmodels.ExperimentDetailsViewModel
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import kotlinx.coroutines.delay
import timber.log.Timber
import java.nio.ByteBuffer
import java.util.concurrent.ArrayBlockingQueue

@Composable
fun DemonstrationARScreen(
    viewModel: ExperimentDetailsViewModel = hiltViewModel(),
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasCameraPermission = granted }
    )

    LaunchedEffect(key1 = true) {
        if (!hasCameraPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    ARCoreContainer(viewModel = viewModel, hasCameraPermission = hasCameraPermission, onBack = onBack)
}

@Composable
private fun ARCoreContainer(
    viewModel: ExperimentDetailsViewModel,
    hasCameraPermission: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val queuedSingleTaps = remember { ArrayBlockingQueue<MotionEvent>(16) }
    var renderer by remember { mutableStateOf<DemonstrationARRenderer?>(null) }
    var session by remember { mutableStateOf<Session?>(null) }
    var isRunning by remember { mutableStateOf(false) }

    val choreographer = remember { Choreographer.getInstance() }
    val frameCallback = remember {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!isRunning) return
                choreographer.postFrameCallback(this)
                val localRenderer = renderer ?: return
                queuedSingleTaps.poll()
                localRenderer.renderFallback(frameTimeNanos)
            }
        }
    }

    val gestureDetector = remember {
        GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                queuedSingleTaps.offer(e)
                return true
            }
            override fun onDown(e: MotionEvent): Boolean = true
        })
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    val newRenderer = DemonstrationARRenderer(ctx, this)
                    renderer = newRenderer
                    setOnTouchListener { _, event -> gestureDetector.onTouchEvent(event) }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        IconButton(
            onClick = onBack,
            modifier = Modifier
                .padding(16.dp)
                .align(Alignment.TopStart)
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
        }
    }

    LaunchedEffect(uiState.arScenario, session) {
        for (command in uiState.arScenario) {
            val parts = command.split(": ")
            val action = parts[0]
            val parameter = parts.getOrNull(1)

            when (action) {
                "NARRATOR" -> {
                    if (!parameter.isNullOrBlank()) {
                        Toast.makeText(context, parameter, Toast.LENGTH_LONG).show()
                    }
                    delay(3000)
                }
                "SHOW_MODEL" -> {
                    val modelName = parameter ?: "water"
                    val activeSession = session
                    renderer?.let { r ->
                        try {
                            val frame = activeSession?.update()
                            if (frame?.camera?.trackingState == TrackingState.TRACKING) {
                                val planes = activeSession.getAllTrackables(Plane::class.java)
                                val plane = planes.find { it.trackingState == TrackingState.TRACKING }
                                val anchor = plane?.let { activeSession.createAnchor(it.centerPose) }
                                if (anchor != null) {
                                    val modelPath = "models/$modelName.glb"
                                    val buffer = context.assets.open(modelPath).use { it.readBytes() }
                                    val byteBuffer = ByteBuffer.allocateDirect(buffer.size).put(buffer)
                                    byteBuffer.flip()
                                    r.addModel(anchor, modelName, byteBuffer)
                                }
                            }
                        } catch (e: Exception) {
                            Timber.w(e, "Model $modelName unavailable in assets, continuing safely")
                        }
                        r.showModel(modelName)
                    }
                }
                "HIDE_MODELS" -> {
                    parameter?.split(",")?.forEach { name ->
                        renderer?.hideModel(name.trim())
                    }
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, hasCameraPermission) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isRunning = true
                    if (hasCameraPermission && session == null) {
                        try {
                            val availability = ArCoreApk.getInstance().checkAvailability(context)
                            if (availability.isSupported) {
                                session = Session(context)
                            }
                        } catch (t: Throwable) {
                            Timber.w(t, "ARCore unavailable in DemonstrationAR, using 3D fallback")
                            session = null
                        }
                    }
                    try {
                        session?.resume()
                    } catch (_: Throwable) {
                        session = null
                    }
                    choreographer.postFrameCallback(frameCallback)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isRunning = false
                    choreographer.removeFrameCallback(frameCallback)
                    try {
                        session?.pause()
                    } catch (_: Throwable) {
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isRunning = false
            choreographer.removeFrameCallback(frameCallback)
            lifecycleOwner.lifecycle.removeObserver(observer)
            renderer?.destroy()
            renderer = null
            try {
                session?.close()
            } catch (_: Throwable) {
            }
            session = null
        }
    }
}
