package com.semaforocorridas.app.data

import android.content.Context
import com.semaforocorridas.app.model.FuelType
import com.semaforocorridas.app.model.MetricsConfig
import com.semaforocorridas.app.model.PlatformSelection

class ConfigRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): MetricsConfig {
        return MetricsConfig(
            platformSelection = PlatformSelection.fromKey(prefs.getString(KEY_PLATFORM, PlatformSelection.BOTH.storageKey)),
            carBrand = prefs.getString(KEY_CAR_BRAND, "Hyundai") ?: "Hyundai",
            carModel = prefs.getString(KEY_CAR_MODEL, "Creta") ?: "Creta",
            fuelType = FuelType.fromDisplayName(prefs.getString(KEY_FUEL_TYPE, FuelType.ETANOL.displayName)),
            kmPerLiter = prefs.getFloat(KEY_KM_PER_L, 5.0f).toDouble(),
            fuelPricePerLiter = prefs.getFloat(KEY_FUEL_PRICE, 4.60f).toDouble(),
            minReaisPerKm = prefs.getFloat(KEY_MIN_RS_KM, 1.82f).toDouble(),
            minReaisPerHour = prefs.getFloat(KEY_MIN_RS_H, 40.00f).toDouble(),
            minFare = prefs.getFloat(KEY_MIN_FARE, 0.0f).toDouble(),
            minNetProfit = prefs.getFloat(KEY_MIN_NET_PROFIT, 0.0f).toDouble(),
            minPassengerRating = prefs.getFloat(KEY_MIN_RATING, 4.86f).toDouble(),
            maxPickupMeters = prefs.getInt(KEY_MAX_PICKUP_M, 500),
            includePickupInMetrics = prefs.getBoolean(KEY_INCLUDE_PICKUP, true),
            overlayDurationSeconds = prefs.getInt(KEY_OVERLAY_SECONDS, 8),
            enableAudioAlerts = prefs.getBoolean(KEY_ENABLE_AUDIO, true),
            enableAndroidAutoNotifications = prefs.getBoolean(KEY_ENABLE_AA_NOTIF, true),
            customGreenAudioUri = prefs.getString(KEY_AUDIO_GREEN_URI, "") ?: "",
            customYellowAudioUri = prefs.getString(KEY_AUDIO_YELLOW_URI, "") ?: "",
            customRedAudioUri = prefs.getString(KEY_AUDIO_RED_URI, "") ?: ""
        )
    }

    fun save(config: MetricsConfig) {
        prefs.edit()
            .putString(KEY_PLATFORM, config.platformSelection.storageKey)
            .putString(KEY_CAR_BRAND, config.carBrand)
            .putString(KEY_CAR_MODEL, config.carModel)
            .putString(KEY_FUEL_TYPE, config.fuelType.displayName)
            .putFloat(KEY_KM_PER_L, config.kmPerLiter.toFloat())
            .putFloat(KEY_FUEL_PRICE, config.fuelPricePerLiter.toFloat())
            .putFloat(KEY_MIN_RS_KM, config.minReaisPerKm.toFloat())
            .putFloat(KEY_MIN_RS_H, config.minReaisPerHour.toFloat())
            .putFloat(KEY_MIN_FARE, config.minFare.toFloat())
            .putFloat(KEY_MIN_NET_PROFIT, config.minNetProfit.toFloat())
            .putFloat(KEY_MIN_RATING, config.minPassengerRating.toFloat())
            .putInt(KEY_MAX_PICKUP_M, config.maxPickupMeters)
            .putBoolean(KEY_INCLUDE_PICKUP, config.includePickupInMetrics)
            .putInt(KEY_OVERLAY_SECONDS, config.overlayDurationSeconds.coerceIn(2, 30))
            .putBoolean(KEY_ENABLE_AUDIO, config.enableAudioAlerts)
            .putBoolean(KEY_ENABLE_AA_NOTIF, config.enableAndroidAutoNotifications)
            .putString(KEY_AUDIO_GREEN_URI, config.customGreenAudioUri)
            .putString(KEY_AUDIO_YELLOW_URI, config.customYellowAudioUri)
            .putString(KEY_AUDIO_RED_URI, config.customRedAudioUri)
            .apply()
    }

    fun loadOverlayY(): Int = prefs.getInt(KEY_OVERLAY_Y, 140)

    fun saveOverlayY(y: Int) {
        prefs.edit().putInt(KEY_OVERLAY_Y, y).apply()
    }

    fun loadLastSeenVersion(): String = prefs.getString(KEY_LAST_SEEN_VERSION, "") ?: ""

    fun saveLastSeenVersion(version: String) {
        prefs.edit().putString(KEY_LAST_SEEN_VERSION, version).apply()
    }

    fun savePendingReleaseNotes(version: String, notes: String) {
        prefs.edit()
            .putString(KEY_PENDING_NOTES_VERSION, version)
            .putString(KEY_PENDING_NOTES_BODY, notes)
            .apply()
    }

    fun loadPendingReleaseNotes(currentVersion: String): String? {
        val savedVer = prefs.getString(KEY_PENDING_NOTES_VERSION, "") ?: ""
        val cleanSaved = savedVer.removePrefix("v").removePrefix("V")
        val cleanCurrent = currentVersion.removePrefix("v").removePrefix("V")
        if (cleanSaved.isNotEmpty() && cleanSaved == cleanCurrent) {
            return prefs.getString(KEY_PENDING_NOTES_BODY, null)?.takeIf { it.isNotBlank() }
        }
        return null
    }

    companion object {
        private const val PREFS_NAME = "semaforo_corridas_prefs"
        private const val KEY_PLATFORM = "platform_selection"
        private const val KEY_CAR_BRAND = "car_brand"
        private const val KEY_CAR_MODEL = "car_model"
        private const val KEY_FUEL_TYPE = "fuel_type"
        private const val KEY_KM_PER_L = "km_per_l"
        private const val KEY_FUEL_PRICE = "fuel_price"
        private const val KEY_MIN_RS_KM = "min_rs_km"
        private const val KEY_MIN_RS_H = "min_rs_h"
        private const val KEY_MIN_FARE = "min_fare"
        private const val KEY_MIN_NET_PROFIT = "min_net_profit"
        private const val KEY_MIN_RATING = "min_rating"
        private const val KEY_MAX_PICKUP_M = "max_pickup_m"
        private const val KEY_INCLUDE_PICKUP = "include_pickup"
        private const val KEY_OVERLAY_SECONDS = "overlay_seconds"
        private const val KEY_ENABLE_AUDIO = "enable_audio"
        private const val KEY_ENABLE_AA_NOTIF = "enable_aa_notif"
        private const val KEY_AUDIO_GREEN_URI = "audio_green_uri"
        private const val KEY_AUDIO_YELLOW_URI = "audio_yellow_uri"
        private const val KEY_AUDIO_RED_URI = "audio_red_uri"
        private const val KEY_OVERLAY_Y = "overlay_y"
        private const val KEY_LAST_SEEN_VERSION = "last_seen_version"
        private const val KEY_PENDING_NOTES_VERSION = "pending_notes_version"
        private const val KEY_PENDING_NOTES_BODY = "pending_notes_body"
    }
}
