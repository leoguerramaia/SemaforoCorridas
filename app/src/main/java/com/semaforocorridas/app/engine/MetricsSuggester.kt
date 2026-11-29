package com.semaforocorridas.app.engine

import com.semaforocorridas.app.model.FuelType
import kotlin.math.max
import kotlin.math.round

data class MetricSuggestion(
    val fuelCostPerKm: Double,
    val maintenanceReservePerKm: Double,
    val totalCostPerKm: Double,
    val suggestedReaisPerKm: Double,
    val suggestedReaisPerHour: Double,
    val estimatedNetPerHour: Double
)

object MetricsSuggester {

    private const val TARGET_NET_MARGIN_PER_KM = 0.60
    private const val MIN_FLOOR_REAIS_PER_KM = 1.50
    private const val MIN_FLOOR_REAIS_PER_HOUR = 35.00
    private const val AVG_URBAN_SPEED_KMH = 22.0

    fun suggest(
        fuelType: FuelType,
        kmPerLiter: Double,
        fuelPricePerLiter: Double
    ): MetricSuggestion {
        val safeConsumption = kmPerLiter.coerceAtLeast(0.5)
        val safePrice = fuelPricePerLiter.coerceAtLeast(0.0)

        val fuelCostPerKm = round2(safePrice / safeConsumption)
        val maintenancePerKm = fuelType.defaultMaintenancePerKm
        val totalCostPerKm = round2(fuelCostPerKm + maintenancePerKm)

        val suggestedKm = round2(max(MIN_FLOOR_REAIS_PER_KM, totalCostPerKm + TARGET_NET_MARGIN_PER_KM))
        val rawHour = suggestedKm * AVG_URBAN_SPEED_KMH
        val suggestedHour = roundHalf(max(MIN_FLOOR_REAIS_PER_HOUR, rawHour))
        val estimatedNetHour = round2((suggestedKm - fuelCostPerKm) * AVG_URBAN_SPEED_KMH)

        return MetricSuggestion(
            fuelCostPerKm = fuelCostPerKm,
            maintenanceReservePerKm = maintenancePerKm,
            totalCostPerKm = totalCostPerKm,
            suggestedReaisPerKm = suggestedKm,
            suggestedReaisPerHour = suggestedHour,
            estimatedNetPerHour = estimatedNetHour
        )
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0

    private fun roundHalf(v: Double): Double = round(v * 2.0) / 2.0
}
