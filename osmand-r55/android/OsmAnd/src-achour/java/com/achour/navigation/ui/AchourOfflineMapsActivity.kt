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
import androidx.compose.foundation.background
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
import kotlinx.coroutines.delay
import net.osmand.IndexConstants
import net.osmand.plus.OsmandApplication
import net.osmand.plus.download.DownloadActivityType
import net.osmand.plus.download.DownloadIndexesThread
import net.osmand.plus.download.IndexItem
import java.io.File
import java.util.Locale

private data class LocalMapEntry(
    val file: File,
    val displayName: String,
    val isRoadsOnly: Boolean,
    val sizeBytes: Long
)

private data class RemoteMapEntry(
    val item: IndexItem,
    val displayName: String,
    val fileName: String,
    val isRoadsOnly: Boolean,
    val sizeMb: Double,
    val isDownloaded: Boolean,
    val isOutdated: Boolean
)

/**
 * Native Achour Offline Maps Manager backed directly by OsmAnd r5.5's official
 * DownloadIndexesThread, DownloadResources, IndexItem, and ResourceManager.
 * No fake catalogs or mock downloads; shows only real files from OsmAnd servers and local storage.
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
                        onOpenSatellite = {
                            startActivity(Intent(this, AchourSatelliteManagerActivity::class.java))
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

private fun scanInstalledMaps(app: OsmandApplication): List<LocalMapEntry> {
    val result = ArrayList<LocalMapEntry>()
    val mapsDir = app.getAppPath(IndexConstants.MAPS_PATH)
    mapsDir?.listFiles()?.forEach { f ->
        if (f.isFile && f.name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT, ignoreCase = true)) {
            val clean = f.name
                .removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT)
                .replace('_', ' ')
            result.add(LocalMapEntry(f, clean, false, f.length()))
        }
    }
    val roadsDir = app.getAppPath(IndexConstants.ROADS_INDEX_DIR)
    roadsDir?.listFiles()?.forEach { f ->
        if (f.isFile && f.name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT, ignoreCase = true)) {
            val clean = f.name
                .removeSuffix(IndexConstants.BINARY_ROAD_MAP_INDEX_EXT)
                .removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT)
                .replace('_', ' ')
            result.add(LocalMapEntry(f, clean, true, f.length()))
        }
    }
    return result.sortedBy { it.displayName.lowercase(Locale.ROOT) }
}

private fun loadRemoteCatalog(app: OsmandApplication): List<RemoteMapEntry> {
    val indexes = app.downloadThread.indexes ?: return emptyList()
    val types = listOf(DownloadActivityType.NORMAL_FILE, DownloadActivityType.ROADS_FILE)
    val items = runCatching { indexes.getIndexItems(types) }.getOrDefault(emptyList())
    val regions = app.regions
    return items.map { item ->
        val visible = runCatching {
            item.getVisibleName(app, regions, true).takeIf { !it.isNullOrBlank() }
        }.getOrNull() ?: item.fileName
            .removeSuffix(IndexConstants.BINARY_ROAD_MAP_INDEX_EXT_ZIP)
            .removeSuffix(IndexConstants.BINARY_MAP_INDEX_EXT_ZIP)
            .replace('_', ' ')
        RemoteMapEntry(
            item = item,
            displayName = visible,
            fileName = item.fileName,
            isRoadsOnly = item.type == DownloadActivityType.ROADS_FILE,
            sizeMb = item.archiveSizeMB,
            isDownloaded = item.isDownloaded,
            isOutdated = item.isOutdated
        )
    }.sortedBy { it.displayName.lowercase(Locale.ROOT) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AchourOfflineMapsScreen(
    app: OsmandApplication,
    lang: String,
    colors: AchourUiColors,
    textScale: Float,
    onOpenSatellite: () -> Unit,
    onBack: () -> Unit
) {
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val downloadThread = remember { app.downloadThread }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Download, 1 = Installed
    var searchQuery by remember { mutableStateOf("") }
    var filterRoadsOnly by remember { mutableStateOf(false) }
    var catalogTick by remember { mutableIntStateOf(0) }
    var installedTick by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var isErrorStatus by remember { mutableStateOf(false) }
    var mapToDelete by remember { mutableStateOf<LocalMapEntry?>(null) }

    var isDownloading by remember { mutableStateOf(downloadThread.isDownloading) }
    var activeItemName by remember { mutableStateOf<String?>(null) }
    var progressPercent by remember { mutableFloatStateOf(0f) }

    val isOnline = remember(catalogTick) { hasNetworkConnection(app) }
    val remoteMaps = remember(catalogTick) { loadRemoteCatalog(app) }
    val installedMaps = remember(installedTick) { scanInstalledMaps(app) }
    val freeMb = remember(installedTick, catalogTick) {
        runCatching { downloadThread.availableSpace }.getOrDefault(0.0)
    }
    val totalInstalledBytes = remember(installedMaps) { installedMaps.sumOf { it.sizeBytes } }

    // Register official OsmAnd DownloadEvents listener & clean up safely
    DisposableEffect(downloadThread) {
        val listener = object : DownloadIndexesThread.DownloadEvents {
            override fun onUpdatedIndexesList() {
                mainHandler.post {
                    isRefreshing = false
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
                            "ar" -> "فشل الاتصال بخادم خرائط OsmAnd."
                            "de" -> "Verbindung zum OsmAnd-Kartenserver fehlgeschlagen."
                            "tr" -> "OsmAnd harita sunucusuna bağlanılamadı."
                            else -> "Failed to connect to OsmAnd map server."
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
        downloadThread.setUiActivity(listener)
        if (!downloadThread.indexes.isDownloadedFromInternet && hasNetworkConnection(app)) {
            isRefreshing = true
            downloadThread.runReloadIndexFiles()
        }
        onDispose {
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

    val filteredRemote = remember(remoteMaps, searchQuery, filterRoadsOnly) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        remoteMaps.filter { entry ->
            val typeMatch = !filterRoadsOnly || entry.isRoadsOnly
            val queryMatch = q.isEmpty() ||
                entry.displayName.lowercase(Locale.ROOT).contains(q) ||
                entry.fileName.lowercase(Locale.ROOT).contains(q)
            typeMatch && queryMatch
        }.take(200)
    }

    fun startRealDownload(entry: RemoteMapEntry) {
        if (entry.isDownloaded && !entry.isOutdated) {
            isErrorStatus = false
            statusMessage = when (lang) {
                "ar" -> "هذه الخريطة مثبتة بالفعل (تم منع التنزيل المكرر)."
                "de" -> "Diese Karte ist bereits installiert (Duplikat verhindert)."
                "tr" -> "Bu harita zaten yüklü (tekrar indirme engellendi)."
                else -> "This map is already installed (duplicate prevented)."
            }
            return
        }
        if (downloadThread.isDownloading(entry.item)) {
            return
        }
        if (!hasNetworkConnection(app)) {
            isErrorStatus = true
            statusMessage = when (lang) {
                "ar" -> "لا يوجد اتصال بالإنترنت لتنزيل الخريطة."
                "de" -> "Keine Internetverbindung für den Kartendownload."
                "tr" -> "Harita indirmek için internet bağlantısı yok."
                else -> "No internet connection to download this map."
            }
            return
        }
        val availableMb = runCatching { downloadThread.availableSpace }.getOrDefault(0.0)
        // Safe unzip headroom estimate: archive + extracted file buffer
        val neededMb = entry.sizeMb * 2.1 + 25.0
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
        activeItemName = entry.displayName
        progressPercent = 0f
        downloadThread.runDownloadFiles(entry.item)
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
                    IconButton(onClick = onOpenSatellite) {
                        Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = colors.accent)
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
            // Active download progress banner (real OsmAnd DownloadIndexesThread progress)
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
                            "ar" -> "غير متصل بالإنترنت — يمكنك إدارة وحذف الخرائط المثبتة محلياً."
                            "de" -> "Offline — installierte Karten können lokal verwaltet werden."
                            "tr" -> "Çevrimdışı — yüklü haritaları yerel olarak yönetebilirsiniz."
                            else -> "Offline — you can manage and remove installed maps locally."
                        },
                        color = if (isErrorStatus) Color.White else colors.text,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Tabs: Available / Installed
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabButton(
                    label = when (lang) {
                        "ar" -> "المتاحة للتنزيل (${remoteMaps.size})"
                        "de" -> "Downloads (${remoteMaps.size})"
                        "tr" -> "İndirilebilir (${remoteMaps.size})"
                        else -> "Download (${remoteMaps.size})"
                    },
                    selected = selectedTab == 0,
                    colors = colors,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTab = 0 }
                )
                TabButton(
                    label = when (lang) {
                        "ar" -> "المثبتة (${installedMaps.size})"
                        "de" -> "Installiert (${installedMaps.size})"
                        "tr" -> "Yüklü (${installedMaps.size})"
                        else -> "Installed (${installedMaps.size})"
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

            if (selectedTab == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.accent) },
                        placeholder = {
                            Text(
                                when (lang) {
                                    "ar" -> "ابحث عن دولة أو منطقة…"
                                    "de" -> "Land oder Region suchen…"
                                    "tr" -> "Ülke veya bölge ara…"
                                    else -> "Search country or region…"
                                },
                                fontSize = 12.sp,
                                color = colors.muted
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text
                        )
                    )
                    FilterChip(
                        selected = filterRoadsOnly,
                        onClick = { filterRoadsOnly = !filterRoadsOnly },
                        label = {
                            Text(
                                when (lang) {
                                    "ar" -> "طرق فقط"
                                    "de" -> "Nur Straßen"
                                    "tr" -> "Sadece Yol"
                                    else -> "Roads"
                                },
                                fontSize = 11.sp
                            )
                        }
                    )
                }

                // Honest note about OsmAnd r5.5 stop vs pause/resume
                Text(
                    text = when (lang) {
                        "ar" -> "القائمة رسمية من خوادم OsmAnd. يدعم المحرك إيقاف التنزيل وإعادة بدئه لاحقاً (لا يوجد إيقاف مؤقت منفصل)."
                        "de" -> "Offizieller OsmAnd-Katalog. Stoppen und späteres erneutes Starten wird unterstützt."
                        "tr" -> "Resmi OsmAnd kataloğu. Durdurma ve daha sonra yeniden başlatma desteklenir."
                        else -> "Official OsmAnd catalog. Stopping and restarting a download later is supported."
                    },
                    color = colors.muted,
                    fontSize = 10.sp
                )

                if (isRefreshing && remoteMaps.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.accent)
                    }
                } else if (filteredRemote.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = when (lang) {
                                "ar" -> "لا توجد خرائط مطابقة. اضغط تحديث لجلب قائمة OsmAnd الرسمية."
                                "de" -> "Keine passenden Karten. Tippe auf Aktualisieren für den OsmAnd-Katalog."
                                "tr" -> "Eşleşen harita yok. Resmi listeyi almak için yenileyin."
                                else -> "No matching maps. Tap Refresh to load the official OsmAnd catalog."
                            },
                            color = colors.muted,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(if (isLandscapeCompact) 5.dp else 7.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredRemote, key = { it.fileName }) { entry ->
                            val isThisDownloading = downloadThread.isDownloading(entry.item)
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (entry.isDownloaded) colors.success else colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (entry.isRoadsOnly) Icons.Default.AltRoute else Icons.Default.Map,
                                        contentDescription = null,
                                        tint = if (entry.isDownloaded) colors.success else colors.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.displayName,
                                            color = colors.text,
                                            fontSize = (13f * textScale).sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(String.format(Locale.US, "%.1f MB", entry.sizeMb))
                                                append(" · ")
                                                append(
                                                    if (entry.isRoadsOnly) {
                                                        when (lang) {
                                                            "ar" -> "طرق وتوجيه فقط"
                                                            "de" -> "Nur Straßen"
                                                            "tr" -> "Sadece yollar"
                                                            else -> "Roads only"
                                                        }
                                                    } else {
                                                        when (lang) {
                                                            "ar" -> "خريطة كاملة + توجيه"
                                                            "de" -> "Standardkarte + Routing"
                                                            "tr" -> "Tam harita + rota"
                                                            else -> "Full map + routing"
                                                        }
                                                    }
                                                )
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
                                            fontSize = 11.sp
                                        )
                                    }

                                    if (isThisDownloading) {
                                        IconButton(onClick = {
                                            downloadThread.cancelDownload(entry.item)
                                            isDownloading = downloadThread.isDownloading
                                        }) {
                                            Icon(Icons.Default.Stop, contentDescription = null, tint = colors.danger)
                                        }
                                    } else if (entry.isDownloaded && !entry.isOutdated) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.success)
                                    } else {
                                        Button(
                                            onClick = { startRealDownload(entry) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(10.dp)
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
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Installed Maps Tab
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
                        items(installedMaps, key = { it.file.absolutePath }) { local ->
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (local.isRoadsOnly) Icons.Default.AltRoute else Icons.Default.OfflinePin,
                                        contentDescription = null,
                                        tint = colors.success,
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
                                            text = AchourPreferences.formatBytes(local.sizeBytes) + " · " +
                                                if (local.isRoadsOnly) {
                                                    when (lang) {
                                                        "ar" -> "طرق فقط (.obf)"
                                                        "de" -> "Nur Straßen (.obf)"
                                                        "tr" -> "Sadece yollar (.obf)"
                                                        else -> "Roads only (.obf)"
                                                    }
                                                } else {
                                                    when (lang) {
                                                        "ar" -> "خريطة كاملة (.obf)"
                                                        "de" -> "Vollständige Karte (.obf)"
                                                        "tr" -> "Tam harita (.obf)"
                                                        else -> "Full map (.obf)"
                                                    }
                                                },
                                            color = colors.muted,
                                            fontSize = 11.sp
                                        )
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
                                "ar" -> "تم حذف الخريطة وتحديث فهرس OsmAnd."
                                "de" -> "Karte gelöscht und Index aktualisiert."
                                "tr" -> "Harita silindi ve dizin güncellendi."
                                else -> "Map deleted and OsmAnd index refreshed."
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
