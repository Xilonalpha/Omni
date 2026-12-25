package com.chemscanner.omniscient.marrow.data.models

import android.os.Parcelable
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.parcelize.Parcelize

/**
 * SOVEREIGN MODELS HUB v4.3.
 * INTEGRITY GUARD: Removed unused imports (Offset, Anchor, RawValue).
 */

@Parcelize
@Entity(tableName = "scan_history")
data class ScanHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chemicalName: String = "",
    val chemicalFormula: String = "",
    val smilesNotation: String? = null,
    val chemicalCid: String? = null,
    val confidenceScore: Float = 1.0f,
    val imagePath: String? = null,
    val scanDate: Long = System.currentTimeMillis(),
    val resultDescription: String? = null,
    val sustainabilityScore: Double? = null,
    val scanType: String = "CHEMICAL",
    val isFavorite: Boolean = false,
    val blockchainHash: String? = null 
) : Parcelable

@Entity(tableName = "blockchain_ledger")
data class BlockchainEntry(
    @PrimaryKey val blockHash: String,
    val previousHash: String,
    val module: String,
    val dataPayload: String,
    val timestamp: Long,
    val merkleRoot: String
)

@Entity(tableName = "toxicity_data")
data class ToxicityData(
    @PrimaryKey val casNumber: String,
    val chemicalName: String,
    val toxicityScore: Double,
    val safetyLevel: String,
    val precautions: String
)

@Entity(tableName = "chemicals")
data class ChemicalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val formula: String? = null,
    val smiles: String? = null,
    val molecularWeight: Double = 0.0,
    val description: String? = null,
    val cid: String? = null,
    val spectralHex: String? = null
)

@Entity(tableName = "cached_reactions")
data class CachedReaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reactant1: String,
    val reactant2: String,
    val result: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val content: String,
    val role: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "discovered_planets")
data class DiscoveredPlanetEntity(
    @PrimaryKey val name: String,
    val type: String,
    val gravity: Float,
    val temperature: Float,
    val radius: Float = 1.0f,
    val distanceLy: Float = 0f,
    val hostStar: String = "Unknown",
    val ra: Double = 0.0,
    val dec: Double = 0.0,
    val telescopeSource: String = "Sovereign Network",
    val blockchainHash: String? = null,
    val resources: List<String> = emptyList(),
    val oxygenLevel: Float = 0f,
    val methaneLevel: Float = 0f,
    val bioIndex: Float = 0f,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "chemical_properties")
data class ChemicalProperty(
    @PrimaryKey val propertyName: String,
    val propertyValue: String
)

@Entity(tableName = "genomic_organisms")
data class GenomicOrganismEntity(
    @PrimaryKey val id: String,
    val name: String,
    val geneticSequence: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "material_blueprints")
data class MaterialBlueprintEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val materialName: String,
    val atomicComposition: String,
    val stabilityIndex: Float,
    val maxGForceResisted: Float,
    val notarizationHash: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class GeneratedMolecule(
    val smiles: String,
    val sustainabilityScore: Double,
    val justification: String
)

enum class ExperimentType { HANDS_ON, AR_DEMO }

@Parcelize
data class Experiment(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val category: String,
    val materials: List<String>,
    val steps: List<String>,
    val type: ExperimentType = ExperimentType.HANDS_ON,
    val videoUrl: String? = null
) : Parcelable

@Parcelize
data class PeriodicElement(
    val atomicNumber: Int,
    val symbol: String,
    val name: String,
    val atomicMass: Double,
    val category: String,
    val group: Int,
    val period: Int,
    val electronConfiguration: String?,
    val electronegativity: Double?,
    val discoveryYear: String?,
    val discoveredBy: String?,
    val summary: String?,
    val density: Double?,
    val melt: Double?,
    val boil: Double?,
    val isotopes: List<String> = emptyList()
) : Parcelable

@Parcelize
data class QuizQuestion(
    val id: String,
    val question: String,
    val options: List<String>,
    val correctAnswerIndex: Int,
    val explanation: String
) : Parcelable


