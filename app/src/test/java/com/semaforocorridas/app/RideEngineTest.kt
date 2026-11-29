package com.semaforocorridas.app

import com.semaforocorridas.app.engine.MetricsSuggester
import com.semaforocorridas.app.engine.RideEvaluator
import com.semaforocorridas.app.engine.RideOfferParser
import com.semaforocorridas.app.model.FuelType
import com.semaforocorridas.app.model.MetricsConfig
import com.semaforocorridas.app.model.PlatformSelection
import com.semaforocorridas.app.model.RidePlatform
import com.semaforocorridas.app.model.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideEngineTest {

    private val defaultConfig = MetricsConfig(
        platformSelection = PlatformSelection.BOTH,
        minReaisPerKm = 1.82,
        minReaisPerHour = 40.00,
        minFare = 0.0,
        minPassengerRating = 4.86,
        maxPickupMeters = 500,
        includePickupInMetrics = true,
        kmPerLiter = 5.0,
        fuelPricePerLiter = 4.60
    )

    @Test
    fun suggester_for5KmLEtanolAt460_suggests182PerKmAnd40PerHour() {
        val suggestion = MetricsSuggester.suggest(
            fuelType = FuelType.ETANOL,
            kmPerLiter = 5.0,
            fuelPricePerLiter = 4.60
        )
        assertEquals(0.92, suggestion.fuelCostPerKm, 0.01)
        assertEquals(1.82, suggestion.suggestedReaisPerKm, 0.01)
        assertEquals(40.00, suggestion.suggestedReaisPerHour, 0.01)
    }

    @Test
    fun platformSelection_filtersUberAnd99Correctly() {
        assertTrue(PlatformSelection.UBER.allows(RidePlatform.UBER))
        assertFalse(PlatformSelection.UBER.allows(RidePlatform.NINETY_NINE))

        assertTrue(PlatformSelection.NINETY_NINE.allows(RidePlatform.NINETY_NINE))
        assertFalse(PlatformSelection.NINETY_NINE.allows(RidePlatform.UBER))

        assertTrue(PlatformSelection.BOTH.allows(RidePlatform.UBER))
        assertTrue(PlatformSelection.BOTH.allows(RidePlatform.NINETY_NINE))
    }

    @Test
    fun uberGoodOffer_shouldAcceptUnderOneSecond() {
        val lines = listOf(
            "UberX",
            "R$ 16,50",
            "★ 4,94",
            "2 min (350 m) de distância",
            "14 min (6,8 km) de viagem",
            "Aceitar"
        )
        val offer = RideOfferParser.parse(lines, RidePlatform.UBER)
        assertNotNull(offer)

        val eval = RideEvaluator.evaluate(offer!!, defaultConfig)
        assertEquals(Verdict.ACCEPT, eval.verdict)
        assertEquals(7.15, eval.effectiveDistanceKm, 0.01)
        assertEquals(16, eval.effectiveDurationMin)
        assertTrue(eval.latencyMs < 1000L)
    }

    @Test
    fun ninetyNineOffer_withLowPerKmAndLowPerHour_shouldReject() {
        val lines = listOf(
            "99Pop",
            "R$ 11,00",
            "4,72 ★",
            "4 min (950 m)",
            "21 min (6,5 km)",
            "Aceitar"
        )
        val offer = RideOfferParser.parse(lines, RidePlatform.NINETY_NINE)
        assertNotNull(offer)

        val eval = RideEvaluator.evaluate(offer!!, defaultConfig)
        assertEquals(Verdict.REJECT, eval.verdict)
        assertFalse(eval.isIndexFavorable)
        assertTrue(eval.failedCriteria.any { it.contains("Embarque") })
        assertTrue(eval.failedCriteria.any { it.contains("Nota") })
    }

    @Test
    fun realUberTripRadarScreenshot_shouldParseRatingWithCountAndReject() {
        val lines = listOf(
            "UberX",
            "R$ 8,58",
            "Est. de R$1,87/km",
            "4,79 (335)",
            "Verificado",
            "16 min (4.2 km)",
            "Av. Noé Mendes, Renascença, Teresina",
            "2 minutos (0.4 km)",
            "Rua Folclorista Jose de Deus, 6937, Colorado, Teresina",
            "Tenho interesse"
        )
        val offer = RideOfferParser.parse(lines, RidePlatform.UBER)
        assertNotNull(offer)
        assertEquals(8.58, offer!!.fareReais, 0.01)
        assertEquals(4.79, offer.passengerRating ?: 0.0, 0.01)
        assertEquals(4.2, offer.pickupDistanceKm, 0.01)
        assertEquals(0.4, offer.tripDistanceKm, 0.01)

        val eval = RideEvaluator.evaluate(offer, defaultConfig)
        // R$/km = 1.87 (ok), R$/h = 28.60 (ruim), Nota = 4.79 (ruim), Embarque = 4200m (ruim) -> índice baixo -> VERMELHO
        assertEquals(Verdict.REJECT, eval.verdict)
        assertFalse(eval.isIndexFavorable)
    }

    @Test
    fun highPriorityMet_secondaryFailed_shouldBeYellowWithFavorableIndex() {
        val lines = listOf(
            "UberX",
            "R$ 14,65",
            "Est. de R$2,36/km",
            "4,82 (2112)",
            "8 min (2.6 km)",
            "11 minutos (3.6 km)",
            "Tenho interesse"
        )
        val offer = RideOfferParser.parse(lines, RidePlatform.UBER)!!
        val eval = RideEvaluator.evaluate(offer, defaultConfig)
        // R$/km (2.36) e R$/h (46.26) batem a meta com folga; apenas embarque e nota ficaram abaixo -> Índice >= 75 -> AMARELO
        assertEquals(Verdict.CAUTION, eval.verdict)
        assertTrue(eval.isIndexFavorable)
        assertTrue(eval.acceptanceIndex >= 75)
        assertTrue(eval.failedCriteria.any { it.contains("Embarque") })
    }

    @Test
    fun minNetProfitFilter_shouldEvaluateWhenNonZero() {
        val configWithNet = defaultConfig.copy(minNetProfit = 10.0)
        val lines = listOf(
            "UberX",
            "R$ 14,65",
            "4,95 (100)",
            "2 min (300 m)",
            "14 min (5.7 km)",
            "Aceitar"
        )
        val offer = RideOfferParser.parse(lines, RidePlatform.UBER)!!
        val eval = RideEvaluator.evaluate(offer, configWithNet)
        // 6.0 km * 0.92 = 5.52 combustível -> líquido 9.13 < 10.00, mas R$/km e R$/h ótimos -> AMARELO
        assertEquals(Verdict.CAUTION, eval.verdict)
        assertTrue(eval.failedCriteria.any { it.contains("Líquido") })
    }
}
