package com.semaforocorridas.app.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DiagnosticLog {
    @Volatile
    var serviceConnected: Boolean = false

    @Volatile
    var lastEventSummary: String = "Nenhum evento do Uber/99 capturado ainda."

    fun record(packageName: String, textsCount: Int, sample: List<String>, status: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val preview = sample.take(6).joinToString(" | ")
        lastEventSummary = "[$time] App: $packageName\nTextos lidos: $textsCount\nResultado: $status\nAmostra: $preview"
    }
}
