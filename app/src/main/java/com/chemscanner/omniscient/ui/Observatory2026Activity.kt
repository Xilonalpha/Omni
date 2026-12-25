package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.chemscanner.omniscient.ui.compose.screens.Observatory2026Screen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class Observatory2026Activity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Observatory2026Screen(
                onBack = { finish() }
            )
        }
    }
}
