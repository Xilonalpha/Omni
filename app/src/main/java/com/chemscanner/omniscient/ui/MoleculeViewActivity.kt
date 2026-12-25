package com.chemscanner.omniscient.ui

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.chemscanner.omniscient.marrow.repository.MainRepository
import com.chemscanner.omniscient.marrow.services.Molecule3DGenerator
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import java.nio.ByteBuffer
import javax.inject.Inject

@AndroidEntryPoint
class MoleculeViewActivity : AppCompatActivity() {

    @Inject lateinit var mainRepository: MainRepository
    @Inject lateinit var molecule3DGenerator: Molecule3DGenerator

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val smiles = intent.getStringExtra("SMILES_STRING")
            ?: intent.getStringExtra("EXTRA_SMILES")
            ?: "C1=CC=CC=C1"

        setContent {
            var statusText by remember { mutableStateOf("Generare model 3D pentru $smiles...") }
            var gltfPayload by remember { mutableStateOf<String?>(null) }
            var viewerRef by remember { mutableStateOf<ModelViewer?>(null) }

            LaunchedEffect(smiles) {
                try {
                    val gltfJson = molecule3DGenerator.generateGltfFromSmiles(smiles)
                    if (gltfJson != null) {
                        gltfPayload = gltfJson
                        statusText = "Model 3D activ • SMILES: $smiles"
                    } else {
                        statusText = "Nu s-a putut genera geometria 3D pentru $smiles"
                    }
                } catch (e: Exception) {
                    Timber.e(e, "MoleculeView: Rendering error")
                    statusText = "Eroare generare 3D: ${e.message}"
                }
            }

            LaunchedEffect(gltfPayload, viewerRef) {
                val payload = gltfPayload ?: return@LaunchedEffect
                val viewer = viewerRef ?: return@LaunchedEffect
                try {
                    val bytes = payload.toByteArray(Charsets.UTF_8)
                    val buffer = ByteBuffer.wrap(bytes)
                    viewer.loadModelGltf(buffer)
                } catch (e: Exception) {
                    Timber.w(e, "MoleculeView: Failed to push GLTF into WebView")
                }
            }

            DisposableEffect(Unit) {
                onDispose {
                    try {
                        viewerRef?.destroy()
                    } catch (_: Exception) {
                    }
                    viewerRef = null
                }
            }

            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text("VIZUALIZARE 3D MOLECULĂ", color = Color.Cyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(statusText, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, maxLines = 2)
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = { finish() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF04090B))
                    )
                },
                containerColor = Color(0xFF04090B)
            ) { paddingValues ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF04090B))
                        .padding(paddingValues)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                viewerRef = ModelViewer(this)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (gltfPayload == null) {
                        CircularProgressIndicator(
                            color = Color.Cyan,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }
    }
}
