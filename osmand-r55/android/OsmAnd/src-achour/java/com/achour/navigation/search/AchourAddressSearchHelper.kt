package com.achour.navigation.search

import java.util.Locale

data class ParsedAddressQuery(
    val rawQuery: String,
    val street: String,
    val houseNumber: String?,
    val postalCode: String?,
    val city: String?
) {
    val hasCityConstraint: Boolean
        get() = !city.isNullOrBlank() || !postalCode.isNullOrBlank()

    /**
     * Clean query string forwarded to OsmAnd's offline SearchUICore so street + house number +
     * city are processed cleanly without trailing punctuation noise.
     */
    val normalizedCoreQuery: String
        get() {
            val parts = mutableListOf<String>()
            if (street.isNotBlank()) parts.add(street)
            if (!houseNumber.isNullOrBlank()) parts.add(houseNumber)
            if (!postalCode.isNullOrBlank()) parts.add(postalCode)
            if (!city.isNullOrBlank()) parts.add(city)
            return if (parts.isNotEmpty()) parts.joinToString(" ") else rawQuery.trim()
        }
}

/**
 * Shared structured address parser, city-scoping filter, ranking engine, and full-address
 * formatter used identically by BOTH text search (`AchourSearchSheet`) and voice search
 * (`AchourVoiceCommandController`).
 */
object AchourAddressSearchHelper {

    private val POSTAL_RE = Regex("""\b(\d{5})\b""")
    private val HOUSE_SUFFIX_RE = Regex("""^(.+?)\s+(\d{1,4}[a-zA-Z]?)$""")
    private val HOUSE_NUMBER_ONLY_RE = Regex("""^\d{1,4}[a-zA-Z]?$""")

