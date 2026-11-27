package com.semaforocorridas.app.model

enum class Verdict {
    ACCEPT,   // Verde: todos os critérios ativos atingidos
    CAUTION,  // Amarelo: algum critério não atingido, mas índice favorável (>= 75)
    REJECT    // Vermelho: algum critério não atingido e índice desfavorável (< 75)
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
