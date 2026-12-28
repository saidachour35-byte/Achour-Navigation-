package com.achour.navigation.ui

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.achour.navigation.AchourVoiceHelper
import com.achour.navigation.voice.AchourInstalledPackInfo
import com.achour.navigation.voice.AchourVoicePackManager
import com.achour.navigation.voice.AchourVoicePackSpec
import com.achour.navigation.voice.AchourVoicePackType
import net.osmand.plus.OsmandApplication
import net.osmand.plus.settings.backend.ApplicationMode
import java.util.Locale

private val VBg = Color(0xFF070D18)
private val VSurface = Color(0xFF0B1220)
private val VCard = Color(0xFF0F172A)
private val VBorder = Color(0xFF1E293B)
private val VBlue = Color(0xFF0B4DA2)
private val VSky = Color(0xFF38BDF8)
private val VGreen = Color(0xFF34D399)
private val VAmber = Color(0xFFFBBF24)
private val VRed = Color(0xFFEF4444)
private val VText = Color(0xFFF8FAFC)
private val VMuted = Color(0xFF94A3B8)

/**
 * Achour Navigation Voice Library & Pack Manager wired directly to OsmAnd r5.5.
 *
 * Combines ONLY verified, real voice sources (zero mock or fabricated entries):
 *   1. Official OsmAnd TTS prompt scripts (*_tts.js, GPLv3) — speak dynamic street names & numbers
 *   2. Official OsmAnd recorded human packs (*.voice.zip, GPLv3) — 100% offline, NO dynamic street names
 *   3. Real installed Android TextToSpeech voices on the user's device (strictly per language)
 *
 * Supports independent per-language selection, online preview without downloading full packs,
 * 1-tap download with progress %, local storage manager, update check, delete, RTL & car landscape.
 */
class AchourVoiceSettingsActivity : ComponentActivity() {

    private var tts: TextToSpeech? = null
    private val ttsReadyState = mutableStateOf(false)
    private val ttsErrorState = mutableStateOf(false)
    private val installedVoicesState = mutableStateOf<List<Voice>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as OsmandApplication
        val initialLang = intent.getStringExtra("lang")?.takeIf { it.isNotBlank() }
            ?.let { AchourVoiceHelper.normalizeLang(it) }
            ?: run {
                val pref: String? = app.settings.PREFERRED_LOCALE.get()
                AchourVoiceHelper.normalizeLang(if (pref.isNullOrBlank()) "de" else pref)
            }

        tts = TextToSpeech(this) { status ->
            runOnUiThread {
                if (status == TextToSpeech.SUCCESS) {
                    ttsReadyState.value = true
                    installedVoicesState.value = tts?.voices?.toList().orEmpty()
                } else {
                    ttsErrorState.value = true
                }
            }
        }

