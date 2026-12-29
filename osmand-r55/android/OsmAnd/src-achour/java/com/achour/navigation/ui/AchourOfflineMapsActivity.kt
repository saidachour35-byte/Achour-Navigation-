package com.achour.navigation.ui

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.achour.navigation.maps.AchourMapSource
import com.achour.navigation.maps.AchourMapSourceManager
import com.achour.navigation.maps.AchourMapUpdateMonitor
import kotlinx.coroutines.delay
import net.osmand.IndexConstants
import net.osmand.plus.OsmandApplication
import net.osmand.plus.download.DownloadActivityType
import net.osmand.plus.download.DownloadIndexesThread
import net.osmand.plus.download.IndexItem
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private data class LocalMapEntry(
    val file: File,
    val baseKey: String,
    val displayName: String,
    val isRoadsOnly: Boolean,
    val sizeBytes: Long,
    val matchedRemote: RemoteMapEntry? = null
) {
    val isOutdated: Boolean
        get() = matchedRemote?.isOutdated == true
}

private data class RemoteMapEntry(
    val item: IndexItem,
    val baseKey: String,
    val displayName: String,
    val fileName: String,
    val countryKey: String,
    val countryLabel: String,
    val stateKey: String?,
    val stateLabel: String?,
    val isRoadsOnly: Boolean,
    val sizeMb: Double,
    val dataDate: String?,
    val isDownloaded: Boolean,
    val isOutdated: Boolean
)

private data class StateGroup(
    val key: String,
    val label: String,
    val entries: List<RemoteMapEntry>
) {
    val pendingEntries: List<RemoteMapEntry>
        get() = entries.filter { !it.isDownloaded || it.isOutdated }
    val totalPendingMb: Double
        get() = pendingEntries.sumOf { it.sizeMb }
    val totalSizeMb: Double
        get() = entries.sumOf { it.sizeMb }
    val downloadedCount: Int
        get() = entries.count { it.isDownloaded }
    val outdatedCount: Int
        get() = entries.count { it.isDownloaded && it.isOutdated }
}

private data class CountryGroup(
    val key: String,
    val label: String,
    val directEntries: List<RemoteMapEntry>,
    val states: List<StateGroup>
) {
    val allEntries: List<RemoteMapEntry>
        get() = directEntries + states.flatMap { it.entries }
    val pendingEntries: List<RemoteMapEntry>
        get() = allEntries.filter { !it.isDownloaded || it.isOutdated }
    val totalPendingMb: Double
        get() = pendingEntries.sumOf { it.sizeMb }
    val totalSizeMb: Double
        get() = allEntries.sumOf { it.sizeMb }
    val downloadedCount: Int
        get() = allEntries.count { it.isDownloaded }
    val outdatedCount: Int
        get() = allEntries.count { it.isDownloaded && it.isOutdated }
}

/**
 * Native Achour Offline Maps Manager backed directly by OsmAnd r5.5's official
 * DownloadIndexesThread, IndexItem, and ResourceManager.
 *
 * Fixes:
 *  1) Country/State one-tap batch downloads queued sequentially via OsmAnd's DownloadIndexesThread.
 *  2) Clean hierarchical catalog (Country -> State -> Sub-region) separating Full Maps vs Roads Only.
 *  3) Displays real server map data release date from IndexItem only (never fabricated timestamps).
 *  4) Dedicated Updates section on Installed tab with per-map Update & Update All buttons.
 *  5) Automatic update checks when internet becomes available via AchourMapUpdateMonitor.
 *  6) Honest note distinguishing static .obf road data from live temporary road closures / Baustellen.
 */
class AchourOfflineMapsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OsmandApplication
        val prefLang = app.settings.PREFERRED_LOCALE.get()
        val lang = AchourVoiceHelper.normalizeLang(
            if (prefLang.isNullOrBlank()) "de" else prefLang
        )

        setContent {
            val colors = AchourPreferences.resolveColors(this, isSystemInDarkTheme())
            val layoutDir = if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
            val textScale = AchourPreferences.getUiTextScale(this)

            CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                MaterialTheme(
                    colorScheme = if (colors.isDark) darkColorScheme(
                        primary = colors.primary,
                        background = colors.background,
                        surface = colors.surface
                    ) else lightColorScheme(
                        primary = colors.primary,
                        background = colors.background,
                        surface = colors.surface
                    )
                ) {
                    AchourOfflineMapsScreen(
                        app = app,
                        lang = lang,
                        colors = colors,
                        textScale = textScale,
                        onOpenOsmMaps = {
                            startActivity(Intent(this, AchourOsmMapsActivity::class.java))
                        },
                        onBack = { finish() }
                    )
                }
            }
        }
    }
}

private fun hasNetworkConnection(context: Context): Boolean {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
}

private fun normalizeBaseKey(rawFileName: String): String {
    return rawFileName
        .removeSuffix(IndexConstants.BINARY_ROAD_MAP_INDEX_EXT_ZIP)
        .removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT_ZIP)
        .removeSuffix(IndexConstants.BINARY_ROAD_MAP_INDEX_EXT)
        .removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT)
        .lowercase(Locale.ROOT)
}

private val CONTINENT_SUFFIXES = setOf(
    "europe", "asia", "africa", "northamerica", "southamerica",
    "australia-oceania", "centralamerica", "russia", "antarctica"
)

private fun prettifySlug(slug: String): String {
    return slug.split('-', '_')
        .filter { it.isNotBlank() }
        .joinToString(" ") { part ->
            part.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
        .ifBlank { slug }
}

private fun parseHierarchy(fileName: String, isRoadsOnly: Boolean): Triple<String, String?, String> {
    val stripped = fileName
        .removeSuffix(IndexConstants.BINARY_ROAD_MAP_INDEX_EXT_ZIP)
        .removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT_ZIP)
        .replace(Regex("""_\d+$"""), "")
    val rawParts = stripped.split('_').filter { it.isNotBlank() }
    val parts = rawParts.filterNot { it.lowercase(Locale.ROOT) in CONTINENT_SUFFIXES }
    val countrySlug = parts.firstOrNull()?.lowercase(Locale.ROOT) ?: "other"
    val stateSlug = when {
        parts.size >= 3 -> parts[1].lowercase(Locale.ROOT)
        parts.size == 2 && countrySlug == "germany" -> parts[1].lowercase(Locale.ROOT)
        else -> null
    }
    val subLabel = when {
        parts.size >= 3 -> prettifySlug(parts.drop(2).joinToString(" "))
        parts.size == 2 -> prettifySlug(parts[1])
        else -> prettifySlug(countrySlug)
    }
    val suffix = if (isRoadsOnly) " (Roads)" else ""
    return Triple(countrySlug, stateSlug, subLabel + suffix)
}

