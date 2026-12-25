package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.GenomicDataAsimilator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DNASequence(
    val id: String,
    val geneFunction: String,
    val nucleotideData: String,
    val gcContentPercent: Float = 0f,
    val pamSitePositions: List<Int> = emptyList(),
    val meltingTempC: Float = 0f,
    val stabilityLevel: Float = 1.0f,
    val isModified: Boolean = false,
    val source: String = "NCBI GenBank"
)

data class GenomicArchitectUiState(
    val dnaSequences: List<DNASequence> = emptyList(),
    val selectedGeneIndex: Int = -1,
    val statusMessage: String = "Caută o genă sau un organism în baza live NIH NCBI GenBank.",
    val analysisResult: String? = null,
    val isAnalyzing: Boolean = false,
    val isCrisprActive: Boolean = false,
    val currentOrganism: String = "",
    val quickQueries: List<String> = listOf(
        "Homo sapiens TP53",
        "Homo sapiens BRCA1",
        "Escherichia coli lacZ",
        "Homo sapiens INS"
    )
)

/**
 * REAL BIOINFORMATICS & CRISPR-CAS9 ARCHITECT VIEWMODEL.
 * Fetches live FASTA DNA sequences from NIH NCBI GenBank E-utilities via GenomicDataAsimilator,
 * computes exact GC%, SpCas9 PAM sites (5'-NGG-3'), Wallace/nearest-neighbor Tm, and generates
 * CRISPR sgRNA design proposals via GeminiService.
 */
