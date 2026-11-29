package com.semaforocorridas.app

import com.semaforocorridas.app.data.RideHistoryRepository
import com.semaforocorridas.app.engine.MetricsSuggester
import com.semaforocorridas.app.engine.RideEvaluator
import com.semaforocorridas.app.engine.RideOfferParser
import com.semaforocorridas.app.model.AcceptanceStatus
import com.semaforocorridas.app.model.FuelType
import com.semaforocorridas.app.model.MetricsConfig
import com.semaforocorridas.app.model.PlatformSelection
import com.semaforocorridas.app.model.RideHistoryRecord
import com.semaforocorridas.app.model.RidePlatform
import com.semaforocorridas.app.model.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        val suggestion = MetricsSuggester.suggest(FuelType.ETANOL, 5.0, 4.60)
        assertEquals(0.92, suggestion.fuelCostPerKm, 0.01)
        assertEquals(1.82, suggestion.suggestedReaisPerKm, 0.01)
        assertEquals(40.00, suggestion.suggestedReaisPerHour, 0.01)
    }

    @Test
    fun activeTripNavigationScreen_mustNotTriggerOfferPopup() {
        val navScreenLines = listOf(
            "R$ 42,50",
            "8 min",
            "3,2 km",
            "Av. Frei Serafim",
            "Iniciar viagem",
            "Cancelar viagem"
        )
        assertTrue(RideOfferParser.isActiveTripScreen(navScreenLines))
        assertNull(RideOfferParser.parse(navScreenLines, RidePlatform.UBER))
    }

    @Test
    fun uberGoodOffer_shouldAcceptWithIndex100() {
        val lines = listOf(
            "UberX", "R$ 16,50", "★ 4,94",
            "2 min (350 m) de distância", "14 min (6,8 km) de viagem", "Aceitar"
        )
        val offer = RideOfferParser.parse(lines, RidePlatform.UBER)
        assertNotNull(offer)
        val eval = RideEvaluator.evaluate(offer!!, defaultConfig)
        assertEquals(Verdict.ACCEPT, eval.verdict)
        assertEquals(100, eval.acceptanceIndex)
    }

    @Test
    fun highPriorityMet_secondaryFailed_shouldBeYellow() {
        val lines = listOf(
            "UberX", "R$ 14,65", "Est. de R$2,36/km", "4,82 (2112)",
            "8 min (2.6 km)", "11 minutos (3.6 km)", "Tenho interesse"
        )
        val offer = RideOfferParser.parse(lines, RidePlatform.UBER)!!
        val eval = RideEvaluator.evaluate(offer, defaultConfig)
        assertEquals(Verdict.CAUTION, eval.verdict)
        assertTrue(eval.isIndexFavorable)
    }

    @Test
    fun badOffer_shouldBeRed() {
        val lines = listOf(
            "99Pop", "R$ 11,00", "4,72 ★",
            "4 min (950 m)", "21 min (6,5 km)", "Aceitar"
        )
        val offer = RideOfferParser.parse(lines, RidePlatform.NINETY_NINE)!!
        val eval = RideEvaluator.evaluate(offer, defaultConfig)
        assertEquals(Verdict.REJECT, eval.verdict)
        assertFalse(eval.isIndexFavorable)
    }

    @Test
    fun dailySummary_compilesOnlyAcceptedRidesAndChecksTargets() {
        val rec1 = RideHistoryRecord(
            id = "1", timestampMs = 1L, dateKey = "2026-11-29", platformName = "Uber",
            fareReais = 20.0, effectiveDistanceKm = 8.0, pickupMeters = 300,
            effectiveDurationMin = 20, passengerRating = 4.95, verdict = Verdict.ACCEPT,
            acceptanceIndex = 100, isIndexFavorable = true, reaisPerKm = 2.5,
            reaisPerHour = 60.0, estimatedFuelCost = 7.36, netProfit = 12.64,
            reasonSummary = "OK", acceptanceStatus = AcceptanceStatus.ACCEPTED
        )
        val rec2 = rec1.copy(id = "2", fareReais = 10.0, acceptanceStatus = AcceptanceStatus.DECLINED)

        val summary = RideHistoryRepository.computeDailySummary("2026-11-29", listOf(rec1, rec2), defaultConfig)
        assertEquals(2, summary.totalOffers)
        assertEquals(1, summary.acceptedCount)
        assertEquals(1, summary.declinedCount)
        assertEquals(20.0, summary.totalGrossReais, 0.01)
        assertEquals(12.64, summary.totalNetProfit, 0.01)
        assertTrue(summary.meetsTargetParameters)
    }
}
