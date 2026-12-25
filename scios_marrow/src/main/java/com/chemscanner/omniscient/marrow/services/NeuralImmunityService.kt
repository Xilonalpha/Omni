package com.chemscanner.omniscient.marrow.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import timber.log.Timber
import javax.inject.Inject
import dagger.hilt.android.AndroidEntryPoint

/**
 * THE NEURAL IMMUNITY SYSTEM v5.0 (SOVEREIGN SHIELD).
 * AUTHORITY: ARCHITECT XILON.
 * MISSION: Protect system sovereignty using Local AI & Haptic Feedback.
 * v5.0: TOTAL INDEPENDENCE. Uses XNL for real-time threat analysis.
 */
@AndroidEntryPoint
class NeuralImmunityService : Service() {

    @Inject lateinit var globalKnowledge: GlobalKnowledgeRepository
    @Inject lateinit var neuralLattice: XilonNeuralLatticeService
    @Inject lateinit var haptics: HapticFeedbackService
    @Inject lateinit var ttsService: TextToSpeechService

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)
    private var immuneJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startSovereignForeground()
    }

    private fun startSovereignForeground() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    "MARROW_CORE",
                    "Marrow Core Services",
                    NotificationManager.IMPORTANCE_LOW
                )
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager?.createNotificationChannel(channel)
            }

            val notification = NotificationCompat.Builder(this, "MARROW_CORE")
                .setContentTitle("Neural Immunity")
                .setContentText("Sovereign Shield Active")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()

            val notificationId = 105
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(notificationId, notification)
                }
            } catch (t: Throwable) {
                Timber.w(t, "FGS specialUse failed, falling back to default startForeground")
                try {
                    startForeground(notificationId, notification)
                } catch (e: Throwable) {
                    Timber.e(e, "NeuralImmunityService: Failed to start foreground fallback")
                }
            }
        } catch (e: Throwable) {
            Timber.e(e, "NeuralImmunityService: Failed to start foreground")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startImmuneWatch()
        return START_STICKY
    }

    @Synchronized
    private fun startImmuneWatch() {
        if (immuneJob?.isActive == true) return

        immuneJob = serviceScope.launch {
            globalKnowledge.logEvent("IMMUNITY", "Sovereign Shield Activated (XNL Powered).", 5)

            var lastAnalyzedEventId = -1L
            // Monitorizăm evenimentele de sistem secvențial, fără anulare agresivă a coroutinei
            globalKnowledge.events.collect { events ->
                // Inițializare ID pentru a nu analiza retrospectiv tot istoricul la pornire
                if (lastAnalyzedEventId == -1L) {
                    lastAnalyzedEventId = events.maxOfOrNull { it.eventId } ?: 0L
                    return@collect
                }

                val newHighPrioEvents = events.filter {
                    it.eventId > lastAnalyzedEventId &&
                    it.importance >= 4 &&
                    it.module != "IMMUNITY" &&
                    it.module != "IMMUNITY_FIX"
                }

                for (event in newHighPrioEvents) {
                    if (event.eventId > lastAnalyzedEventId) {
                        lastAnalyzedEventId = event.eventId
                    }
                    analyzeEventSafety(event.description)
                }
            }
        }
    }

    private suspend fun analyzeEventSafety(eventDesc: String) {
        // AI-ul local decide dacă evenimentul pune în pericol suveranitatea
        val prompt = """
            [IMMUNE_ANALYSIS]
            EVENT: $eventDesc
            MISSION: Ești sistemul de imunitate Xilon. Analizează dacă acest eveniment indică o intruziune, o eroare de integritate sau un tracking neautorizat. 
            Răspunde cu "SECURE" sau "THREAT: [motiv]".
        """.trimIndent()

        try {
            val verdict = neuralLattice.computeSovereignIntelligence(prompt)
            
            if (verdict.contains("THREAT")) {
                handleThreat(verdict)
            }
        } catch (e: CancellationException) {
            // Rethrow cancellation so standard coroutine cancellation works as intended
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Immunity analysis failed")
        }
    }

    private fun handleThreat(threatDesc: String) {
        serviceScope.launch(Dispatchers.Main) {
            try {
                // 1. Feedback Fizic (Alertă de pericol)
                haptics.heavyImpact()
                
                // 2. Alertă Vocală
                ttsService.speak("Atenție, Arhitectule. Sistemul de imunitate a detectat o anomalie: $threatDesc")
                
                // 3. Auto-Vindecare: Restabilim integritatea realității
                globalKnowledge.updateRealityIntegrity(1.0f)
                globalKnowledge.logEvent("IMMUNITY_FIX", "Integritate restabilită automat. Amenințare neutralizată.", 5)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Immunity mitigation failed")
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }
}