    /**
     * Normalizes German/Arabic/Turkish diacritics & punctuation for reliable comparison.
     */
    fun normalize(raw: String): String {
        val noDiacritics = raw.replace(Regex("[\u064B-\u065F\u0670]"), "")
        val folded = buildString(noDiacritics.length) {
            for (ch in noDiacritics.lowercase(Locale.ROOT)) {
                append(
                    when (ch) {
                        'أ', 'إ', 'آ' -> 'a'
                        'ة' -> 'ه'
                        'ى' -> 'ي'
                        'ı' -> 'i'
                        'ş' -> 's'
                        'ğ' -> 'g'
                        'ç' -> 'c'
                        'ö' -> 'o'
                        'ü' -> 'u'
                        'ß' -> "ss"
                        else -> ch
                    }
                )
            }
        }
        return folded
            .replace(Regex("""[.,!?;:،؟»«"'„“()\[\]/\\-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /**
     * Parses inputs such as:
     *  - "Hauptstraße 12, 40213 Düsseldorf"
     *  - "Königsallee 27 Düsseldorf"
     *  - "Düsseldorf, Hauptstraße 12"
     *  - "40213 Düsseldorf"
     *  - explicit [cityFilter] provided by the user in the UI
     */
    fun parseQuery(rawInput: String, explicitCityFilter: String = ""): ParsedAddressQuery {
        val trimmed = rawInput.trim()
        val explicitCity = explicitCityFilter.trim().takeIf { it.length >= 2 }

        // Extract explicit postal code (5 digits, standard in DE/FR/TR/etc.)
        val postalFromQuery = POSTAL_RE.find(trimmed)?.groupValues?.getOrNull(1)
        val explicitPostal = explicitCity?.let { POSTAL_RE.find(it)?.groupValues?.getOrNull(1) }
        val postalCode = explicitPostal ?: postalFromQuery

        // Remove commas into parts if user used structured comma format
        val commaParts = trimmed.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        var streetPart = trimmed
        var detectedCity: String? = null

        if (commaParts.size >= 2) {
            val first = commaParts[0]
            val second = commaParts[1]
            val firstHasDigit = first.any { it.isDigit() }
            val secondHasDigit = second.any { it.isDigit() }
            if (secondHasDigit && !firstHasDigit && !POSTAL_RE.containsMatchIn(second)) {
                // "Düsseldorf, Hauptstraße 12"
                detectedCity = first
                streetPart = commaParts.drop(1).joinToString(" ")
            } else {
                // "Hauptstraße 12, 40213 Düsseldorf"
                streetPart = first
                detectedCity = second.replace(POSTAL_RE, "").trim().takeIf { it.length >= 2 }
            }
        } else if (postalFromQuery != null) {
            // "Hauptstraße 12 40213 Düsseldorf" or "40213 Düsseldorf Hauptstraße 12"
            val idx = trimmed.indexOf(postalFromQuery)
            val before = trimmed.substring(0, idx).trim()
            val after = trimmed.substring(idx + postalFromQuery.length).trim()
            if (before.isNotEmpty() && after.isNotEmpty()) {
                streetPart = before
                detectedCity = after.takeIf { it.length >= 2 }
            } else if (after.isNotEmpty()) {
                // "40213 Düsseldorf"
                detectedCity = after.takeIf { it.length >= 2 }
                streetPart = ""
            }
        }

        // Clean explicit city filter out of street text if user typed it in both places
        val finalCity = explicitCity
            ?.replace(POSTAL_RE, "")
            ?.trim()
            ?.takeIf { it.length >= 2 }
            ?: detectedCity

        // Split trailing house number from street part
        var houseNumber: String? = null
        val cleanedStreet = streetPart.replace(POSTAL_RE, "").trim()
        val houseMatch = HOUSE_SUFFIX_RE.matchEntire(cleanedStreet)
        val finalStreet = if (houseMatch != null) {
            houseNumber = houseMatch.groupValues[2]
            houseMatch.groupValues[1].trim()
        } else {
            cleanedStreet
        }

        return ParsedAddressQuery(
            rawQuery = trimmed,
            street = finalStreet,
            houseNumber = houseNumber,
            postalCode = postalCode,
            city = finalCity
        )
    }

    /**
     * Checks whether a search candidate belongs to the requested city / postal code scope.
     * Prevents unrelated cities with identical street names from leaking into results.
     */
    fun matchesCityScope(
        parsed: ParsedAddressQuery,
        candidateTitle: String,
        candidateSubtitle: String,
        candidateCity: String?
    ): Boolean {
        if (!parsed.hasCityConstraint) return true

        val cityHaystack = normalize(
            listOfNotNull(candidateCity, candidateSubtitle, candidateTitle).joinToString(" ")
        )

        val cityOk = parsed.city?.let { reqCity ->
            val normCity = normalize(reqCity)
            normCity.length < 2 || cityHaystack.contains(normCity)
        } ?: true

        val postalOk = parsed.postalCode?.let { reqPostal ->
            cityHaystack.contains(reqPostal) || !candidateSubtitle.contains(Regex("""\b\d{5}\b"""))
        } ?: true

        return cityOk && postalOk
    }

    /**
     * Computes a deterministic relevance score so exact street + house number + city matches
     * always rank above generic or distant results.
     */
    fun scoreCandidate(
        parsed: ParsedAddressQuery,
        title: String,
        subtitle: String,
        cityName: String?,
        isHouseObject: Boolean,
        isStreetObject: Boolean,
        isSavedPlace: Boolean,
        distanceMeters: Double
    ): Int {
        var score = 0
        if (isSavedPlace) score += 200

        val normTitle = normalize(title)
        val normSub = normalize(subtitle)
        val normCity = normalize(cityName.orEmpty())
        val normStreet = normalize(parsed.street)

        if (normStreet.isNotEmpty()) {
            when {
                normTitle == normStreet -> score += 120
                normTitle.startsWith(normStreet) -> score += 90
                normTitle.contains(normStreet) -> score += 60
                normSub.contains(normStreet) -> score += 25
            }
        }

        if (!parsed.houseNumber.isNullOrBlank()) {
            val hn = normalize(parsed.houseNumber)
            val hasExactHouse = Regex("""\b${Regex.escape(hn)}\b""").containsMatchIn(normTitle) ||
                Regex("""\b${Regex.escape(hn)}\b""").containsMatchIn(normSub)
            if (hasExactHouse) score += 110
            if (isHouseObject) score += 45
        } else if (isStreetObject) {
            score += 20
        }

        if (!parsed.city.isNullOrBlank()) {
            val c = normalize(parsed.city)
            when {
                normCity == c -> score += 140
                normCity.contains(c) -> score += 100
                normSub.contains(c) -> score += 70
                else -> score -= 250 // Heavily penalize wrong city
            }
        }

        if (!parsed.postalCode.isNullOrBlank()) {
            if (normSub.contains(parsed.postalCode) || normTitle.contains(parsed.postalCode)) {
                score += 90
            }
        }

        // Mild proximity tie-breaker (up to +30 pts within 100 km)
        if (!distanceMeters.isNaN() && distanceMeters >= 0.0) {
            val km = distanceMeters / 1000.0
            score += (30.0 - (km / 3.5)).coerceIn(0.0, 30.0).toInt()
        }

        return score
    }

    /**
     * Prevents bare house numbers (e.g. "12") from appearing detached from their street name.
     */
    fun buildDisplayTitle(rawName: String?, streetName: String?, relatedObjectName: String?): String {
        val name = rawName?.trim().orEmpty()
        val street = streetName?.trim().orEmpty()
        val related = relatedObjectName?.trim().orEmpty()
        if (name.isEmpty()) return street.ifEmpty { related }

        if (HOUSE_NUMBER_ONLY_RE.matches(name)) {
            val prefix = street.ifEmpty { related }
            if (prefix.isNotEmpty() && !prefix.contains(name)) {
                return "$prefix $name"
            }
        }
        return name
    }

    /**
     * Formats the full address string stored in history and favourites so street, house number,
     * postal code, and city are always preserved together (never just the short name).
     */
    fun buildFullAddress(title: String, subtitle: String): String {
        val cleanTitle = title.trim()
        val cleanSub = subtitle.trim()
        return when {
            cleanTitle.isEmpty() -> cleanSub
            cleanSub.isEmpty() -> cleanTitle
            cleanSub.contains(cleanTitle, ignoreCase = true) -> cleanSub
            cleanTitle.contains(cleanSub, ignoreCase = true) -> cleanTitle
            else -> "$cleanTitle, $cleanSub"
        }
    }
}