private fun loadRemoteCatalog(app: OsmandApplication): List<RemoteMapEntry> {
    val indexes = app.downloadThread.indexes ?: return emptyList()
    val types = listOf(DownloadActivityType.NORMAL_FILE, DownloadActivityType.ROADS_FILE)
    val items = runCatching { indexes.getIndexItems(types) }.getOrDefault(emptyList())
    val regions = app.regions

    return items.map { item ->
        val isRoads = item.type == DownloadActivityType.ROADS_FILE
        val (countrySlug, stateSlug, parsedSub) = parseHierarchy(item.fileName, isRoads)
        val countryLabel = prettifySlug(countrySlug)
        val stateLabel = stateSlug?.let { prettifySlug(it) }
        val visible = runCatching {
            item.getVisibleName(app, regions, true)?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: parsedSub
        val dataDate = AchourMapUpdateMonitor.readRealIndexDate(item)

        RemoteMapEntry(
            item = item,
            baseKey = normalizeBaseKey(item.fileName),
            displayName = visible,
            fileName = item.fileName,
            countryKey = countrySlug,
            countryLabel = countryLabel,
            stateKey = stateSlug?.let { "$countrySlug/$it" },
            stateLabel = stateLabel,
            isRoadsOnly = isRoads,
            sizeMb = item.archiveSizeMB,
            dataDate = dataDate,
            isDownloaded = item.isDownloaded,
            isOutdated = item.isOutdated
        )
    }.sortedWith(
        compareBy<RemoteMapEntry> { it.countryLabel.lowercase(Locale.ROOT) }
            .thenBy { it.stateLabel.orEmpty().lowercase(Locale.ROOT) }
            .thenBy { it.displayName.lowercase(Locale.ROOT) }
    )
}

private fun buildCountryGroups(entries: List<RemoteMapEntry>): List<CountryGroup> {
    return entries.groupBy { it.countryKey }.map { (cKey, cEntries) ->
        val cLabel = cEntries.first().countryLabel
        val direct = cEntries.filter { it.stateKey == null }
        val states = cEntries.filter { it.stateKey != null }
            .groupBy { it.stateKey!! }
            .map { (sKey, sEntries) ->
                StateGroup(
                    key = sKey,
                    label = sEntries.first().stateLabel ?: sKey,
                    entries = sEntries.sortedBy { it.displayName.lowercase(Locale.ROOT) }
                )
            }
            .sortedBy { it.label.lowercase(Locale.ROOT) }

        CountryGroup(
            key = cKey,
            label = cLabel,
            directEntries = direct.sortedBy { it.displayName.lowercase(Locale.ROOT) },
            states = states
        )
    }.sortedBy { it.label.lowercase(Locale.ROOT) }
}

private fun scanInstalledMaps(
    app: OsmandApplication,
    remoteIndexByKey: Map<String, RemoteMapEntry>
): List<LocalMapEntry> {
    val result = ArrayList<LocalMapEntry>()
    val mapsDir = app.getAppPath(IndexConstants.MAPS_PATH)
    mapsDir?.listFiles()?.forEach { f ->
        if (f.isFile && f.name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT, ignoreCase = true)) {
            val baseKey = normalizeBaseKey(f.name)
            val matched = remoteIndexByKey["std:$baseKey"]
            val clean = matched?.displayName ?: f.name
                .removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT)
                .replace('_', ' ')
            result.add(LocalMapEntry(f, baseKey, clean, false, f.length(), matched))
        }
    }
    val roadsDir = app.getAppPath(IndexConstants.ROADS_INDEX_DIR)
    roadsDir?.listFiles()?.forEach { f ->
        if (f.isFile && f.name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT, ignoreCase = true)) {
            val baseKey = normalizeBaseKey(f.name)
            val matched = remoteIndexByKey["road:$baseKey"]
            val clean = matched?.displayName ?: f.name
                .removeSuffix(IndexConstants.BINARY_ROAD_MAP_INDEX_EXT)
                .removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT)
                .replace('_', ' ')
            result.add(LocalMapEntry(f, baseKey, clean, true, f.length(), matched))
        }
    }
    return result.sortedWith(
        compareByDescending<LocalMapEntry> { it.isOutdated }
            .thenBy { it.displayName.lowercase(Locale.ROOT) }
    )
}

/**
 * Estimates safe peak free disk space needed when downloading a sequential queue of .obf.zip items.
 * Because OsmAnd extracts one archive at a time, peak temporary overhead is based on the
 * cumulative extracted estimate (~1.5x archive) PLUS the largest single archive buffer (1x).
 */
private fun estimateRequiredDiskMb(items: List<RemoteMapEntry>): Double {
    if (items.isEmpty()) return 0.0
    val cumulativeExtracted = items.sumOf { it.sizeMb } * 1.5
    val largestZipBuffer = items.maxOf { it.sizeMb }
    return cumulativeExtracted + largestZipBuffer + 30.0
}

