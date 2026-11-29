package com.semaforocorridas.app.service

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.semaforocorridas.app.audio.VerdictAudioPlayer
import com.semaforocorridas.app.data.ConfigRepository
import com.semaforocorridas.app.data.DiagnosticLog
import com.semaforocorridas.app.data.RideHistoryRepository
import com.semaforocorridas.app.engine.RideEvaluator
import com.semaforocorridas.app.engine.RideOfferParser
import com.semaforocorridas.app.model.RidePlatform
import com.semaforocorridas.app.overlay.AndroidAutoNotifier
import com.semaforocorridas.app.overlay.OverlayManager

class RideAccessibilityService : AccessibilityService() {

    private lateinit var configRepository: ConfigRepository
    private lateinit var historyRepository: RideHistoryRepository
    private lateinit var overlayManager: OverlayManager
    private lateinit var androidAutoNotifier: AndroidAutoNotifier
    private lateinit var audioPlayer: VerdictAudioPlayer
    private val handler = Handler(Looper.getMainLooper())

    private var isInspectScheduled: Boolean = false
    private var lastOfferFingerprint: String? = null
    private var lastOfferTimestampMs: Long = 0L

    private val processRunnable = Runnable {
        isInspectScheduled = false
        inspectActiveWindow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        configRepository = ConfigRepository(this)
        historyRepository = RideHistoryRepository(this)
        overlayManager = OverlayManager(this)
        androidAutoNotifier = AndroidAutoNotifier(this)
        audioPlayer = VerdictAudioPlayer(this)
        DiagnosticLog.serviceConnected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!isInspectScheduled) {
            isInspectScheduled = true
            handler.postDelayed(processRunnable, THROTTLE_MS)
        }
    }

    override fun onInterrupt() {
        handler.removeCallbacks(processRunnable)
        isInspectScheduled = false
        if (::overlayManager.isInitialized) overlayManager.hide()
    }

    override fun onDestroy() {
        handler.removeCallbacks(processRunnable)
        isInspectScheduled = false
        if (::overlayManager.isInitialized) overlayManager.hide()
        if (::audioPlayer.isInitialized) audioPlayer.release()
        super.onDestroy()
    }

    private fun inspectActiveWindow() {
        val startNanos = System.nanoTime()
        val config = configRepository.load()

        val candidateRoots = mutableListOf<Pair<RidePlatform, AccessibilityNodeInfo>>()
        try {
            for (window in windows.asReversed()) {
                val root = window.root ?: continue
                val platform = RideOfferParser.detectPlatform(root.packageName?.toString())
                if (platform != RidePlatform.UNKNOWN && config.platformSelection.allows(platform)) {
                    candidateRoots.add(platform to root)
                }
            }
        } catch (_: Exception) {
        }

        if (candidateRoots.isEmpty()) {
            val activeRoot = rootInActiveWindow
            val activePlatform = RideOfferParser.detectPlatform(activeRoot?.packageName?.toString())
            if (activeRoot != null && activePlatform != RidePlatform.UNKNOWN && config.platformSelection.allows(activePlatform)) {
                candidateRoots.add(activePlatform to activeRoot)
            }
        }

        for ((platform, root) in candidateRoots) {
            val collectedTexts = ArrayList<String>(48)
            collectVisibleTexts(root, collectedTexts, depth = 0)

            // Se a corrida já foi aceita e está em navegação/andamento, fecha o popup e não gera falsos alertas
            if (RideOfferParser.isActiveTripScreen(collectedTexts)) {
                overlayManager.hide()
                androidAutoNotifier.clear()
                DiagnosticLog.record(
                    root.packageName?.toString() ?: platform.displayName,
                    collectedTexts.size,
                    collectedTexts,
                    "Corrida ativa/navegação (leitura pausada)"
                )
                return
            }

            val offer = RideOfferParser.parse(collectedTexts, platform)
            if (offer == null) {
                DiagnosticLog.record(
                    root.packageName?.toString() ?: platform.displayName,
                    collectedTexts.size,
                    collectedTexts,
                    "Sem card de oferta pendente"
                )
                continue
            }

            val fingerprint = "${offer.platform}|${offer.fareReais}|${offer.pickupDistanceKm}|${offer.tripDistanceKm}|${offer.passengerRating}"
            val now = System.currentTimeMillis()
            if (fingerprint == lastOfferFingerprint && (now - lastOfferTimestampMs) < DUPLICATE_COOLDOWN_MS) {
                return
            }

            lastOfferFingerprint = fingerprint
            lastOfferTimestampMs = now

            val evaluation = RideEvaluator.evaluate(offer, config, startNanos)
            historyRepository.recordEvaluation(evaluation)

            DiagnosticLog.record(
                root.packageName?.toString() ?: platform.displayName,
                collectedTexts.size,
                collectedTexts,
                "${evaluation.verdict} • Índice ${evaluation.acceptanceIndex} (${evaluation.latencyMs} ms)"
            )

            overlayManager.show(evaluation, config.overlayDurationSeconds)
            if (config.enableAndroidAutoNotifications) {
                androidAutoNotifier.notifyOffer(evaluation)
            }
            audioPlayer.play(evaluation.verdict, config)
            return
        }
    }

    private fun collectVisibleTexts(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > MAX_TREE_DEPTH || out.size >= MAX_TEXT_NODES) return

        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != node.text?.toString() }?.let {
            out.add(it)
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            val child = node.getChild(i) ?: continue
            collectVisibleTexts(child, out, depth + 1)
        }
    }

    companion object {
        private const val THROTTLE_MS = 80L
        private const val DUPLICATE_COOLDOWN_MS = 8_000L
        private const val MAX_TREE_DEPTH = 35
        private const val MAX_TEXT_NODES = 350
    }
}
