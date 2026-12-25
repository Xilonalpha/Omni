package com.chemscanner.omniscient.ui.viewmodels

import android.app.Application
import android.os.Environment
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.LanguageManager
import com.chemscanner.omniscient.marrow.utils.SettingsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.inject.Inject

/**
 * SETTINGS VIEW MODEL v17.0 (SCOPED STORAGE COMPLIANT + WAL-SAFE BACKUP).
 * Uses app-scoped Documents directory (getExternalFilesDir) so backup/restore works cleanly
 * on Android 11-15 with zero broad storage permissions, copying DB + WAL + SHM files together.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val application: Application,
    private val globalKnowledge: GlobalKnowledgeRepository,
    val languageManager: LanguageManager,
    val settingsManager: SettingsManager
) : AndroidViewModel(application) {

    val availableLanguages = mapOf(
        "English" to "en", "Română" to "ro", "Italiano" to "it",
        "العربية" to "ar", "中文" to "zh", "Português" to "pt", "Español" to "es"
    )

    fun onLanguageSelected(languageCode: String) {
        if (languageManager.getLanguage() != languageCode) {
            languageManager.setLanguage(languageCode)
        }
    }

    fun saveCustomKey(provider: String, key: String, index: Int) {
        val keyName = if (provider == "GEMINI") "GEMINI_$index" else provider
        globalKnowledge.updateCustomKey(keyName, key)
        Toast.makeText(application, "Cheia $keyName a fost salvată.", Toast.LENGTH_SHORT).show()
    }

    fun onSaveScansToggled(shouldSave: Boolean) {
        settingsManager.setSaveScansAutomatically(shouldSave)
    }

    fun shouldSaveScans(): Boolean {
        return settingsManager.shouldSaveScansAutomatically()
    }

    fun getCurrentLanguageName(): String {
        val currentCode = languageManager.getLanguage()
        return availableLanguages.entries.find { it.value == currentCode }?.key ?: "Română"
    }

    fun getAppVersionName(): String {
        return try {
            val info = application.packageManager.getPackageInfo(application.packageName, 0)
            info.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    private fun getBackupDir(): File {
        val base = application.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: application.filesDir
        val dir = File(base, "OmniSovereign_Backups")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun exportDatabase() {
        try {
            val dbFile = application.getDatabasePath("omniscient_database")
            if (!dbFile.exists()) {
                Toast.makeText(application, "Baza de date nu a fost creată încă.", Toast.LENGTH_SHORT).show()
                return
            }
            val backupDir = getBackupDir()
            val suffixes = listOf("", "-wal", "-shm")
            var copied = 0
            for (suffix in suffixes) {
                val src = File("${dbFile.absolutePath}$suffix")
                val dst = File(backupDir, "akasha_backup.db$suffix")
                if (src.exists()) {
                    FileInputStream(src).use { input ->
                        FileOutputStream(dst).use { output -> input.copyTo(output) }
                    }
                    copied++
                }
            }
            Toast.makeText(
                application,
                "Backup salvat ($copied fișiere) în ${backupDir.name}/akasha_backup.db",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(application, "Eroare export: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun importDatabase() {
        try {
            val backupDir = getBackupDir()
            val backupMain = File(backupDir, "akasha_backup.db")
            if (!backupMain.exists()) {
                Toast.makeText(application, "Nu s-a găsit niciun backup local salvat.", Toast.LENGTH_SHORT).show()
                return
            }
            val dbFile = application.getDatabasePath("omniscient_database")
            val suffixes = listOf("", "-wal", "-shm")
            for (suffix in suffixes) {
                val src = File(backupDir, "akasha_backup.db$suffix")
                val dst = File("${dbFile.absolutePath}$suffix")
                if (src.exists()) {
                    FileInputStream(src).use { input ->
                        FileOutputStream(dst).use { output -> input.copyTo(output) }
                    }
                } else if (suffix.isNotEmpty() && dst.exists()) {
                    dst.delete()
                }
            }
            Toast.makeText(application, "Restaurare reușită. Repornește aplicația pentru reîncărcare.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(application, "Eroare import: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
