package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.PharmaGenome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PHARMA GENOME SERVICE v4.0 (VALID OPEN TARGETS PLATFORM v4 GRAPHQL).
 * Fixes broken `... on Drug` inline fragment on `hits` (must be inside `object { ... on Drug }`),
 * uses safe GraphQL variables, removes fake "XNL_CALIBRATED" dosage & placeholder mechanism strings,
 * and exposes real loading/error states.
 */
@Singleton
class PharmaGenomeService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val genomicAsimilator: GenomicDataAsimilator
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private val openTargetsUrl = "https://api.platform.opentargets.org/api/v4/graphql"

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    suspend fun analyzeDrug(rawName: String) {
        val drugName = rawName.trim()
        if (drugName.isBlank()) return

        _isLoading.value = true
        _errorMessage.value = null
        globalKnowledge.logEvent("PHARMA_GENOME", "Căutare Open Targets v4 pentru: $drugName", 3)

        try {
            val result = fetchDrugData(drugName)
            if (result != null) {
                globalKnowledge.updatePharmaGenome(result)
                globalKnowledge.logEvent(
                    "PHARMA_GENOME",
                    "Open Targets OK: ${result.drugName} (${result.targetGenes.size} gene țintă).",
                    4
                )
                withContext(Dispatchers.Main) {
                    ttsService.speak("Date Open Targets încărcate pentru ${result.drugName}.")
                }
                result.targetGenes.firstOrNull()?.let { gene ->
                    runCatching { genomicAsimilator.fetchRealSequence(gene) }
                }
            } else {
                _errorMessage.value = "Medicamentul \"$drugName\" nu a fost găsit în Open Targets Platform (încercați denumirea internațională în engleză, ex: Aspirin, Ibuprofen, Metformin) sau conexiunea lipsește."
            }
        } catch (e: Exception) {
            Timber.e(e, "PharmaGenome Open Targets error")
            _errorMessage.value = "Eroare Open Targets: ${e.message ?: "Verificați conexiunea la internet."}"
        } finally {
            _isLoading.value = false
        }
    }

    private suspend fun fetchDrugData(name: String): PharmaGenome? = withContext(Dispatchers.IO) {
        val query = """
            query SearchDrug(${'$'}q: String!) {
              search(queryString: ${'$'}q, entityNames: ["drug"], page: { index: 0, size: 1 }) {
                hits {
                  id
                  name
                  object {
                    ... on Drug {
                      name
                      drugType
                      isApproved
                      maximumClinicalTrialPhase
                      mechanismsOfAction {
                        rows {
                          mechanismOfAction
                          targets {
                            approvedSymbol
                          }
                        }
                      }
                      adverseEvents {
                        count
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val variables = JSONObject().put("q", name)
        val payload = JSONObject()
            .put("query", query)
            .put("variables", variables)
            .toString()

        val request = Request.Builder()
            .url(openTargetsUrl)
            .header("User-Agent", "OmniSovereignLab/2.1")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Timber.w("Open Targets HTTP ${response.code}")
                return@withContext null
            }
            val bodyStr = response.body?.string() ?: return@withContext null
            val json = JSONObject(bodyStr)
            val hit = json.optJSONObject("data")
                ?.optJSONObject("search")
                ?.optJSONArray("hits")
                ?.optJSONObject(0)
                ?: return@withContext null

            val chemblId = hit.optString("id", "")
            val drugObj = hit.optJSONObject("object") ?: return@withContext null
            val officialName = drugObj.optString("name", hit.optString("name", name))
            val drugType = drugObj.optString("drugType", "Unknown")
            val isApproved = drugObj.optBoolean("isApproved", false)
            val maxPhase = drugObj.optDouble("maximumClinicalTrialPhase", 0.0)
            val adverseCount = drugObj.optJSONObject("adverseEvents")?.optInt("count", 0) ?: 0

            val targets = mutableListOf<String>()
            val mechanisms = mutableListOf<String>()
            val moaRows = drugObj.optJSONObject("mechanismsOfAction")?.optJSONArray("rows")
            if (moaRows != null) {
                for (i in 0 until moaRows.length()) {
                    val row = moaRows.optJSONObject(i) ?: continue
                    val moaText = row.optString("mechanismOfAction", "").trim()
                    if (moaText.isNotBlank()) mechanisms.add(moaText)
                    val tArray = row.optJSONArray("targets") ?: continue
                    for (j in 0 until tArray.length()) {
                        val sym = tArray.optJSONObject(j)?.optString("approvedSymbol", "").orEmpty()
                        if (sym.isNotBlank()) targets.add(sym)
                    }
                }
            }

            val clinicalStatus = buildString {
                if (chemblId.isNotBlank()) append("$chemblId • ")
                append(drugType)
                append(" • ")
                append(if (isApproved) "Aprobat clinic" else "Fază max. ${maxPhase.toInt()}")
                append(" • FAERS: $adverseCount rapoarte")
            }

            // Normalized pharmacovigilance signal index (0..1) from real FDA FAERS count
            val faersIndex = (adverseCount / 1000f).coerceIn(0f, 1f)

            PharmaGenome(
                drugName = officialName,
                targetGenes = targets.distinct().take(12),
                toxicityRisk = faersIndex,
                precisionDosage = clinicalStatus,
                interactions = mechanisms.distinct().ifEmpty { listOf("Fără mecanism de acțiune indexat în Open Targets") },
                timestamp = System.currentTimeMillis()
            )
        }
    }
}
