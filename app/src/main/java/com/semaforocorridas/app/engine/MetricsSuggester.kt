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

/**
 * Calcula sugestões realistas de R$/km e R$/hora com base no veículo, combustível e consumo.
 *
 * Premissas transparentes:
 * - Custo de combustível/km = Preço do combustível / Consumo (km/L)
 * - Reserva de manutenção/desgaste/pneus/seguro = R$ 0,30/km (combustão) ou R$ 0,18/km (elétrico)
 * - Margem líquida mínima alvo = R$ 0,60/km (piso geral de R$ 1,50/km)
 * - Velocidade média urbana de referência = 22 km/h (piso geral de R$ 35,00/h)
 */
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