        setContent {
            AchourVoiceSettingsScreen(
                app = app,
                initialLang = initialLang,
                ttsReady = ttsReadyState.value,
                ttsError = ttsErrorState.value,
                allInstalledVoices = installedVoicesState.value,
                onPreviewDeviceVoice = { lang, voice -> previewDeviceVoice(lang, voice) },
                onPreviewLangSample = { lang -> previewLangSampleWithSavedVoice(lang) },
                onSelectDeviceVoice = { lang, voice ->
                    AchourVoiceHelper.saveSelectedVoice(this, lang, voice.name)
                    // Also make sure the matching OsmAnd TTS script is active if installed
                    val ttsDir = AchourVoiceHelper.getSelectedProvider(this, lang)
                        ?.takeIf { it.contains("tts") }
                        ?: AchourVoicePackManager.defaultTtsProviderForLang(lang)
                    val matchingSpec = AchourVoicePackManager.packsForLanguage(lang)
                        .firstOrNull { it.providerDirName == ttsDir && it.type == AchourVoicePackType.TTS_SCRIPT }
                    if (matchingSpec != null && AchourVoicePackManager.isPackInstalled(app, matchingSpec)) {
                        AchourVoicePackManager.activatePackInOsmAnd(app, this, matchingSpec)
                    } else {
                        val mode = app.settings.applicationMode ?: ApplicationMode.CAR
                        app.settings.VOICE_PROVIDER.setModeValue(mode, ttsDir)
                        app.initVoiceCommandPlayer(this, mode, null, false, false, true, false)
                    }
                    previewDeviceVoice(lang, voice)
                },
                onOpenAndroidTtsInstaller = {
                    runCatching {
                        startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                    }
                },
                onBack = { finish() }
            )
        }
    }

    private fun previewDeviceVoice(lang: String, voice: Voice) {
        AchourVoicePackManager.stopPreviewAudio()
        val engine = tts ?: return
        if (!ttsReadyState.value) return
        engine.stop()
        engine.voice = voice
        engine.setSpeechRate(0.96f)
        engine.speak(
            AchourVoiceHelper.getSamplePhrase(lang),
            TextToSpeech.QUEUE_FLUSH,
            null,
            "achour_preview_${System.currentTimeMillis()}"
        )
    }

    private fun previewLangSampleWithSavedVoice(lang: String) {
        AchourVoicePackManager.stopPreviewAudio()
        val engine = tts ?: return
        if (!ttsReadyState.value) return
        engine.stop()
        val locale = AchourVoiceHelper.localeForLang(lang)
        engine.language = locale
        AchourVoiceHelper.applySavedVoiceIfAvailable(application as OsmandApplication, engine, locale)
        engine.setSpeechRate(0.96f)
        engine.speak(
            AchourVoiceHelper.getSamplePhrase(lang),
            TextToSpeech.QUEUE_FLUSH,
            null,
            "achour_pack_preview_${System.currentTimeMillis()}"
        )
    }

    override fun onPause() {
        AchourVoicePackManager.stopPreviewAudio()
        tts?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        AchourVoicePackManager.stopPreviewAudio()
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AchourVoiceSettingsScreen(
    app: OsmandApplication,
    initialLang: String,
    ttsReady: Boolean,
    ttsError: Boolean,
    allInstalledVoices: List<Voice>,
    onPreviewDeviceVoice: (String, Voice) -> Unit,
    onPreviewLangSample: (String) -> Unit,
    onSelectDeviceVoice: (String, Voice) -> Unit,
    onOpenAndroidTtsInstaller: () -> Unit,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540

    var selectedTab by remember { mutableStateOf(initialLang) } // "de" | "ar" | "tr" | "en" | "saved"
    val uiLang = if (selectedTab == "saved") initialLang else selectedTab
    val layoutDir = if (uiLang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr

    var refreshTick by remember { mutableIntStateOf(0) }
    var downloadProgress by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var previewingPackId by remember { mutableStateOf<String?>(null) }
    var packToDelete by remember { mutableStateOf<AchourVoicePackSpec?>(null) }
    var checkingUpdateId by remember { mutableStateOf<String?>(null) }
    var genderFilter by remember { mutableStateOf("all") }

    val activeProviderForLang = remember(selectedTab, refreshTick) {
        if (selectedTab == "saved") null
        else AchourVoiceHelper.getSelectedProvider(context, selectedTab)
            ?: app.settings.VOICE_PROVIDER.get()
    }
    val savedVoiceName = remember(selectedTab, refreshTick) {
        if (selectedTab == "saved") null
        else AchourVoiceHelper.getSelectedVoiceName(context, selectedTab)
    }

    val catalogForLang = remember(selectedTab) {
        if (selectedTab == "saved") emptyList()
        else AchourVoicePackManager.packsForLanguage(selectedTab)
    }

    val installedPacks = remember(refreshTick) {
        AchourVoicePackManager.listInstalledPacks(app)
    }
    val totalUsedBytes = remember(refreshTick) {
        AchourVoicePackManager.totalInstalledBytes(app)
    }

    val deviceVoicesForLang = remember(allInstalledVoices, selectedTab) {
        if (selectedTab == "saved") emptyList()
        else allInstalledVoices
            .filter { AchourVoiceHelper.normalizeLang(it.locale?.language) == selectedTab }
            .sortedWith(
                compareBy<Voice> { !AchourVoiceHelper.isOfflineVoice(it) }
                    .thenByDescending { it.quality }
                    .thenBy { AchourVoiceHelper.getFriendlyVoiceTitle(it) }
            )
    }

    val filteredDeviceVoices = remember(deviceVoicesForLang, genderFilter) {
        if (genderFilter == "all") deviceVoicesForLang
        else deviceVoicesForLang.filter { AchourVoiceHelper.classifyGender(it) == genderFilter }
    }

    fun triggerDownload(spec: AchourVoicePackSpec, forceUpdate: Boolean) {
        if (downloadProgress.containsKey(spec.id)) return
        downloadProgress = downloadProgress + (spec.id to 0.02f)
        AchourVoicePackManager.downloadOrUpdatePack(
            app = app,
            spec = spec,
            forceUpdate = forceUpdate,
            onProgress = { pct ->
                downloadProgress = downloadProgress + (spec.id to pct)
            },
            onComplete = { res ->
                downloadProgress = downloadProgress - spec.id
                res.onSuccess {
                    refreshTick += 1
                    Toast.makeText(
                        context,
                        when (uiLang) {
                            "ar" -> "تم تنزيل الحزمة محلياً (${AchourVoicePackManager.formatBytes(it)})"
                            "de" -> "Paket lokal gespeichert (${AchourVoicePackManager.formatBytes(it)})"
                            "tr" -> "Paket cihaza indirildi (${AchourVoicePackManager.formatBytes(it)})"
                            else -> "Pack saved locally (${AchourVoicePackManager.formatBytes(it)})"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        when (uiLang) {
                            "ar" -> "فشل التنزيل: ${err.message}"
                            "de" -> "Download fehlgeschlagen: ${err.message}"
                            "tr" -> "İndirme hatası: ${err.message}"
                            else -> "Download failed: ${err.message}"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        MaterialTheme(colorScheme = darkColorScheme()) {
            Scaffold(
                containerColor = VBg,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = VSurface,
                            titleContentColor = Color.White
                        ),
                        navigationIcon = {
                            IconButton(onClick = {
                                AchourVoicePackManager.stopPreviewAudio()
                                onBack()
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = when (uiLang) {
                                        "ar" -> "مكتبة أصوات الملاحة"
                                        "de" -> "Navigationsstimmen"
                                        "tr" -> "Navigasyon Sesleri"
                                        else -> "Navigation Voice Library"
                                    },
                                    fontSize = if (isLandscapeCompact) 15.sp else 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${when (uiLang) {
                                        "ar" -> "المساحة المستخدمة محلياً"
                                        "de" -> "Lokaler Speicher"
                                        "tr" -> "Yerel depolama"
                                        else -> "Local storage"
                                    }}: ${AchourVoicePackManager.formatBytes(totalUsedBytes)} · ${installedPacks.size}",
                                    fontSize = 11.sp,
                                    color = VMuted
                                )
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = if (isLandscapeCompact) 14.dp else 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Independent language tabs + Downloaded storage manager tab
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val tabs = listOf(
                            "de" to "Deutsch",
                            "ar" to "العربية",
                            "tr" to "Türkçe",
                            "en" to "English",
                            "saved" to when (uiLang) {
                                "ar" -> "المحفوظة"
                                "de" -> "Geladen"
                                "tr" -> "İndirilen"
                                else -> "Saved"
                            }
                        )
                        tabs.forEach { (id, label) ->
                            val active = selectedTab == id
                            Button(
                                onClick = {
                                    AchourVoicePackManager.stopPreviewAudio()
                                    previewingPackId = null
                                    selectedTab = id
                                    genderFilter = "all"
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(vertical = if (isLandscapeCompact) 7.dp else 9.dp, horizontal = 2.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (active) VBlue else Color(0xFF1E293B),
                                    contentColor = Color.White
                                )
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (selectedTab == "saved") {
                        // Downloaded Packs & Storage Manager view
                        DownloadedPacksView(
                            installedPacks = installedPacks,
                            totalBytes = totalUsedBytes,
                            uiLang = uiLang,
                            downloadProgress = downloadProgress,
                            checkingUpdateId = checkingUpdateId,
                            onActivate = { spec ->
                                if (AchourVoicePackManager.activatePackInOsmAnd(app, context, spec)) {
                                    refreshTick += 1
                                    Toast.makeText(
                                        context,
                                        when (uiLang) {
                                            "ar" -> "تم تفعيل ${spec.localizedTitle(uiLang)}"
                                            "de" -> "${spec.localizedTitle(uiLang)} aktiviert"
                                            "tr" -> "${spec.localizedTitle(uiLang)} etkinleştirildi"
                                            else -> "${spec.localizedTitle(uiLang)} activated"
                                        },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onCheckAndUpdate = { spec ->
                                checkingUpdateId = spec.id
                                AchourVoicePackManager.checkForUpdate(app, spec) { hasUpdate, err ->
                                    checkingUpdateId = null
                                    if (err != null) {
                                        Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                    } else if (hasUpdate) {
                                        triggerDownload(spec, forceUpdate = true)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            when (uiLang) {
                                                "ar" -> "الحزمة محدّثة بالفعل"
                                                "de" -> "Paket ist bereits aktuell"
                                                "tr" -> "Paket zaten güncel"
                                                else -> "Pack is already up to date"
                                            },
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            onDelete = { spec -> packToDelete = spec }
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // Honest notice explaining TTS vs Recorded Human Packs
                            item {
                                Surface(
                                    color = VCard,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, VBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(11.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(Icons.Default.Info, contentDescription = null, tint = VSky, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = when (uiLang) {
                                                "ar" -> "نعرض فقط الأصوات والمصادر الحقيقية المرخصة (GPLv3 من OsmAnd وأصوات Android TTS المثبتة على جهازك). أصوات TTS تنطق أسماء الشوارع والمسافات والأرقام، بينما التسجيلات البشرية الثابتة تعمل دون إنترنت لكنها لا تنطق أسماء الشوارع المتغيرة."
                                                "de" -> "Zeigt ausschließlich echte lizenzierte Quellen (OsmAnd GPLv3-Pakete & installierte Android-TTS-Stimmen). TTS spricht Straßennamen/Nummern; feste Sprachaufnahmen arbeiten offline, nennen aber keine Straßennamen."
                                                "tr" -> "Yalnızca gerçek ve lisanslı kaynaklar listelenir (OsmAnd GPLv3 paketleri ve cihazdaki Android TTS sesleri). TTS sokak adlarını okur; kayıtlı sesler çevrimdışı çalışır ancak sokak adı okuyamaz."
                                                else -> "Only real licensed sources are shown (OsmAnd GPLv3 packs & installed Android TTS voices). TTS reads dynamic street names/numbers; recorded clips work offline without street names."
                                            },
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                            }

                            // Section 1: Official OsmAnd Downloadable Packs (TTS scripts + Recorded human packs)
                            item {
                                SectionTitle(
                                    title = when (uiLang) {
                                        "ar" -> "حزم OsmAnd الحقيقية للتنزيل (${catalogForLang.size})"
                                        "de" -> "Echte OsmAnd-Sprachpakete (${catalogForLang.size})"
                                        "tr" -> "Resmi OsmAnd Ses Paketleri (${catalogForLang.size})"
                                        else -> "Official OsmAnd Voice Packs (${catalogForLang.size})"
                                    }
                                )
                            }

                            itemsIndexed(catalogForLang, key = { _, spec -> spec.id }) { idx, spec ->
                                val numberLabel = String.format(Locale.US, "Voice %02d", idx + 1)
                                val installed = AchourVoicePackManager.isPackInstalled(app, spec)
                                val active = installed && activeProviderForLang == spec.providerDirName
                                val progress = downloadProgress[spec.id]
                                val previewing = previewingPackId == spec.id

                                OsmAndPackCard(
                                    numberLabel = numberLabel,
                                    spec = spec,
                                    uiLang = uiLang,
                                    installed = installed,
                                    installedBytes = if (installed) AchourVoicePackManager.installedSizeBytes(app, spec) else 0L,
                                    active = active,
                                    downloadProgress = progress,
                                    previewing = previewing,
                                    onPreview = {
                                        if (spec.type == AchourVoicePackType.RECORDED_HUMAN) {
                                            if (previewing) {
                                                AchourVoicePackManager.stopPreviewAudio()
                                                previewingPackId = null
                                            } else {
                                                previewingPackId = spec.id
                                                AchourVoicePackManager.previewRecordedPack(
                                                    app = app,
                                                    spec = spec,
                                                    onStarted = {},
                                                    onFinished = { previewingPackId = null },
                                                    onError = { err ->
                                                        previewingPackId = null
                                                        Toast.makeText(
                                                            context,
                                                            when (uiLang) {
                                                                "ar" -> "تعذرت المعاينة عبر الإنترنت: $err"
                                                                "de" -> "Online-Vorschau fehlgeschlagen: $err"
                                                                "tr" -> "Önizleme başarısız: $err"
                                                                else -> "Preview failed: $err"
                                                            },
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                )
                                            }
                                        } else {
                                            onPreviewLangSample(spec.lang)
                                        }
                                    },
                                    onDownload = { triggerDownload(spec, forceUpdate = false) },
                                    onUpdate = { triggerDownload(spec, forceUpdate = true) },
                                    onActivate = {
                                        if (AchourVoicePackManager.activatePackInOsmAnd(app, context, spec)) {
                                            refreshTick += 1
                                            Toast.makeText(
                                                context,
                                                when (uiLang) {
                                                    "ar" -> "تم تفعيل $numberLabel للملاحة"
                                                    "de" -> "$numberLabel für Navigation aktiviert"
                                                    "tr" -> "$numberLabel navigasyon için etkin"
                                                    else -> "$numberLabel activated for navigation"
                                                },
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    onDelete = { packToDelete = spec }
                                )
                            }

                            // Section 2: Real Installed Android TTS Voices (dynamic street names!)
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SectionTitle(
                                        title = when (uiLang) {
                                            "ar" -> "أصوات Android TTS المثبتة (${deviceVoicesForLang.size})"
                                            "de" -> "Installierte Android-TTS-Stimmen (${deviceVoicesForLang.size})"
                                            "tr" -> "Yüklü Android TTS Sesleri (${deviceVoicesForLang.size})"
                                            else -> "Installed Android TTS Voices (${deviceVoicesForLang.size})"
                                        }
                                    )
                                    TextButton(onClick = onOpenAndroidTtsInstaller) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp), tint = VSky)
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = when (uiLang) {
                                                "ar" -> "تنزيل أصوات النظام"
                                                "de" -> "System-Stimmen"
                                                "tr" -> "Sistem sesleri"
                                                else -> "System TTS"
                                            },
                                            color = VSky,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            // Honest gender filter (includes Unknown so nothing is guessed)
                            if (deviceVoicesForLang.isNotEmpty()) {
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val chips = listOf(
                                            "all" to when (uiLang) {
                                                "ar" -> "الكل"
                                                "de" -> "Alle"
                                                "tr" -> "Tümü"
                                                else -> "All"
                                            },
                                            AchourVoiceHelper.GENDER_MALE to when (uiLang) {
                                                "ar" -> "رجالي"
                                                "de" -> "Männlich"
                                                "tr" -> "Erkek"
                                                else -> "Male"
                                            },
                                            AchourVoiceHelper.GENDER_FEMALE to when (uiLang) {
                                                "ar" -> "نسائي"
                                                "de" -> "Weiblich"
                                                "tr" -> "Kadın"
                                                else -> "Female"
                                            },
                                            AchourVoiceHelper.GENDER_UNKNOWN to when (uiLang) {
                                                "ar" -> "غير محدد"
                                                "de" -> "Unbekannt"
                                                "tr" -> "Belirsiz"
                                                else -> "Unspecified"
                                            }
                                        )
                                        chips.forEach { (id, label) ->
                                            FilterChip(
                                                selected = genderFilter == id,
                                                onClick = { genderFilter = id },
                                                label = { Text(label, fontSize = 11.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = Color(0xFF0284C7),
                                                    selectedLabelColor = Color.White,
                                                    containerColor = Color(0xFF1E293B),
                                                    labelColor = Color(0xFFCBD5E1)
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            if (ttsError) {
                                item {
                                    Text(
                                        text = when (uiLang) {
                                            "ar" -> "تعذر تشغيل محرك النطق Android TTS على هذا الجهاز."
                                            "de" -> "Android-TTS-Engine konnte nicht gestartet werden."
                                            "tr" -> "Android TTS motoru başlatılamadı."
                                            else -> "Could not initialize Android Text-to-Speech engine."
                                        },
                                        color = VRed,
                                        fontSize = 13.sp
                                    )
                                }
                            } else if (!ttsReady) {
                                item {
                                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = VSky, modifier = Modifier.size(28.dp))
                                    }
                                }
                            } else if (filteredDeviceVoices.isEmpty()) {
                                item {
                                    Surface(
                                        color = VCard,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, VBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = when (uiLang) {
                                                    "ar" -> "لا توجد أصوات Android TTS مثبتة لهذه اللغة/التصفية حالياً."
                                                    "de" -> "Keine installierten Android-TTS-Stimmen für diesen Filter gefunden."
                                                    "tr" -> "Bu dil/filtre için yüklü Android TTS sesi bulunamadı."
                                                    else -> "No installed Android TTS voices match this language/filter."
                                                },
                                                color = VText,
                                                fontSize = 13.sp
                                            )
                                            OutlinedButton(
                                                onClick = onOpenAndroidTtsInstaller,
                                                border = BorderStroke(1.dp, VBorder)
                                            ) {
                                                Text(
                                                    text = when (uiLang) {
                                                        "ar" -> "تنزيل حزم TTS من إعدادات النظام"
                                                        "de" -> "Android-TTS-Daten installieren"
                                                        "tr" -> "Sistem TTS verilerini yükle"
                                                        else -> "Install System TTS Data"
                                                    },
                                                    color = VSky,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                itemsIndexed(filteredDeviceVoices, key = { _, v -> v.name }) { idx, voice ->
                                    val voiceNum = String.format(Locale.US, "Voice %02d", catalogForLang.size + idx + 1)
                                    val isSelected = voice.name == savedVoiceName
                                    val isOffline = AchourVoiceHelper.isOfflineVoice(voice)
                                    val gender = AchourVoiceHelper.classifyGender(voice)
                                    val realTitle = AchourVoiceHelper.getFriendlyVoiceTitle(voice)

                                    Surface(
                                        color = if (isSelected) Color(0xFF0C2A4D) else VCard,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, if (isSelected) VSky else VBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .background(Color(0xFF1E293B), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.RecordVoiceOver,
                                                    contentDescription = null,
                                                    tint = VSky,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "$voiceNum · $realTitle",
                                                    color = VText,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val genderText = when (gender) {
                                                    AchourVoiceHelper.GENDER_MALE -> when (uiLang) {
                                                        "ar" -> "رجالي"
                                                        "de" -> "Männlich"
                                                        "tr" -> "Erkek"
                                                        else -> "Male"
                                                    }
                                                    AchourVoiceHelper.GENDER_FEMALE -> when (uiLang) {
                                                        "ar" -> "نسائي"
                                                        "de" -> "Weiblich"
                                                        "tr" -> "Kadın"
                                                        else -> "Female"
                                                    }
                                                    else -> when (uiLang) {
                                                        "ar" -> "الجنس غير محدد"
                                                        "de" -> "Geschlecht unbekannt"
                                                        "tr" -> "Cinsiyet belirtilmemiş"
                                                        else -> "Gender unspecified"
                                                    }
                                                }
                                                val netText = if (isOffline) {
                                                    when (uiLang) {
                                                        "ar" -> "دون إنترنت"
                                                        "de" -> "Offline"
                                                        "tr" -> "Çevrimdışı"
                                                        else -> "Offline"
                                                    }
                                                } else {
                                                    when (uiLang) {
                                                        "ar" -> "عبر الإنترنت"
                                                        "de" -> "Online"
                                                        "tr" -> "Çevrimiçi"
                                                        else -> "Online"
                                                    }
                                                }
                                                Text(
                                                    text = "TTS · ${voice.locale?.toLanguageTag().orEmpty()} · $genderText · $netText",
                                                    color = if (isOffline) VGreen else VAmber,
                                                    fontSize = 10.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            IconButton(onClick = { onPreviewDeviceVoice(selectedTab, voice) }) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = VSky)
                                            }

                                            Button(
                                                onClick = {
                                                    onSelectDeviceVoice(selectedTab, voice)
                                                    refreshTick += 1
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (isSelected) VGreen else VBlue
                                                )
                                            ) {
                                                Text(
                                                    text = if (isSelected) {
                                                        when (uiLang) {
                                                            "ar" -> "مفعّل"
                                                            "de" -> "Aktiv"
                                                            "tr" -> "Etkin"
                                                            else -> "Active"
                                                        }
                                                    } else {
                                                        when (uiLang) {
                                                            "ar" -> "اختيار"
                                                            "de" -> "Wählen"
                                                            "tr" -> "Seç"
                                                            else -> "Use"
                                                        }
                                                    },
                                                    color = if (isSelected) Color(0xFF042F2E) else Color.White,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            packToDelete?.let { spec ->
                AlertDialog(
                    onDismissRequest = { packToDelete = null },
                    containerColor = VSurface,
                    titleContentColor = VText,
                    textContentColor = VMuted,
                    title = {
                        Text(
                            when (uiLang) {
                                "ar" -> "حذف الحزمة الصوتية؟"
                                "de" -> "Sprachpaket löschen?"
                                "tr" -> "Ses paketi silinsin mi?"
                                else -> "Delete voice pack?"
                            }
                        )
                    },
                    text = {
                        Text("${spec.localizedTitle(uiLang)} (${AchourVoicePackManager.formatBytes(AchourVoicePackManager.installedSizeBytes(app, spec))})")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                AchourVoicePackManager.deletePack(app, spec)
                                refreshTick += 1
                                packToDelete = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VRed)
                        ) {
                            Text(
                                when (uiLang) {
                                    "ar" -> "حذف"
                                    "de" -> "Löschen"
                                    "tr" -> "Sil"
                                    else -> "Delete"
                                }
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { packToDelete = null }) {
                            Text(
                                when (uiLang) {
                                    "ar" -> "إلغاء"
                                    "de" -> "Abbrechen"
                                    "tr" -> "İptal"
                                    else -> "Cancel"
                                },
                                color = VSky
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun OsmAndPackCard(
    numberLabel: String,
    spec: AchourVoicePackSpec,
    uiLang: String,
    installed: Boolean,
    installedBytes: Long,
    active: Boolean,
    downloadProgress: Float?,
    previewing: Boolean,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onUpdate: () -> Unit,
    onActivate: () -> Unit,
    onDelete: () -> Unit
) {
    val isTts = spec.type == AchourVoicePackType.TTS_SCRIPT

    Surface(
        color = if (active) Color(0xFF0C2A4D) else VCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (active) VSky else VBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(if (isTts) Color(0xFF0B4DA2).copy(alpha = 0.28f) else Color(0xFF334155), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isTts) Icons.Default.RecordVoiceOver else Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = if (isTts) VSky else VAmber,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$numberLabel · ${spec.localizedTitle(uiLang)}",
                        color = VText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sizeText = AchourVoicePackManager.formatBytes(
                        if (installed && installedBytes > 0L) installedBytes else spec.archiveSizeBytes
                    )
                    Text(
                        text = "${spec.variantLabel} · $sizeText · ${spec.licenseNote}",
                        color = VMuted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isTts) {
                            when (uiLang) {
                                "ar" -> "TTS: ينطق أسماء الشوارع والوجهات والمسافات والأرقام"
                                "de" -> "TTS: spricht Straßennamen, Ziele, Distanzen & Zahlen"
                                "tr" -> "TTS: sokak adlarını, hedefleri ve mesafeleri okur"
                                else -> "TTS: speaks street names, destinations, distances & numbers"
                            }
                        } else {
                            when (uiLang) {
                                "ar" -> "تسجيل ثابت (${spec.clipCount} مقطعاً) · لا ينطق أسماء الشوارع المتغيرة"
                                "de" -> "Feste Aufnahmen (${spec.clipCount} Clips) · keine Straßennamen"
                                "tr" -> "Sabit kayıt (${spec.clipCount} klip) · sokak adını okumaz"
                                else -> "Fixed clips (${spec.clipCount}) · cannot read dynamic street names"
                            }
                        },
                        color = if (isTts) VGreen else VAmber,
                        fontSize = 10.5.sp,
                        maxLines = 2
                    )
                }
            }

            if (downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { downloadProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = VSky,
                    trackColor = Color(0xFF1E293B)
                )
                Text(
                    text = "${(downloadProgress * 100).toInt()}%",
                    color = VSky,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPreview,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, VBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (previewing) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = VSky,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = when (uiLang) {
                                "ar" -> if (previewing) "إيقاف" else "معاينة"
                                "de" -> if (previewing) "Stopp" else "Probe"
                                "tr" -> if (previewing) "Durdur" else "Dinle"
                                else -> if (previewing) "Stop" else "Preview"
                            },
                            color = VSky,
                            fontSize = 11.sp
                        )
                    }

                    if (!installed) {
                        Button(
                            onClick = onDownload,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VBlue),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${when (uiLang) {
                                    "ar" -> "تنزيل"
                                    "de" -> "Laden"
                                    "tr" -> "İndir"
                                    else -> "Download"
                                }} (${AchourVoicePackManager.formatBytes(spec.archiveSizeBytes)})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    } else {
                        Button(
                            onClick = onActivate,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (active) VGreen else VBlue),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (active) {
                                    when (uiLang) {
                                        "ar" -> "مفعّل"
                                        "de" -> "Aktiv"
                                        "tr" -> "Etkin"
                                        else -> "Active"
                                    }
                                } else {
                                    when (uiLang) {
                                        "ar" -> "تفعيل"
                                        "de" -> "Aktivieren"
                                        "tr" -> "Etkinleştir"
                                        else -> "Activate"
                                    }
                                },
                                color = if (active) Color(0xFF042F2E) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(onClick = onUpdate, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = VSky, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = VRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadedPacksView(
    installedPacks: List<AchourInstalledPackInfo>,
    totalBytes: Long,
    uiLang: String,
    downloadProgress: Map<String, Float>,
    checkingUpdateId: String?,
    onActivate: (AchourVoicePackSpec) -> Unit,
    onCheckAndUpdate: (AchourVoicePackSpec) -> Unit,
    onDelete: (AchourVoicePackSpec) -> Unit
) {
    if (installedPacks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = VMuted, modifier = Modifier.size(44.dp))
                Text(
                    text = when (uiLang) {
                        "ar" -> "لا توجد حزم صوتية منزّلة محلياً بعد"
                        "de" -> "Noch keine Sprachpakete heruntergeladen"
                        "tr" -> "Henüz indirilmiş ses paketi yok"
                        else -> "No voice packs downloaded locally yet"
                    },
                    color = VText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        return
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Surface(
                color = VCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, VBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (uiLang) {
                            "ar" -> "إجمالي الحزم المحفوظة: ${installedPacks.size}"
                            "de" -> "Geladene Pakete: ${installedPacks.size}"
                            "tr" -> "İndirilen paketler: ${installedPacks.size}"
                            else -> "Downloaded packs: ${installedPacks.size}"
                        },
                        color = VText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = AchourVoicePackManager.formatBytes(totalBytes),
                        color = VGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        itemsIndexed(installedPacks, key = { _, info -> info.spec.id }) { _, info ->
            val spec = info.spec
            val progress = downloadProgress[spec.id]
            Surface(
                color = VCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, VBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${spec.lang.uppercase()} · ${spec.localizedTitle(uiLang)}",
                                color = VText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${AchourVoicePackManager.formatBytes(info.diskBytes)} · ${info.installedDate}",
                                color = VMuted,
                                fontSize = 11.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { onActivate(spec) }) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = VGreen)
                            }
                            IconButton(
                                onClick = { onCheckAndUpdate(spec) },
                                enabled = checkingUpdateId != spec.id && progress == null
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = VSky)
                            }
                            IconButton(onClick = { onDelete(spec) }) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = VRed)
                            }
                        }
                    }
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = VSky
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        color = VMuted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
    )
}
