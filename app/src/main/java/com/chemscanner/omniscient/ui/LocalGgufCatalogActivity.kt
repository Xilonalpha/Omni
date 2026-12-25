package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.chemscanner.omniscient.ui.compose.screens.LocalGgufCatalogScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class LocalGgufCatalogActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LocalGgufCatalogScreen(
                onBack = { finish() }
            )
        }
    }
}
