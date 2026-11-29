package com.semaforocorridas.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.speech.tts.TextToSpeech
import com.semaforocorridas.app.model.MetricsConfig
import com.semaforocorridas.app.model.Verdict
import java.util.Locale

/**
 * Reproduz alerta sonoro por veredito (também audível nos alto-falantes do carro / Android Auto).
 *
 * - Se o motorista selecionou um arquivo .mp3 personalizado no celular para aquela cor, toca o .mp3.
 * - Caso contrário, usa TextToSpeech em PT-BR com as frases configuradas:
 *   Verde: "Ô louco meu!"
 *   Amarelo: "Se vira nos 30!"
 *   Vermelho: "Tá pegando fogo bicho!"
 */
class VerdictAudioPlayer(context: Context) {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("pt", "BR")
                tts?.setSpeechRate(1.12f)
                tts?.setPitch(1.05f)
                ttsReady = true
            }
        }
    }

    fun play(verdict: Verdict, config: MetricsConfig) {
        if (!config.enableAudioAlerts) return

        val customUriStr = when (verdict) {
            Verdict.ACCEPT -> config.customGreenAudioUri
            Verdict.CAUTION -> config.customYellowAudioUri
            Verdict.REJECT -> config.customRedAudioUri
        }

        if (customUriStr.isNotBlank() && playCustomAudio(Uri.parse(customUriStr))) {
            return
        }

        val phrase = when (verdict) {
            Verdict.ACCEPT -> "Ô louco meu!"
            Verdict.CAUTION -> "Se vira nos 30!"
            Verdict.REJECT -> "Tá pegando fogo bicho!"
        }
        if (ttsReady) {
            tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "verdict_${verdict.name}")
        }
    }

    private fun playCustomAudio(uri: Uri): Boolean {
        return try {
            mediaPlayer?.release()
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(appContext, uri)
                setOnCompletionListener { mp -> mp.release() }
                prepare()
                start()
            }
            mediaPlayer = player
            true
        } catch (_: Exception) {
            false
        }
    }

    fun release() {
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}
