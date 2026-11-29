package com.semaforocorridas.app.engine

import com.semaforocorridas.app.model.MetricsConfig
import com.semaforocorridas.app.model.RideEvaluation
import com.semaforocorridas.app.model.RideOffer
import com.semaforocorridas.app.model.Verdict
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Motor de avaliação com Índice de Aceitação ponderado (0 a 100).
 *
 * Pesos:
 * - Prioritárias (Peso 3 cada): R$/km e R$/hora
 * - Secundárias (Peso 1 cada): Valor Mínimo, Valor Líquido, Nota Mínima e Distância até Embarque
 *
 * Semáforo:
 * - VERDE: todos os critérios preenchidos (> 0) atingidos
 * - AMARELO: algum critério falhou, mas Índice >= 75 (Favorável)
 * - VERMELHO: algum critério falhou e Índice < 75 (Desfavorável)
 */
object RideEvaluator {

    const val WEIGHT_PRIORITY = 3.0
    const val WEIGHT_SECONDARY = 1.0
    const val FAVORABLE_THRESHOLD = 75

    fun evaluate(offer: RideOffer, config: MetricsConfig, startTimeNanos: Long = System.nanoTime()): RideEvaluation {
        val effectiveDistanceKm = if (config.includePickupInMetrics) {
            offer.pickupDistanceKm + offer.tripDistanceKm
        } else {
            offer.tripDistanceKm
        }.coerceAtLeast(0.01)

        val effectiveDurationMin = if (config.includePickupInMetrics) {
            offer.pickupDurationMin + offer.tripDurationMin
        } else {
            offer.tripDurationMin
        }

        val reaisPerKm = offer.fareReais / effectiveDistanceKm
        val reaisPerHour = if (effectiveDurationMin > 0) {
            offer.fareReais / (effectiveDurationMin / 60.0)
        } else {
            null
        }

        val estimatedFuelCost = effectiveDistanceKm * config.fuelCostPerKm
        val netProfit = offer.fareReais - estimatedFuelCost
        val netReaisPerHour = if (effectiveDurationMin > 0) {
            netProfit / (effectiveDurationMin / 60.0)
        } else {
            null
        }

        val metCriteria = mutableListOf<String>()
        val failedCriteria = mutableListOf<String>()

        var weightedSum = 0.0
        var totalWeight = 0.0

        // 1. PRIORITÁRIA (Peso 3): R$/km mínimo
        if (config.minReaisPerKm > 0.0) {
            totalWeight += WEIGHT_PRIORITY
            val score = scoreHigherIsBetter(reaisPerKm, config.minReaisPerKm)
            weightedSum += score * WEIGHT_PRIORITY
            if (reaisPerKm >= config.minReaisPerKm) {
                metCriteria.add("R$/km")
            } else {
                failedCriteria.add("R$ ${fmt(reaisPerKm)}/km < R$ ${fmt(config.minReaisPerKm)}/km")
            }
        }

        // 2. PRIORITÁRIA (Peso 3): R$/hora mínimo
        if (config.minReaisPerHour > 0.0 && reaisPerHour != null) {
            totalWeight += WEIGHT_PRIORITY
            val score = scoreHigherIsBetter(reaisPerHour, config.minReaisPerHour)
            weightedSum += score * WEIGHT_PRIORITY
            if (reaisPerHour >= config.minReaisPerHour) {
                metCriteria.add("R$/h")
            } else {
                failedCriteria.add("R$ ${fmt(reaisPerHour)}/h < R$ ${fmt(config.minReaisPerHour)}/h")
            }
        }

        // 3. SECUNDÁRIA (Peso 1): Valor mínimo da corrida
        if (config.minFare > 0.0) {
            totalWeight += WEIGHT_SECONDARY
            val score = scoreHigherIsBetter(offer.fareReais, config.minFare)
            weightedSum += score * WEIGHT_SECONDARY
            if (offer.fareReais >= config.minFare) {
                metCriteria.add("Valor")
            } else {
                failedCriteria.add("Valor R$ ${fmt(offer.fareReais)} < R$ ${fmt(config.minFare)}")
            }
        }

        // 4. SECUNDÁRIA (Peso 1): Valor líquido mínimo
        if (config.minNetProfit > 0.0) {
            totalWeight += WEIGHT_SECONDARY
            val score = if (netProfit <= 0.0) 0.0 else scoreHigherIsBetter(netProfit, config.minNetProfit)
            weightedSum += score * WEIGHT_SECONDARY
            if (netProfit >= config.minNetProfit) {
                metCriteria.add("Líquido")
            } else {
                failedCriteria.add("Líquido R$ ${fmt(netProfit)} < R$ ${fmt(config.minNetProfit)}")
            }
        }

        // 5. SECUNDÁRIA (Peso 1): Nota mínima do passageiro
        if (config.minPassengerRating > 0.0) {
            val rating = offer.passengerRating
            if (rating != null) {
                totalWeight += WEIGHT_SECONDARY
                val score = if (rating >= config.minPassengerRating) {
                    1.0
                } else {
                    max(0.0, 1.0 - (config.minPassengerRating - rating) / 0.25)
                }
                weightedSum += score * WEIGHT_SECONDARY
                if (rating >= config.minPassengerRating) {
                    metCriteria.add("Nota")
                } else {
                    failedCriteria.add("Nota ${fmt(rating)} < ${fmt(config.minPassengerRating)}")
                }
            }
        }

        // 6. SECUNDÁRIA (Peso 1): Distância máxima até embarque
        if (config.maxPickupMeters > 0) {
            totalWeight += WEIGHT_SECONDARY
            val score = if (offer.pickupMeters <= config.maxPickupMeters) {
                1.0
            } else {
                max(0.0, config.maxPickupMeters.toDouble() / offer.pickupMeters.toDouble())
            }
            weightedSum += score * WEIGHT_SECONDARY
            if (offer.pickupMeters <= config.maxPickupMeters) {
                metCriteria.add("Embarque")
            } else {
                failedCriteria.add("Embarque ${offer.pickupMeters} m > ${config.maxPickupMeters} m")
            }
        }

        val acceptanceIndex = if (totalWeight > 0.0) {
            ((weightedSum / totalWeight) * 100.0).roundToInt().coerceIn(0, 100)
        } else {
            100
        }
        val isFavorable = acceptanceIndex >= FAVORABLE_THRESHOLD

        val verdict = when {
            failedCriteria.isEmpty() -> Verdict.ACCEPT
            isFavorable -> Verdict.CAUTION
            else -> Verdict.REJECT
        }

        val reasons = if (verdict == Verdict.ACCEPT) {
            if (metCriteria.isNotEmpty()) {
                listOf("✓ Atingidos: ${metCriteria.joinToString(" • ")}")
            } else {
                listOf("✓ Nenhum filtro restritivo ativo")
            }
        } else {
            listOf("✗ Fora da meta: ${failedCriteria.joinToString(" | ")}")
        }

        val elapsedMs = ((System.nanoTime() - startTimeNanos) / 1_000_000L).coerceAtLeast(1L)

        return RideEvaluation(
            offer = offer,
            verdict = verdict,
            acceptanceIndex = acceptanceIndex,
            isIndexFavorable = isFavorable,
            effectiveDistanceKm = effectiveDistanceKm,
            effectiveDurationMin = effectiveDurationMin,
            reaisPerKm = reaisPerKm,
            reaisPerHour = reaisPerHour,
            estimatedFuelCost = estimatedFuelCost,
            netProfit = netProfit,
            netReaisPerHour = netReaisPerHour,
            metCriteria = metCriteria,
            failedCriteria = failedCriteria,
            reasons = reasons,
            latencyMs = elapsedMs
        )
    }

    private fun scoreHigherIsBetter(actual: Double, target: Double): Double {
        if (target <= 0.0 || actual >= target) return 1.0
        val ratio = actual / target
        return max(0.0, min(1.0, (ratio - 0.5) / 0.5))
    }

    private fun fmt(value: Double): String = String.format(Locale("pt", "BR"), "%.2f", value)
}
