package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * THE GENOMIC DATA ASIMILATOR v2.0.
 * Integration: NIH NCBI Entrez E-utilities / GenBank (keyless public API).
 * Properly URL-encodes organism/gene queries and limits retmax=1 for fast mobile responses.
 */
@Singleton
class GenomicDataAsimilator @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val bioBridge: BioBridgeService
) {
    private val ncbiBaseUrl = "https://eutils.ncbi.nlm.nih.gov/entrez/eutils"

    data class GeneticRecord(
        val id: String,
        val definition: String,
        val sequence: String,
        val source: String = "NCBI GenBank"
    )

    suspend fun fetchRealSequence(organismName: String): GeneticRecord? = withContext(Dispatchers.IO) {
        val cleanQuery = organismName.trim()
        if (cleanQuery.isBlank() || cleanQuery.equals("unknown", ignoreCase = true) || cleanQuery.equals("necunoscut", ignoreCase = true)) {
            return@withContext null
        }

        return@withContext try {
            val encodedTerm = URLEncoder.encode(cleanQuery, "UTF-8")
            val searchUrl = "$ncbiBaseUrl/esearch.fcgi?db=nucleotide&term=$encodedTerm&retmax=1&retmode=json"
            val searchRequest = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            val id = okHttpClient.newCall(searchRequest).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val json = JSONObject(body)
                json.optJSONObject("esearchresult")
                    ?.optJSONArray("idlist")
                    ?.optString(0)
            }

            if (id.isNullOrBlank()) {
                Timber.w("GENOMIC_LINK: No NCBI GenBank record found for '$cleanQuery'")
                return@withContext null
            }

            val fetchUrl = "$ncbiBaseUrl/efetch.fcgi?db=nucleotide&id=$id&rettype=fasta&retmode=text"
            val fetchRequest = Request.Builder()
                .url(fetchUrl)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            okHttpClient.newCall(fetchRequest).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val fastaData = response.body?.string().orEmpty()
                val lines = fastaData.lines().filter { it.isNotBlank() }
                val definition = lines.firstOrNull()?.removePrefix(">")?.trim() ?: cleanQuery
                val sequence = lines.drop(1).joinToString("")
                if (sequence.isBlank()) return@withContext null

                globalKnowledge.logEvent("GENOMIC_LINK", "Secvență NCBI GenBank #$id încărcată pentru $cleanQuery.", 3)
                runCatching { bioBridge.initiateDnaArchiving(sequence.take(500)) }

                GeneticRecord(
                    id = id,
                    definition = definition,
                    sequence = sequence.take(1000)
                )
            }
        } catch (e: Exception) {
            Timber.e(e, "GENOMIC_LINK: Failed to access NCBI GenBank for '$cleanQuery'")
            null
        }
    }
}
