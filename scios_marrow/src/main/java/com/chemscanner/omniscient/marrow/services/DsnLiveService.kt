package com.chemscanner.omniscient.marrow.services

import android.util.Xml
import com.chemscanner.omniscient.marrow.repository.DsnSignal
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.NetworkHelper
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import timber.log.Timber
import java.io.StringReader
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real NASA Deep Space Network (DSN) Live XML Monitor (https://eyes.nasa.gov/dsn/data/dsn.xml).
 * Supports clean start/stop lifecycle without spawning duplicate background loops.
 */
@Singleton
class DsnLiveService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val xilonProf: XilonProfManager,
    private val networkHelper: NetworkHelper
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()
    private var dsnJob: Job? = null

    companion object {
        private const val DSN_URL = "https://eyes.nasa.gov/dsn/data/dsn.xml"
        private const val SPEED_OF_LIGHT_KMS = 299792.458
    }

    fun startDsnMonitoring() {
        if (dsnJob?.isActive == true) return
        dsnJob = scope.launch {
            while (isActive) {
                if (networkHelper.isNetworkConnected()) {
                    try {
                        val request = Request.Builder()
                            .url(DSN_URL)
                            .header("User-Agent", "OmniSovereignLab/2.1")
                            .build()
                        client.newCall(request).execute().use { response ->
                            if (response.isSuccessful) {
                                val xml = response.body?.string() ?: ""
                                val signals = parseDsnXml(xml)
                                if (signals.isNotEmpty()) {
                                    globalKnowledge.updateDsn(signals)
                                    processDeepSpaceAnomalies(signals)
                                }
                            }
                        }
                    } catch (e: UnknownHostException) {
                        Timber.w("DSN: Link offline (DNS resolution failure).")
                    } catch (e: Exception) {
                        Timber.e(e, "DSN: Interstellar link failure.")
                    }
                } else {
                    Timber.v("DSN: Network unavailable. Monitoring in standby.")
                }

                val waitTime = if (networkHelper.isNetworkConnected()) 120_000L else 300_000L
                delay(waitTime)
            }
        }
    }

    fun stopDsnMonitoring() {
        dsnJob?.cancel()
        dsnJob = null
    }

    private fun processDeepSpaceAnomalies(signals: List<DsnSignal>) {
        signals.filter { it.rangeKm > 1e9 }.forEach { sig ->
            val delaySeconds = sig.rangeKm / SPEED_OF_LIGHT_KMS
            val content = "DSN LIVE: ${sig.spacecraft} via ${sig.antenna} @ ${"%.2f".format(sig.rangeKm / 1e9)}B km (light-time ${"%.0f".format(delaySeconds)}s)."
            scope.launch {
                globalKnowledge.logEvent("DSN_NASA", content, 4)
                xilonProf.recordDiscovery("DEEP_SPACE", content, 4)
                withContext(Dispatchers.Main) {
                    ttsService.speak("Xilon, date reale de la sonda ${sig.spacecraft} prin rețeaua Deep Space NASA.", "ro", false)
                }
            }
        }
    }

    private fun parseDsnXml(xml: String): List<DsnSignal> {
        val signals = mutableListOf<DsnSignal>()
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        var eventType = parser.eventType
        var currentAntenna = ""
        var currentSpacecraft = ""

        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name
            if (eventType == XmlPullParser.START_TAG) {
                when (name) {
                    "dish" -> currentAntenna = parser.getAttributeValue(null, "name") ?: "Unknown"
                    "target" -> currentSpacecraft = parser.getAttributeValue(null, "name") ?: ""
                    "downSignal" -> {
                        val range = parser.getAttributeValue(null, "range")?.toDoubleOrNull() ?: 0.0
                        val dataRate = parser.getAttributeValue(null, "dataRate")?.toFloatOrNull() ?: 0f
                        if (currentSpacecraft.isNotEmpty()) {
                            signals.add(
                                DsnSignal(
                                    antenna = currentAntenna,
                                    spacecraft = currentSpacecraft,
                                    rangeKm = range,
                                    dataRate = dataRate,
                                    dataRateKbps = dataRate / 1000f,
                                    band = parser.getAttributeValue(null, "band") ?: "X",
                                    signalPowerDbm = parser.getAttributeValue(null, "power")?.toFloatOrNull() ?: 0f
                                )
                            )
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return signals
    }
}