private fun formatCheckedTime(ms: Long, lang: String): String? {
    if (ms <= 0L) return null
    val fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault())
    val formatted = fmt.format(Date(ms))
    return when (lang) {
        "ar" -> "آخر فحص تحديثات: $formatted"
        "de" -> "Letzte Prüfung: $formatted"
        "tr" -> "Son kontrol: $formatted"
        else -> "Last update check: $formatted"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AchourOfflineMapsScreen(
    app: OsmandApplication,
    lang: String,
    colors: AchourUiColors,
    textScale: Float,
    onOpenOsmMaps: () -> Unit,
    onBack: () -> Unit
) {
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val downloadThread = remember { app.downloadThread }
    val updateMonitor = remember { AchourMapUpdateMonitor.getInstance(app) }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Download Catalog, 1 = Installed & Updates
    var searchQuery by remember { mutableStateOf("") }
    var mapTypeFilter by remember { mutableIntStateOf(0) } // 0 = Full maps (default), 1 = Roads only
    var catalogTick by remember { mutableIntStateOf(0) }
    var installedTick by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var isErrorStatus by remember { mutableStateOf(false) }
    var mapToDelete by remember { mutableStateOf<LocalMapEntry?>(null) }
    var pendingBatchConfirm by remember { mutableStateOf<Pair<String, List<RemoteMapEntry>>?>(null) }
    var lastCheckedMs by remember { mutableLongStateOf(updateMonitor.lastCheckedMs) }

    var expandedCountries by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedStates by remember { mutableStateOf<Set<String>>(emptySet()) }

    var isDownloading by remember { mutableStateOf(downloadThread.isDownloading) }
    var activeItemName by remember { mutableStateOf<String?>(null) }
    var progressPercent by remember { mutableFloatStateOf(0f) }

    val isOnline = remember(catalogTick) { hasNetworkConnection(app) }
    val remoteMaps = remember(catalogTick) { loadRemoteCatalog(app) }
    val remoteByKey = remember(remoteMaps) {
        remoteMaps.associateBy { entry ->
            (if (entry.isRoadsOnly) "road:" else "std:") + entry.baseKey
        }
    }
    val installedMaps = remember(installedTick, remoteByKey) { scanInstalledMaps(app, remoteByKey) }
    val outdatedInstalled = remember(installedMaps) { installedMaps.filter { it.isOutdated } }
    val freeMb = remember(installedTick, catalogTick) {
        runCatching { downloadThread.availableSpace }.getOrDefault(0.0)
    }
    val totalInstalledBytes = remember(installedMaps) { installedMaps.sumOf { it.sizeBytes } }

    // Subscribe to automatic update checks & OsmAnd download callbacks
    DisposableEffect(downloadThread, updateMonitor) {
        val monitorListener = object : AchourMapUpdateMonitor.UpdateListener {
            override fun onMapUpdatesChecked(outdatedCount: Int, checkedMs: Long) {
                lastCheckedMs = checkedMs
                catalogTick += 1
                installedTick += 1
            }
        }
        val listener = object : DownloadIndexesThread.DownloadEvents {
            override fun onUpdatedIndexesList() {
                mainHandler.post {
                    isRefreshing = false
                    updateMonitor.onIndexListRefreshed()
                    lastCheckedMs = updateMonitor.lastCheckedMs
                    catalogTick += 1
                    installedTick += 1
                    if (downloadThread.indexes.isDownloadedFromInternet) {
                        isErrorStatus = false
                        statusMessage = ""
                    }
                }
            }

            override fun downloadInProgress() {
                mainHandler.post {
                    isDownloading = true
                    val current = downloadThread.currentDownloadingItem
                    activeItemName = current?.fileName
                        ?.removeSuffix(IndexConstants.BINARY_ROAD_MAP_INDEX_EXT_ZIP)
                        ?.removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT_ZIP)
                        ?.replace('_', ' ')
                    progressPercent = downloadThread.currentDownloadProgress.coerceIn(0f, 100f)
                }
            }

            override fun downloadingError(error: String) {
                mainHandler.post {
                    isRefreshing = false
                    isDownloading = downloadThread.isDownloading
                    isErrorStatus = true
                    statusMessage = error.ifBlank {
                        when (lang) {
                            "ar" -> "فشل الاتصال بخادم الخرائط."
                            "de" -> "Verbindung zum Kartenserver fehlgeschlagen."
                            "tr" -> "Harita sunucusuna bağlanılamadı."
                            else -> "Failed to connect to map server."
                        }
                    }
                }
            }

            override fun downloadHasFinished() {
                mainHandler.post {
                    isDownloading = downloadThread.isDownloading
                    if (!isDownloading) {
                        activeItemName = null
                        progressPercent = 0f
                    }
                    downloadThread.updateLoadedFiles()
                    catalogTick += 1
                    installedTick += 1
                    isErrorStatus = false
                    statusMessage = when (lang) {
                        "ar" -> "تم تحديث الخرائط المثبتة بنجاح."
                        "de" -> "Installierte Karten wurden aktualisiert."
                        "tr" -> "Yüklü haritalar güncellendi."
                        else -> "Installed maps updated."
                    }
                }
            }
        }
        updateMonitor.addListener(monitorListener)
        downloadThread.setUiActivity(listener)
        if (!downloadThread.indexes.isDownloadedFromInternet && hasNetworkConnection(app)) {
            isRefreshing = true
            downloadThread.runReloadIndexFiles()
        } else {
            updateMonitor.checkNowIfOnline(force = false)
        }
        onDispose {
            updateMonitor.removeListener(monitorListener)
            downloadThread.resetUiActivity(listener)
        }
    }

    // Light progress poll strictly while an active OsmAnd download is running
    LaunchedEffect(isDownloading) {
        while (isDownloading) {
            delay(500L)
            isDownloading = downloadThread.isDownloading
            val cur = downloadThread.currentDownloadingItem
            activeItemName = cur?.fileName
                ?.removeSuffix(IndexConstants.BINARY_ROAD_MAP_INDEX_EXT_ZIP)
                ?.removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT_ZIP)
                ?.replace('_', ' ')
            progressPercent = downloadThread.currentDownloadProgress.coerceIn(0f, 100f)
        }
    }

    // Filtered entries (separate Full Maps vs Roads Only cleanly!)
    val filteredRemote = remember(remoteMaps, searchQuery, mapTypeFilter) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val wantsRoads = mapTypeFilter == 1
        remoteMaps.filter { entry ->
            val typeMatch = entry.isRoadsOnly == wantsRoads
            val queryMatch = q.isEmpty() ||
                entry.displayName.lowercase(Locale.ROOT).contains(q) ||
                entry.countryLabel.lowercase(Locale.ROOT).contains(q) ||
                entry.stateLabel.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                entry.fileName.lowercase(Locale.ROOT).contains(q) ||
                (q == "deutschland" && entry.countryKey == "germany") ||
                (q == "nrw" && entry.stateKey?.contains("nordrhein") == true) ||
                (q == "ألمانيا" && entry.countryKey == "germany")
            typeMatch && queryMatch
        }
    }

    val countryGroups = remember(filteredRemote) { buildCountryGroups(filteredRemote) }
    val searching = searchQuery.trim().isNotEmpty()

    fun enqueueRealDownloads(entries: List<RemoteMapEntry>) {
        val actionable = entries.filter { (!it.isDownloaded || it.isOutdated) && !downloadThread.isDownloading(it.item) }
        if (actionable.isEmpty()) {
            isErrorStatus = false
            statusMessage = when (lang) {
                "ar" -> "جميع خرائط هذه المنطقة مثبتة ومحدّثة بالفعل."
                "de" -> "Alle Karten dieser Region sind bereits aktuell installiert."
                "tr" -> "Bu bölgedeki tüm haritalar zaten güncel."
                else -> "All maps in this region are already installed and up to date."
            }
            return
        }
        if (!hasNetworkConnection(app)) {
            isErrorStatus = true
            statusMessage = when (lang) {
                "ar" -> "لا يوجد اتصال بالإنترنت لتنزيل الخرائط."
                "de" -> "Keine Internetverbindung für den Kartendownload."
                "tr" -> "Harita indirmek için internet bağlantısı yok."
                else -> "No internet connection to download maps."
            }
            return
        }
        val availableMb = runCatching { downloadThread.availableSpace }.getOrDefault(0.0)
        val neededMb = estimateRequiredDiskMb(actionable)
        if (availableMb > 0.0 && availableMb < neededMb) {
            isErrorStatus = true
            statusMessage = when (lang) {
                "ar" -> String.format(Locale.US, "المساحة المتوفرة غير كافية (%.0f MB متوفر، المطلوب تقريباً %.0f MB).", availableMb, neededMb)
                "de" -> String.format(Locale.US, "Nicht genügend Speicherplatz (%.0f MB frei, ca. %.0f MB benötigt).", availableMb, neededMb)
                "tr" -> String.format(Locale.US, "Yetersiz depolama alanı (%.0f MB boş, yaklaşık %.0f MB gerekli).", availableMb, neededMb)
                else -> String.format(Locale.US, "Insufficient storage (%.0f MB free, ~%.0f MB required).", availableMb, neededMb)
            }
            return
        }

        isErrorStatus = false
        statusMessage = ""
        isDownloading = true
        activeItemName = if (actionable.size > 1) {
            "${actionable.first().displayName} (+${actionable.size - 1})"
        } else {
            actionable.first().displayName
        }
        progressPercent = 0f
        downloadThread.runDownloadFiles(*actionable.map { it.item }.toTypedArray())
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.deepHeader,
                    titleContentColor = colors.text
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = colors.text)
                    }
                },
                title = {
                    Column {
                        Text(
                            text = when (lang) {
                                "ar" -> "الخرائط دون إنترنت"
                                "de" -> "Offline-Karten"
                                "tr" -> "Çevrimdışı Haritalar"
                                else -> "Offline Maps"
                            },
                            fontSize = (17f * textScale).sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.text
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%s: %s · %s: %.0f MB",
                                when (lang) {
                                    "ar" -> "المستخدم"
                                    "de" -> "Belegt"
                                    "tr" -> "Kullanılan"
                                    else -> "Used"
                                },
                                AchourPreferences.formatBytes(totalInstalledBytes),
                                when (lang) {
                                    "ar" -> "المتوفر"
                                    "de" -> "Frei"
                                    "tr" -> "Boş"
                                    else -> "Free"
                                },
                                freeMb
                            ),
                            fontSize = 11.sp,
                            color = colors.muted
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (!hasNetworkConnection(app)) {
                                isErrorStatus = true
                                statusMessage = when (lang) {
                                    "ar" -> "لا يوجد اتصال بالإنترنت لتحديث قائمة الخرائط."
                                    "de" -> "Offline – Kartenliste kann nicht aktualisiert werden."
                                    "tr" -> "Çevrimdışı – harita listesi yenilenemedi."
                                    else -> "Offline – cannot refresh map catalog."
                                }
                            } else {
                                isRefreshing = true
                                isErrorStatus = false
                                statusMessage = ""
                                downloadThread.runReloadIndexFiles()
                            }
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = colors.accent)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Active map data source bar & quick jump to OpenStreetMap (Geofabrik) manager
            val activeSource = remember(catalogTick, installedTick) { AchourMapSourceManager.getActiveSource(app) }
            Surface(
                color = colors.card,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (activeSource == AchourMapSource.OSMAND) colors.border else colors.warning
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (lang) {
                                "ar" -> "المصدر النشط: ${activeSource.label(lang)}"
                                "de" -> "Aktive Quelle: ${activeSource.label(lang)}"
                                "tr" -> "Aktif kaynak: ${activeSource.label(lang)}"
                                else -> "Active source: ${activeSource.label(lang)}"
                            },
                            color = if (activeSource == AchourMapSource.OSMAND) colors.text else colors.warning,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeSource != AchourMapSource.OSMAND) {
                            Text(
                                text = when (lang) {
                                    "ar" -> "خرائط OsmAnd معزولة مؤقتاً. فعّل OsmAnd من الإعدادات لعرضها."
                                    "de" -> "OsmAnd-Karten pausiert. Quelle in Einstellungen wechseln."
                                    "tr" -> "OsmAnd haritaları bekletiliyor. Ayarlardan geçiş yapın."
                                    else -> "OsmAnd maps are parked. Switch source in Settings to view."
                                },
                                color = colors.muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    TextButton(
                        onClick = onOpenOsmMaps,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = colors.accent, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "OpenStreetMap",
                            color = colors.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Active download progress banner
            if (isDownloading) {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = (activeItemName ?: when (lang) {
                                    "ar" -> "جارٍ التنزيل…"
                                    "de" -> "Download läuft…"
                                    "tr" -> "İndiriliyor…"
                                    else -> "Downloading…"
                                }) + " (${progressPercent.toInt()}%)",
                                color = colors.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    downloadThread.currentDownloadingItem?.let {
                                        downloadThread.cancelDownload(it)
                                    }
                                    isDownloading = downloadThread.isDownloading
                                    activeItemName = null
                                    progressPercent = 0f
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = when (lang) {
                                        "ar" -> "إيقاف"
                                        "de" -> "Stoppen"
                                        "tr" -> "Durdur"
                                        else -> "Stop"
                                    },
                                    color = colors.danger,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (progressPercent / 100f).coerceIn(0f, 1f) },
                            color = colors.accent,
                            trackColor = colors.background,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Status / offline / error banner
            if (statusMessage.isNotBlank() || !isOnline) {
                Surface(
                    color = if (isErrorStatus) Color(0xFF3B1518) else colors.card,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isErrorStatus) colors.danger else colors.warning),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (statusMessage.isNotBlank()) statusMessage else when (lang) {
                            "ar" -> "غير متصل بالإنترنت — يمكنك إدارة وحذف الخرائط المثبتة محلياً. سيتم فحص التحديثات تلقائياً عند عودة الاتصال."
                            "de" -> "Offline — installierte Karten sind lokal verwaltbar. Update-Prüfung erfolgt automatisch bei Verbindung."
                            "tr" -> "Çevrimdışı — yüklü haritaları yönetebilirsiniz. İnternet gelince güncellemeler otomatik kontrol edilir."
                            else -> "Offline — installed maps can be managed locally. Updates check automatically when online."
                        },
                        color = if (isErrorStatus) Color.White else colors.text,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Honest notice about static map data vs live road closures / Baustellen
            Surface(
                color = colors.card,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = when (lang) {
                            "ar" -> "تحتوي خرائط الأوفلاين (.obf) على بيانات OpenStreetMap الثابتة وتُحدَّث تلقائياً عند عودة الإنترنت. أعمال الطرق المؤقتة والإغلاقات اللحظية (Baustellen / Live Traffic) غير مدعومة حالياً لعدم توفر مصدر بيانات مرورية مباشرة."
                            "de" -> "Offline-Karten (.obf) enthalten statische OpenStreetMap-Daten (inkl. dauerhafter Sperrungen/Umbauten) und werden bei Internetverbindung automatisch auf Updates geprüft. Temporäre Live-Baustellen und Echtzeit-Sperrungen sind mangels Live-Verkehrsquelle derzeit nicht verfügbar."
                            "tr" -> "Çevrimdışı haritalar (.obf) sabit OpenStreetMap verilerini içerir ve internet geldiğinde güncellemeler otomatik kontrol edilir. Canlı trafik ve geçici yol çalışmaları şu an desteklenmemektedir."
                            else -> "Offline (.obf) maps contain static OpenStreetMap data and auto-check for updates when online. Temporary live road closures / construction (Baustellen) are not currently available because no live traffic feed is connected."
                        },
                        color = colors.muted,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp
                    )
                }
            }

            // Tabs: Catalog (Countries & States) / Installed & Updates
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabButton(
                    label = when (lang) {
                        "ar" -> "الدول والمناطق (${countryGroups.size})"
                        "de" -> "Länder & Regionen (${countryGroups.size})"
                        "tr" -> "Ülkeler (${countryGroups.size})"
                        else -> "Countries (${countryGroups.size})"
                    },
                    selected = selectedTab == 0,
                    colors = colors,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTab = 0 }
                )
                val updSuffix = if (outdatedInstalled.isNotEmpty()) " · ${outdatedInstalled.size}↑" else ""
                TabButton(
                    label = when (lang) {
                        "ar" -> "المثبتة (${installedMaps.size})$updSuffix"
                        "de" -> "Installiert (${installedMaps.size})$updSuffix"
                        "tr" -> "Yüklü (${installedMaps.size})$updSuffix"
                        else -> "Installed (${installedMaps.size})$updSuffix"
                    },
                    selected = selectedTab == 1,
                    colors = colors,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        installedTick += 1
                        selectedTab = 1
                    }
                )
            }

            formatCheckedTime(lastCheckedMs, lang)?.let { stamp ->
                Text(text = stamp, color = colors.muted, fontSize = 10.sp)
            }

            if (selectedTab == 0) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.accent) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = null, tint = colors.muted)
                            }
                        }
                    },
                    placeholder = {
                        Text(
                            when (lang) {
                                "ar" -> "ابحث عن دولة أو ولاية (مثال: Deutschland, NRW)…"
                                "de" -> "Land oder Bundesland (z. B. Deutschland, NRW)…"
                                "tr" -> "Ülke veya eyalet ara (örn. Deutschland, NRW)…"
                                else -> "Search country or state (e.g. Germany, NRW)…"
                            },
                            fontSize = 12.sp,
                            color = colors.muted
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text
                    )
                )

                // Separate Full Maps vs Roads Only cleanly
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mapTypeFilter == 0,
                        onClick = { mapTypeFilter = 0 },
                        label = {
                            Text(
                                when (lang) {
                                    "ar" -> "خرائط كاملة + توجيه"
                                    "de" -> "Vollständige Karten"
                                    "tr" -> "Tam haritalar"
                                    else -> "Full Maps"
                                },
                                fontSize = 11.sp
                            )
                        }
                    )
                    FilterChip(
                        selected = mapTypeFilter == 1,
                        onClick = { mapTypeFilter = 1 },
                        label = {
                            Text(
                                when (lang) {
                                    "ar" -> "طرق فقط (حجم أصغر)"
                                    "de" -> "Nur Straßen"
                                    "tr" -> "Sadece yollar"
                                    else -> "Roads Only"
                                },
                                fontSize = 11.sp
                            )
                        }
                    )
                }

                if (isRefreshing && remoteMaps.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.accent)
                    }
                } else if (countryGroups.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = when (lang) {
                                "ar" -> "لا توجد خرائط مطابقة. اضغط تحديث لجلب قائمة الخرائط الرسمية."
                                "de" -> "Keine passenden Karten. Tippe auf Aktualisieren für den Kartenkatalog."
                                "tr" -> "Eşleşen harita yok. Resmi listeyi almak için yenileyin."
                                else -> "No matching maps. Tap Refresh to load the official map catalog."
                            },
                            color = colors.muted,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(if (isLandscapeCompact) 6.dp else 8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(countryGroups, key = { it.key }) { country ->
                            val isExpanded = searching || country.key in expandedCountries
                            val pending = country.pendingEntries

                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        country.outdatedCount > 0 -> colors.warning
                                        pending.isEmpty() && country.allEntries.isNotEmpty() -> colors.success
                                        else -> colors.border
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // Country header with one-tap Download/Update Whole Country
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedCountries = if (country.key in expandedCountries) {
                                                    expandedCountries - country.key
                                                } else {
                                                    expandedCountries + country.key
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = country.label,
                                                color = colors.text,
                                                fontSize = (13.5f * textScale).sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = buildString {
                                                    append(String.format(Locale.US, "%.0f MB", country.totalSizeMb))
                                                    append(" · ")
                                                    append("${country.downloadedCount}/${country.allEntries.size}")
                                                    if (country.outdatedCount > 0) {
                                                        append(" · ")
                                                        append("${country.outdatedCount} ")
                                                        append(
                                                            when (lang) {
                                                                "ar" -> "تحديث"
                                                                "de" -> "Update"
                                                                "tr" -> "Güncelleme"
                                                                else -> "update"
                                                            }
                                                        )
                                                    }
                                                },
                                                color = if (country.outdatedCount > 0) colors.warning else colors.muted,
                                                fontSize = 11.sp
                                            )
                                        }

                                        if (pending.isNotEmpty()) {
                                            Button(
                                                onClick = {
                                                    if (pending.size == 1) {
                                                        enqueueRealDownloads(pending)
                                                    } else {
                                                        pendingBatchConfirm = country.label to pending
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (country.outdatedCount > 0) colors.warning else colors.primary
                                                ),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text(
                                                    text = if (pending.size > 1) {
                                                        when (lang) {
                                                            "ar" -> "الكل (${pending.size})"
                                                            "de" -> "Alle (${pending.size})"
                                                            "tr" -> "Tümü (${pending.size})"
                                                            else -> "All (${pending.size})"
                                                        }
                                                    } else if (pending.first().isOutdated) {
                                                        when (lang) {
                                                            "ar" -> "تحديث"
                                                            "de" -> "Update"
                                                            "tr" -> "Güncelle"
                                                            else -> "Update"
                                                        }
                                                    } else {
                                                        when (lang) {
                                                            "ar" -> "تنزيل"
                                                            "de" -> "Laden"
                                                            "tr" -> "İndir"
                                                            else -> "Get"
                                                        }
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (country.outdatedCount > 0) Color.Black else Color.White
                                                )
                                            }
                                        } else {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.success)
                                        }
                                    }

                                    // Expanded Country content: States + Direct items
                                    if (isExpanded) {
                                        HorizontalDivider(color = colors.border)
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            // State / Bundesland groups (e.g. Nordrhein-Westfalen)
                                            country.states.forEach { state ->
                                                val stateExpanded = searching || state.key in expandedStates
                                                val statePending = state.pendingEntries
                                                Surface(
                                                    color = colors.surface,
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, colors.border),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clickable {
                                                                    expandedStates = if (state.key in expandedStates) {
                                                                        expandedStates - state.key
                                                                    } else {
                                                                        expandedStates + state.key
                                                                    }
                                                                }
                                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = if (stateExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                                contentDescription = null,
                                                                tint = colors.muted,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = state.label,
                                                                    color = colors.text,
                                                                    fontSize = 12.5.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = String.format(
                                                                        Locale.US,
                                                                        "%.0f MB · %d/%d",
                                                                        state.totalSizeMb,
                                                                        state.downloadedCount,
                                                                        state.entries.size
                                                                    ),
                                                                    color = if (state.outdatedCount > 0) colors.warning else colors.muted,
                                                                    fontSize = 10.5.sp
                                                                )
                                                            }
                                                            if (statePending.isNotEmpty()) {
                                                                OutlinedButton(
                                                                    onClick = {
                                                                        if (statePending.size == 1) {
                                                                            enqueueRealDownloads(statePending)
                                                                        } else {
                                                                            pendingBatchConfirm = state.label to statePending
                                                                        }
                                                                    },
                                                                    shape = RoundedCornerShape(8.dp),
                                                                    border = BorderStroke(1.dp, if (state.outdatedCount > 0) colors.warning else colors.accent),
                                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                                ) {
                                                                    Text(
                                                                        text = if (statePending.size > 1) {
                                                                            when (lang) {
                                                                                "ar" -> "الولاية كاملة (${statePending.size})"
                                                                                "de" -> "Komplett (${statePending.size})"
                                                                                "tr" -> "Tümü (${statePending.size})"
                                                                                else -> "All (${statePending.size})"
                                                                            }
                                                                        } else if (statePending.first().isOutdated) {
                                                                            when (lang) {
                                                                                "ar" -> "تحديث"
                                                                                "de" -> "Update"
                                                                                "tr" -> "Güncelle"
                                                                                else -> "Update"
                                                                            }
                                                                        } else {
                                                                            when (lang) {
                                                                                "ar" -> "تنزيل"
                                                                                "de" -> "Laden"
                                                                                "tr" -> "İndir"
                                                                                else -> "Get"
                                                                            }
                                                                        },
                                                                        fontSize = 10.5.sp,
                                                                        color = if (state.outdatedCount > 0) colors.warning else colors.accent,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                }
                                                            } else {
                                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                                                            }
                                                        }

                                                        if (stateExpanded && state.entries.size > 1) {
                                                            HorizontalDivider(color = colors.border)
                                                            Column(
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                                            ) {
                                                                state.entries.forEach { entry ->
                                                                    RemoteItemRow(
                                                                        entry = entry,
                                                                        lang = lang,
                                                                        colors = colors,
                                                                        isThisDownloading = downloadThread.isDownloading(entry.item),
                                                                        onDownloadOrUpdate = { enqueueRealDownloads(listOf(entry)) },
                                                                        onCancel = {
                                                                            downloadThread.cancelDownload(entry.item)
                                                                            isDownloading = downloadThread.isDownloading
                                                                        }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            // Direct sub-regions inside the country
                                            country.directEntries.forEach { entry ->
                                                RemoteItemRow(
                                                    entry = entry,
                                                    lang = lang,
                                                    colors = colors,
                                                    isThisDownloading = downloadThread.isDownloading(entry.item),
                                                    onDownloadOrUpdate = { enqueueRealDownloads(listOf(entry)) },
                                                    onCancel = {
                                                        downloadThread.cancelDownload(entry.item)
                                                        isDownloading = downloadThread.isDownloading
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // ================= INSTALLED MAPS & UPDATES TAB =================
                if (installedMaps.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = when (lang) {
                                "ar" -> "لا توجد خرائط (.obf) مثبتة على الجهاز حالياً."
                                "de" -> "Derzeit keine Offline-Karten (.obf) installiert."
                                "tr" -> "Cihazda yüklü çevrimdışı harita (.obf) yok."
                                else -> "No offline (.obf) maps installed yet."
                            },
                            color = colors.muted,
                            fontSize = 12.5.sp
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(if (isLandscapeCompact) 5.dp else 7.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Dedicated Updates Available Banner & Update All action
                        if (outdatedInstalled.isNotEmpty()) {
                            item(key = "updates_header") {
                                Surface(
                                    color = Color(0xFF2B2110),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colors.warning),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = colors.warning)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = when (lang) {
                                                    "ar" -> "تحديثات متاحة (${outdatedInstalled.size})"
                                                    "de" -> "Updates verfügbar (${outdatedInstalled.size})"
                                                    "tr" -> "Güncelleme mevcut (${outdatedInstalled.size})"
                                                    else -> "Updates available (${outdatedInstalled.size})"
                                                },
                                                color = colors.warning,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            val updList = outdatedInstalled.mapNotNull { it.matchedRemote }
                                            Text(
                                                text = String.format(Locale.US, "~%.0f MB", updList.sumOf { it.sizeMb }),
                                                color = colors.text,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                val list = outdatedInstalled.mapNotNull { it.matchedRemote }
                                                if (list.isNotEmpty()) {
                                                    pendingBatchConfirm = when (lang) {
                                                        "ar" -> "تحديث جميع الخرائط"
                                                        "de" -> "Alle Karten aktualisieren"
                                                        "tr" -> "Tüm haritaları güncelle"
                                                        else -> "Update all maps"
                                                    } to list
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.warning),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = when (lang) {
                                                    "ar" -> "تحديث الكل"
                                                    "de" -> "Alle"
                                                    "tr" -> "Hepsi"
                                                    else -> "Update all"
                                                },
                                                color = Color.Black,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(installedMaps, key = { it.file.absolutePath }) { local ->
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (local.isOutdated) colors.warning else colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            local.isOutdated -> Icons.Default.SystemUpdate
                                            local.isRoadsOnly -> Icons.Default.AltRoute
                                            else -> Icons.Default.OfflinePin
                                        },
                                        contentDescription = null,
                                        tint = if (local.isOutdated) colors.warning else colors.success,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = local.displayName,
                                            color = colors.text,
                                            fontSize = (13f * textScale).sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(AchourPreferences.formatBytes(local.sizeBytes))
                                                append(" · ")
                                                append(
                                                    if (local.isRoadsOnly) {
                                                        when (lang) {
                                                            "ar" -> "طرق فقط"
                                                            "de" -> "Nur Straßen"
                                                            "tr" -> "Sadece yollar"
                                                            else -> "Roads only"
                                                        }
                                                    } else {
                                                        when (lang) {
                                                            "ar" -> "خريطة كاملة"
                                                            "de" -> "Vollständig"
                                                            "tr" -> "Tam harita"
                                                            else -> "Full map"
                                                        }
                                                    }
                                                )
                                                val remoteDate = local.matchedRemote?.dataDate
                                                if (!remoteDate.isNullOrBlank()) {
                                                    append(" · ")
                                                    append(
                                                        when (lang) {
                                                            "ar" -> if (local.isOutdated) "تحديث: $remoteDate" else "بيانات الخادم: $remoteDate"
                                                            "de" -> if (local.isOutdated) "Neu: $remoteDate" else "Stand: $remoteDate"
                                                            "tr" -> if (local.isOutdated) "Yeni: $remoteDate" else "Tarih: $remoteDate"
                                                            else -> if (local.isOutdated) "Update: $remoteDate" else "Data: $remoteDate"
                                                        }
                                                    )
                                                }
                                            },
                                            color = if (local.isOutdated) colors.warning else colors.muted,
                                            fontSize = 11.sp
                                        )
                                    }
                                    if (local.isOutdated && local.matchedRemote != null) {
                                        Button(
                                            onClick = { enqueueRealDownloads(listOf(local.matchedRemote)) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.warning),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = when (lang) {
                                                    "ar" -> "تحديث"
                                                    "de" -> "Update"
                                                    "tr" -> "Güncelle"
                                                    else -> "Update"
                                                },
                                                color = Color.Black,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    IconButton(onClick = { mapToDelete = local }) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = colors.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Batch download confirmation dialog showing exact total size & estimated required storage
    pendingBatchConfirm?.let { (label, items) ->
        val totalDownloadMb = items.sumOf { it.sizeMb }
        val estNeededMb = estimateRequiredDiskMb(items)
        val enoughSpace = freeMb <= 0.0 || freeMb >= estNeededMb
        AlertDialog(
            onDismissRequest = { pendingBatchConfirm = null },
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = {
                Text(
                    when (lang) {
                        "ar" -> "تنزيل $label"
                        "de" -> "$label laden"
                        "tr" -> "$label indir"
                        else -> "Download $label"
                    }
                )
            },
            text = {
                Text(
                    buildString {
                        append(
                            when (lang) {
                                "ar" -> "سيتم تنزيل ${items.size} خريطة بالتتابع (دون استهلاك ذاكرة الجهاز)."
                                "de" -> "${items.size} Karten werden nacheinander geladen (speicherschonend)."
                                "tr" -> "${items.size} harita sırayla indirilecektir."
                                else -> "${items.size} map files will be queued sequentially."
                            }
                        )
                        append("\n")
                        append(
                            String.format(
                                Locale.US,
                                when (lang) {
                                    "ar" -> "حجم التنزيل: %.0f MB · المساحة المطلوبة تقريباً: %.0f MB · المتوفر: %.0f MB"
                                    "de" -> "Downloadgröße: %.0f MB · Benötigt ca.: %.0f MB · Frei: %.0f MB"
                                    "tr" -> "İndirme boyutu: %.0f MB · Gerekli: ~%.0f MB · Boş: %.0f MB"
                                    else -> "Download: %.0f MB · Est. required: %.0f MB · Free: %.0f MB"
                                },
                                totalDownloadMb,
                                estNeededMb,
                                freeMb
                            )
                        )
                        if (!enoughSpace) {
                            append("\n")
                            append(
                                when (lang) {
                                    "ar" -> "تحذير: المساحة الحرة قد لا تكفي لإكمال جميع الملفات."
                                    "de" -> "Warnung: Freier Speicher reicht evtl. nicht aus."
                                    "tr" -> "Uyarı: Boş alan yetersiz olabilir."
                                    else -> "Warning: Available free space may be insufficient."
                                }
                            )
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBatchConfirm = null
                        enqueueRealDownloads(items)
                    },
                    enabled = enoughSpace,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text(
                        when (lang) {
                            "ar" -> "بدء التنزيل"
                            "de" -> "Jetzt laden"
                            "tr" -> "İndir"
                            else -> "Download"
                        },
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBatchConfirm = null }) {
                    Text(
                        when (lang) {
                            "ar" -> "إلغاء"
                            "de" -> "Abbrechen"
                            "tr" -> "İptal"
                            else -> "Cancel"
                        },
                        color = colors.accent
                    )
                }
            }
        )
    }

    mapToDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { mapToDelete = null },
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = {
                Text(
                    when (lang) {
                        "ar" -> "حذف الخريطة؟"
                        "de" -> "Karte löschen?"
                        "tr" -> "Harita silinsin mi?"
                        else -> "Delete map?"
                    }
                )
            },
            text = {
                Text("${entry.displayName} (${AchourPreferences.formatBytes(entry.sizeBytes)})")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val deleted = runCatching { entry.file.delete() }.getOrDefault(false)
                        mapToDelete = null
                        if (deleted) {
                            app.resourceManager.reloadIndexesAsync(null, null)
                            downloadThread.updateLoadedFiles()
                            installedTick += 1
                            catalogTick += 1
                            isErrorStatus = false
                            statusMessage = when (lang) {
                                "ar" -> "تم حذف الخريطة وتحديث الفهرس المحلي."
                                "de" -> "Karte gelöscht und Index aktualisiert."
                                "tr" -> "Harita silindi ve dizin güncellendi."
                                else -> "Map deleted and local index refreshed."
                            }
                        } else {
                            isErrorStatus = true
                            statusMessage = when (lang) {
                                "ar" -> "تعذر حذف الملف. حاول مرة أخرى."
                                "de" -> "Datei konnte nicht gelöscht werden."
                                "tr" -> "Dosya silinemedi."
                                else -> "Could not delete map file."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                ) {
                    Text(
                        when (lang) {
                            "ar" -> "حذف"
                            "de" -> "Löschen"
                            "tr" -> "Sil"
                            else -> "Delete"
                        },
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { mapToDelete = null }) {
                    Text(
                        when (lang) {
                            "ar" -> "إلغاء"
                            "de" -> "Abbrechen"
                            "tr" -> "İptal"
                            else -> "Cancel"
                        },
                        color = colors.accent
                    )
                }
            }
        )
    }
}

@Composable
private fun RemoteItemRow(
    entry: RemoteMapEntry,
    lang: String,
    colors: AchourUiColors,
    isThisDownloading: Boolean,
    onDownloadOrUpdate: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        color = colors.background,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp,
            when {
                entry.isOutdated -> colors.warning
                entry.isDownloaded -> colors.success
                else -> colors.border
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (entry.isRoadsOnly) Icons.Default.AltRoute else Icons.Default.Map,
                contentDescription = null,
                tint = when {
                    entry.isOutdated -> colors.warning
                    entry.isDownloaded -> colors.success
                    else -> colors.accent
                },
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayName,
                    color = colors.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(String.format(Locale.US, "%.1f MB", entry.sizeMb))
                        if (!entry.dataDate.isNullOrBlank()) {
                            append(" · ")
                            append(entry.dataDate)
                        }
                        if (entry.isOutdated) {
                            append(" · ")
                            append(
                                when (lang) {
                                    "ar" -> "تحديث متاح"
                                    "de" -> "Update"
                                    "tr" -> "Güncelleme"
                                    else -> "Update"
                                }
                            )
                        }
                    },
                    color = if (entry.isOutdated) colors.warning else colors.muted,
                    fontSize = 10.5.sp
                )
            }
            if (isThisDownloading) {
                IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Stop, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                }
            } else if (entry.isDownloaded && !entry.isOutdated) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
            } else {
                Button(
                    onClick = onDownloadOrUpdate,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (entry.isOutdated) colors.warning else colors.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (entry.isOutdated) {
                            when (lang) {
                                "ar" -> "تحديث"
                                "de" -> "Update"
                                "tr" -> "Güncelle"
                                else -> "Update"
                            }
                        } else {
                            when (lang) {
                                "ar" -> "تنزيل"
                                "de" -> "Laden"
                                "tr" -> "İndir"
                                else -> "Get"
                            }
                        },
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (entry.isOutdated) Color.Black else Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun TabButton(
    label: String,
    selected: Boolean,
    colors: AchourUiColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) colors.primary else colors.card,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
        ) {
            Text(
                text = label,
                color = if (selected) Color.White else colors.text,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
