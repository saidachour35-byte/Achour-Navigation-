package com.achour.navigation.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.achour.navigation.AchourVoiceHelper
import com.achour.navigation.engine.AchourMapEngine
import com.achour.navigation.search.AchourAddressSearchHelper
import net.osmand.ResultMatcher
import net.osmand.data.LatLon
import net.osmand.data.PointDescription
import net.osmand.plus.OsmAndTaskManager
import net.osmand.plus.OsmandApplication
import net.osmand.plus.routing.IRouteInformationListener
import net.osmand.plus.settings.backend.ApplicationMode
import net.osmand.plus.settings.enums.HistorySource
import net.osmand.data.ValueHolder
import net.osmand.search.core.ObjectType
import net.osmand.search.core.SearchResult
import net.osmand.util.MapUtils
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class VoiceUiState {
    HIDDEN,
    LISTENING_DESTINATION,
    SEARCHING,
    SPEAKING_CLARIFICATION,
    LISTENING_CLARIFICATION,
    SPEAKING_CONFIRMATION,
    LISTENING_CONFIRMATION,
    STARTING_NAVIGATION,
    PAUSED,
    ERROR
}

enum class VoiceUncertaintyReason {
    NONE,
    MULTIPLE_AMBIGUOUS,
    ONLINE_UNVERIFIED,
    GENERIC_OFFLINE_TYPE
}

enum class VoiceRecognitionMode {
    UNKNOWN,
    ON_DEVICE_AVAILABLE,
    REQUIRES_SERVICE_OR_ONLINE
}

data class VoiceDestinationCandidate(
    val title: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
    val fromOfflineOsmAnd: Boolean,
    val isConfirmedType: Boolean,
    val isSavedPlace: Boolean = false,
    val pointType: String = PointDescription.POINT_TYPE_ADDRESS,
    val distanceMeters: Double = -1.0
)

private enum class VoiceYesNoIntent {
    YES,
    NO,
    CANCEL,
    UNKNOWN
}

/**
 * Interactive native Android voice assistant wired directly to OsmAnd r5.5:
 *   1. Real SpeechRecognizer listening (destination + live partial results + RMS meter)
 *   2. Real OsmAnd SearchUICore + local Saved Places lookup (with honest Geocoder fallback)
 *   3. Uncertainty guard: refuses to start navigation on ambiguous/unverified matches before clarification
 *   4. Real TextToSpeech speaking the destination + asking confirmation (respects AchourVoiceHelper)
 *   5. Real post-prompt SpeechRecognizer listening cycle for YES / NO / CANCEL / retry (max 2 retries)
 *   6. Never starts navigation automatically after TTS; never keeps microphone open in background.
 */
