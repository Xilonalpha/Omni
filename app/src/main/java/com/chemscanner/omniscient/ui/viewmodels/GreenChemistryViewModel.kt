package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.data.models.GeneratedMolecule
import com.chemscanner.omniscient.marrow.repository.AnalysisResult
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import com.google.gson.JsonParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject

data class PubChemRecord(
    val cid: Long,
    val formula: String,
    val molecularWeight: String,
    val iupacName: String,
    val smiles: String,
    val xLogP: String?,
    val tpsa: String?
)

/**
 * GREEN CHEMISTRY AUDITOR v26.0 (LIVE PUBCHEM PUG-REST + GROUNDED ECO-AUDIT).
 * - Fetches verified chemical properties directly from NIH/NCBI PubChem PUG-REST (free, keyless).
 * - Parses structured sustainability score & biodegradable alternatives (no hardcoded 5.0 or empty alternatives).
 */
@HiltViewModel
class GreenChemistryViewModel @Inject constructor(
    private val geminiService: GeminiService,
    private val notary: BlockchainNotaryService,
    private val ttsService: TextToSpeechService
) : ViewModel() {

    private val _analysisResult = MutableStateFlow<AnalysisResult?>(null)
    val analysisResult: StateFlow<AnalysisResult?> = _analysisResult.asStateFlow()

    private val _pubChemRecord = MutableStateFlow<PubChemRecord?>(null)
    val pubChemRecord: StateFlow<PubChemRecord?> = _pubChemRecord.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    fun analyzeChemical(rawName: String) {
        val chemicalName = rawName.trim()
        if (chemicalName.isBlank() || _isLoading.value) return

        viewModelScope.launch {
            _isLoading.value = true
            _analysisResult.value = null
            _pubChemRecord.value = null

            try {
                val pubChem = fetchPubChemProperties(chemicalName)
                _pubChemRecord.value = pubChem

                val pubChemContext = if (pubChem != null) {
                    """
                    Date oficiale NIH PubChem (CID ${pubChem.cid}):
                    - Formulă moleculară: ${pubChem.formula}
                    - Masă molară: ${pubChem.molecularWeight} g/mol
                    - Denumire IUPAC: ${pubChem.iupacName}
                    - SMILES: ${pubChem.smiles}
                    - XLogP: ${pubChem.xLogP ?: "N/A"} | TPSA: ${pubChem.tpsa ?: "N/A"} Å²
                    """.trimIndent()
                } else {
                    "Compusul nu a fost găsit direct în PubChem după numele exact (posibil denumire în română sau amestec)."
                }

                val prompt = """
                    Efectuează un audit real de Chimie Verde pentru substanța: "$chemicalName"
                    $pubChemContext

                    Respectă STRICT structura următoare în limba română:
                    SCORE: <număr între 1 și 10>
                    ALT: <Nume alternativă ecologică 1> | <Justificare scurtă și reală>
                    ALT: <Nume alternativă ecologică 2> | <Justificare scurtă și reală>
                    RAPORT:
                    <3-5 propoziții clare despre toxicitate, biodegradabilitate, bioacumulare și măsuri de siguranță reale>
                """.trimIndent()

                val aiReport = geminiService.generateContent(prompt, "ANA - GREEN CHEMISTRY")
                if (aiReport.isBlank() || aiReport.startsWith("Eroare", ignoreCase = true)) {
                    _analysisResult.value = AnalysisResult(
                        chemicalName = chemicalName,
                        sustainabilityScore = 0.0,
                        greenAlternatives = emptyList(),
                        error = if (pubChem != null) {
                            "Serviciul AI nu a răspuns, dar datele reale PubChem (CID ${pubChem.cid}) au fost încărcate mai sus."
                        } else {
                            aiReport.ifBlank { "Auditul nu a putut fi realizat. Verificați conexiunea la internet." }
                        }
                    )
                    _isLoading.value = false
                    return@launch
                }

                val parsedScore = parseScore(aiReport)
                val parsedAlts = parseAlternatives(aiReport, parsedScore)
                val cleanNarrative = aiReport.substringAfter("RAPORT:", aiReport).trim()

                _analysisResult.value = AnalysisResult(
                    chemicalName = chemicalName,
                    sustainabilityScore = parsedScore,
                    greenAlternatives = parsedAlts,
                    error = cleanNarrative
                )

                notary.notarizeDiscovery(
                    "GREEN_CHEM_AUDIT",
                    "Substance=$chemicalName | PubChemCID=${pubChem?.cid ?: "N/A"} | Score=$parsedScore"
                )
                ttsService.speak("Auditul de chimie verde pentru $chemicalName a fost finalizat.")
            } catch (e: Exception) {
                Timber.e(e, "Green chemistry audit failed")
                _analysisResult.value = AnalysisResult(
                    chemicalName = chemicalName,
                    sustainabilityScore = 0.0,
                    greenAlternatives = emptyList(),
                    error = "Eroare la audit: ${e.message ?: "necunoscută"}"
                )
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun fetchPubChemProperties(name: String): PubChemRecord? = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
            val url = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/name/$encoded/property/MolecularFormula,MolecularWeight,CanonicalSMILES,ConnectivitySMILES,IUPACName,XLogP,TPSA/JSON"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val root = JsonParser.parseString(body).asJsonObject
                val props = root
                    .getAsJsonObject("PropertyTable")
                    ?.getAsJsonArray("Properties")
                    ?.firstOrNull()
                    ?.asJsonObject
                    ?: return@withContext null

                PubChemRecord(
                    cid = props.get("CID")?.asLong ?: 0L,
                    formula = props.get("MolecularFormula")?.asString ?: "-",
                    molecularWeight = props.get("MolecularWeight")?.asString ?: "-",
                    iupacName = props.get("IUPACName")?.asString ?: name,
                    smiles = props.get("CanonicalSMILES")?.asString
                        ?: props.get("ConnectivitySMILES")?.asString
                        ?: "-",
                    xLogP = props.get("XLogP")?.asString,
                    tpsa = props.get("TPSA")?.asString
                )
            }
        } catch (e: Exception) {
            Timber.w("PubChem lookup skipped for '$name': ${e.message}")
            null
        }
    }

    private fun parseScore(text: String): Double {
        val regex = Regex("""(?i)(?:SCORE|SCOR)\s*[:=]\s*(\d+(?:[.,]\d+)?)""")
        val matched = regex.find(text)?.groupValues?.getOrNull(1)?.replace(',', '.')?.toDoubleOrNull()
        return matched?.coerceIn(0.0, 10.0) ?: 0.0
    }

    private fun parseAlternatives(text: String, baseScore: Double): List<GeneratedMolecule> {
        return text.lines()
            .map { it.trim() }
            .filter { it.startsWith("ALT:", ignoreCase = true) && it.contains("|") }
            .take(3)
            .mapNotNull { line ->
                val payload = line.substringAfter(":").trim()
                val parts = payload.split("|", limit = 2)
                val altName = parts.getOrNull(0)?.trim()?.replace("**", "").orEmpty()
                val justification = parts.getOrNull(1)?.trim().orEmpty()
                if (altName.isBlank()) return@mapNotNull null
                GeneratedMolecule(
                    smiles = altName,
                    sustainabilityScore = (baseScore + 2.0).coerceIn(1.0, 10.0),
                    justification = justification.ifBlank { "Alternativă mai sustenabilă recomandată în audit." }
                )
            }
    }
}
