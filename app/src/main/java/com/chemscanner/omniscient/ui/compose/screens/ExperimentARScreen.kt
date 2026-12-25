package com.chemscanner.omniscient.ui.compose.screens

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.view.Choreographer
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import com.chemscanner.omniscient.ui.ar.ExperimentARRenderer
import com.chemscanner.omniscient.ui.viewmodels.ExperimentARViewModel
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Session
import com.google.ar.core.exceptions.UnavailableException
import timber.log.Timber
import java.util.concurrent.ArrayBlockingQueue

private fun Context.findComponentActivity(): ComponentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    return current as? ComponentActivity
}

@Composable
fun ExperimentARScreen(
    viewModel: ExperimentARViewModel = hiltViewModel(),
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
    viewModel: ExperimentARViewModel,
    hasCameraPermission: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val queuedSingleTaps = remember { ArrayBlockingQueue<MotionEvent>(16) }
    var renderer by remember { mutableStateOf<ExperimentARRenderer?>(null) }
    var session by remember { mutableStateOf<Session?>(null) }
    var isArSupported by remember { mutableStateOf(true) }
    var isRunning by remember { mutableStateOf(false) }

    val choreographer = remember { Choreographer.getInstance() }
    val frameCallback = remember {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!isRunning) return
                choreographer.postFrameCallback(this)
                val localRenderer = renderer ?: return
                localRenderer.renderFallback(frameTimeNanos)
                queuedSingleTaps.poll()?.let {
                    if (uiState.remainingLabels.isNotEmpty()) {
                        localRenderer.addLabelAtDefault()
                        viewModel.onLabelPlaced(uiState.remainingLabels.first())
                    }
                }
            }
        }
    }

    fun requestArCoreInstallation() {
        try {
            val availability = ArCoreApk.getInstance().checkAvailability(context)
            if (!availability.isSupported) {
                isArSupported = false
                return
            }
            val activity = context.findComponentActivity() ?: run {
                isArSupported = false
                return
            }
            when (ArCoreApk.getInstance().requestInstall(activity, true)) {
                ArCoreApk.InstallStatus.INSTALLED -> {
                    session = Session(context)
                }
                ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                    // Activity will pause/resume
                }
            }
        } catch (e: UnavailableException) {
            isArSupported = false
            Toast.makeText(context, "Mod 3D interactiv activat (ARCore indisponibil)", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            Timber.w(t, "ARCore install check failed, using 3D fallback")
            isArSupported = false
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
                    val newRenderer = ExperimentARRenderer(ctx, this)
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

    DisposableEffect(lifecycleOwner, hasCameraPermission) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isRunning = true
                    if (hasCameraPermission && session == null && isArSupported) {
                        requestArCoreInstallation()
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
