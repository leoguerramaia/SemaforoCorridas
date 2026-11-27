package com.semaforocorridas.app.model

enum class RidePlatform(val displayName: String) {
    UBER("Uber"),
    NINETY_NINE("99"),
    UNKNOWN("App")
}

data class RideOffer(
    val platform: RidePlatform,
    val fareReais: Double,
    val pickupDistanceKm: Double,
    val tripDistanceKm: Double,
    val pickupDurationMin: Int,
    val tripDurationMin: Int,
    val passengerRating: Double?,
    val rawSnippet: String = ""
) {
    val pickupMeters: Int
        get() = (pickupDistanceKm * 1000.0).toInt()
}
