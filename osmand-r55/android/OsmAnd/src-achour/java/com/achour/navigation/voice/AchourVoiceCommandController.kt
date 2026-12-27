package com.achour.navigation.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.achour.navigation.AchourVoiceHelper
import net.osmand.ResultMatcher
import net.osmand.data.LatLon
import net.osmand.data.PointDescription
import net.osmand.plus.OsmAndTaskManager
import net.osmand.plus.OsmandApplication
import net.osmand.plus.activities.MapActivity
import net.osmand.plus.settings.backend.ApplicationMode
import net.osmand.search.core.ObjectType
import net.osmand.search.core.SearchResult
import java.util.Locale

enum class VoiceUiState {
    HIDDEN,
    LISTENING,
    SEARCHING,
    CONFIRM_DESTINATION,
    ERROR
}

data class VoiceDestinationCandidate(
    val title: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
    val fromOfflineOsmAnd: Boolean
)

/**
 * In-map native Android SpeechRecognizer controller wired directly to OsmAnd r5.5's
 * QuickSearchHelper + TargetPointsHelper + MapActions. Never navigates away from MapActivity.
 */
class AchourVoiceCommandController(
    private val mapActivity: MapActivity
) {
    companion object {
        const val REQ_RECORD_AUDIO = 9412
    }

    private val app: OsmandApplication = mapActivity.application as OsmandApplication
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    var uiState by mutableStateOf(VoiceUiState.HIDDEN)
        private set
    var recognizedText by mutableStateOf("")
        private set
    var statusMessage by mutableStateOf("")
        private set
    var candidates by mutableStateOf<List<VoiceDestinationCandidate>>(emptyList())
        private set
    var selectedCandidate by mutableStateOf<VoiceDestinationCandidate?>(null)
        private set
    var awaitingAudioPermission by mutableStateOf(false)
        private set

    fun currentLang(): String {
        val pref = app.settings.PREFERRED_LOCALE.get()
        return AchourVoiceHelper.normalizeLang(pref?.ifBlank { Locale.getDefault().language } ?: Locale.getDefault().language)
    }

    fun openAndListen() {
        val lang = currentLang()
        recognizedText = ""
        candidates = emptyList()
        selectedCandidate = null

        if (ContextCompat.checkSelfPermission(mapActivity, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            awaitingAudioPermission = true
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "يرجى منح صلاحية الميكروفون للاستماع إلى أمرك الصوتي.",
                de = "Bitte Mikrofon-Berechtigung erteilen, um Sprachbefehle zu nutzen.",
                tr = "Sesli komutlar için lütfen mikrofon izni verin.",
                en = "Please grant microphone permission to use voice commands."
            )
            ActivityCompat.requestPermissions(
                mapActivity,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQ_RECORD_AUDIO
            )
            return
        }
        awaitingAudioPermission = false

        if (!SpeechRecognizer.isRecognitionAvailable(mapActivity)) {
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "خدمة التعرف الصوتي غير متوفرة على هذا الجهاز. يمكنك كتابة الوجهة أدناه مباشرة.",
                de = "Spracherkennung ist auf diesem Gerät nicht verfügbar. Bitte Ziel unten eingeben.",
                tr = "Bu cihazda ses tanıma hizmeti yok. Hedefi aşağıya yazabilirsiniz.",
                en = "Speech recognition is unavailable on this device. You can type your destination below."
            )
            return
        }

        startSpeechRecognizer(lang)
    }

    fun onPermissionResult(granted: Boolean) {
        awaitingAudioPermission = false
        if (granted && uiState == VoiceUiState.ERROR) {
            openAndListen()
        }
    }

    fun dismiss() {
        stopRecognizer()
        uiState = VoiceUiState.HIDDEN
    }

    fun submitManualOrSpokenQuery(rawQuery: String) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return
        recognizedText = trimmed
        handleRecognizedPhrase(trimmed)
    }

    fun confirmAndStartNavigation(candidate: VoiceDestinationCandidate) {
        val targets = app.targetPointsHelper
        val pd = PointDescription(PointDescription.POINT_TYPE_LOCATION, candidate.title)
        targets.navigateToPoint(LatLon(candidate.lat, candidate.lon), true, -1, pd)
        mapActivity.mapActions.startNavigation()
        dismiss()
    }

    fun selectCandidate(candidate: VoiceDestinationCandidate) {
        selectedCandidate = candidate
    }

    private fun startSpeechRecognizer(lang: String) {
        stopRecognizer()
        uiState = VoiceUiState.LISTENING
        statusMessage = msg(
            lang,
            ar = "تحدث الآن: قل اسم المدينة أو الشارع أو الوجهة...",
            de = "Sprechen Sie jetzt: Stadt, Straße oder Ziel nennen...",
            tr = "Şimdi konuşun: Şehir, sokak veya adres söyleyin...",
            en = "Speak now: say a city, street, or destination..."
        )

        val recognizer = SpeechRecognizer.createSpeechRecognizer(mapActivity)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                uiState = VoiceUiState.ERROR
                statusMessage = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> msg(
                        lang,
                        ar = "لم أسمع أو أفهم الوجهة بوضوح. اضغط المحاولة مرة أخرى أو اكتب الوجهة.",
                        de = "Befehl wurde nicht verstanden. Bitte erneut versuchen oder Ziel eingeben.",
                        tr = "Komut anlaşılamadı. Tekrar deneyin veya hedefi yazın.",
                        en = "Could not understand the command. Please try again or type the destination."
                    )
                    else -> msg(
                        lang,
                        ar = "تعذر تشغيل الميكروفون (رمز $error). يمكنك كتابة الوجهة أدناه.",
                        de = "Mikrofonfehler ($error). Sie können das Ziel unten eingeben.",
                        tr = "Mikrofon hatası ($error). Hedefi aşağıya yazabilirsiniz.",
                        en = "Microphone error ($error). You can type the destination below."
                    )
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val top = matches?.firstOrNull()?.trim().orEmpty()
                if (top.isEmpty()) {
                    onError(SpeechRecognizer.ERROR_NO_MATCH)
                    return
                }
                recognizedText = top
                handleRecognizedPhrase(top)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    recognizedText = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val localeTag = when (lang) {
            "de" -> "de-DE"
            "ar" -> "ar-SA"
            "tr" -> "tr-TR"
            else -> "en-US"
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        recognizer.startListening(intent)
    }

    private fun stopRecognizer() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun handleRecognizedPhrase(phrase: String) {
        val lang = currentLang()
        val lower = phrase.lowercase(Locale.ROOT).trim()

        // Direct in-map navigation commands (no page jump)
        if (Regex("(أوقف الملاحة|ايقاف الملاحة|إيقاف الملاحة|navigation stoppen|stop navigation|navigasyonu durdur)").containsMatchIn(lower)) {
            mapActivity.mapActions.stopNavigationWithoutConfirm()
            dismiss()
            return
        }
        if (Regex("(أعد حساب|إعادة حساب|route neu berechnen|recalculate|yeniden hesapla)").containsMatchIn(lower)) {
            mapActivity.mapActions.recalculateRoute(false)
            dismiss()
            return
        }
        if (Regex("(تجنب الطرق السريعة|بدون طريق سريع|autobahn vermeiden|avoid highway|otobansız)").containsMatchIn(lower)) {
            val mode = app.settings.applicationMode ?: ApplicationMode.CAR
            val motorwayPref = app.settings.getCustomRoutingBooleanProperty("avoid_motorway", false)
            motorwayPref.setModeValue(mode, true)
            mapActivity.mapActions.recalculateRoute(false)
            dismiss()
            return
        }

        // Strip common navigation prefixes to isolate destination query
        val cleanedQuery = stripCommandPrefix(phrase)
        if (cleanedQuery.length < 2) {
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "لم أتبين اسم الوجهة في «$phrase». يرجى قول اسم المدينة أو الشارع.",
                de = "Ziel in „$phrase“ nicht erkannt. Bitte Stadt oder Straße nennen.",
                tr = "“$phrase” içinde hedef anlaşılamadı. Lütfen şehir veya sokak adı söyleyin.",
                en = "Could not detect a destination in \"$phrase\". Please say a city or street."
            )
            return
        }

        searchDestinationInOsmAnd(cleanedQuery, lang)
    }

    private fun stripCommandPrefix(raw: String): String {
        val prefixes = listOf(
            "ابدأ الملاحة إلى", "ابدأ الملاحة الى", "توجه إلى", "توجه الى",
            "اذهب إلى", "اذهب الى", "أوصلني إلى", "اوصلني الى", "ابحث عن",
            "navigiere zu", "navigiere nach", "fahre nach", "fahre zu", "bring mich nach", "route nach", "suche nach",
            "navigate to", "drive to", "take me to", "go to", "search for",
            "adresine git", "git", "rota oluştur"
        )
        var text = raw.trim()
        val lower = text.lowercase(Locale.ROOT)
        for (p in prefixes) {
            if (lower.startsWith(p)) {
                text = text.substring(p.length).trim()
                break
            }
        }
        return text
    }

    private fun searchDestinationInOsmAnd(query: String, lang: String) {
        uiState = VoiceUiState.SEARCHING
        statusMessage = msg(
            lang,
            ar = "جارٍ البحث عن «$query» في خرائط OsmAnd...",
            de = "Suche nach „$query“ in OsmAnd...",
            tr = "OsmAnd haritalarında “$query” aranıyor...",
            en = "Searching OsmAnd for \"$query\"..."
        )

        val quickSearch = app.quickSearchHelper
        val core = quickSearch.core
        quickSearch.setRepositoriesForSearchUICore(app)

        val lastLoc = app.locationProvider.lastKnownLocation
        val center = if (lastLoc != null) {
            LatLon(lastLoc.latitude, lastLoc.longitude)
        } else {
            app.osmandMap.mapView.currentRotatedTileBox.centerLatLon
        }
        core.updateSettings(core.searchSettings.setOriginalLocation(center))

        val collected = mutableListOf<VoiceDestinationCandidate>()
        var finishedHandled = false

        val finishSearch: () -> Unit = {
            if (!finishedHandled) {
                finishedHandled = true
                if (collected.isNotEmpty()) {
                    mainHandler.post {
                        candidates = collected.take(5)
                        selectedCandidate = candidates.first()
                        uiState = VoiceUiState.CONFIRM_DESTINATION
                        statusMessage = msg(
                            lang,
                            ar = "تم العثور على الوجهة. اضغط تأكيد لبدء الملاحة فوراً:",
                            de = "Ziel gefunden. Zum Starten der Navigation bestätigen:",
                            tr = "Hedef bulundu. Navigasyonu başlatmak için onaylayın:",
                            en = "Destination found. Confirm to start navigation immediately:"
                        )
                    }
                } else {
                    fallbackGeocoderSearch(query, lang)
                }
            }
        }

        core.search(query, false, object : ResultMatcher<SearchResult> {
            override fun publish(sr: SearchResult?): Boolean {
                if (sr == null) return false
                if (sr.objectType == ObjectType.SEARCH_FINISHED) {
                    finishSearch()
                    return false
                }
                val loc = sr.location
                if (loc != null && collected.size < 8) {
                    val title = sr.localeName?.takeIf { it.isNotBlank() } ?: query
                    val sub = listOfNotNull(
                        sr.cityName?.takeIf { it.isNotBlank() && it != title },
                        sr.addressName?.takeIf { it.isNotBlank() && it != title },
                        sr.localeRelatedObjectName?.takeIf { it.isNotBlank() && it != title }
                    ).distinct().joinToString(" · ")
                        .ifBlank { String.format(Locale.US, "%.4f, %.4f", loc.latitude, loc.longitude) }

                    if (collected.none { it.title == title && kotlin.math.abs(it.lat - loc.latitude) < 0.0005 }) {
                        collected.add(
                            VoiceDestinationCandidate(
                                title = title,
                                subtitle = sub,
                                lat = loc.latitude,
                                lon = loc.longitude,
                                fromOfflineOsmAnd = true
                            )
                        )
                    }
                }
                return true
            }

            override fun isCancelled(): Boolean = uiState == VoiceUiState.HIDDEN
        })

        // Timeout guard in case offline OBF is empty or search takes long
        mainHandler.postDelayed({ finishSearch() }, 3500L)
    }

    @Suppress("DEPRECATION")
    private fun fallbackGeocoderSearch(query: String, lang: String) {
        OsmAndTaskManager.executeTask(object : android.os.AsyncTask<Void, Void, List<VoiceDestinationCandidate>>() {
            override fun doInBackground(vararg params: Void?): List<VoiceDestinationCandidate> {
                if (!Geocoder.isPresent()) return emptyList()
                return try {
                    val geocoder = Geocoder(mapActivity, AchourVoiceHelper.localeForLang(lang))
                    val list = geocoder.getFromLocationName(query, 4).orEmpty()
                    list.map { addr ->
                        val title = listOfNotNull(addr.thoroughfare, addr.subThoroughfare)
                            .joinToString(" ").ifBlank { addr.featureName ?: query }
                        val sub = listOfNotNull(addr.locality, addr.adminArea, addr.countryName)
                            .distinct().joinToString(", ")
                        VoiceDestinationCandidate(
                            title = title,
                            subtitle = sub,
                            lat = addr.latitude,
                            lon = addr.longitude,
                            fromOfflineOsmAnd = false
                        )
                    }
                } catch (_: Throwable) {
                    emptyList()
                }
            }

            override fun onPostExecute(result: List<VoiceDestinationCandidate>) {
                if (uiState == VoiceUiState.HIDDEN) return
                if (result.isNotEmpty()) {
                    candidates = result
                    selectedCandidate = result.first()
                    uiState = VoiceUiState.CONFIRM_DESTINATION
                    statusMessage = msg(
                        lang,
                        ar = "تم العثور على الوجهة. اضغط تأكيد لبدء الملاحة فوراً:",
                        de = "Ziel gefunden. Zum Starten der Navigation bestätigen:",
                        tr = "Hedef bulundu. Navigasyonu başlatmak için onaylayın:",
                        en = "Destination found. Confirm to start navigation:"
                    )
                } else {
                    uiState = VoiceUiState.ERROR
                    statusMessage = msg(
                        lang,
                        ar = "لم يتم العثور على «$query». تأكد من تنزيل خريطة المنطقة أو وضوح الاسم.",
                        de = "„$query“ nicht gefunden. Bitte Offline-Karte prüfen oder Namen genauer nennen.",
                        tr = "“$query” bulunamadı. Çevrimdışı haritayı kontrol edin veya tekrar deneyin.",
                        en = "Could not find \"$query\". Make sure the region map is downloaded or try again."
                    )
                }
            }
        })
    }

    fun destroy() {
        stopRecognizer()
    }

    private fun msg(lang: String, ar: String, de: String, tr: String, en: String): String =
        when (lang) {
            "ar" -> ar
            "de" -> de
            "tr" -> tr
            else -> en
        }
}
