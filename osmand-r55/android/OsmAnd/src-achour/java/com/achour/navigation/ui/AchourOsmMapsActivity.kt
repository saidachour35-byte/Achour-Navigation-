package com.achour.navigation.ui

import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import com.achour.navigation.maps.AchourOsmGeofabrikManager
import com.achour.navigation.maps.GeofabrikRegion
import com.achour.navigation.maps.InstalledOsmMap
import com.achour.navigation.maps.OsmDownloadState
import net.osmand.plus.OsmandApplication
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private fun tr(lang: String, ar: String, de: String, trText: String, en: String): String =
    when (lang) {
        "ar" -> ar
        "de" -> de
        "tr" -> trText
        else -> en
    }

/**
 * Dedicated OpenStreetMap (Geofabrik) Map Source Manager running on top of Achour Navigation's
 * **single existing OsmAnd r5.5 engine** (zero duplicate map engines).
 */
class AchourOsmMapsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OsmandApplication
        val prefLang = app.settings.PREFERRED_LOCALE.get()
        val lang = AchourVoiceHelper.normalizeLang(if (prefLang.isNullOrBlank()) "de" else prefLang)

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
                    AchourOsmMapsScreen(
                        app = app,
                        activity = this,
                        lang = lang,
                        colors = colors,
                        textScale = textScale,
                        onBack = { finish() }
                    )
                }
            }
        }
    }
}

