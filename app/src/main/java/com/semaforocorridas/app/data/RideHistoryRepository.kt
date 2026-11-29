package com.semaforocorridas.app.data

import android.content.Context
import com.semaforocorridas.app.model.AcceptanceStatus
import com.semaforocorridas.app.model.DailySummary
import com.semaforocorridas.app.model.MetricsConfig
import com.semaforocorridas.app.model.RideEvaluation
import com.semaforocorridas.app.model.RideHistoryRecord
import com.semaforocorridas.app.model.Verdict
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class RideHistoryRepository(context: Context) {

    private val historyFile = File(context.applicationContext.filesDir, "ride_history.json")
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    @Synchronized
    fun recordEvaluation(eval: RideEvaluation): RideHistoryRecord {
        val now = System.currentTimeMillis()
        val record = RideHistoryRecord(
            id = UUID.randomUUID().toString(),
            timestampMs = now,
            dateKey = dateFormat.format(Date(now)),
            platformName = eval.offer.platform.displayName,
            fareReais = eval.offer.fareReais,
            effectiveDistanceKm = eval.effectiveDistanceKm,
            pickupMeters = eval.offer.pickupMeters,
            effectiveDurationMin = eval.effectiveDurationMin,
            passengerRating = eval.offer.passengerRating,
            verdict = eval.verdict,
            acceptanceIndex = eval.acceptanceIndex,
            isIndexFavorable = eval.isIndexFavorable,
            reaisPerKm = eval.reaisPerKm,
            reaisPerHour = eval.reaisPerHour,
            estimatedFuelCost = eval.estimatedFuelCost,
            netProfit = eval.netProfit,
            reasonSummary = eval.reasons.joinToString(" | "),
            acceptanceStatus = AcceptanceStatus.PENDING
        )
        val all = loadAll().toMutableList()
        all.add(0, record)
        // Mantém até as 500 ofertas mais recentes para manter leitura instantânea
        val trimmed = if (all.size > 500) all.take(500) else all
        saveAll(trimmed)
        return record
    }

    @Synchronized
    fun updateStatus(recordId: String, status: AcceptanceStatus) {
        val updated = loadAll().map { item ->
            if (item.id == recordId) item.copy(acceptanceStatus = status) else item
        }
        saveAll(updated)
    }

    @Synchronized
    fun loadAll(): List<RideHistoryRecord> {
        if (!historyFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(historyFile.readText(Charsets.UTF_8))
            val out = ArrayList<RideHistoryRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out.add(
                    RideHistoryRecord(
                        id = obj.getString("id"),
                        timestampMs = obj.getLong("timestampMs"),
                        dateKey = obj.getString("dateKey"),
                        platformName = obj.optString("platformName", "App"),
                        fareReais = obj.getDouble("fareReais"),
                        effectiveDistanceKm = obj.getDouble("effectiveDistanceKm"),
                        pickupMeters = obj.optInt("pickupMeters", 0),
                        effectiveDurationMin = obj.optInt("effectiveDurationMin", 0),
                        passengerRating = if (obj.has("passengerRating") && !obj.isNull("passengerRating")) {
                            obj.getDouble("passengerRating")
                        } else null,
                        verdict = runCatching { Verdict.valueOf(obj.getString("verdict")) }.getOrDefault(Verdict.CAUTION),
                        acceptanceIndex = obj.optInt("acceptanceIndex", 0),
                        isIndexFavorable = obj.optBoolean("isIndexFavorable", false),
                        reaisPerKm = obj.getDouble("reaisPerKm"),
                        reaisPerHour = if (obj.has("reaisPerHour") && !obj.isNull("reaisPerHour")) {
                            obj.getDouble("reaisPerHour")
                        } else null,
                        estimatedFuelCost = obj.optDouble("estimatedFuelCost", 0.0),
                        netProfit = obj.optDouble("netProfit", 0.0),
                        reasonSummary = obj.optString("reasonSummary", ""),
                        acceptanceStatus = runCatching {
                            AcceptanceStatus.valueOf(obj.optString("acceptanceStatus", "PENDING"))
                        }.getOrDefault(AcceptanceStatus.PENDING)
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getAvailableDates(): List<String> {
        val today = dateFormat.format(Date())
        val dates = loadAll().map { it.dateKey }.toMutableSet()
        dates.add(today)
        return dates.sortedDescending()
    }

    fun getForDate(dateKey: String): List<RideHistoryRecord> {
        return loadAll().filter { it.dateKey == dateKey }.sortedByDescending { it.timestampMs }
    }

    private fun saveAll(records: List<RideHistoryRecord>) {
        val arr = JSONArray()
        for (r in records) {
            val obj = JSONObject()
                .put("id", r.id)
                .put("timestampMs", r.timestampMs)
                .put("dateKey", r.dateKey)
                .put("platformName", r.platformName)
                .put("fareReais", r.fareReais)
                .put("effectiveDistanceKm", r.effectiveDistanceKm)
                .put("pickupMeters", r.pickupMeters)
                .put("effectiveDurationMin", r.effectiveDurationMin)
                .put("verdict", r.verdict.name)
                .put("acceptanceIndex", r.acceptanceIndex)
                .put("isIndexFavorable", r.isIndexFavorable)
                .put("reaisPerKm", r.reaisPerKm)
                .put("estimatedFuelCost", r.estimatedFuelCost)
                .put("netProfit", r.netProfit)
                .put("reasonSummary", r.reasonSummary)
                .put("acceptanceStatus", r.acceptanceStatus.name)
            if (r.passengerRating != null) obj.put("passengerRating", r.passengerRating)
            if (r.reaisPerHour != null) obj.put("reaisPerHour", r.reaisPerHour)
            arr.put(obj)
        }
        historyFile.writeText(arr.toString(), Charsets.UTF_8)
    }

    companion object {
        fun computeDailySummary(
            dateKey: String,
            records: List<RideHistoryRecord>,
            config: MetricsConfig
        ): DailySummary {
            val accepted = records.filter { it.acceptanceStatus == AcceptanceStatus.ACCEPTED }
            val declined = records.count { it.acceptanceStatus == AcceptanceStatus.DECLINED }
            val pending = records.count { it.acceptanceStatus == AcceptanceStatus.PENDING }

            val totalGross = accepted.sumOf { it.fareReais }
            val totalFuel = accepted.sumOf { it.estimatedFuelCost }
            val totalNet = accepted.sumOf { it.netProfit }
            val totalKm = accepted.sumOf { it.effectiveDistanceKm }
            val totalMin = accepted.sumOf { it.effectiveDurationMin }

            val avgKm = if (totalKm > 0.0) totalGross / totalKm else 0.0
            val avgHour = if (totalMin > 0) totalGross / (totalMin / 60.0) else 0.0

            val failures = mutableListOf<String>()
            if (accepted.isNotEmpty()) {
                if (config.minReaisPerKm > 0.0 && avgKm < config.minReaisPerKm) {
                    failures.add("Média R$/km abaixo da meta")
                }
                if (config.minReaisPerHour > 0.0 && totalMin > 0 && avgHour < config.minReaisPerHour) {
                    failures.add("Média R$/h abaixo da meta")
                }
            }

            val meets = accepted.isNotEmpty() && failures.isEmpty()
            val note = when {
                accepted.isEmpty() -> "Classifique suas corridas como 'Aceitei' ou 'Não aceitei' para gerar o compilado do dia."
                meets -> "✅ No geral, o seu dia ficou DENTRO dos parâmetros estabelecidos!"
                else -> "⚠️ Dia fora dos parâmetros: ${failures.joinToString(" e ")}."
            }

            return DailySummary(
                dateKey = dateKey,
                totalOffers = records.size,
                acceptedCount = accepted.size,
                declinedCount = declined,
                pendingCount = pending,
                totalGrossReais = totalGross,
                totalFuelCost = totalFuel,
                totalNetProfit = totalNet,
                totalDistanceKm = totalKm,
                totalDurationMin = totalMin,
                avgReaisPerKm = avgKm,
                avgReaisPerHour = avgHour,
                meetsTargetParameters = meets,
                summaryNote = note
            )
        }
    }
}
