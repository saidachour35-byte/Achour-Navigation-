package com.achour.navigation.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.util.Log
import com.achour.navigation.routing.AchourRoutingEngine.ManeuverStep
import com.achour.navigation.routing.AchourRoutingEngine.ManeuverType
import java.util.*

/**
 * Multilingual Voice Guidance Service
 * Supports: Arabic, English, German, Turkish.
 * Handles automotive audio ducking so car music lowers volume automatically
 * during turn announcements.
 */
class VoiceGuidanceService(private val context: Context) : TextToSpeech.OnInitListener {

    companion object {
        const val TAG = "AchourVoice"
    }

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var currentLanguage = "ar" // "ar", "en", "de", "tr"
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    init {
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = true
            setLanguage(currentLanguage)
            Log.i(TAG, "TTS initialized successfully.")
        } else {
            Log.e(TAG, "TTS initialization failed.")
        }
    }

    fun setLanguage(langCode: String) {
        currentLanguage = langCode
        if (!isTtsReady || tts == null) return

        val locale = when (langCode.lowercase()) {
            "ar" -> Locale("ar")
            "de" -> Locale.GERMAN
            "tr" -> Locale("tr", "TR")
            else -> Locale.ENGLISH
        }

        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Log.w(TAG, "Language $langCode missing offline data or not supported.")
        }
    }

    fun speakManeuver(step: ManeuverStep, distanceMeters: Double) {
        val message = formatManeuverSpeech(step, distanceMeters)
        speak(message)
    }

    fun speakRecalculating() {
        val message = when (currentLanguage) {
            "ar" -> "جارٍ إعادة حساب المسار"
            "de" -> "Route wird neu berechnet"
            "tr" -> "Rota yeniden hesaplanıyor"
            else -> "Recalculating route"
        }
        speak(message)
    }

    fun speakArrival() {
        val message = when (currentLanguage) {
            "ar" -> "لقد وصلت إلى وجهتك"
            "de" -> "Sie haben Ihr Ziel erreicht"
            "tr" -> "Hedefinize ulaştınız"
            else -> "You have arrived at your destination"
        }
        speak(message)
    }

    private fun speak(text: String) {
        if (!isTtsReady || tts == null) return

        requestCarAudioDucking()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "AchourNavPrompt")
        } else {
            @Suppress("DEPRECATION")
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null)
        }
    }

    /**
     * Ducks (lowers) car stereo music while navigation announces instructions.
     */
    private fun requestCarAudioDucking() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .build()
            audioManager.requestAudioFocus(focusRequest)
        }
    }

    private fun formatManeuverSpeech(step: ManeuverStep, distanceMeters: Double): String {
        val roundedDist = ((distanceMeters / 50.0).toInt() * 50).coerceAtLeast(50)
        val street = if (step.streetName.isNotBlank()) step.streetName else ""

        return when (currentLanguage) {
            "ar" -> {
                val maneuverAr = when (step.type) {
                    ManeuverType.TURN_LEFT -> "انعطف يساراً"
                    ManeuverType.TURN_RIGHT -> "انعطف يميناً"
                    ManeuverType.TURN_SLIGHT_LEFT -> "اتجه قليلاً إلى اليسار"
                    ManeuverType.TURN_SLIGHT_RIGHT -> "اتجه قليلاً إلى اليمين"
                    ManeuverType.ROUNDABOUT_ENTER -> "ادخل الدوار"
                    ManeuverType.HIGHWAY_EXIT -> "اسلك المخرج"
                    ManeuverType.U_TURN -> "قم بالدوران للخلف"
                    else -> "تابع السير إلى الأمام"
                }
                if (distanceMeters < 30) {
                    "الآن $maneuverAr ${if (street.isNotBlank()) "إلى $street" else ""}"
                } else {
                    "بعد $roundedDist متر، $maneuverAr ${if (street.isNotBlank()) "إلى $street" else ""}"
                }
            }
            "de" -> {
                val maneuverDe = when (step.type) {
                    ManeuverType.TURN_LEFT -> "links abbiegen"
                    ManeuverType.TURN_RIGHT -> "rechts abbiegen"
                    ManeuverType.TURN_SLIGHT_LEFT -> "halb links abbiegen"
                    ManeuverType.TURN_SLIGHT_RIGHT -> "halb rechts abbiegen"
                    ManeuverType.ROUNDABOUT_ENTER -> "in den Kreisverkehr einfahren"
                    ManeuverType.HIGHWAY_EXIT -> "die Ausfahrt nehmen"
                    ManeuverType.U_TURN -> "bitte wenden"
                    else -> "geradeaus weiterfahren"
                }
                if (distanceMeters < 30) {
                    "Jetzt $maneuverDe ${if (street.isNotBlank()) "auf $street" else ""}"
                } else {
                    "In $roundedDist Metern $maneuverDe ${if (street.isNotBlank()) "auf $street" else ""}"
                }
            }
            "tr" -> {
                val maneuverTr = when (step.type) {
                    ManeuverType.TURN_LEFT -> "sola dönün"
                    ManeuverType.TURN_RIGHT -> "sağa dönün"
                    ManeuverType.TURN_SLIGHT_LEFT -> "hafif sola dönün"
                    ManeuverType.TURN_SLIGHT_RIGHT -> "hafif sağa dönün"
                    ManeuverType.ROUNDABOUT_ENTER -> "dönel kavşağa girin"
                    ManeuverType.HIGHWAY_EXIT -> "çıkışı kullanın"
                    ManeuverType.U_TURN -> "U dönüşü yapın"
                    else -> "düz devam edin"
                }
                if (distanceMeters < 30) {
                    "Şimdi $maneuverTr ${if (street.isNotBlank()) "$street yönüne" else ""}"
                } else {
                    "$roundedDist metre sonra $maneuverTr ${if (street.isNotBlank()) "$street yönüne" else ""}"
                }
            }
            else -> {
                val maneuverEn = when (step.type) {
                    ManeuverType.TURN_LEFT -> "turn left"
                    ManeuverType.TURN_RIGHT -> "turn right"
                    ManeuverType.TURN_SLIGHT_LEFT -> "keep slightly left"
                    ManeuverType.TURN_SLIGHT_RIGHT -> "keep slightly right"
                    ManeuverType.ROUNDABOUT_ENTER -> "enter the roundabout"
                    ManeuverType.HIGHWAY_EXIT -> "take the exit"
                    ManeuverType.U_TURN -> "make a U-turn"
                    else -> "continue straight"
                }
                if (distanceMeters < 30) {
                    "Now $maneuverEn ${if (street.isNotBlank()) "onto $street" else ""}"
                } else {
                    "In $roundedDist meters, $maneuverEn ${if (street.isNotBlank()) "onto $street" else ""}"
                }
            }
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
