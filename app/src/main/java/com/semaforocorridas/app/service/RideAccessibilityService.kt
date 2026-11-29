package com.semaforocorridas.app.service

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.semaforocorridas.app.data.ConfigRepository
import com.semaforocorridas.app.engine.RideEvaluator
import com.semaforocorridas.app.engine.RideOfferParser
import com.semaforocorridas.app.model.RidePlatform
import com.semaforocorridas.app.overlay.OverlayManager

/**
 * Serviço de Acessibilidade (somente leitura) otimizado para responder em < 1 segundo.
 * Respeita a seleção ativa de plataforma (Uber, 99 ou Ambos) definida pelo motorista.
 */
class RideAccessibilityService : AccessibilityService() {

    private lateinit var configRepository: ConfigRepository
    private lateinit var overlayManager: OverlayManager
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
        overlayManager = OverlayManager(this)
        com.semaforocorridas.app.data.DiagnosticLog.serviceConnected = true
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
        if (::overlayManager.isInitialized) {
            overlayManager.hide()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(processRunnable)
        isInspectScheduled = false
        if (::overlayManager.isInitialized) {
            overlayManager.hide()
        }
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
            // Fallback abaixo
        }

        if (candidateRoots.isEmpty()) {
            val activeRoot = rootInActiveWindow
            val activePlatform = RideOfferParser.detectPlatform(activeRoot?.packageName?.toString())
            if (activeRoot != null && activePlatform != RidePlatform.UNKNOWN && config.platformSelection.allows(activePlatform)) {
                candidateRoots.add(activePlatform to activeRoot)
            }
        }

        for ((platform, root) in candidateRoots) {
            val collectedTexts = ArrayList<String>(40)
            collectVisibleTexts(root, collectedTexts, depth = 0)

            val offer = RideOfferParser.parse(collectedTexts, platform)
            if (offer == null) {
                com.semaforocorridas.app.data.DiagnosticLog.record(
                    root.packageName?.toString() ?: platform.displayName,
                    collectedTexts.size,
                    collectedTexts,
                    "Não reconhecido como oferta"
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
            com.semaforocorridas.app.data.DiagnosticLog.record(
                root.packageName?.toString() ?: platform.displayName,
                collectedTexts.size,
                collectedTexts,
                "${evaluation.verdict} (${evaluation.latencyMs} ms)"
            )
            overlayManager.show(evaluation, config.overlayDurationSeconds)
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
        private const val DUPLICATE_COOLDOWN_MS = 4_000L
        private const val MAX_TREE_DEPTH = 35
        private const val MAX_TEXT_NODES = 350
    }
}
