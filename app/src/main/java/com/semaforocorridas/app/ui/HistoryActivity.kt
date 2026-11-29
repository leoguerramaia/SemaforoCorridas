package com.semaforocorridas.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.semaforocorridas.app.R
import com.semaforocorridas.app.data.ConfigRepository
import com.semaforocorridas.app.data.RideHistoryRepository
import com.semaforocorridas.app.databinding.ActivityHistoryBinding
import com.semaforocorridas.app.model.AcceptanceStatus
import com.semaforocorridas.app.model.RideHistoryRecord
import com.semaforocorridas.app.model.Verdict
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHistoryBinding
    private lateinit var historyRepository: RideHistoryRepository
    private lateinit var configRepository: ConfigRepository

    private var availableDates: List<String> = emptyList()
    private var currentDateIndex: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        historyRepository = RideHistoryRepository(this)
        configRepository = ConfigRepository(this)

        availableDates = historyRepository.getAvailableDates()
        currentDateIndex = 0

        binding.btnBackHistory.setOnClickListener { finish() }
        binding.btnPrevDay.setOnClickListener {
            if (currentDateIndex < availableDates.lastIndex) {
                currentDateIndex++
                renderDay()
            }
        }
        binding.btnNextDay.setOnClickListener {
            if (currentDateIndex > 0) {
                currentDateIndex--
                renderDay()
            }
        }

        renderDay()
    }

    private fun renderDay() {
        val dateKey = availableDates.getOrNull(currentDateIndex) ?: return
        binding.tvSelectedDate.text = formatDatePtBr(dateKey)
        binding.btnPrevDay.isEnabled = currentDateIndex < availableDates.lastIndex
        binding.btnNextDay.isEnabled = currentDateIndex > 0

        val records = historyRepository.getForDate(dateKey)
        val config = configRepository.load()
        val summary = RideHistoryRepository.computeDailySummary(dateKey, records, config)

        binding.tvDailyStatusBadge.text = if (summary.acceptedCount == 0) {
            "Compilado do Dia (${summary.totalOffers} ofertas)"
        } else if (summary.meetsTargetParameters) {
            "✅ Dia dentro dos parâmetros (${summary.acceptedCount} aceitas)"
        } else {
            "⚠️ Dia abaixo dos parâmetros (${summary.acceptedCount} aceitas)"
        }

        binding.tvDailyMetrics.text = String.format(
            Locale("pt", "BR"),
            "Ofertas: %d | Aceitas: %d | Recusadas: %d | Pendentes: %d\n" +
                "Bruto: R$ %.2f | Combustível: R$ %.2f | Líquido: R$ %.2f\n" +
                "Média: R$ %.2f/km | R$ %.2f/h | Distância: %.1f km\n%s",
            summary.totalOffers,
            summary.acceptedCount,
            summary.declinedCount,
            summary.pendingCount,
            summary.totalGrossReais,
            summary.totalFuelCost,
            summary.totalNetProfit,
            summary.avgReaisPerKm,
            summary.avgReaisPerHour,
            summary.totalDistanceKm,
            summary.summaryNote
        )

        binding.containerHistoryList.removeAllViews()
        if (records.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = "Nenhuma oferta registrada neste dia ainda."
                setTextColor(getColor(R.color.text_secondary))
                textSize = 14f
                setPadding(8, 24, 8, 24)
            }
            binding.containerHistoryList.addView(emptyTv)
            return
        }

        val inflater = LayoutInflater.from(this)
        val timeFmt = SimpleDateFormat("HH:mm", Locale("pt", "BR"))

        for (record in records) {
            val itemView = inflater.inflate(R.layout.item_ride_history, binding.containerHistoryList, false)
            bindHistoryItem(itemView, record, timeFmt)
            binding.containerHistoryList.addView(itemView)
        }
    }

    private fun bindHistoryItem(view: android.view.View, record: RideHistoryRecord, timeFmt: SimpleDateFormat) {
        val tvTitle = view.findViewById<TextView>(R.id.tvItemOfferTitle)
        val tvStatus = view.findViewById<TextView>(R.id.tvItemStatusChip)
        val tvDetails = view.findViewById<TextView>(R.id.tvItemOfferDetails)
        val boxSuggestion = view.findViewById<LinearLayout>(R.id.boxItemSuggestion)
        val tvVerdict = view.findViewById<TextView>(R.id.tvItemVerdictLine)
        val tvCalc = view.findViewById<TextView>(R.id.tvItemCalcLine)
        val tvReason = view.findViewById<TextView>(R.id.tvItemReasonLine)
        val btnAccept = view.findViewById<MaterialButton>(R.id.btnMarkAccepted)
        val btnDecline = view.findViewById<MaterialButton>(R.id.btnMarkDeclined)

        val timeStr = timeFmt.format(Date(record.timestampMs))
        tvTitle.text = "${record.platformName} • $timeStr • R$ ${fmt(record.fareReais)}"

        tvStatus.text = when (record.acceptanceStatus) {
            AcceptanceStatus.ACCEPTED -> "✓ ACEITA"
            AcceptanceStatus.DECLINED -> "✕ RECUSADA"
            AcceptanceStatus.PENDING -> "Pendente"
        }

        val ratingStr = record.passengerRating?.let { "★ ${fmt(it)}" } ?: "★ --"
        tvDetails.text = "Total ${fmt(record.effectiveDistanceKm)} km (Emb. ${record.pickupMeters} m) • ${record.effectiveDurationMin} min • $ratingStr"

        when (record.verdict) {
            Verdict.ACCEPT -> {
                boxSuggestion.setBackgroundResource(R.drawable.bg_overlay_green)
                tvVerdict.text = "● VERDE (ACEITAR) • Índice ${record.acceptanceIndex}/100"
            }
            Verdict.CAUTION -> {
                boxSuggestion.setBackgroundResource(R.drawable.bg_overlay_yellow)
                tvVerdict.text = "● AMARELO (ATENÇÃO) • Índice ${record.acceptanceIndex}/100"
            }
            Verdict.REJECT -> {
                boxSuggestion.setBackgroundResource(R.drawable.bg_overlay_red)
                tvVerdict.text = "● VERMELHO (RECUSAR) • Índice ${record.acceptanceIndex}/100"
            }
        }

        val rsH = record.reaisPerHour?.let { "R$ ${fmt(it)}/h" } ?: "--/h"
        tvCalc.text = "R$ ${fmt(record.reaisPerKm)}/km • $rsH • Líquido R$ ${fmt(record.netProfit)}"
        tvReason.text = record.reasonSummary

        btnAccept.setOnClickListener {
            historyRepository.updateStatus(record.id, AcceptanceStatus.ACCEPTED)
            renderDay()
        }
        btnDecline.setOnClickListener {
            historyRepository.updateStatus(record.id, AcceptanceStatus.DECLINED)
            renderDay()
        }
    }

    private fun formatDatePtBr(dateKey: String): String {
        val parts = dateKey.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else dateKey
    }

    private fun fmt(value: Double): String = String.format(Locale("pt", "BR"), "%.2f", value)
}
