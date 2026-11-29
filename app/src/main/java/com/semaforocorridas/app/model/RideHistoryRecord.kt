package com.semaforocorridas.app.model

enum class AcceptanceStatus {
    PENDING,
    ACCEPTED,
    DECLINED
}

data class RideHistoryRecord(
    val id: String,
    val timestampMs: Long,
    val dateKey: String,
    val platformName: String,
    val fareReais: Double,
    val effectiveDistanceKm: Double,
    val pickupMeters: Int,
    val effectiveDurationMin: Int,
    val passengerRating: Double?,
    val verdict: Verdict,
    val acceptanceIndex: Int,
    val isIndexFavorable: Boolean,
    val reaisPerKm: Double,
    val reaisPerHour: Double?,
    val estimatedFuelCost: Double,
    val netProfit: Double,
    val reasonSummary: String,
    val acceptanceStatus: AcceptanceStatus = AcceptanceStatus.PENDING
)

data class DailySummary(
    val dateKey: String,
    val totalOffers: Int,
    val acceptedCount: Int,
    val declinedCount: Int,
    val pendingCount: Int,
    val totalGrossReais: Double,
    val totalFuelCost: Double,
    val totalNetProfit: Double,
    val totalDistanceKm: Double,
    val totalDurationMin: Int,
    val avgReaisPerKm: Double,
    val avgReaisPerHour: Double,
    val meetsTargetParameters: Boolean,
    val summaryNote: String
)