private fun queryDisplayName(activity: AppCompatActivity, uri: Uri): String {
    return runCatching {
        activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull().orEmpty().ifBlank { uri.lastPathSegment.orEmpty().ifBlank { "imported.obf" } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AchourOsmMapsScreen(
    app: OsmandApplication,
    activity: AppCompatActivity,
    lang: String,
    colors: AchourUiColors,
    textScale: Float,
    onBack: () -> Unit
) {
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540
    val manager = remember { AchourOsmGeofabrikManager.getInstance(app) }

    var activeSource by remember { mutableStateOf(AchourMapSourceManager.getActiveSource(app)) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Catalog, 1 = Installed & Updates
    var searchQuery by remember { mutableStateOf("") }
    var onlyReadyObf by remember { mutableStateOf(false) }
    var parentFilterId by remember { mutableStateOf<String?>(null) }

    var regions by remember { mutableStateOf(manager.cachedRegions) }
    var obfCatalogLoaded by remember { mutableStateOf(manager.obfCatalogLoaded) }
    var downloadState by remember { mutableStateOf(manager.downloadState) }
    var lastCheckedMs by remember { mutableLongStateOf(manager.lastCheckedMs) }
    var statusMessage by remember { mutableStateOf("") }
    var isErrorStatus by remember { mutableStateOf(false) }
    var installedTick by remember { mutableIntStateOf(0) }
    var probedRegionMap by remember { mutableStateOf<Map<String, GeofabrikRegion>>(emptyMap()) }

    var showServerDialog by remember { mutableStateOf(false) }
    var catalogUrlInput by remember { mutableStateOf(manager.obfCatalogUrl) }
    var isSwitchingSource by remember { mutableStateOf(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var convertInfoRegion by remember { mutableStateOf<GeofabrikRegion?>(null) }
    var mapToDelete by remember { mutableStateOf<InstalledOsmMap?>(null) }

    val installedMaps = remember(installedTick, regions, downloadState.completed) {
        manager.listInstalledMaps()
    }
    val outdatedCount = remember(installedMaps) { installedMaps.count { it.isOutdated } }
    val terrainStatus = remember(installedTick) { AchourMapSourceManager.getTerrainElevationStatus(app) }
    val osmUsedBytes = remember(installedMaps) { installedMaps.sumOf { it.sizeBytes } }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val fileName = queryDisplayName(activity, uri)
            manager.importLocalObf(uri, fileName) { ok, info ->
                installedTick += 1
                isErrorStatus = !ok
                statusMessage = if (ok) {
                    tr(lang,
                        "تم استيراد خريطة OpenStreetMap بنجاح: $info",
                        "OpenStreetMap-Karte importiert: $info",
                        "OpenStreetMap haritası içe aktarıldı: $info",
                        "Imported OpenStreetMap .obf map: $info")
                } else {
                    info
                }
            }
        }
    }

    DisposableEffect(manager) {
        val listener = object : AchourOsmGeofabrikManager.Listener {
            override fun onCatalogUpdated(
                newRegions: List<GeofabrikRegion>,
                loadedObf: Boolean,
                error: String?
            ) {
                regions = newRegions
                obfCatalogLoaded = loadedObf
                if (!error.isNullOrBlank()) {
                    isErrorStatus = true
                    statusMessage = error
                }
                installedTick += 1
            }

            override fun onDownloadProgress(state: OsmDownloadState) {
                downloadState = state
                if (!state.error.isNullOrBlank()) {
                    isErrorStatus = true
                    statusMessage = state.error
                } else if (state.completed) {
                    isErrorStatus = false
                    statusMessage = tr(lang,
                        "تم تنزيل وتفعيل خريطة ${state.regionName.orEmpty()} بنجاح.",
                        "${state.regionName.orEmpty()} erfolgreich heruntergeladen und geprüft.",
                        "${state.regionName.orEmpty()} indirildi ve doğrulandı.",
                        "Downloaded and verified ${state.regionName.orEmpty()}.")
                    installedTick += 1
                }
            }

            override fun onUpdatesChecked(outdated: Int, checkedMs: Long) {
                lastCheckedMs = checkedMs
                installedTick += 1
            }
        }
        manager.addListener(listener)
        if (regions.isEmpty()) {
            manager.loadCachedCatalogs()
            if (manager.isOnline()) manager.refreshCatalogs(force = false)
        } else {
            manager.checkNowIfOnline(force = false)
        }
        onDispose { manager.removeListener(listener) }
    }

    val mergedRegions = remember(regions, probedRegionMap) {
        regions.map { probedRegionMap[it.id] ?: it }
    }

    val regionById = remember(mergedRegions) {
        mergedRegions.associateBy { it.id }
    }

    val filteredRegions = remember(mergedRegions, searchQuery, onlyReadyObf, parentFilterId) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        mergedRegions.filter { r ->
            val readyMatch = !onlyReadyObf || r.hasReadyObf
            val queryMatch = if (q.isNotEmpty()) {
                r.name.lowercase(Locale.ROOT).contains(q) ||
                    r.id.lowercase(Locale.ROOT).contains(q) ||
                    r.isoCodes.any { it.equals(q, ignoreCase = true) } ||
                    ((q == "deutschland" || q == "ألمانيا") && r.id == "germany") ||
                    (q == "nrw" && r.id.contains("nordrhein"))
            } else {
                r.parentId == parentFilterId
            }
            readyMatch && queryMatch
        }
    }

    val childCountById = remember(mergedRegions) {
        mergedRegions.mapNotNull { it.parentId }.groupingBy { it }.eachCount()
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
                    IconButton(onClick = {
                        if (selectedTab == 0 && parentFilterId != null && searchQuery.isBlank()) {
                            parentFilterId = regionById[parentFilterId]?.parentId
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = colors.text)
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "OpenStreetMap (Geofabrik)",
                            fontSize = (16f * textScale).sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${AchourPreferences.formatBytes(osmUsedBytes)} · ${
                                if (activeSource == AchourMapSource.OPENSTREETMAP) {
                                    tr(lang, "المصدر النشط الآن", "Aktive Quelle", "Aktif kaynak", "Active source")
                                } else {
                                    tr(lang, "غير نشط (خرائط OsmAnd نشطة)", "Inaktiv (OsmAnd aktiv)", "Pasif (OsmAnd aktif)", "Inactive (OsmAnd active)")
                                }
                            }",
                            fontSize = 10.5.sp,
                            color = if (activeSource == AchourMapSource.OPENSTREETMAP) colors.success else colors.muted
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        catalogUrlInput = manager.obfCatalogUrl
                        showServerDialog = true
                    }) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = colors.accent)
                    }
                    IconButton(onClick = {
                        isErrorStatus = false
                        statusMessage = tr(lang, "جارٍ تحديث فهرس Geofabrik…", "Geofabrik-Katalog wird aktualisiert…", "Geofabrik kataloğu yenileniyor…", "Refreshing Geofabrik catalog…")
                        manager.refreshCatalogs(force = true)
                    }) {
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
            // Quick Source Switch Banner
            if (activeSource != AchourMapSource.OPENSTREETMAP) {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        Text(
                            text = tr(lang,
                                "يمكنك تنزيل/استيراد خرائط OSM هنا دون حذف خرائط OsmAnd. فعّلها عندما تصبح جاهزة.",
                                "OSM-Karten können hier parallel zu OsmAnd verwaltet werden.",
                                "OSM haritalarını OsmAnd silinmeden burada yönetebilirsiniz.",
                                "Manage OSM maps alongside OsmAnd without deleting existing maps."),
                            color = colors.text,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = !isSwitchingSource,
                            onClick = {
                                if (!isSwitchingSource) {
                                    isSwitchingSource = true
                                    Thread {
                                        val res = AchourMapSourceManager.switchSource(app, AchourMapSource.OPENSTREETMAP)
                                        mainHandler.post {
                                            isSwitchingSource = false
                                            activeSource = res.activeSource
                                            installedTick += 1
                                            Toast.makeText(
                                                app,
                                                if (res.success) {
                                                    tr(lang,
                                                        "تم التبديل إلى OpenStreetMap (${res.activatedCount} خريطة مفعّلة).",
                                                        "Zu OpenStreetMap gewechselt (${res.activatedCount} aktiv).",
                                                        "OpenStreetMap kaynağına geçildi (${res.activatedCount} aktif).",
                                                        "Switched to OpenStreetMap (${res.activatedCount} active).")
                                                } else {
                                                    res.errorMessage ?: "Switch failed."
                                                },
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }.start()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                if (isSwitchingSource) tr(lang, "جارٍ التبديل…", "Wechsel…", "Geçiliyor…", "Switching…")
                                else tr(lang, "تفعيل", "Aktivieren", "Etkinleştir", "Activate"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Active Download Progress
            if (downloadState.isDownloading) {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${downloadState.regionName.orEmpty()} (${downloadState.progressPercent.toInt()}%)",
                                color = colors.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { manager.cancelActiveDownload() }) {
                                Text(tr(lang, "إيقاف", "Stopp", "Durdur", "Cancel"), color = colors.danger, fontSize = 11.5.sp)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (downloadState.progressPercent / 100f).coerceIn(0f, 1f) },
                            color = colors.accent,
                            trackColor = colors.background,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${AchourPreferences.formatBytes(downloadState.bytesDownloaded)} / ${
                                if (downloadState.totalBytes > 0L) AchourPreferences.formatBytes(downloadState.totalBytes) else "?"
                            }",
                            color = colors.muted,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            if (statusMessage.isNotBlank()) {
                Surface(
                    color = if (isErrorStatus) Color(0xFF3B1518) else colors.card,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isErrorStatus) colors.danger else colors.success),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage,
                        color = if (isErrorStatus) Color.White else colors.text,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(9.dp)
                    )
                }
            }

            // Honest technical note about Geofabrik PBF -> OBF conversion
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
                        text = tr(lang,
                            "يوفر Geofabrik ملفات .osm.pbf الخام، ولا يقبل محرك OsmAnd على Android قراءتها مباشرةً (التحويل يحتاج حاسوباً/خادماً). اضبط رابط كتالوج .obf المحوّل (عبر GitHub Actions المرفق) أو استورد ملف .obf محوّل محلياً.",
                            "Geofabrik liefert rohe .osm.pbf-Dateien. OsmAnd auf Android benötigt konvertierte .obf-Dateien (Konvertierung erfolgt über den beigefügten GitHub-Actions-Workflow / OsmAndMapCreator, nicht auf schwachen Geräten).",
                            "Geofabrik ham .osm.pbf sağlar; Android'deki OsmAnd motoru dönüştürülmüş .obf gerektirir. GitHub Actions iş akışından üretilen .obf kataloğu bağlayın veya yerel .obf içe aktarın.",
                            "Geofabrik publishes raw .osm.pbf files. OsmAnd on Android requires converted .obf files (desktop/CI conversion via the included GitHub Actions workflow — never heavy on-device conversion)."),
                        color = colors.muted,
                        fontSize = 10.sp,
                        lineHeight = 13.5.sp
                    )
                }
            }

            // Tabs
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OsmTabPill(
                    label = tr(lang, "دليل Geofabrik (${regions.size})", "Geofabrik-Katalog (${regions.size})", "Geofabrik (${regions.size})", "Geofabrik (${regions.size})"),
                    selected = selectedTab == 0,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                ) { selectedTab = 0 }
                val updBadge = if (outdatedCount > 0) " · ${outdatedCount}↑" else ""
                OsmTabPill(
                    label = tr(lang, "المثبتة (${installedMaps.size})$updBadge", "Installiert (${installedMaps.size})$updBadge", "Yüklü (${installedMaps.size})$updBadge", "Installed (${installedMaps.size})$updBadge"),
                    selected = selectedTab == 1,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                ) {
                    installedTick += 1
                    selectedTab = 1
                }
            }

            if (lastCheckedMs > 0L) {
                val fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault())
                Text(
                    text = tr(lang,
                        "آخر فحص تحديثات OSM: ${fmt.format(Date(lastCheckedMs))}",
                        "Letzte OSM-Prüfung: ${fmt.format(Date(lastCheckedMs))}",
                        "Son OSM kontrolü: ${fmt.format(Date(lastCheckedMs))}",
                        "Last OSM update check: ${fmt.format(Date(lastCheckedMs))}"),
                    color = colors.muted,
                    fontSize = 10.sp
                )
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
                            tr(lang, "بحث: ألمانيا، NRW، مدينة، دولة…", "Suche: Deutschland, NRW, Land…", "Ara: Almanya, NRW, ülke…", "Search: Germany, NRW, country…"),
                            fontSize = 12.sp,
                            color = colors.muted
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text,
                        focusedContainerColor = colors.card,
                        unfocusedContainerColor = colors.card
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (parentFilterId != null && searchQuery.isBlank()) {
                        val currentName = regionById[parentFilterId]?.name ?: parentFilterId.orEmpty()
                        TextButton(
                            onClick = { parentFilterId = regionById[parentFilterId]?.parentId },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = colors.accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(currentName, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            text = if (obfCatalogLoaded) {
                                tr(lang, "كتالوج .obf متصل", ".obf-Katalog verbunden", ".obf kataloğu bağlı", ".obf catalog connected")
                            } else {
                                tr(lang, "اضبط رابط .obf للتنزيل المباشر", "Kein .obf-Feed gesetzt", ".obf kaynağı ayarlanmadı", "No .obf feed configured")
                            },
                            color = if (obfCatalogLoaded) colors.success else colors.warning,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = tr(lang, "جاهز (.obf) فقط", "Nur .obf", "Sadece .obf", "Ready .obf only"),
                            color = colors.muted,
                            fontSize = 11.sp
                        )
                        Checkbox(checked = onlyReadyObf, onCheckedChange = { onlyReadyObf = it })
                    }
                }

                if (filteredRegions.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (regions.isEmpty()) {
                                    tr(lang, "اضغط تحديث لتحميل دليل Geofabrik العالمي.", "Aktualisieren drücken, um den Geofabrik-Katalog zu laden.", "Geofabrik kataloğunu yüklemek için yenileyin.", "Tap Refresh to load the live Geofabrik catalog.")
                                } else {
                                    tr(lang, "لا توجد مناطق مطابقة.", "Keine passenden Regionen.", "Eşleşen bölge yok.", "No matching regions.")
                                },
                                color = colors.muted,
                                fontSize = 12.sp
                            )
                            Button(onClick = { importLauncher.launch(arrayOf("*/*")) }, shape = RoundedCornerShape(10.dp)) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr(lang, "استيراد ملف .obf محلي", "Lokale .obf importieren", "Yerel .obf içe aktar", "Import local .obf"), fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredRegions, key = { it.id }) { region ->
                            val childrenCount = childCountById[region.id] ?: 0
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (region.hasReadyObf) colors.success.copy(alpha = 0.5f) else colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = childrenCount > 0 && searchQuery.isBlank()) {
                                        parentFilterId = region.id
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (childrenCount > 0) Icons.Default.Public else Icons.Default.Map,
                                        contentDescription = null,
                                        tint = if (region.hasReadyObf) colors.success else colors.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = region.name + if (childrenCount > 0) " ($childrenCount)" else "",
                                            color = colors.text,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sizeLabel = region.obfSizeBytes?.let { AchourPreferences.formatBytes(it) }
                                            ?: region.pbfSizeBytes?.let { "PBF: ${AchourPreferences.formatBytes(it)}" }
                                        val dateLabel = (region.obfDataDate ?: region.pbfLastModified)
                                            ?: tr(lang, "التاريخ: غير معروف", "Datum: unbekannt", "Tarih: bilinmiyor", "Date: unknown")
                                        val meta = listOfNotNull(
                                            if (region.hasReadyObf) {
                                                if (region.obfIndexesVerified) tr(lang, "جاهز (.obf · مفحوص)", ".obf bereit (geprüft)", ".obf hazır (doğrulandı)", ".obf ready (verified)")
                                                else tr(lang, "جاهز (.obf)", ".obf bereit", ".obf hazır", ".obf ready")
                                            } else tr(lang, "PBF خام فقط", "Nur rohes PBF", "Sadece PBF", "Raw PBF only"),
                                            sizeLabel,
                                            dateLabel
                                        ).joinToString(" · ")
                                        Text(text = meta, color = colors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (!region.hasReadyObf && region.pbfUrl != null && region.pbfSizeBytes == null) {
                                        IconButton(
                                            onClick = {
                                                manager.probeRemoteMetadata(region) { updated ->
                                                    probedRegionMap = probedRegionMap + (updated.id to updated)
                                                }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.CloudSync, contentDescription = null, tint = colors.muted, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                    if (region.hasReadyObf) {
                                        Button(
                                            onClick = { manager.downloadObfRegion(region) },
                                            enabled = !downloadState.isDownloading,
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr(lang, "تنزيل", "Laden", "İndir", "Get"), fontSize = 11.sp)
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = { convertInfoRegion = region },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, colors.border)
                                        ) {
                                            Text(tr(lang, "تحويل", "Konv.", "Dönüştür", "Info"), fontSize = 10.5.sp, color = colors.accent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Tab 1: Installed OpenStreetMap maps, updates, local import & terrain status
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "استيراد .obf محلي", "Lokale .obf importieren", "Yerel .obf içe aktar", "Import local .obf"), fontSize = 12.sp)
                    }
                }

                // Honest Terrain / 3D Elevation status card
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = tr(lang, "حالة التضاريس والارتفاعات (DEM / SRTM)", "Gelände & Höhenlinien (DEM / SRTM)", "Arazi ve Yükseklik (DEM / SRTM)", "Terrain & Elevation (DEM / SRTM)"),
                            color = colors.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (terrainStatus.hasSrtmContours || terrainStatus.hasReliefTiles) {
                                tr(lang,
                                    "متوفر محلياً (${terrainStatus.fileCount} ملف · ${AchourPreferences.formatBytes(terrainStatus.totalBytes)}). يتم عرضه مع خرائط OSM في وضع 3D.",
                                    "Lokal installiert (${terrainStatus.fileCount} Dateien · ${AchourPreferences.formatBytes(terrainStatus.totalBytes)}).",
                                    "Yerel olarak yüklü (${terrainStatus.fileCount} dosya · ${AchourPreferences.formatBytes(terrainStatus.totalBytes)}).",
                                    "Installed locally (${terrainStatus.fileCount} files · ${AchourPreferences.formatBytes(terrainStatus.totalBytes)}).")
                            } else {
                                tr(lang,
                                    "غير مثبتة. ملفات OpenStreetMap (.osm.pbf) لا تشمل بيانات ارتفاع الجبال (DEM) — نزّل خرائط SRTM/التضاريس من مصدر OsmAnd لعرض الجبال ثلاثية الأبعاد.",
                                    "Nicht installiert. OpenStreetMap-PBF enthält keine Höhendaten (DEM) — für 3D-Berge SRTM-Daten im OsmAnd-Manager laden.",
                                    "Yüklü değil. OpenStreetMap PBF dosyaları DEM yükseklik verisi içermez — dağlar için SRTM indirin.",
                                    "Not installed. Raw OSM PBF does not contain DEM mountain elevations — install SRTM/terrain from the OsmAnd tab for 3D relief.")
                            },
                            color = colors.muted,
                            fontSize = 10.5.sp
                        )
                    }
                }

                if (installedMaps.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            text = tr(lang,
                                "لا توجد خرائط OpenStreetMap مثبتة بعد. نزّل من كتالوج .obf أو استورد ملف .obf محوّل من Geofabrik.",
                                "Noch keine OpenStreetMap-Karten installiert. Über .obf-Katalog laden oder lokal importieren.",
                                "Henüz OpenStreetMap haritası yüklü değil.",
                                "No OpenStreetMap maps installed yet. Download from an .obf catalog or import locally."),
                            color = colors.muted,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(installedMaps, key = { it.fileName }) { item ->
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (item.isOutdated) colors.warning else colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (item.isOutdated) Icons.Default.SystemUpdate else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = if (item.isOutdated) colors.warning else colors.success,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.displayName, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        val details = listOfNotNull(
                                            AchourPreferences.formatBytes(item.sizeBytes),
                                            item.dataDate?.let { tr(lang, "بيانات: $it", "Stand: $it", "Tarih: $it", "Data: $it") }
                                                ?: tr(lang, "بيانات: غير معروف", "Stand: unbekannt", "Tarih: bilinmiyor", "Data: unknown"),
                                            if (item.importedLocally) tr(lang, "مستورد محلياً", "Lokal importiert", "Yerel içe aktarım", "Local import") else null,
                                            if (item.updatesUrl != null) tr(lang, "تحديثات تفاضلية (.osc.gz) متوفرة في الخادم", "Diffs verfügbar (CI)", "Fark güncelleme var", "Diffs supported (CI)") else null
                                        ).joinToString(" · ")
                                        Text(details, color = colors.muted, fontSize = 10.5.sp)
                                    }
                                    if (item.isOutdated && item.latestObfUrl != null) {
                                        Button(
                                            onClick = {
                                                manager.downloadObfRegion(
                                                    GeofabrikRegion(
                                                        id = item.regionId,
                                                        name = item.displayName,
                                                        parentId = null,
                                                        isoCodes = emptyList(),
                                                        pbfUrl = null,
                                                        updatesUrl = item.updatesUrl,
                                                        obfUrl = item.latestObfUrl,
                                                        obfSizeBytes = item.latestSizeBytes,
                                                        obfSha256 = item.latestSha256,
                                                        obfDataDate = item.latestDataDate,
                                                        obfFileName = item.fileName
                                                    )
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.warning),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(tr(lang, "تحديث", "Update", "Güncelle", "Update"), fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    IconButton(onClick = { mapToDelete = item }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showServerDialog) {
        AlertDialog(
            onDismissRequest = { showServerDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = { Text(tr(lang, "رابط كتالوج OpenStreetMap (.obf)", ".obf-Katalog-URL", ".obf Katalog URL", ".obf Catalog URL")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(lang,
                            "أدخل رابط ملف achour-osm-catalog.json الناتج عن مسار التحويل (GitHub Actions: osm-geofabrik-to-obf.yml أو خادمك الخاص).",
                            "URL zur achour-osm-catalog.json aus dem GitHub-Actions-Konvertierungsworkflow oder Ihrem eigenen Server.",
                            "GitHub Actions iş akışından üretilen achour-osm-catalog.json bağlantısını girin.",
                            "Enter the HTTPS URL to achour-osm-catalog.json generated by the included GitHub Actions workflow or your own server."),
                        fontSize = 11.5.sp
                    )
                    OutlinedTextField(
                        value = catalogUrlInput,
                        onValueChange = { catalogUrlInput = it },
                        singleLine = true,
                        placeholder = { Text("https://.../achour-osm-catalog.json", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (manager.defaultCatalogUrl.isNotBlank()) {
                        TextButton(
                            onClick = { catalogUrlInput = manager.defaultCatalogUrl },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                tr(lang, "استعادة الرابط الافتراضي", "Standard-URL wiederherstellen", "Varsayılan URL'yi geri yükle", "Restore default URL"),
                                color = colors.accent,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (catalogUrlInput.trim() == manager.defaultCatalogUrl && manager.defaultCatalogUrl.isNotBlank()) {
                        manager.resetCatalogUrlToDefault()
                    } else {
                        manager.obfCatalogUrl = catalogUrlInput
                    }
                    showServerDialog = false
                    manager.refreshCatalogs(force = true)
                }) { Text(tr(lang, "حفظ وتحديث", "Speichern & Laden", "Kaydet ve Yenile", "Save & Refresh")) }
            },
            dismissButton = {
                TextButton(onClick = { showServerDialog = false }) { Text(tr(lang, "إلغاء", "Abbrechen", "İptal", "Cancel")) }
            }
        )
    }

    convertInfoRegion?.let { region ->
        AlertDialog(
            onDismissRequest = { convertInfoRegion = null },
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = { Text(region.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        tr(lang,
                            "هذا الإقليم متوفر حالياً كملف خام (.osm.pbf) على Geofabrik فقط. لا يستطيع محرك OsmAnd على Android تشغيل PBF مباشرةً.",
                            "Diese Region liegt bei Geofabrik nur als rohes .osm.pbf vor und muss zuerst in .obf konvertiert werden.",
                            "Bu bölge Geofabrik üzerinde yalnızca ham .osm.pbf olarak bulunur.",
                            "This region is only available as raw .osm.pbf on Geofabrik and must be converted to .obf first."),
                        fontSize = 12.sp
                    )
                    Text(
                        "Region ID: ${region.id}" +
                            (region.pbfUrl?.let { "\nPBF: $it" } ?: "") +
                            (region.updatesUrl?.let { "\nDiffs: $it" } ?: ""),
                        fontSize = 10.5.sp
                    )
                    Text(
                        tr(lang,
                            "شغّل سير عمل GitHub Actions المرفق (.github/workflows/osm-geofabrik-to-obf.yml) بمعرّف الإقليم أعلاه لتحويله إلى .obf متوافق كاملاً مع البحث والتوجيه والمباني ثلاثية الأبعاد.",
                            "Starten Sie den beigefügten Workflow osm-geofabrik-to-obf.yml mit dieser Region-ID, um eine vollständige .obf-Datei zu erzeugen.",
                            "Tam uyumlu .obf üretmek için osm-geofabrik-to-obf.yml iş akışını bu bölge kimliği ile çalıştırın.",
                            "Run the included workflow osm-geofabrik-to-obf.yml with this Region ID to compile a full .obf map compatible with search, routing, and 3D buildings."),
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { convertInfoRegion = null }) { Text(tr(lang, "حسناً", "OK", "Tamam", "OK")) }
            }
        )
    }

    mapToDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { mapToDelete = null },
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = { Text(tr(lang, "حذف الخريطة؟", "Karte löschen?", "Harita silinsin mi?", "Delete map?")) },
            text = { Text(item.displayName) },
            confirmButton = {
                Button(
                    onClick = {
                        manager.deleteInstalledMap(item.fileName)
                        installedTick += 1
                        mapToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                ) { Text(tr(lang, "حذف", "Löschen", "Sil", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { mapToDelete = null }) { Text(tr(lang, "إلغاء", "Abbrechen", "İptal", "Cancel")) }
            }
        )
    }
}

@Composable
private fun OsmTabPill(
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
        Box(modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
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
