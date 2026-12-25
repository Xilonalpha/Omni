package com.chemscanner.omniscient.marrow.services

import android.content.Context
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.ModelDownloadStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MODEL DOWNLOADER SERVICE v2.0.
 * Replaced broken placeholder example.com auto-download with LocalGgufEngineService catalog sync.
 */
@Singleton
class ModelDownloaderService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val localGgufEngine: LocalGgufEngineService
) {
    fun checkAndDownloadModels() {
        localGgufEngine.refreshLocalInventory()
        val state = localGgufEngine.state.value
        val activeSpec = localGgufEngine.getActiveModelSpec()
        if (state.isTakeoverEnabled && activeSpec != null) {
            globalKnowledge.updateDownload(ModelDownloadStatus(activeSpec.name, 100f, false))
        } else {
            globalKnowledge.updateDownload(ModelDownloadStatus("Free Cloud AI", 0f, false))
        }
    }
}
