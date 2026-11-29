package com.semaforocorridas.app.model

enum class PlatformSelection(val storageKey: String) {
    UBER("UBER"),
    NINETY_NINE("99"),
    BOTH("BOTH");

    fun allows(platform: RidePlatform): Boolean = when (this) {
        UBER -> platform == RidePlatform.UBER
        NINETY_NINE -> platform == RidePlatform.NINETY_NINE
        BOTH -> platform == RidePlatform.UBER || platform == RidePlatform.NINETY_NINE
    }

    companion object {
        fun fromKey(key: String?): PlatformSelection {
            return entries.firstOrNull { it.storageKey == key } ?: BOTH
        }
    }
}

data class MetricsConfig(
    val platformSelection: PlatformSelection = PlatformSelection.BOTH,
    val carBrand: String = "Hyundai",
    val carModel: String = "Creta",
    val fuelType: FuelType = FuelType.ETANOL,
    val kmPerLiter: Double = 5.0,
    val fuelPricePerLiter: Double = 4.60,
    val minReaisPerKm: Double = 1.82,
    val minReaisPerHour: Double = 40.00,
    val minFare: Double = 0.0,
    val minNetProfit: Double = 0.0,
    val minPassengerRating: Double = 4.86,
    val maxPickupMeters: Int = 500,
    val includePickupInMetrics: Boolean = true,
    val overlayDurationSeconds: Int = 8,
    val enableAudioAlerts: Boolean = true,
    val enableAndroidAutoNotifications: Boolean = true,
    val customGreenAudioUri: String = "",
    val customYellowAudioUri: String = "",
    val customRedAudioUri: String = ""
) {
    val fuelCostPerKm: Double
        get() = if (kmPerLiter > 0.0) fuelPricePerLiter / kmPerLiter else 0.0
}
