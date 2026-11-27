package com.semaforocorridas.app.engine

import com.semaforocorridas.app.model.RideOffer
import com.semaforocorridas.app.model.RidePlatform

/**
 * Parser ultrarrápido (< 5 ms) para textos capturados da tela do Uber Motorista
 * e 99 Motorista em Português (Brasil).
 *
 * Todas as expressões regulares são pré-compiladas para evitar alocações em tempo real.
 */
object RideOfferParser {

    private val FARE_REGEX = Regex("""R\$\s*(\d{1,4}(?:[.,]\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val DISTANCE_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m)\b""", RegexOption.IGNORE_CASE)
    private val DURATION_REGEX = Regex(
        """(?:(\d+)\s*h(?:oras?)?\s*(?:(\d+)\s*min(?:utos?)?)?)|(?:(\d+)\s*min(?:utos?)?\b)""",
        RegexOption.IGNORE_CASE
    )
    private val RATING_WITH_STAR_REGEX = Regex("""[★⭐]\s*([1-5][.,]\d{1,2})|([1-5][.,]\d{1,2})\s*[★⭐]""")
    private val STANDALONE_RATING_REGEX = Regex("""^([1-5][.,]\d{2})(?:\s*\(\d+\))?$""")

    private val OFFER_HINT_KEYWORDS = listOf(
        "aceitar", "tenho interesse", "confirmar", "toque", "viagem", "corrida", "distância", "embarque", "min", "km", "uberx", "comfort", "black", "pop", "99pop", "exclusivo", "moto", "est. de"
    )

    fun detectPlatform(packageName: String?): RidePlatform {
        val pkg = packageName?.lowercase() ?: return RidePlatform.UNKNOWN
        return when {
            pkg.contains("ubercab.driver") -> RidePlatform.UBER
            pkg.contains("taxis99") || pkg.contains("app99") || pkg.contains("didi") -> RidePlatform.NINETY_NINE
            else -> RidePlatform.UNKNOWN
        }
    }

    fun parse(rawLines: List<String>, platform: RidePlatform): RideOffer? {
        if (rawLines.isEmpty()) return null

        val lines = rawLines.map {
            it.replace('\u00A0', ' ')
                .replace('\u202F', ' ')
                .replace('\n', ' ')
                .trim()
        }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val joinedLower = lines.joinToString(" ").lowercase()
        val hasOfferHint = OFFER_HINT_KEYWORDS.any { joinedLower.contains(it) }
        if (!hasOfferHint) return null

        var fare: Double? = null
        val distancesKm = mutableListOf<Double>()
        val durationsMin = mutableListOf<Int>()
        var rating: Double? = null

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (fare == null && !line.contains("/km", ignoreCase = true)) {
                val fareMatch = FARE_REGEX.find(line)
                if (fareMatch != null) {
                    val parsedFare = parsePtBrDouble(fareMatch.groupValues[1])
                    if (parsedFare != null && parsedFare in 3.0..2000.0) {
                        fare = parsedFare
                    }
                }
            }

            for (match in DISTANCE_REGEX.findAll(line)) {
                val value = parsePtBrDouble(match.groupValues[1]) ?: continue
                val unit = match.groupValues[2].lowercase()
                val km = if (unit == "m") value / 1000.0 else value
                if (km > 0.0 && km < 500.0) {
                    distancesKm.add(km)
                }
            }

            for (match in DURATION_REGEX.findAll(line)) {
                val hours = match.groupValues[1].toIntOrNull()
                val minsAfterHours = match.groupValues[2].toIntOrNull()
                val onlyMins = match.groupValues[3].toIntOrNull()
                val totalMin = when {
                    hours != null -> hours * 60 + (minsAfterHours ?: 0)
                    onlyMins != null -> onlyMins
                    else -> 0
                }
                if (totalMin in 1..600) {
                    durationsMin.add(totalMin)
                }
            }

            if (rating == null) {
                val starMatch = RATING_WITH_STAR_REGEX.find(line)
                if (starMatch != null) {
                    val raw = starMatch.groupValues[1].ifEmpty { starMatch.groupValues[2] }
                    rating = parsePtBrDouble(raw)?.takeIf { it in 1.0..5.0 }
                } else if (!line.contains("R$", ignoreCase = true) &&
                    !line.contains("km", ignoreCase = true) &&
                    !line.contains("min", ignoreCase = true)
                ) {
                    val standaloneMatch = STANDALONE_RATING_REGEX.find(line)
                    if (standaloneMatch != null) {
                        rating = parsePtBrDouble(standaloneMatch.groupValues[1])?.takeIf { it in 1.0..5.0 }
                    }
                }
            }
        }

        val validFare = fare ?: return null
        if (distancesKm.isEmpty()) return null

        val (pickupKm, tripKm) = if (distancesKm.size >= 2) {
            distancesKm[0] to distancesKm[1]
        } else {
            0.0 to distancesKm[0]
        }

        val (pickupMin, tripMin) = when {
            durationsMin.size >= 2 -> durationsMin[0] to durationsMin[1]
            durationsMin.size == 1 -> 0 to durationsMin[0]
            else -> 0 to 0
        }

        return RideOffer(
            platform = platform,
            fareReais = validFare,
            pickupDistanceKm = pickupKm,
            tripDistanceKm = tripKm,
            pickupDurationMin = pickupMin,
            tripDurationMin = tripMin,
            passengerRating = rating,
            rawSnippet = lines.take(8).joinToString(" | ")
        )
    }

    private fun parsePtBrDouble(raw: String): Double? {
        return raw.replace(",", ".").toDoubleOrNull()
    }
}
