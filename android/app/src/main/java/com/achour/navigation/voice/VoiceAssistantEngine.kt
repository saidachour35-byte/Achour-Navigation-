package com.achour.navigation.voice

import android.content.Context
import android.util.Log

data class ParsedVoiceAddress(
    val rawText: String,
    val street: String,
    val houseNumber: String?,
    val city: String,
    val country: String?
)

enum class AssistantIntent {
    NAVIGATE_ADDRESS,
    QUERY_REMAINING,
    FIND_FUEL,
    AVOID_HIGHWAYS,
    RECALCULATE_ROUTE,
    CONFIRM_ACTION,
    CANCEL_ACTION,
    UNKNOWN
}

data class AssistantResponse(
    val spokenText: String,
    val intent: AssistantIntent,
    val parsedAddress: ParsedVoiceAddress? = null,
    val requiresConfirmation: Boolean = false
)

/**
 * Native Offline Voice Assistant & Dialog Engine for Achour Navigation.
 * Supports: Arabic, German, English, Turkish.
 * Handles address parsing, conversational confirmation, and in-drive navigation queries.
 */
class VoiceAssistantEngine(
    private val context: Context,
    private val voiceGuidance: VoiceGuidanceService
) {
    companion object {
        const val TAG = "AchourVoiceAssistant"
    }

    private var currentLanguage = "ar"
    private var pendingIntent: AssistantIntent? = null
    private var pendingAddress: ParsedVoiceAddress? = null

    fun setLanguage(langCode: String) {
        this.currentLanguage = langCode
    }

    /**
     * Parses spoken input and generates an intelligent voice dialog response.
     */
    fun processSpokenText(spokenText: String, remainingDistance: String = "14 كم", remainingTime: String = "18 دقيقة"): AssistantResponse {
        val trimmed = spokenText.trim()
        val lower = trimmed.lowercase()

        // 1. Handle Dialog Confirmations
        if (pendingIntent != null) {
            if (isAffirmative(lower)) {
                val executedIntent = pendingIntent!!
                val addr = pendingAddress
                pendingIntent = null
                pendingAddress = null

                val reply = when (currentLanguage) {
                    "de" -> "Verstanden. Navigation wird gestartet."
                    "tr" -> "Anlaşıldı. Navigasyon başlatılıyor."
                    "en" -> "Understood. Starting navigation."
                    else -> "تم التأكيد بنجاح. جارٍ بدء الملاحة."
                }
                voiceGuidance.speakArrival() // triggers TTS
                return AssistantResponse(reply, executedIntent, addr, false)
            } else if (isNegative(lower)) {
                pendingIntent = null
                pendingAddress = null
                val reply = when (currentLanguage) {
                    "de" -> "Aktion abgebrochen. Wie kann ich helfen?"
                    "tr" -> "İşlem iptal edildi."
                    "en" -> "Action cancelled. How can I help?"
                    else -> "تم إلغاء الأمر. كيف يمكنني مساعدتك؟"
                }
                return AssistantResponse(reply, AssistantIntent.CANCEL_ACTION, null, false)
            }
        }

        // 2. Query remaining time/distance
        if (matchesRemaining(lower)) {
            val reply = when (currentLanguage) {
                "de" -> "Reststrecke beträgt $remainingDistance, verbleibende Fahrzeit $remainingTime."
                "tr" -> "Kalan mesafe $remainingDistance, tahmini süre $remainingTime."
                "en" -> "Remaining distance is $remainingDistance with about $remainingTime left."
                else -> "المسافة المتبقية حتى الوصول هي $remainingDistance، والوقت المقدر $remainingTime."
            }
            return AssistantResponse(reply, AssistantIntent.QUERY_REMAINING, null, false)
        }

        // 3. Search fuel station
        if (matchesFuel(lower)) {
            pendingIntent = AssistantIntent.FIND_FUEL
            val reply = when (currentLanguage) {
                "de" -> "Nächste Tankstelle in 1.2 km gefunden. Als Zwischenstopp hinzufügen?"
                "tr" -> "En yakın benzinlik 1.2 km mesafede bulundu. Rotaya eklensin mi?"
                "en" -> "Nearest gas station found in 1.2 km. Add as waypoint?"
                else -> "تم العثور على محطة وقود على بعد 1.2 كم. هل ترغب في التوجه إليها؟"
            }
            return AssistantResponse(reply, AssistantIntent.FIND_FUEL, null, true)
        }

        // 4. Avoid highways
        if (matchesAvoidHighways(lower)) {
            pendingIntent = AssistantIntent.AVOID_HIGHWAYS
            val reply = when (currentLanguage) {
                "de" -> "Autobahnen werden vermieden. Route neu berechnen?"
                "tr" -> "Otobanlar devre dışı bırakıldı. Yeni rota hesaplansın mı?"
                "en" -> "Highways will be avoided. Recalculate route?"
                else -> "تم تفعيل تجنب الطرق السريعة. هل ترغب في إعادة حساب المسار؟"
            }
            return AssistantResponse(reply, AssistantIntent.AVOID_HIGHWAYS, null, true)
        }

        // 5. Recalculate route
        if (matchesRecalculate(lower)) {
            val reply = when (currentLanguage) {
                "de" -> "Route wird neu berechnet."
                "tr" -> "Rota yeniden hesaplanıyor."
                "en" -> "Recalculating route now."
                else -> "جارٍ إعادة حساب المسار الآن."
            }
            return AssistantResponse(reply, AssistantIntent.RECALCULATE_ROUTE, null, false)
        }

        // 6. Parse Full Address (e.g. "Mainstraße 5, Dormagen, Deutschland")
        val parsed = parseAddress(trimmed)
        if (parsed.street.isNotBlank() && (parsed.city.isNotBlank() || parsed.houseNumber != null)) {
            pendingIntent = AssistantIntent.NAVIGATE_ADDRESS
            pendingAddress = parsed

            val reply = when (currentLanguage) {
                "de" -> "Möchten Sie die Navigation nach ${parsed.street} ${parsed.houseNumber ?: ""} in ${parsed.city} starten?"
                "tr" -> "${parsed.city} konumundaki ${parsed.street} adresine rota başlatılsın mı?"
                "en" -> "Start navigation to ${parsed.street} ${parsed.houseNumber ?: ""} in ${parsed.city}?"
                else -> "هل ترغب في بدء الملاحة إلى ${parsed.street} ${parsed.houseNumber ?: ""} في ${parsed.city}؟ قل نعم للتأكيد."
            }
            return AssistantResponse(reply, AssistantIntent.NAVIGATE_ADDRESS, parsed, true)
        }

        // Fallback clarification
        val clarify = when (currentLanguage) {
            "de" -> "Entschuldigung, ich habe die Adresse nicht verstanden. Bitte Straße und Stadt nennen."
            "tr" -> "Adresi tam anlayamadım. Lütfen sokak ve şehir adını söyleyin."
            "en" -> "I didn't catch the address clearly. Please specify the street and city."
            else -> "عفواً، لم أتبين العنوان بدقة. يرجى ذكر اسم الشارع والمدينة بوضوح."
        }
        return AssistantResponse(clarify, AssistantIntent.UNKNOWN, null, false)
    }

    private fun parseAddress(text: String): ParsedVoiceAddress {
        val parts = text.split(",", "،").map { it.trim() }
        var street = ""
        var number: String? = null
        var city = ""
        var country: String? = null

        if (parts.size >= 2) {
            val streetPart = parts[0]
            val numRegex = Regex("(\\d+)")
            val match = numRegex.find(streetPart)
            if (match != null) {
                number = match.value
                street = streetPart.replace(match.value, "").trim()
            } else {
                street = streetPart
            }
            city = parts[1]
            if (parts.size >= 3) {
                country = parts[2]
            }
        } else {
            street = text
            city = "المدينة"
        }

        return ParsedVoiceAddress(text, street, number, city, country)
    }

    private fun isAffirmative(text: String) = Regex("^(نعم|أجل|تأكيد|ابدأ|ja|yes|start|evet|onayla)").containsMatchIn(text)
    private fun isNegative(text: String) = Regex("^(لا|كلا|إلغاء|nein|cancel|abbrechen|hayır|iptal)").containsMatchIn(text)
    private fun matchesRemaining(text: String) = Regex("(كم بقي|المسافة المتبقية|wie weit|how far|ne kadar)").containsMatchIn(text)
    private fun matchesFuel(text: String) = Regex("(محطة وقود|بنزين|tankstelle|fuel|gas station|benzinlik)").containsMatchIn(text)
    private fun matchesAvoidHighways(text: String) = Regex("(تجنب الطرق السريعة|autobahn vermeiden|avoid highway|otoban)").containsMatchIn(text)
    private fun matchesRecalculate(text: String) = Regex("(أعد حساب|neu berechnen|recalculate|yeniden hesapla)").containsMatchIn(text)
}