@HiltViewModel
class GenomicArchitectViewModel @Inject constructor(
    private val geminiService: GeminiService,
    private val genomicAsimilator: GenomicDataAsimilator,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(GenomicArchitectUiState())
    val uiState: StateFlow<GenomicArchitectUiState> = _uiState.asStateFlow()

    fun selectGene(index: Int) {
        if (index in _uiState.value.dnaSequences.indices) {
            _uiState.update { it.copy(selectedGeneIndex = index) }
        }
    }

    fun searchAndAsimilate(organismName: String) {
        val query = organismName.trim()
        if (query.isBlank()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzing = true,
                    statusMessage = "Interogare live NIH NCBI GenBank pentru \"$query\"...",
                    analysisResult = null
                )
            }
            val record = genomicAsimilator.fetchRealSequence(query)
            if (record != null) {
                val cleanSeq = record.sequence.uppercase().filter { it in "ATGCN" }
                val gc = computeGcPercent(cleanSeq)
                val pamSites = findSpCas9PamSites(cleanSeq)
                val tm = computeMeltingTempC(cleanSeq.take(20))
                val newSeq = DNASequence(
                    id = "NCBI:${record.id}",
                    geneFunction = record.definition,
                    nucleotideData = cleanSeq,
                    gcContentPercent = gc,
                    pamSitePositions = pamSites,
                    meltingTempC = tm,
                    stabilityLevel = (gc / 100f).coerceIn(0.25f, 1.0f),
                    source = record.source
                )
                val updatedList = listOf(newSeq) + _uiState.value.dnaSequences.filterNot { it.id == newSeq.id }.take(5)
                _uiState.update {
                    it.copy(
                        dnaSequences = updatedList,
                        selectedGeneIndex = 0,
                        isAnalyzing = false,
                        currentOrganism = query,
                        statusMessage = "Încărcat ${cleanSeq.length} bp | GC=${"%.1f".format(gc)}% | Situri PAM (NGG): ${pamSites.size}"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        statusMessage = "Nicio înregistrare NCBI GenBank găsită pentru \"$query\" (verifică conexiunea sau termenul)."
                    )
                }
            }
        }
    }

    fun performArchitectAnalysis() {
        val index = _uiState.value.selectedGeneIndex.takeIf { it in _uiState.value.dnaSequences.indices } ?: 0
        val seq = _uiState.value.dnaSequences.getOrNull(index) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, statusMessage = "Analiză bioinformatică AI pe secvența reală...") }
            val prompt = """
                Ești specialist în bioinformatică și genetică moleculară.
                Analizează această secvență ADN reală descărcată din NIH NCBI GenBank:
                - ID: ${seq.id}
                - Definiție: ${seq.geneFunction}
                - Lungime fragment: ${seq.nucleotideData.length} bp
                - Conținut GC: ${"%.2f".format(seq.gcContentPercent)}%
                - Situri PAM SpCas9 (5'-NGG-3') detectate: ${seq.pamSitePositions.size}
                - Fragment 5'→3': ${seq.nucleotideData.take(240)}
                
                Descrie concis în română rolul biologic al genei, stabilitatea termică dată de conținutul GC și eventualele cadre de citire (ORF) observabile.
            """.trimIndent()
            try {
                val result = geminiService.generateContent(prompt, "BIOINFORMATICS ANALYST")
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        analysisResult = result,
                        statusMessage = "Analiză NCBI finalizată (${seq.id})."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        statusMessage = "Eroare analiză AI: ${e.message ?: "verifică conexiunea"}."
                    )
                }
            }
        }
    }

    fun applyCrispr() {
        val index = _uiState.value.selectedGeneIndex
        if (index !in _uiState.value.dnaSequences.indices) return
        val seq = _uiState.value.dnaSequences[index]
        val firstPam = seq.pamSitePositions.firstOrNull()
        val spacer = if (firstPam != null && firstPam >= 20) {
            seq.nucleotideData.substring(firstPam - 20, firstPam)
        } else {
            seq.nucleotideData.take(20)
        }
        val pamTriplet = if (firstPam != null && firstPam + 3 <= seq.nucleotideData.length) {
            seq.nucleotideData.substring(firstPam, firstPam + 3)
        } else "NGG"

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCrisprActive = true,
                    statusMessage = "Proiectare sgRNA SpCas9 pentru ținta $spacer-$pamTriplet..."
                )
            }
            val prompt = """
                Proiectează un ghid sgRNA CRISPR-SpCas9 realist pentru secvența NCBI reală ${seq.id} (${seq.geneFunction}):
                - Spacer 20-nt detectat (5'→3'): $spacer
                - Motiv PAM detectat: $pamTriplet (poziția ${firstPam ?: 0} bp)
                - Conținut GC al spacer-ului: ${"%.1f".format(computeGcPercent(spacer))}%
                - Tm estimat primer/spacer: ${"%.1f".format(computeMeltingTempC(spacer))} °C
                
                Evaluează eficiența on-target (interval optim GC 40–60%), riscul de efecte off-target și mecanismul de reparare (NHEJ vs HDR). Răspunde concis în română.
            """.trimIndent()
            try {
                val edit = geminiService.generateContent(prompt, "CRISPR-CAS9 DESIGNER")
                val hash = notary.notarizeDiscovery("CRISPR_SGRNA_${seq.id}", "$spacer-$pamTriplet")
                val updated = _uiState.value.dnaSequences.toMutableList()
                updated[index] = seq.copy(isModified = true)
                _uiState.update {
                    it.copy(
                        dnaSequences = updated,
                        isCrisprActive = false,
                        analysisResult = "sgRNA 5'-$spacer-3' | PAM: $pamTriplet | SHA-256: ${hash.take(10)}\n\n$edit",
                        statusMessage = "Design sgRNA finalizat și notarizat local."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isCrisprActive = false,
                        statusMessage = "Eroare proiectare CRISPR: ${e.message ?: "verifică rețeaua"}."
                    )
                }
            }
        }
    }

    private fun computeGcPercent(seq: String): Float {
        if (seq.isEmpty()) return 0f
        val valid = seq.count { it in "ATGC" }
        if (valid == 0) return 0f
        val gc = seq.count { it == 'G' || it == 'C' }
        return (gc * 100f) / valid
    }

    private fun findSpCas9PamSites(seq: String): List<Int> {
        val positions = mutableListOf<Int>()
        for (i in 20..seq.length - 3) {
            if (seq[i + 1] == 'G' && seq[i + 2] == 'G') {
                positions.add(i)
            }
        }
        return positions
    }

    // Standard Marmur-Doty / Wallace rule for short oligonucleotides
    private fun computeMeltingTempC(oligo: String): Float {
        if (oligo.isEmpty()) return 0f
        val a = oligo.count { it == 'A' }
        val t = oligo.count { it == 'T' }
        val g = oligo.count { it == 'G' }
        val c = oligo.count { it == 'C' }
        return (2 * (a + t) + 4 * (g + c)).toFloat()
    }
}
