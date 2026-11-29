package com.semaforocorridas.app.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.semaforocorridas.app.R
import com.semaforocorridas.app.model.RideEvaluation
import com.semaforocorridas.app.model.Verdict
import java.util.Locale

/**
 * Envia notificação heads-up de alta prioridade compatível com Android Auto.
 * Como o Android Auto bloqueia janelas flutuantes de terceiros na multimídia do carro,
 * esta notificação permite visualizar o veredito do Semáforo na tela do carro em tempo real.
 */
class AndroidAutoNotifier(context: Context) {

    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureChannel()
    }

    fun notifyOffer(eval: RideEvaluation) {
        val emoji = when (eval.verdict) {
            Verdict.ACCEPT -> "🟢 ACEITAR"
            Verdict.CAUTION -> "🟡 ATENÇÃO"
            Verdict.REJECT -> "🔴 RECUSAR"
        }
        val title = "$emoji • Índice ${eval.acceptanceIndex}/100 (${eval.offer.platform.displayName})"
        val rsKm = fmt(eval.reaisPerKm)
        val rsH = eval.reaisPerHour?.let { "R$ ${fmt(it)}/h" } ?: "--/h"
        val body = "R$ $rsKm/km • $rsH • Líq. R$ ${fmt(eval.netProfit)} • ${eval.reasons.joinToString(" ")}"

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_semaforo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setTimeoutAfter(8_000L)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .build()

        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permissão POST_NOTIFICATIONS não concedida ainda no Android 13+
        }
    }

    fun clear() {
        manager.cancel(NOTIFICATION_ID)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alertas de Corrida (Android Auto)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Exibe o veredito do Semáforo na tela do Android Auto."
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun fmt(value: Double): String = String.format(Locale("pt", "BR"), "%.2f", value)

    companion object {
        private const val CHANNEL_ID = "semaforo_android_auto_alerts"
        private const val NOTIFICATION_ID = 9901
    }
}
