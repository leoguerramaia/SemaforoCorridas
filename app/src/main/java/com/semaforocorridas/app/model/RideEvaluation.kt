package com.semaforocorridas.app.model

enum class Verdict {
    ACCEPT,   // Verde
    CAUTION,  // Amarelo
    REJECT    // Vermelho
}

data class RideEvaluation(
    val offer: RideOffer,
    val verdict: Verdict,
    val acceptanceIndex: Int,
    val isIndexFavorable: Boolean,
    val effectiveDistanceKm: Double,
    val effectiveDurationMin: Int,
    val reaisPerKm: Double,
    val reaisPerHour: Double?,
    val estimatedFuelCost: Double,
    val netProfit: Double,
    val netReaisPerHour: Double?,
    val metCriteria: List<String>,
    val failedCriteria: List<String>,
    val reasons: List<String>,
    val latencyMs: Long
)
