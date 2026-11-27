package com.semaforocorridas.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.semaforocorridas.app.R
import com.semaforocorridas.app.data.ConfigRepository
import com.semaforocorridas.app.model.RideEvaluation
import com.semaforocorridas.app.model.Verdict
import java.util.Locale

class OverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val configRepository = ConfigRepository(context)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private val autoDismissRunnable = Runnable { hide() }

    @SuppressLint("ClickableViewAccessibility")
    fun show(evaluation: RideEvaluation, durationSeconds: Int) {
        if (!Settings.canDrawOverlays(context)) return

        mainHandler.post {
            mainHandler.removeCallbacks(autoDismissRunnable)

            val view = overlayView ?: createOverlayView().also { created ->
                overlayView = created
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = configRepository.loadOverlayY()
                }
                layoutParams = params
                attachDragListener(created, params)
                windowManager.addView(created, params)
            }

            bindEvaluation(view, evaluation)
            mainHandler.postDelayed(autoDismissRunnable, durationSeconds * 1000L)
        }
    }

    fun hide() {
        mainHandler.post {
            mainHandler.removeCallbacks(autoDismissRunnable)
            overlayView?.let { view ->
                try {
                    windowManager.removeView(view)
                } catch (_: IllegalArgumentException) {
                    // View já removida
                }
            }
            overlayView = null
            layoutParams = null
        }
    }

    private fun createOverlayView(): View {
        val inflater = LayoutInflater.from(context)
        val view = inflater.inflate(R.layout.overlay_ride_card, null)
        view.findViewById<TextView>(R.id.btnCloseOverlay).setOnClickListener {
            hide()
        }
        return view
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(view: View, params: WindowManager.LayoutParams) {
        var initialY = 0
        var initialTouchY = 0f

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.y = (initialY + (event.rawY - initialTouchY).toInt()).coerceAtLeast(40)
                    try {
                        windowManager.updateViewLayout(view, params)
                    } catch (_: IllegalArgumentException) {
                        // Ignora se já removida
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    configRepository.saveOverlayY(params.y)
                    true
                }
                else -> false
            }
        }
    }

    private fun bindEvaluation(view: View, eval: RideEvaluation) {
        val root = view.findViewById<LinearLayout>(R.id.overlayRoot)
        val tvVerdict = view.findViewById<TextView>(R.id.tvVerdictBadge)
        val tvAppLatency = view.findViewById<TextView>(R.id.tvAppAndLatency)
        val tvReaisPerKm = view.findViewById<TextView>(R.id.tvReaisPerKm)
        val tvReaisPerHour = view.findViewById<TextView>(R.id.tvReaisPerHour)
        val tvNetProfit = view.findViewById<TextView>(R.id.tvNetProfit)
        val tvSummary = view.findViewById<TextView>(R.id.tvRideSummary)
        val tvIndexLabel = view.findViewById<TextView>(R.id.tvIndexLabel)
        val tvReason = view.findViewById<TextView>(R.id.tvReason)

        when (eval.verdict) {
            Verdict.ACCEPT -> {
                root.setBackgroundResource(R.drawable.bg_overlay_green)
                tvVerdict.text = "● ACEITAR • ${eval.acceptanceIndex}/100"
            }
            Verdict.CAUTION -> {
                root.setBackgroundResource(R.drawable.bg_overlay_yellow)
                tvVerdict.text = "● ATENÇÃO • ${eval.acceptanceIndex}/100"
            }
            Verdict.REJECT -> {
                root.setBackgroundResource(R.drawable.bg_overlay_red)
                tvVerdict.text = "● RECUSAR • ${eval.acceptanceIndex}/100"
            }
        }

        val statusTexto = if (eval.isIndexFavorable) "Favorável" else "Desfavorável"
        tvIndexLabel.text = "Índice de Aceitação: ${eval.acceptanceIndex}/100 ($statusTexto)"

        tvAppLatency.text = "${eval.offer.platform.displayName} • ${eval.latencyMs} ms"
        tvReaisPerKm.text = "R$ ${fmt(eval.reaisPerKm)}"
        tvReaisPerHour.text = eval.reaisPerHour?.let { "R$ ${fmt(it)}" } ?: "--"
        tvNetProfit.text = "R$ ${fmt(eval.netProfit)}"

        val ratingText = eval.offer.passengerRating?.let { "★ ${fmt(it)}" } ?: "★ --"
        val pickupText = if (eval.offer.pickupMeters > 0) "Emb. ${eval.offer.pickupMeters} m" else "Emb. --"
        val timeText = if (eval.effectiveDurationMin > 0) "${eval.effectiveDurationMin} min" else "-- min"

        tvSummary.text = "R$ ${fmt(eval.offer.fareReais)} • Total ${fmt(eval.effectiveDistanceKm)} km ($pickupText) • $timeText • $ratingText"
        tvReason.text = eval.reasons.joinToString(" | ")
    }

    private fun fmt(value: Double): String = String.format(Locale("pt", "BR"), "%.2f", value)
}
