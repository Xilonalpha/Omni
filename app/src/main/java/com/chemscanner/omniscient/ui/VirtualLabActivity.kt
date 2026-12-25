package com.chemscanner.omniscient.ui

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.chemscanner.omniscient.databinding.ActivityVirtualLabBinding
import com.chemscanner.omniscient.marrow.repository.MainRepository
import com.chemscanner.omniscient.marrow.services.ReactionSimulator
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import com.chemscanner.omniscient.marrow.utils.LanguageManager
import com.github.mikephil.charting.components.Description
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.google.gson.Gson
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class SimulationResult(
    val description: String? = null,
    val equation: String? = null,
    val energy_points: List<EnergyPoint>? = null,
    val stability_earth: String? = null,
    val stability_mars: String? = null,
    val hazard_level: String? = null
)

data class EnergyPoint(val coord: Float, val energy: Float)

@AndroidEntryPoint
class VirtualLabActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVirtualLabBinding
    private val gson = Gson()

    @Inject
    lateinit var reactionSimulator: ReactionSimulator

    @Inject
    lateinit var ttsService: TextToSpeechService

    @Inject
    lateinit var mainRepository: MainRepository

    override fun attachBaseContext(newBase: Context) {
        val languageManager = LanguageManager(newBase)
        super.attachBaseContext(languageManager.updateContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVirtualLabBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupVirtualLab()

        binding.simulateButton.setOnClickListener {
            executeSimulation()
        }

        binding.speakButtonLab.setOnClickListener {
            val textToSpeak = binding.simulationResultText.text.toString()
            if (textToSpeak.isNotBlank()) {
                ttsService.speak(textToSpeak)
            }
        }
    }

    private fun executeSimulation() {
        val r1 = binding.reactant1Input.text.toString().trim()
        val r2 = binding.reactant2Input.text.toString().trim()

        if (r1.isBlank() || r2.isBlank()) {
            binding.simulationResultText.text = "Introduceți ambii reactanți pentru a rula simularea."
            return
        }

        binding.labProgressBar.visibility = View.VISIBLE
        binding.energyChart.visibility = View.GONE
        binding.simulateButton.isEnabled = false

        lifecycleScope.launch {
            try {
                val rawResult = reactionSimulator.simulateReaction(r1, r2)
                parseAndDisplayResult(rawResult)
            } catch (e: Exception) {
                binding.simulationResultText.text = "Eroare simulare: ${e.message ?: "Verificați conexiunea."}"
                Timber.e(e)
            } finally {
                binding.labProgressBar.visibility = View.GONE
                binding.simulateButton.isEnabled = true
            }
        }
    }

    private fun parseAndDisplayResult(rawText: String) {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val jsonStart = cleaned.indexOf('{')
        val jsonEnd = cleaned.lastIndexOf('}')
        val candidateJson = if (jsonStart >= 0 && jsonEnd > jsonStart) {
            cleaned.substring(jsonStart, jsonEnd + 1)
        } else {
            cleaned
        }

        try {
            val result = gson.fromJson(candidateJson, SimulationResult::class.java)
            if (result != null && (!result.equation.isNullOrBlank() || !result.description.isNullOrBlank())) {
                val displayText = buildString {
                    if (!result.equation.isNullOrBlank()) appendLine("ECUAȚIE: ${result.equation}")
                    if (!result.hazard_level.isNullOrBlank()) appendLine("RISC: ${result.hazard_level}")
                    if (!result.description.isNullOrBlank()) {
                        appendLine()
                        appendLine(result.description)
                    }
                    if (!result.stability_earth.isNullOrBlank() || !result.stability_mars.isNullOrBlank()) {
                        appendLine()
                        appendLine("[ STABILITATE AMBIENTALĂ ]")
                        if (!result.stability_earth.isNullOrBlank()) appendLine("PĂMÂNT: ${result.stability_earth}")
                        if (!result.stability_mars.isNullOrBlank()) appendLine("MARTE: ${result.stability_mars}")
                    }
                }.trim()

                binding.simulationResultText.text = displayText
                updateEnergyChart(result.energy_points)
                return
            }
        } catch (_: Exception) {
            // Fall through to raw text display
        }

        binding.simulationResultText.text = rawText
        binding.energyChart.visibility = View.GONE
    }

    private fun updateEnergyChart(points: List<EnergyPoint>?) {
        if (points.isNullOrEmpty()) {
            binding.energyChart.visibility = View.GONE
            return
        }

        val entries = points.sortedBy { it.coord }.map { Entry(it.coord, it.energy) }
        val dataSet = LineDataSet(entries, "Profil Energetic Reacție (kJ/mol)").apply {
            color = Color.CYAN
            setCircleColor(Color.WHITE)
            lineWidth = 2f
            circleRadius = 4f
            setDrawCircleHole(false)
            valueTextColor = Color.WHITE
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawFilled(true)
            fillColor = Color.CYAN
            fillAlpha = 50
        }

        binding.energyChart.apply {
            data = LineData(dataSet)
            description = Description().apply {
                text = ""
                isEnabled = false
            }
            xAxis.textColor = Color.WHITE
            axisLeft.textColor = Color.WHITE
            axisRight.isEnabled = false
            legend.textColor = Color.WHITE
            visibility = View.VISIBLE
            invalidate()
        }
    }

    private fun setupVirtualLab() {
        lifecycleScope.launch {
            binding.labProgressBar.visibility = View.VISIBLE
            val scanHistory = mainRepository.getAllScansSortedByDateDesc()
            val userChemicals = scanHistory.map { it.chemicalName }.filter { it.isNotBlank() }.distinct()
            binding.labProgressBar.visibility = View.GONE

            val adapter = ArrayAdapter(this@VirtualLabActivity, android.R.layout.simple_dropdown_item_1line, userChemicals)
            binding.reactant1Input.setAdapter(adapter)
            binding.reactant2Input.setAdapter(adapter)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Do NOT call ttsService.shutdown() on the app-wide @Singleton TextToSpeechService!
        ttsService.stop()
    }
}