class AchourVoiceCommandController(
    private val activity: AppCompatActivity,
    private val mapEngine: AchourMapEngine
) {
    companion object {
        const val REQ_RECORD_AUDIO = 9412
        private const val MAX_CONFIRM_RETRIES = 2
        private const val MAX_CLARIFY_RETRIES = 2
        private const val SEARCH_TIMEOUT_MS = 3500L
        private const val TTS_WATCHDOG_MS = 14000L
        private const val UTTERANCE_PREFIX = "achour_voice_"
    }

    private val app: OsmandApplication = mapEngine.app
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionToken = AtomicInteger(0)
    private val utteranceCounter = AtomicInteger(0)

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var ttsInitFailed: Boolean = false
    private var ttsActiveLang: String = ""
    private var pendingUtterance: Triple<String, String, () -> Unit>? = null
    private var activeUtteranceId: String? = null
    private var activeUtteranceOnDone: (() -> Unit)? = null
    private var ttsWatchdogRunnable: Runnable? = null
    private var searchTimeoutRunnable: Runnable? = null
    private var autoDismissRunnable: Runnable? = null

    private var lastListenStage: VoiceUiState = VoiceUiState.LISTENING_DESTINATION

    var uiState by mutableStateOf(VoiceUiState.HIDDEN)
        private set
    var recognizedText by mutableStateOf("")
        private set
    var partialText by mutableStateOf("")
        private set
    var statusMessage by mutableStateOf("")
        private set
    var candidates by mutableStateOf<List<VoiceDestinationCandidate>>(emptyList())
        private set
    var selectedCandidate by mutableStateOf<VoiceDestinationCandidate?>(null)
        private set
    var uncertaintyReason by mutableStateOf(VoiceUncertaintyReason.NONE)
        private set
    var rmsLevel by mutableFloatStateOf(0f)
        private set
    var retryCount by mutableIntStateOf(0)
        private set
    var awaitingAudioPermission by mutableStateOf(false)
        private set
    var permissionPermanentlyDenied by mutableStateOf(false)
        private set
    var recognitionUnavailable by mutableStateOf(false)
        private set
    var recognitionMode by mutableStateOf(VoiceRecognitionMode.UNKNOWN)
        private set
    var hasInternet by mutableStateOf(true)
        private set
    var ttsAvailable by mutableStateOf(true)
        private set

    val isActivelyListening: Boolean
        get() = uiState == VoiceUiState.LISTENING_DESTINATION ||
            uiState == VoiceUiState.LISTENING_CLARIFICATION ||
            uiState == VoiceUiState.LISTENING_CONFIRMATION

    val isSpeaking: Boolean
        get() = uiState == VoiceUiState.SPEAKING_CLARIFICATION ||
            uiState == VoiceUiState.SPEAKING_CONFIRMATION

    val canResumeVoiceFlow: Boolean
        get() = !recognitionUnavailable && !awaitingAudioPermission && !permissionPermanentlyDenied

    // Callback hooked by AchourMapHudOverlay to open Phase 2 Search sheet when user says "No".
    private var returnToSearchCallback: (() -> Unit)? = null

    fun setReturnToSearchCallback(callback: () -> Unit) {
        returnToSearchCallback = callback
    }

    fun currentLang(): String {
        val pref: String? = app.settings.PREFERRED_LOCALE.get()
        return AchourVoiceHelper.normalizeLang(if (pref.isNullOrBlank()) "de" else pref)
    }

    fun openAndListen() {
        val lang = currentLang()
        cancelPendingTimers()
        stopRecognizer()
        stopTtsSpeaking()
        sessionToken.incrementAndGet()

        recognizedText = ""
        partialText = ""
        candidates = emptyList()
        selectedCandidate = null
        uncertaintyReason = VoiceUncertaintyReason.NONE
        retryCount = 0
        rmsLevel = 0f
        recognitionUnavailable = false
        permissionPermanentlyDenied = false
        lastListenStage = VoiceUiState.LISTENING_DESTINATION

        refreshEnvironmentStatus()

        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            awaitingAudioPermission = true
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "يرجى منح صلاحية الميكروفون لاستخدام البحث والأوامر الصوتية.",
                de = "Bitte Mikrofon-Berechtigung für die Sprachsuche erteilen.",
                tr = "Sesli arama için lütfen mikrofon izni verin.",
                en = "Please grant microphone permission to use voice search."
            )
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQ_RECORD_AUDIO
            )
            return
        }
        awaitingAudioPermission = false

        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            recognitionUnavailable = true
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "خدمة التعرف الصوتي غير متوفرة على هذا الجهاز (لا توجد خدمة SpeechRecognizer مثبّتة).",
                de = "Spracherkennung ist auf diesem Gerät nicht verfügbar (kein SpeechRecognizer-Dienst).",
                tr = "Bu cihazda ses tanıma hizmeti bulunamadı.",
                en = "Speech recognition service is unavailable on this device."
            )
            return
        }

        ensureTtsInitialized(lang)
        startListeningForStage(VoiceUiState.LISTENING_DESTINATION, lang)
    }

    fun retryCurrentStage() {
        val lang = currentLang()
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            openAndListen()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            recognitionUnavailable = true
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "خدمة التعرف الصوتي غير متوفرة على هذا الجهاز.",
                de = "Spracherkennung ist auf diesem Gerät nicht verfügbar.",
                tr = "Bu cihazda ses tanıma hizmeti yok.",
                en = "Speech recognition is unavailable on this device."
            )
            return
        }
        refreshEnvironmentStatus()
        when (lastListenStage) {
            VoiceUiState.LISTENING_CONFIRMATION -> {
                val chosen = selectedCandidate
                if (chosen != null) {
                    retryCount = 0
                    promptDestinationConfirmation(chosen, lang)
                } else {
                    openAndListen()
                }
            }
            VoiceUiState.LISTENING_CLARIFICATION -> {
                if (candidates.isNotEmpty()) {
                    retryCount = 0
                    promptClarification(candidates, uncertaintyReason, lang)
                } else {
                    openAndListen()
                }
            }
            else -> openAndListen()
        }
    }

    fun stopListeningKeepOverlay() {
        val lang = currentLang()
        sessionToken.incrementAndGet()
        cancelPendingTimers()
        stopRecognizer()
        stopTtsSpeaking()
        rmsLevel = 0f
        if (uiState == VoiceUiState.HIDDEN) return
        uiState = VoiceUiState.PAUSED
        statusMessage = msg(
            lang,
            ar = "تم إيقاف الاستماع. اضغط الميكروفون للمتابعة أو إلغاء للإغلاق.",
            de = "Zuhören gestoppt. Mikrofon drücken zum Fortfahren oder Abbrechen zum Schließen.",
            tr = "Dinleme durduruldu. Devam etmek için mikrofona basın veya iptal edin.",
            en = "Listening stopped. Tap mic to resume or cancel to close."
        )
    }

    fun openAppSettingsForPermission() {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", activity.packageName, null)
            }
            activity.startActivity(intent)
        }
    }

    fun onPermissionResult(granted: Boolean) {
        awaitingAudioPermission = false
        val lang = currentLang()
        if (granted) {
            permissionPermanentlyDenied = false
            if (uiState == VoiceUiState.ERROR) {
                openAndListen()
            }
        } else {
            val canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.RECORD_AUDIO
            )
            permissionPermanentlyDenied = !canShowRationale
            uiState = VoiceUiState.ERROR
            statusMessage = if (permissionPermanentlyDenied) {
                msg(
                    lang,
                    ar = "تم رفض إذن الميكروفون نهائياً. افتح إعدادات التطبيق لمنح الإذن.",
                    de = "Mikrofon-Berechtigung dauerhaft verweigert. Bitte in den App-Einstellungen erlauben.",
                    tr = "Mikrofon izni kalıcı olarak reddedildi. Lütfen uygulama ayarlarından izin verin.",
                    en = "Microphone permission permanently denied. Enable it in app settings."
                )
            } else {
                msg(
                    lang,
                    ar = "تم رفض إذن الميكروفون. لا يمكن استخدام البحث الصوتي دون الإذن.",
                    de = "Mikrofon-Berechtigung verweigert. Sprachsuche ist ohne Zugriff nicht möglich.",
                    tr = "Mikrofon izni reddedildi. İzin olmadan sesli arama çalışmaz.",
                    en = "Microphone permission denied. Voice search requires audio access."
                )
            }
        }
    }

    fun pauseForBackground() {
        // Never keep microphone or TTS speaking when AchourMainActivity leaves foreground.
        if (uiState == VoiceUiState.HIDDEN) return
        stopListeningKeepOverlay()
    }

    fun dismiss() {
        sessionToken.incrementAndGet()
        cancelPendingTimers()
        stopRecognizer()
        stopTtsSpeaking()
        rmsLevel = 0f
        partialText = ""
        uiState = VoiceUiState.HIDDEN
    }

    fun destroy() {
        dismiss()
        runCatching {
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
    }

    private fun refreshEnvironmentStatus() {
        recognitionMode = detectRecognitionMode()
        hasInternet = checkInternetAvailable()
    }

    private fun detectRecognitionMode(): VoiceRecognitionMode {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)) {
                    VoiceRecognitionMode.ON_DEVICE_AVAILABLE
                } else {
                    VoiceRecognitionMode.REQUIRES_SERVICE_OR_ONLINE
                }
            } else {
                // Pre-Android 12 cannot reliably query on-device availability without invoking the service.
                VoiceRecognitionMode.UNKNOWN
            }
        } catch (_: Throwable) {
            VoiceRecognitionMode.UNKNOWN
        }
    }

    private fun checkInternetAvailable(): Boolean {
        return try {
            val cm = activity.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Throwable) {
            false
        }
    }

    private fun ensureTtsInitialized(lang: String) {
        if (tts != null) {
            if (ttsReady) applyTtsLocale(lang)
            return
        }
        ttsInitFailed = false
        try {
            tts = TextToSpeech(activity.applicationContext) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        ttsReady = true
                        ttsAvailable = true
                        configureTtsListener()
                        applyTtsLocale(currentLang())
                        pendingUtterance?.let { (text, l, onDone) ->
                            pendingUtterance = null
                            speakText(text, l, onDone)
                        }
                    } else {
                        ttsReady = false
                        ttsInitFailed = true
                        ttsAvailable = false
                        pendingUtterance?.let { (_, _, onDone) ->
                            pendingUtterance = null
                            onDone()
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            ttsReady = false
            ttsInitFailed = true
            ttsAvailable = false
        }
    }

    private fun applyTtsLocale(lang: String) {
        val engine = tts ?: return
        val locale = AchourVoiceHelper.localeForLang(lang)
        val res = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        ttsAvailable = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        ttsActiveLang = lang
        // Apply user's saved voice (Male / Female / Offline) from AchourVoiceSettingsActivity if installed.
        runCatching { AchourVoiceHelper.applySavedVoiceIfAvailable(app, engine, locale) }
    }

    private fun configureTtsListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                handleUtteranceCompleted(utteranceId)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                handleUtteranceCompleted(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleUtteranceCompleted(utteranceId)
            }
        })
    }

    private fun handleUtteranceCompleted(utteranceId: String?) {
        mainHandler.post {
            if (utteranceId == null || utteranceId != activeUtteranceId) return@post
            cancelTtsWatchdog()
            val callback = activeUtteranceOnDone
            activeUtteranceId = null
            activeUtteranceOnDone = null
            callback?.invoke()
        }
    }

    private fun speakText(text: String, lang: String, onDone: () -> Unit) {
        cancelTtsWatchdog()
        stopRecognizer() // Never let mic hear our own TTS prompt.

        val tokenAtCall = sessionToken.get()
        val wrappedDone: () -> Unit = {
            if (sessionToken.get() == tokenAtCall && uiState != VoiceUiState.HIDDEN && uiState != VoiceUiState.PAUSED) {
                onDone()
            }
        }

        if (ttsInitFailed) {
            ttsAvailable = false
            // Still advance to listening after a short pause so the user reads the prompt and answers by voice.
            mainHandler.postDelayed({ wrappedDone() }, 900L)
            return
        }

        val engine = tts
        if (engine == null || !ttsReady) {
            pendingUtterance = Triple(text, lang, wrappedDone)
            ensureTtsInitialized(lang)
            val fallback = Runnable {
                if (pendingUtterance != null && sessionToken.get() == tokenAtCall) {
                    pendingUtterance = null
                    wrappedDone()
                }
            }
            ttsWatchdogRunnable = fallback
            mainHandler.postDelayed(fallback, 2800L)
            return
        }

        if (ttsActiveLang != lang) {
            applyTtsLocale(lang)
        }
        if (!ttsAvailable) {
            mainHandler.postDelayed({ wrappedDone() }, 900L)
            return
        }

        val utteranceId = UTTERANCE_PREFIX + utteranceCounter.incrementAndGet()
        activeUtteranceId = utteranceId
        activeUtteranceOnDone = wrappedDone

        val watchdog = Runnable {
            if (activeUtteranceId == utteranceId) {
                activeUtteranceId = null
                activeUtteranceOnDone = null
                wrappedDone()
            }
        }
        ttsWatchdogRunnable = watchdog
        mainHandler.postDelayed(watchdog, TTS_WATCHDOG_MS)

        val speakResult = runCatching {
            val params = Bundle()
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (speakResult == TextToSpeech.ERROR) {
            cancelTtsWatchdog()
            activeUtteranceId = null
            activeUtteranceOnDone = null
            ttsAvailable = false
            mainHandler.postDelayed({ wrappedDone() }, 900L)
        }
    }

    private fun stopTtsSpeaking() {
        cancelTtsWatchdog()
        pendingUtterance = null
        activeUtteranceId = null
        activeUtteranceOnDone = null
        runCatching { tts?.stop() }
    }

    private fun cancelTtsWatchdog() {
        ttsWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        ttsWatchdogRunnable = null
    }

    private fun cancelPendingTimers() {
        cancelTtsWatchdog()
        searchTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        searchTimeoutRunnable = null
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
    }

    private fun startListeningForStage(stage: VoiceUiState, lang: String) {
        stopTtsSpeaking()
        stopRecognizer()

        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            openAndListen()
            return
        }

        val token = sessionToken.incrementAndGet()
        lastListenStage = stage
        partialText = ""
        rmsLevel = 0f
        uiState = stage

        statusMessage = when (stage) {
            VoiceUiState.LISTENING_CONFIRMATION -> msg(
                lang,
                ar = "أجب الآن بصوتك: قل «نعم» للبدء، أو «لا» للبحث، أو «إلغاء».",
                de = "Jetzt antworten: „Ja“ starten, „Nein“ zurück zur Suche, oder „Abbrechen“.",
                tr = "Şimdi yanıtlayın: Başlatmak için “Evet”, aramaya dönmek için “Hayır” veya “İptal”.",
                en = "Answer now: say “Yes” to start, “No” to search again, or “Cancel”."
            )
            VoiceUiState.LISTENING_CLARIFICATION -> msg(
                lang,
                ar = "تحدث الآن للتوضيح: قل رقم الخيار أو اسم المدينة/الشارع بدقة، أو «إلغاء».",
                de = "Bitte klären: Nummer, genauen Orts-/Straßennamen nennen oder „Abbrechen“.",
                tr = "Lütfen açıklığa kavuşturun: Numara veya tam yer adını söyleyin ya da “İptal”.",
                en = "Please clarify: say the option number, exact city/street name, or “Cancel”."
            )
            else -> msg(
                lang,
                ar = "أستمع الآن: قل اسم المدينة أو الشارع أو المكان المحفوظ...",
                de = "Ich höre zu: Stadt, Straße oder gespeicherten Ort nennen...",
                tr = "Dinliyorum: Şehir, sokak veya kayıtlı yer adını söyleyin...",
                en = "Listening: say a city, street, or saved place..."
            )
        }

        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(activity)
        } catch (_: Throwable) {
            recognitionUnavailable = true
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "تعذر إنشاء خدمة التعرف الصوتي على هذا الجهاز.",
                de = "Spracherkennungsdienst konnte nicht gestartet werden.",
                tr = "Ses tanıma hizmeti başlatılamadı.",
                en = "Could not create speech recognizer on this device."
            )
            return
        }
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                if (sessionToken.get() != token) return
                // Android typically reports rmsdB in [-2..10]. Normalize smoothly to [0..1].
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                rmsLevel = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (sessionToken.get() == token) rmsLevel = 0f
            }

            override fun onError(error: Int) {
                mainHandler.post {
                    if (sessionToken.get() != token) return@post
                    rmsLevel = 0f
                    stopRecognizer()
                    handleSpeechError(error, stage, lang)
                }
            }

            override fun onResults(results: Bundle?) {
                mainHandler.post {
                    if (sessionToken.get() != token) return@post
                    rmsLevel = 0f
                    stopRecognizer()
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()
                    val top = matches.firstOrNull().orEmpty()
                    if (top.isEmpty()) {
                        handleSpeechError(SpeechRecognizer.ERROR_NO_MATCH, stage, lang)
                        return@post
                    }
                    partialText = ""
                    recognizedText = top
                    when (stage) {
                        VoiceUiState.LISTENING_CONFIRMATION -> handleConfirmationAnswer(matches, lang)
                        VoiceUiState.LISTENING_CLARIFICATION -> handleClarificationAnswer(matches, lang)
                        else -> handleDestinationPhrase(top, lang)
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                mainHandler.post {
                    if (sessionToken.get() != token) return@post
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!partial.isNullOrEmpty()) {
                        partialText = partial
                        recognizedText = partial
                    }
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
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }

        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            stopRecognizer()
            handleSpeechError(SpeechRecognizer.ERROR_CLIENT, stage, lang)
        }
    }

    private fun handleSpeechError(error: Int, stage: VoiceUiState, lang: String) {
        refreshEnvironmentStatus()

        val isNoMatchOrTimeout = error == SpeechRecognizer.ERROR_NO_MATCH ||
            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT

        // In confirmation/clarification loops, retry by asking aloud up to MAX retries, then stop cleanly.
        if (isNoMatchOrTimeout && stage == VoiceUiState.LISTENING_CONFIRMATION) {
            if (retryCount < MAX_CONFIRM_RETRIES) {
                retryCount += 1
                val retryPrompt = msg(
                    lang,
                    ar = "لم أفهم إجابتك. هل تريد البدء بالملاحة؟ قل نعم أو لا أو إلغاء.",
                    de = "Antwort nicht verstanden. Navigation starten? Bitte Ja, Nein oder Abbrechen sagen.",
                    tr = "Yanıtınızı anlamadım. Navigasyon başlasın mı? Evet, Hayır veya İptal deyin.",
                    en = "I didn't understand your answer. Start navigation? Please say yes, no, or cancel."
                )
                uiState = VoiceUiState.SPEAKING_CONFIRMATION
                statusMessage = retryPrompt
                speakText(retryPrompt, lang) {
                    startListeningForStage(VoiceUiState.LISTENING_CONFIRMATION, lang)
                }
                return
            }
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "انتهت مهلة الانتظار دون إجابة مفهومة. تم إيقاف الميكروفون ولن تبدأ الملاحة.",
                de = "Keine verständliche Antwort erhalten. Mikrofon gestoppt, Navigation wird nicht gestartet.",
                tr = "Anlaşılır yanıt alınamadı. Mikrofon durduruldu ve navigasyon başlatılmadı.",
                en = "No clear answer received. Microphone stopped and navigation was not started."
            )
            return
        }

        if (isNoMatchOrTimeout && stage == VoiceUiState.LISTENING_CLARIFICATION) {
            if (retryCount < MAX_CLARIFY_RETRIES) {
                retryCount += 1
                val retryPrompt = msg(
                    lang,
                    ar = "لم أفهم التوضيح. قل رقم الخيار أو اسم المدينة والشارع بوضوح، أو قل إلغاء.",
                    de = "Nicht verstanden. Bitte Nummer oder genauen Ortsnamen nennen, oder Abbrechen.",
                    tr = "Anlayamadım. Lütfen numara veya tam yer adını söyleyin ya da İptal deyin.",
                    en = "I didn't catch that. Please say the option number or exact place name, or cancel."
                )
                uiState = VoiceUiState.SPEAKING_CLARIFICATION
                statusMessage = retryPrompt
                speakText(retryPrompt, lang) {
                    startListeningForStage(VoiceUiState.LISTENING_CLARIFICATION, lang)
                }
                return
            }
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "لم يتم توضيح الوجهة. تم إيقاف الميكروفون ولن تبدأ الملاحة.",
                de = "Ziel nicht geklärt. Mikrofon gestoppt, Navigation wird nicht gestartet.",
                tr = "Hedef netleştirilmedi. Mikrofon durduruldu ve navigasyon başlatılmadı.",
                en = "Destination was not clarified. Microphone stopped and navigation was not started."
            )
            return
        }

        uiState = VoiceUiState.ERROR
        statusMessage = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> msg(
                lang,
                ar = "لم أسمع الوجهة بوضوح. اضغط الميكروفون للمحاولة مرة أخرى أو افتح البحث.",
                de = "Kein Sprachbefehl erkannt. Mikrofon drücken für neuen Versuch oder Suche öffnen.",
                tr = "Sesli komut anlaşılamadı. Tekrar denemek için mikrofona basın veya aramayı açın.",
                en = "Could not hear clearly. Tap mic to try again or open Search."
            )
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> msg(
                lang,
                ar = "فشل التعرف الصوتي بسبب انقطاع الإنترنت أو تعذر الوصول للخدمة. يمكنك استخدام البحث المحلي.",
                de = "Spracherkennung benötigt Internetverbindung oder Dienst nicht erreichbar. Offline-Suche verfügbar.",
                tr = "İnternet bağlantısı veya servis hatası nedeniyle ses tanıma başarısız. Çevrimdışı aramayı kullanın.",
                en = "Speech recognition failed due to network/service error. Local offline search is available."
            )
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                permissionPermanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.RECORD_AUDIO
                )
                msg(
                    lang,
                    ar = "لا توجد صلاحية كافية للميكروفون.",
                    de = "Unzureichende Mikrofon-Berechtigung.",
                    tr = "Yetersiz mikrofon izni.",
                    en = "Insufficient microphone permission."
                )
            }
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> msg(
                lang,
                ar = "حزمة اللغة المختارة غير متوفرة حالياً في خدمة التعرف الصوتي على الجهاز.",
                de = "Die gewählte Sprache ist im Spracherkennungsdienst nicht verfügbar.",
                tr = "Seçilen dil ses tanıma hizmetinde kullanılamıyor.",
                en = "The selected language is unavailable in the speech recognition service."
            )
            SpeechRecognizer.ERROR_AUDIO -> msg(
                lang,
                ar = "تعذر التقاط الصوت من الميكروفون. تحقق من عدم استخدامه في تطبيق آخر.",
                de = "Audioaufnahme fehlgeschlagen. Prüfen Sie, ob das Mikrofon frei ist.",
                tr = "Mikrofondan ses alınamadı. Başka bir uygulamanın kullanmadığından emin olun.",
                en = "Audio recording error. Check that the microphone is available."
            )
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> msg(
                lang,
                ar = "خدمة التعرف الصوتي مشغولة حالياً. حاول بعد لحظة.",
                de = "Spracherkennung ist beschäftigt. Bitte kurz warten und erneut versuchen.",
                tr = "Ses tanıma hizmeti şu anda meşgul. Kısa süre sonra tekrar deneyin.",
                en = "Speech recognizer is busy. Please try again in a moment."
            )
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> msg(
                lang,
                ar = "طلبات كثيرة متتالية لخدمة التعرف الصوتي. انتظر قليلاً ثم أعد المحاولة.",
                de = "Zu viele Anfragen an den Sprachdienst. Bitte kurz warten.",
                tr = "Çok fazla istek gönderildi. Lütfen biraz bekleyip tekrar deneyin.",
                en = "Too many requests to the speech service. Please wait and retry."
            )
            else -> msg(
                lang,
                ar = "تعذر تشغيل التعرف الصوتي (رمز $error). يمكنك المحاولة مجدداً أو فتح البحث.",
                de = "Spracherkennungsfehler ($error). Erneut versuchen oder Suche öffnen.",
                tr = "Ses tanıma hatası ($error). Tekrar deneyin veya aramayı açın.",
                en = "Speech recognition error ($error). Try again or open Search."
            )
        }
    }

    private fun stopRecognizer() {
        val rec = speechRecognizer
        speechRecognizer = null
        if (rec != null) {
            runCatching {
                rec.stopListening()
                rec.cancel()
                rec.destroy()
            }
        }
    }

    private fun handleDestinationPhrase(phrase: String, lang: String) {
        val norm = normalizeForCommand(phrase)

        // Direct in-map navigation commands MUST be checked before generic cancel tokens
        // (e.g. "أوقف الملاحة", "stop navigation", "navigasyonu durdur").
        if (Regex("(اوقف الملاحه|ايقاف الملاحه|navigation stoppen|stop navigation|navigasyonu durdur)").containsMatchIn(norm)) {
            mapEngine.stopNavigation()
            dismiss()
            return
        }
        if (Regex("(اعد حساب|اعاده حساب|route neu berechnen|recalculate|yeniden hesapla)").containsMatchIn(norm)) {
            mapEngine.recalculateRoute()
            dismiss()
            return
        }
        if (Regex("(تجنب الطرق السريعه|بدون طريق سريع|autobahn vermeiden|avoid highway|otobansiz)").containsMatchIn(norm)) {
            val mode = app.settings.applicationMode ?: ApplicationMode.CAR
            val motorwayPref = app.settings.getCustomRoutingBooleanProperty("avoid_motorway", false)
            motorwayPref.setModeValue(mode, true)
            mapEngine.recalculateRoute()
            dismiss()
            return
        }

        // Allow direct cancel during initial listening
        if (classifyYesNoCancel(norm) == VoiceYesNoIntent.CANCEL) {
            dismiss()
            return
        }

        val cleanedQuery = stripCommandPrefix(phrase)
        if (cleanedQuery.length < 2) {
            uiState = VoiceUiState.ERROR
            statusMessage = msg(
                lang,
                ar = "لم أتبين اسم الوجهة في «$phrase». اضغط الميكروفون وقل اسم المدينة أو الشارع.",
                de = "Ziel in „$phrase“ nicht erkannt. Bitte Stadt oder Straße erneut nennen.",
                tr = "“$phrase” içinde hedef anlaşılamadı. Lütfen şehir veya sokak adını söyleyin.",
                en = "Could not detect a destination in \"$phrase\". Please say a city or street."
            )
            return
        }

        searchDestinationInOsmAnd(cleanedQuery, lang)
    }

    private fun handleConfirmationAnswer(matches: List<String>, lang: String) {
        val chosen = selectedCandidate
        if (chosen == null) {
            openAndListen()
            return
        }

        var detected = VoiceYesNoIntent.UNKNOWN
        for (m in matches) {
            val intent = classifyYesNoCancel(normalizeForCommand(m))
            if (intent != VoiceYesNoIntent.UNKNOWN) {
                detected = intent
                break
            }
        }

        when (detected) {
            VoiceYesNoIntent.YES -> {
                startOsmAndNavigation(chosen, lang)
            }
            VoiceYesNoIntent.NO -> {
                val feedback = msg(
                    lang,
                    ar = "تم الإلغاء، العودة إلى البحث.",
                    de = "Abgebrochen, zurück zur Suche.",
                    tr = "İptal edildi, aramaya dönülüyor.",
                    en = "Cancelled, returning to search."
                )
                uiState = VoiceUiState.SPEAKING_CONFIRMATION
                statusMessage = feedback
                speakText(feedback, lang) {
                    dismiss()
                    returnToSearchCallback?.invoke()
                }
            }
            VoiceYesNoIntent.CANCEL -> {
                dismiss()
            }
            VoiceYesNoIntent.UNKNOWN -> {
                if (retryCount < MAX_CONFIRM_RETRIES) {
                    retryCount += 1
                    val retryPrompt = msg(
                        lang,
                        ar = "لم أفهم «${matches.first()}». هل تريد البدء بالملاحة؟ قل نعم أو لا أو إلغاء.",
                        de = "„${matches.first()}“ nicht verstanden. Navigation starten? Bitte Ja, Nein oder Abbrechen sagen.",
                        tr = "“${matches.first()}” anlaşılamadı. Navigasyon başlasın mı? Evet, Hayır veya İptal deyin.",
                        en = "Didn't understand \"${matches.first()}\". Start navigation? Please say yes, no, or cancel."
                    )
                    uiState = VoiceUiState.SPEAKING_CONFIRMATION
                    statusMessage = retryPrompt
                    speakText(retryPrompt, lang) {
                        startListeningForStage(VoiceUiState.LISTENING_CONFIRMATION, lang)
                    }
                } else {
                    uiState = VoiceUiState.ERROR
                    statusMessage = msg(
                        lang,
                        ar = "لم أفهم الإجابة بعد عدة محاولات. تم إيقاف الميكروفون ولن تبدأ الملاحة.",
                        de = "Antwort mehrfach nicht verstanden. Mikrofon gestoppt, Navigation nicht gestartet.",
                        tr = "Yanıt birkaç kez anlaşılamadı. Mikrofon durduruldu, navigasyon başlatılmadı.",
                        en = "Could not understand the answer. Microphone stopped and navigation was not started."
                    )
                }
            }
        }
    }

    private fun handleClarificationAnswer(matches: List<String>, lang: String) {
        val topRaw = matches.first()
        val topNorm = normalizeForCommand(topRaw)

        // Check Cancel / No first
        for (m in matches) {
            when (classifyYesNoCancel(normalizeForCommand(m))) {
                VoiceYesNoIntent.CANCEL -> {
                    dismiss()
                    return
                }
                VoiceYesNoIntent.NO -> {
                    val feedback = msg(
                        lang,
                        ar = "تم الإلغاء، العودة إلى البحث.",
                        de = "Abgebrochen, zurück zur Suche.",
                        tr = "İptal edildi, aramaya dönülüyor.",
                        en = "Cancelled, returning to search."
                    )
                    uiState = VoiceUiState.SPEAKING_CLARIFICATION
                    statusMessage = feedback
                    speakText(feedback, lang) {
                        dismiss()
                        returnToSearchCallback?.invoke()
                    }
                    return
                }
                else -> {}
            }
        }

        // Refuse bare "yes" before clarification!
        if (classifyYesNoCancel(topNorm) == VoiceYesNoIntent.YES) {
            if (retryCount < MAX_CLARIFY_RETRIES) {
                retryCount += 1
                val refuseMsg = msg(
                    lang,
                    ar = "هذه الوجهة غير مؤكدة بعد، لا يمكن بدء الملاحة بمجرد قول نعم. يرجى قول رقم الخيار أو اسم المكان والمدينة بدقة، أو قل إلغاء.",
                    de = "Dieses Ziel ist noch unklar. Bitte zuerst die Nummer oder den genauen Ortsnamen nennen, oder Abbrechen.",
                    tr = "Bu hedef henüz net değil. Lütfen önce numarayı veya tam yer adını söyleyin ya da İptal deyin.",
                    en = "This destination is still uncertain. Please say the option number or exact place name first, or cancel."
                )
                uiState = VoiceUiState.SPEAKING_CLARIFICATION
                statusMessage = refuseMsg
                speakText(refuseMsg, lang) {
                    startListeningForStage(VoiceUiState.LISTENING_CLARIFICATION, lang)
                }
            } else {
                uiState = VoiceUiState.ERROR
                statusMessage = msg(
                    lang,
                    ar = "لم يتم توضيح الوجهة. تم إيقاف الميكروفون ولن تبدأ الملاحة.",
                    de = "Ziel nicht geklärt. Mikrofon gestoppt.",
                    tr = "Hedef netleştirilmedi. Mikrofon durduruldu.",
                    en = "Destination not clarified. Microphone stopped."
                )
            }
            return
        }

        // Check option index (1, 2, 3) across recognition hypotheses
        val pickedIndex = matches.firstNotNullOfOrNull { parseOptionIndex(normalizeForCommand(it)) }
        if (pickedIndex != null && pickedIndex in candidates.indices) {
            val clarified = candidates[pickedIndex]
            selectedCandidate = clarified
            uncertaintyReason = VoiceUncertaintyReason.NONE
            retryCount = 0
            promptDestinationConfirmation(clarified, lang)
            return
        }

        // Check title / city substring match against presented candidates
        val matchedCandidate = candidates.firstOrNull { cand ->
            val candTitle = normalizeForCommand(cand.title)
            val candSub = normalizeForCommand(cand.subtitle)
            topNorm.length >= 3 && (
                candTitle.contains(topNorm) ||
                    topNorm.contains(candTitle) ||
                    (candSub.isNotEmpty() && candSub.contains(topNorm))
                )
        }
        if (matchedCandidate != null) {
            selectedCandidate = matchedCandidate
            uncertaintyReason = VoiceUncertaintyReason.NONE
            retryCount = 0
            promptDestinationConfirmation(matchedCandidate, lang)
            return
        }

        // Otherwise treat as a refined destination search phrase
        val refined = stripCommandPrefix(topRaw)
        if (refined.length >= 2) {
            searchDestinationInOsmAnd(refined, lang)
        } else {
            dismiss()
        }
    }

    private fun startOsmAndNavigation(candidate: VoiceDestinationCandidate, lang: String) {
        val fullAddress = AchourAddressSearchHelper.buildFullAddress(candidate.title, candidate.subtitle)
        val pd = PointDescription(candidate.pointType, fullAddress)
        runCatching {
            app.searchHistoryHelper.addNewItemToHistory(candidate.lat, candidate.lon, pd, HistorySource.SEARCH)
        }

        val token = sessionToken.incrementAndGet()
        cancelPendingTimers()
        stopRecognizer()
        stopTtsSpeaking()

        uiState = VoiceUiState.STARTING_NAVIGATION
        statusMessage = msg(
            lang,
            ar = "جارٍ حساب المسار إلى ${candidate.title}...",
            de = "Route nach ${candidate.title} wird berechnet...",
            tr = "${candidate.title} için rota hesaplanıyor...",
            en = "Calculating route to ${candidate.title}..."
        )

        val resolved = AtomicBoolean(false)
        val routingHelper = app.routingHelper
        var routeListener: IRouteInformationListener? = null

        val cleanupListener: () -> Unit = {
            routeListener?.let { listener ->
                runCatching { routingHelper.removeListener(listener) }
            }
            routeListener = null
        }

        val handleRouteFailure: (String) -> Unit = { reason ->
            if (sessionToken.get() == token && resolved.compareAndSet(false, true)) {
                cleanupListener()
                mainHandler.post {
                    if (sessionToken.get() != token) return@post
                    val errText = msg(
                        lang,
                        ar = "تعذر حساب المسار إلى ${candidate.title}. $reason",
                        de = "Route nach ${candidate.title} konnte nicht berechnet werden. $reason",
                        tr = "${candidate.title} hedefine rota hesaplanamadı. $reason",
                        en = "Could not calculate route to ${candidate.title}. $reason"
                    )
                    uiState = VoiceUiState.ERROR
                    statusMessage = errText
                    speakText(errText, lang) {}
                }
            }
        }

        val handleRouteSuccess: () -> Unit = {
            if (sessionToken.get() == token && resolved.compareAndSet(false, true)) {
                cleanupListener()
                mainHandler.post {
                    if (sessionToken.get() != token) return@post
                    val startedOk = runCatching {
                        mapEngine.startNavigation()
                    }.isSuccess && routingHelper.isFollowingMode

                    if (!startedOk) {
                        val errText = msg(
                            lang,
                            ar = "تم حساب المسار، لكن تعذر تفعيل وضع الملاحة. افتح المعاينة يدوياً.",
                            de = "Route berechnet, aber Navigation konnte nicht aktiviert werden.",
                            tr = "Rota hesaplandı ancak navigasyon başlatılamadı.",
                            en = "Route calculated, but navigation mode could not be activated."
                        )
                        uiState = VoiceUiState.ERROR
                        statusMessage = errText
                        speakText(errText, lang) {}
                        return@post
                    }

                    val spokenStart = msg(
                        lang,
                        ar = "تم حساب المسار. بدء الملاحة إلى ${candidate.title}.",
                        de = "Route bereit. Navigation nach ${candidate.title} startet.",
                        tr = "Rota hazır. ${candidate.title} hedefine navigasyon başlıyor.",
                        en = "Route ready. Starting navigation to ${candidate.title}."
                    )
                    statusMessage = spokenStart
                    speakText(spokenStart, lang) {
                        if (sessionToken.get() == token) dismiss()
                    }
                    val dismissTask = Runnable {
                        if (sessionToken.get() == token && uiState == VoiceUiState.STARTING_NAVIGATION) {
                            dismiss()
                        }
                    }
                    autoDismissRunnable = dismissTask
                    mainHandler.postDelayed(dismissTask, 3000L)
                }
            }
        }

        routeListener = object : IRouteInformationListener {
            override fun newRouteIsCalculated(newRoute: Boolean, alert: ValueHolder<Boolean>?) {
                val hasValidRoute = runCatching {
                    routingHelper.isRouteCalculated && !routingHelper.route.isEmpty
                }.getOrDefault(false)
                if (hasValidRoute) {
                    handleRouteSuccess()
                } else {
                    handleRouteFailure(
                        msg(
                            lang,
                            ar = "تحقق من توفر خريطة المنطقة أو إشارة GPS.",
                            de = "Bitte Offline-Karte und GPS-Signal prüfen.",
                            tr = "Lütfen bölge haritasını ve GPS sinyalini kontrol edin.",
                            en = "Please check offline map coverage and GPS signal."
                        )
                    )
                }
            }

            override fun routeWasCancelled() {
                handleRouteFailure(
                    msg(
                        lang,
                        ar = "تم إلغاء حساب المسار.",
                        de = "Routenberechnung wurde abgebrochen.",
                        tr = "Rota hesaplama iptal edildi.",
                        en = "Route calculation was cancelled."
                    )
                )
            }

            override fun routeWasFinished() {}
        }

        routingHelper.addListener(routeListener!!)

        val triggerResult = runCatching {
            val targets = app.targetPointsHelper
            targets.navigateToPoint(LatLon(candidate.lat, candidate.lon), true, -1, pd)
            mapEngine.recalculateRoute()
        }
        if (triggerResult.isFailure) {
            handleRouteFailure(
                msg(
                    lang,
                    ar = "خطأ أثناء طلب المسار من محرك الملاحة.",
                    de = "Fehler beim Starten der Routenberechnung.",
                    tr = "Rota hesaplama isteğinde hata oluştu.",
                    en = "Error requesting route from navigation engine."
                )
            )
            return
        }

        // Guard timeout (12s) — never falsely claim success or auto-dismiss if routing stalls.
        val timeoutTask = Runnable {
            val hasValidRoute = runCatching {
                routingHelper.isRouteCalculated && !routingHelper.route.isEmpty
            }.getOrDefault(false)
            if (hasValidRoute) {
                handleRouteSuccess()
            } else {
                handleRouteFailure(
                    msg(
                        lang,
                        ar = "انتهت مهلة حساب المسار. تأكد من موقع GPS وخريطة المنطقة.",
                        de = "Zeitüberschreitung bei der Routenberechnung. GPS und Karte prüfen.",
                        tr = "Rota hesaplama zaman aşımına uğradı. GPS ve haritayı kontrol edin.",
                        en = "Route calculation timed out. Check GPS signal and downloaded maps."
                    )
                )
            }
        }
        autoDismissRunnable = timeoutTask
        mainHandler.postDelayed(timeoutTask, 12_000L)
    }

    private fun promptDestinationConfirmation(candidate: VoiceDestinationCandidate, lang: String) {
        val spokenTarget = listOf(candidate.title, candidate.subtitle)
            .filter { it.isNotBlank() && !Regex("""^-?\d+\.\d+,\s*-?\d+\.\d+$""").matches(it) }
            .joinToString("، ")

        val question = msg(
            lang,
            ar = "الوجهة هي $spokenTarget. هل تريد البدء بالملاحة إلى هذه الوجهة؟",
            de = "Das Ziel ist $spokenTarget. Möchten Sie die Navigation zu diesem Ziel starten?",
            tr = "Hedef $spokenTarget. Bu hedefe navigasyonu başlatmak istiyor musunuz?",
            en = "The destination is $spokenTarget. Would you like to start navigation to this destination?"
        )

        uiState = VoiceUiState.SPEAKING_CONFIRMATION
        statusMessage = question
        speakText(question, lang) {
            startListeningForStage(VoiceUiState.LISTENING_CONFIRMATION, lang)
        }
    }

    private fun promptClarification(
        list: List<VoiceDestinationCandidate>,
        reason: VoiceUncertaintyReason,
        lang: String
    ) {
        val topFew = list.take(3)
        val prompt = when (reason) {
            VoiceUncertaintyReason.MULTIPLE_AMBIGUOUS -> {
                val spokenOptions = topFew.mapIndexed { idx, c ->
                    val label = listOf(c.title, c.subtitle.takeIf { it.isNotBlank() }).filterNotNull().joinToString(" ")
                    when (lang) {
                        "ar" -> "${idx + 1}: $label"
                        "de" -> "${idx + 1}: $label"
                        "tr" -> "${idx + 1}: $label"
                        else -> "${idx + 1}: $label"
                    }
                }.joinToString(". ")
                msg(
                    lang,
                    ar = "الوجهة غير مؤكدة لأن هناك عدة نتائج متشابهة. $spokenOptions. قل رقم الخيار أو اسم المدينة بدقة، أو قل لا للبحث أو إلغاء.",
                    de = "Das Ziel ist unklar, es gibt mehrere Treffer. $spokenOptions. Bitte Nummer oder genauen Ort nennen, oder Nein beziehungsweise Abbrechen.",
                    tr = "Birden fazla benzer sonuç var. $spokenOptions. Lütfen numara veya tam yer adını söyleyin ya da Hayır veya İptal deyin.",
                    en = "The destination is ambiguous with multiple matches. $spokenOptions. Say the option number or exact place name, or say no or cancel."
                )
            }
            VoiceUncertaintyReason.ONLINE_UNVERIFIED -> {
                val first = topFew.first()
                val label = listOf(first.title, first.subtitle).filter { it.isNotBlank() }.joinToString("، ")
                msg(
                    lang,
                    ar = "هذه النتيجة جاءت عبر الإنترنت وغير مؤكدة محلياً: $label. لتوضيحها قل اسم المكان أو المدينة بدقة، أو قل لا للعودة للبحث، أو إلغاء.",
                    de = "Dieses Ergebnis stammt aus dem Internet und ist lokal unbestätigt: $label. Bitte den Ortsnamen zur Klärung genau wiederholen, oder Nein beziehungsweise Abbrechen sagen.",
                    tr = "Bu sonuç çevrimiçi kaynaktan ve yerel olarak doğrulanmadı: $label. Netleştirmek için yer adını tekrar söyleyin ya da Hayır veya İptal deyin.",
                    en = "This result is from online search and not locally verified: $label. Repeat the exact place name to clarify, or say no or cancel."
                )
            }
            else -> {
                val first = topFew.first()
                val label = listOf(first.title, first.subtitle).filter { it.isNotBlank() }.joinToString("، ")
                msg(
                    lang,
                    ar = "الوجهة غير مؤكدة: $label. يرجى قول اسم المدينة أو الشارع بدقة للتوضيح، أو قل لا أو إلغاء.",
                    de = "Das Ziel ist unbestätigt: $label. Bitte Stadt oder Straße genauer nennen, oder Nein beziehungsweise Abbrechen.",
                    tr = "Hedef doğrulanamadı: $label. Lütfen şehir veya caddeyi net söyleyin ya da Hayır veya İptal deyin.",
                    en = "Destination is unverified: $label. Please state the exact city or street, or say no or cancel."
                )
            }
        }

        uiState = VoiceUiState.SPEAKING_CLARIFICATION
        statusMessage = prompt
        speakText(prompt, lang) {
            startListeningForStage(VoiceUiState.LISTENING_CLARIFICATION, lang)
        }
    }

    private fun evaluateAndPromptCandidates(found: List<VoiceDestinationCandidate>, query: String, lang: String) {
        val limited = found.take(5)
        candidates = limited
        selectedCandidate = limited.first()
        retryCount = 0

        val top = limited.first()
        val normQuery = normalizeForCommand(query)
        val normTop = normalizeForCommand(top.title)

        // Strict uncertainty rules: NEVER jump straight to confirmation on unverified/ambiguous results!
        val reason = when {
            !top.fromOfflineOsmAnd -> VoiceUncertaintyReason.ONLINE_UNVERIFIED
            !top.isConfirmedType -> VoiceUncertaintyReason.GENERIC_OFFLINE_TYPE
            limited.size > 1 &&
                !top.isSavedPlace &&
                normTop != normQuery &&
                normalizeForCommand(limited[1].title) != normTop &&
                limited[1].subtitle != top.subtitle -> VoiceUncertaintyReason.MULTIPLE_AMBIGUOUS
            else -> VoiceUncertaintyReason.NONE
        }

        uncertaintyReason = reason
        if (reason == VoiceUncertaintyReason.NONE) {
            promptDestinationConfirmation(top, lang)
        } else {
            promptClarification(limited, reason, lang)
        }
    }

    private fun searchDestinationInOsmAnd(query: String, lang: String) {
        val token = sessionToken.incrementAndGet()
        cancelPendingTimers()
        stopRecognizer()
        stopTtsSpeaking()

        uiState = VoiceUiState.SEARCHING
        statusMessage = msg(
            lang,
            ar = "جارٍ البحث عن «$query» في الأماكن المحفوظة وخرائط OsmAnd...",
            de = "Suche nach „$query“ in gespeicherten Orten und OsmAnd...",
            tr = "Kayıtlı yerlerde ve OsmAnd haritalarında “$query” aranıyor...",
            en = "Searching saved places and OsmAnd for \"$query\"..."
        )

        val lastLoc = app.locationProvider.lastKnownLocation
        val center = if (lastLoc != null) {
            LatLon(lastLoc.latitude, lastLoc.longitude)
        } else {
            app.osmandMap.mapView.currentRotatedTileBox.centerLatLon
        }

        // 1. Parse query using the exact same structured address parser as text search
        val parsed = AchourAddressSearchHelper.parseQuery(query)
        val coreQuery = parsed.normalizedCoreQuery.ifBlank { query }

        // 2. Check local Saved Places (favourites.gpx) first!
        val normQuery = AchourAddressSearchHelper.normalize(query)
        val savedMatches = app.favoritesHelper.favouritePoints
            .filter { fp ->
                val n = AchourAddressSearchHelper.normalize(fp.name.orEmpty())
                val addr = AchourAddressSearchHelper.normalize(fp.address.orEmpty())
                (n.isNotEmpty() && (n == normQuery || n.contains(normQuery) || normQuery.contains(n))) ||
                    (addr.isNotEmpty() && addr.contains(normQuery))
            }
            .map { fp ->
                val fpName = fp.name.orEmpty()
                VoiceDestinationCandidate(
                    title = fpName,
                    subtitle = listOfNotNull(
                        fp.address?.takeIf { it.isNotBlank() },
                        fp.category?.takeIf { it.isNotBlank() }
                    ).joinToString(" · "),
                    lat = fp.latitude,
                    lon = fp.longitude,
                    fromOfflineOsmAnd = true,
                    isConfirmedType = true,
                    isSavedPlace = true,
                    pointType = PointDescription.POINT_TYPE_FAVORITE,
                    distanceMeters = MapUtils.getDistance(center.latitude, center.longitude, fp.latitude, fp.longitude)
                )
            }
            .sortedBy { it.distanceMeters }

        if (savedMatches.isNotEmpty()) {
            evaluateAndPromptCandidates(savedMatches, query, lang)
            return
        }

        // 3. Real OsmAnd offline SearchUICore lookup with shared city scoping & relevance scoring
        val quickSearch = app.searchUICore
        val core = quickSearch.core
        quickSearch.setRepositoriesForSearchUICore(app)
        core.updateSettings(core.searchSettings.setOriginalLocation(center))

        val collected = mutableListOf<Pair<Int, VoiceDestinationCandidate>>()
        val finishedHandled = AtomicBoolean(false)

        val finishSearch: () -> Unit = {
            if (sessionToken.get() == token && finishedHandled.compareAndSet(false, true)) {
                val snapshot = synchronized(collected) {
                    collected
                        .filter { (_, c) ->
                            AchourAddressSearchHelper.matchesCityScope(parsed, c.title, c.subtitle, null)
                        }
                        .sortedByDescending { it.first }
                        .map { it.second }
                        .take(8)
                }
                mainHandler.post {
                    if (sessionToken.get() != token) return@post
                    searchTimeoutRunnable = null
                    if (snapshot.isNotEmpty()) {
                        evaluateAndPromptCandidates(snapshot, query, lang)
                    } else {
                        fallbackGeocoderSearch(query, lang, token, center)
                    }
                }
            }
        }

        core.search(coreQuery, false, object : ResultMatcher<SearchResult> {
            override fun publish(sr: SearchResult?): Boolean {
                if (sessionToken.get() != token) return false
                if (sr == null) return false
                if (sr.objectType == ObjectType.SEARCH_FINISHED) {
                    finishSearch()
                    return false
                }
                val loc = sr.location ?: return true
                val title = AchourAddressSearchHelper.buildDisplayTitle(
                    rawName = sr.localeName,
                    streetName = sr.addressName,
                    relatedObjectName = sr.localeRelatedObjectName
                ).ifBlank { query }
                val cityVal = sr.cityName?.takeIf { it.isNotBlank() }
                val sub = listOfNotNull(
                    sr.addressName?.takeIf { it.isNotBlank() && !title.contains(it, ignoreCase = true) },
                    cityVal?.takeIf { it != title },
                    sr.localeRelatedObjectName?.takeIf { it.isNotBlank() && it != title && it != cityVal }
                ).distinct().joinToString(" · ")

                val isConfirmedType = when (sr.objectType) {
                    ObjectType.HOUSE,
                    ObjectType.STREET,
                    ObjectType.STREET_INTERSECTION,
                    ObjectType.POSTCODE,
                    ObjectType.CITY,
                    ObjectType.VILLAGE,
                    ObjectType.POI,
                    ObjectType.FAVORITE -> true
                    else -> false
                }
                val ptType = when (sr.objectType) {
                    ObjectType.FAVORITE -> PointDescription.POINT_TYPE_FAVORITE
                    ObjectType.POI -> PointDescription.POINT_TYPE_POI
                    ObjectType.HOUSE, ObjectType.STREET, ObjectType.STREET_INTERSECTION,
                    ObjectType.POSTCODE, ObjectType.CITY, ObjectType.VILLAGE -> PointDescription.POINT_TYPE_ADDRESS
                    else -> PointDescription.POINT_TYPE_LOCATION
                }

                val dist = MapUtils.getDistance(center.latitude, center.longitude, loc.latitude, loc.longitude)
                val score = AchourAddressSearchHelper.scoreCandidate(
                    parsed = parsed,
                    title = title,
                    subtitle = sub,
                    cityName = cityVal,
                    isHouseObject = sr.objectType == ObjectType.HOUSE,
                    isStreetObject = sr.objectType == ObjectType.STREET,
                    isSavedPlace = sr.objectType == ObjectType.FAVORITE,
                    distanceMeters = dist
                )

                synchronized(collected) {
                    if (collected.size < 40 &&
                        collected.none { it.second.title == title && kotlin.math.abs(it.second.lat - loc.latitude) < 0.0004 && kotlin.math.abs(it.second.lon - loc.longitude) < 0.0004 }
                    ) {
                        collected.add(
                            score to VoiceDestinationCandidate(
                                title = title,
                                subtitle = sub,
                                lat = loc.latitude,
                                lon = loc.longitude,
                                fromOfflineOsmAnd = true,
                                isConfirmedType = isConfirmedType,
                                isSavedPlace = sr.objectType == ObjectType.FAVORITE,
                                pointType = ptType,
                                distanceMeters = dist
                            )
                        )
                    }
                }
                return true
            }

            override fun isCancelled(): Boolean = sessionToken.get() != token
        })

        val timeoutRunnable = Runnable { finishSearch() }
        searchTimeoutRunnable = timeoutRunnable
        mainHandler.postDelayed(timeoutRunnable, SEARCH_TIMEOUT_MS)
    }

    @Suppress("DEPRECATION")
    private fun fallbackGeocoderSearch(query: String, lang: String, token: Int, center: LatLon) {
        refreshEnvironmentStatus()
        if (!hasInternet || !Geocoder.isPresent()) {
            uiState = VoiceUiState.ERROR
            statusMessage = if (!hasInternet) {
                msg(
                    lang,
                    ar = "لم يتم العثور على «$query» في الخرائط المحلية، ولا يوجد اتصال إنترنت للبحث الاحتياطي.",
                    de = "„$query“ nicht in Offline-Karten gefunden und keine Internetverbindung für Online-Suche.",
                    tr = "“$query” çevrimdışı haritalarda bulunamadı ve çevrimiçi arama için internet yok.",
                    en = "\"$query\" not found in offline maps and no internet connection for fallback search."
                )
            } else {
                msg(
                    lang,
                    ar = "لم يتم العثور على «$query» في خرائط OsmAnd المثبتة.",
                    de = "„$query“ nicht in den installierten OsmAnd-Karten gefunden.",
                    tr = "“$query” yüklü OsmAnd haritalarında bulunamadı.",
                    en = "\"$query\" was not found in installed OsmAnd maps."
                )
            }
            return
        }

        val parsed = AchourAddressSearchHelper.parseQuery(query)
        val queryForGeocoder = parsed.normalizedCoreQuery.ifBlank { query }

        OsmAndTaskManager.executeTask(object : android.os.AsyncTask<Void, Void, List<VoiceDestinationCandidate>>() {
            override fun doInBackground(vararg params: Void?): List<VoiceDestinationCandidate> {
                return try {
                    val geocoder = Geocoder(activity, AchourVoiceHelper.localeForLang(lang))
                    geocoder.getFromLocationName(queryForGeocoder, 10).orEmpty()
                        .map { addr ->
                            val streetLine = listOfNotNull(addr.thoroughfare, addr.subThoroughfare)
                                .joinToString(" ").trim()
                            val title = AchourAddressSearchHelper.buildDisplayTitle(
                                rawName = streetLine.ifBlank { addr.featureName },
                                streetName = addr.thoroughfare,
                                relatedObjectName = addr.locality
                            ).ifBlank { queryForGeocoder }
                            val cityLabel = addr.locality?.takeIf { it.isNotBlank() }
                            val sub = listOfNotNull(addr.postalCode, cityLabel, addr.adminArea, addr.countryName)
                                .distinct().joinToString(" · ")
                            val dist = MapUtils.getDistance(center.latitude, center.longitude, addr.latitude, addr.longitude)
                            val score = AchourAddressSearchHelper.scoreCandidate(
                                parsed = parsed,
                                title = title,
                                subtitle = sub,
                                cityName = cityLabel,
                                isHouseObject = !addr.subThoroughfare.isNullOrBlank(),
                                isStreetObject = !addr.thoroughfare.isNullOrBlank(),
                                isSavedPlace = false,
                                distanceMeters = dist
                            )
                            score to VoiceDestinationCandidate(
                                title = title,
                                subtitle = sub,
                                lat = addr.latitude,
                                lon = addr.longitude,
                                fromOfflineOsmAnd = false,
                                isConfirmedType = false,
                                isSavedPlace = false,
                                pointType = PointDescription.POINT_TYPE_LOCATION,
                                distanceMeters = dist
                            )
                        }
                        .filter { (_, cand) ->
                            AchourAddressSearchHelper.matchesCityScope(parsed, cand.title, cand.subtitle, null)
                        }
                        .sortedByDescending { it.first }
                        .map { it.second }
                        .take(5)
                } catch (_: Throwable) {
                    emptyList()
                }
            }

            override fun onPostExecute(result: List<VoiceDestinationCandidate>) {
                if (sessionToken.get() != token || uiState == VoiceUiState.HIDDEN || uiState == VoiceUiState.PAUSED) {
                    return
                }
                if (result.isNotEmpty()) {
                    evaluateAndPromptCandidates(result, query, lang)
                } else {
                    uiState = VoiceUiState.ERROR
                    statusMessage = msg(
                        lang,
                        ar = "لم يتم العثور على «$query». تأكد من تنزيل خريطة المنطقة أو وضوح الاسم.",
                        de = "„$query“ nicht gefunden. Bitte Offline-Karte prüfen oder Namen genauer nennen.",
                        tr = "“$query” bulunamadı. Çevrimdışı haritayı kontrol edin veya tekrar deneyin.",
                        en = "Could not find \"$query\". Check downloaded maps or try speaking more clearly."
                    )
                }
            }
        })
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

    private fun normalizeForCommand(raw: String): String {
        val noDiacritics = raw.replace(Regex("[\u064B-\u065F\u0670]"), "")
        val folded = buildString(noDiacritics.length) {
            for (ch in noDiacritics.lowercase(Locale.ROOT)) {
                append(
                    when (ch) {
                        'أ', 'إ', 'آ' -> 'ا'
                        'ة' -> 'ه'
                        'ى' -> 'ي'
                        'ı' -> 'i'
                        'ş' -> 's'
                        'ğ' -> 'g'
                        'ç' -> 'c'
                        'ö' -> 'o'
                        'ü' -> 'u'
                        else -> ch
                    }
                )
            }
        }
        return folded
            .replace(Regex("[.,!?;:،؟»«\"'„“()\\[\\]-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun classifyYesNoCancel(norm: String): VoiceYesNoIntent {
        if (norm.isEmpty()) return VoiceYesNoIntent.UNKNOWN
        val tokens = norm.split(" ").toSet()

        val cancelPhrases = listOf("vergiss es", "الغاء", "الغي", "الغ", "abbrechen", "abbruch", "iptal", "vazgec", "cancel", "abort", "quit", "dismiss")
        val cancelTokens = setOf("توقف", "اوقف", "قف", "خلاص", "اغلق", "سكر", "انهاء", "stopp", "stop", "beenden", "schliessen", "durdur", "kapat", "cik", "bitir", "exit", "close")
        if (cancelPhrases.any { norm == it || norm.contains(" $it ") || norm.startsWith("$it ") || norm.endsWith(" $it") } ||
            tokens.any { it in cancelTokens }
        ) {
            return VoiceYesNoIntent.CANCEL
        }

        val yesTokens = setOf(
            "نعم", "اجل", "ايوه", "ايوا", "اي", "موافق", "ابدا", "انطلق", "تمام", "اوكي", "حسنا", "طيب", "ماشي", "اكيد",
            "ja", "jawohl", "genau", "richtig", "klar", "los", "start", "starten", "einverstanden", "okay", "ok", "gut",
            "evet", "olur", "baslat", "basla", "gidelim", "dogru", "onay", "onayliyorum", "peki",
            "yes", "yeah", "yep", "sure", "confirm", "go"
        )
        val noTokens = setOf(
            "لا", "كلا", "خطا", "غلط", "ارجع",
            "nein", "nicht", "falsch", "zuruck", "nee",
            "hayir", "yok", "degil", "yanlis", "geri", "olmaz",
            "no", "nope", "wrong", "back", "other", "different"
        )

        val hasYes = tokens.any { it in yesTokens } || norm.contains("navigation starten") || norm.contains("start navigation")
        val hasNo = tokens.any { it in noTokens } || norm.contains("nicht starten") || norm.contains("do not") || norm.contains("dont")

        // Ambiguous utterance containing both yes and no -> force retry.
        if (hasYes && hasNo) return VoiceYesNoIntent.UNKNOWN
        if (hasNo) return VoiceYesNoIntent.NO
        if (hasYes) return VoiceYesNoIntent.YES
        return VoiceYesNoIntent.UNKNOWN
    }

    private fun parseOptionIndex(norm: String): Int? {
        val wordList = norm.split(" ").filter { it.isNotEmpty() }
        if (wordList.isEmpty() || wordList.size > 4) return null
        val tokens = wordList.toSet()
        return when {
            tokens.any { it in setOf("1", "الاول", "اول", "واحد", "erste", "erster", "erstes", "eins", "ein", "birinci", "bir", "first", "one") } -> 0
            tokens.any { it in setOf("2", "الثاني", "ثاني", "اثنين", "اتنين", "zweite", "zweiter", "zweites", "zwei", "ikinci", "iki", "second", "two") } -> 1
            tokens.any { it in setOf("3", "الثالث", "ثالث", "ثلاثه", "dritte", "dritter", "drittes", "drei", "ucuncu", "uc", "third", "three") } -> 2
            else -> null
        }
    }

    private fun msg(lang: String, ar: String, de: String, tr: String, en: String): String =
        when (lang) {
            "ar" -> ar
            "de" -> de
            "tr" -> tr
            else -> en
        }
}
