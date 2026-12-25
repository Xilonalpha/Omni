package com.chemscanner.omniscient

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.chemscanner.omniscient.marrow.services.ModelProvider
import com.chemscanner.omniscient.marrow.services.OmniscientOrchestrator
import com.chemscanner.omniscient.marrow.services.DreamingService
import com.google.android.filament.Filament
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import java.io.File
import javax.inject.Inject

/**
 * MAIN SOVEREIGN APPLICATION.
 * AUTHORITY: ARCHITECT XILON.
 * v1.1: Forced Orchestrator instantiation to ensure Mesh is always ONLINE.
 */
@HiltAndroidApp
class OmniscientApplication : Application() {

    @Inject lateinit var orchestrator: OmniscientOrchestrator
    @Inject lateinit var dreamingService: DreamingService

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        ensureMlKitStorageReady(base)
    }

    override fun onCreate() {
        ensureMlKitStorageReady(this)
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        // Log uncaught exceptions and delegate cleanly to the system default handler (prevents ANR freezes)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Timber.e(throwable, "Uncaught exception on thread: ${thread.name}")
            previousHandler?.uncaughtException(thread, throwable)
        }

        createNotificationChannels()

        // FORȚARE PORNIRE NUCLEU: Referențiem orchestratorul pentru a-l trezi în siguranță
        try {
            Timber.d("Initializing Marrow Core v4.8: ${orchestrator.hashCode()}")
        } catch (e: Exception) {
            Timber.e(e, "Error initializing orchestrator")
        }

        try {
            ModelProvider.initializeRegistry()
        } catch (e: Exception) {
            Timber.e(e, "Error initializing ModelProvider registry")
        }

        try {
            Filament.init()
            com.google.android.filament.gltfio.Gltfio.init()
        } catch (t: Throwable) {
            Timber.w(t, "Filament native initialization failed or not supported on this device/ABI")
        }

        // Activate Subconscious simulation safely
        try {
            dreamingService.startDreamCycle()
        } catch (e: Exception) {
            Timber.e(e, "Error starting dream cycle")
        }
        
        Timber.d("Marrow Application: Sovereign Registry and Core Services Online.")
    }

    private fun ensureMlKitStorageReady(ctx: Context) {
        try {
            val mlKitDir = File(ctx.filesDir, "com.google.mlkit.acceleration")
            if (!mlKitDir.exists()) {
                mlKitDir.mkdirs()
            }
            val legacyDotted = File(mlKitDir, "com.google.perception.acceleration_analytics_storage_v2.")
            if (legacyDotted.exists()) {
                legacyDotted.delete()
            }
            val analyticsFile = File(mlKitDir, "com.google.perception.acceleration_analytics_storage_v2")
            if (!analyticsFile.exists()) {
                analyticsFile.createNewFile()
            }
        } catch (_: Exception) {
            // Non-fatal: ML Kit will recreate storage lazily when permitted
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "MARROW_CORE",
                "Marrow Core Services",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Essential background processes for OmniSovereign Lab"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }
}
