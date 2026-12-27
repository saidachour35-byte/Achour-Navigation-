package com.achour.navigation.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.achour.navigation.AchourSatelliteManager
import com.achour.navigation.AchourSatelliteSource
import com.achour.navigation.AchourVoiceHelper
import net.osmand.plus.OsmandApplication
import java.util.Locale

private data class RegionPreset(
    val label: String,
    val north: Double,
    val south: Double,
    val west: Double,
    val east: Double
)

private val PRESET_REGIONS = listOf(
    RegionPreset("Düsseldorf (NRW)", 51.28, 51.17, 6.71, 6.86),
    RegionPreset("Köln Center (NRW)", 50.98, 50.90, 6.90, 7.01),
    RegionPreset("Mannheim / A3", 49.59, 49.45, 8.42, 8.56),
    RegionPreset("Germany Overview", 55.05, 47.27, 5.87, 15.04)
)

class AchourSatelliteManagerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OsmandApplication
        val prefLang = app.settings.PREFERRED_LOCALE.get()
        val lang = AchourVoiceHelper.normalizeLang(
            if (prefLang.isNullOrBlank()) Locale.getDefault().language else prefLang
        )

        setContent {
            AchourSatelliteScreen(
                app = app,
                lang = lang,
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AchourSatelliteScreen(
    app: OsmandApplication,
    lang: String,
    onBack: () -> Unit
) {
    var activeMode by remember { mutableStateOf(AchourSatelliteManager.getMode(app)) }
    var selectedSource by remember {
        mutableStateOf(AchourSatelliteSource.byId(AchourSatelliteManager.getSelectedSourceId(app)))
    }
    var regionIndex by remember { mutableIntStateOf(0) }
    var minZoom by remember(selectedSource) {
        mutableIntStateOf(12.coerceIn(selectedSource.minZoom, selectedSource.maxZoom))
    }
    var maxZoom by remember(selectedSource) {
        mutableIntStateOf(15.coerceIn(selectedSource.minZoom, selectedSource.maxZoom))
    }

    var isDownloading by remember { mutableStateOf(AchourSatelliteManager.isDownloading()) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(1) }
    var statusBanner by remember { mutableStateOf("") }
    var storageRefreshTick by remember { mutableIntStateOf(0) }

    val savedBytes = remember(selectedSource, storageRefreshTick) {
        AchourSatelliteManager.getSavedBytes(app, selectedSource)
    }
    val hasOfflineArchive = savedBytes > 0L
    val region = PRESET_REGIONS[regionIndex]
    val estTiles = remember(region, minZoom, maxZoom) {
        AchourSatelliteManager.estimateTileCount(
            region.north, region.south, region.west, region.east, minZoom, maxZoom
        )
    }
    val estMb = remember(selectedSource, estTiles) {
        AchourSatelliteManager.estimateBytes(selectedSource, estTiles) / (1024.0 * 1024.0)
    }
    val freeBytes = remember(storageRefreshTick) {
        AchourSatelliteManager.getAvailableStorageBytes(app)
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold(
            containerColor = Color(0xFF070D18),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF0B1220),
                        titleContentColor = Color.White
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = when (lang) {
                                    "ar" -> "طبقة الأقمار الصناعية"
                                    "de" -> "Satellitenbilder & Offline-Speicher"
                                    "tr" -> "Uydu Katmanı ve Çevrimdışı"
                                    else -> "Satellite Imagery & Offline Cache"
                                },
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "OsmAnd TileLayer · SQLite (.sqlitedb)",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Mode switchers strictly synchronized with OsmAnd's MapLayers
                Text(
                    text = when (lang) {
                        "ar" -> "وضع عرض الخريطة"
                        "de" -> "Kartenmodus (direkt auf OsmAnd-Karte)"
                        "tr" -> "Harita Görünüm Modu"
                        else -> "Active Map Mode"
                    },
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(
                        AchourSatelliteManager.MODE_STANDARD to when (lang) {
                            "ar" -> "خريطة عادية"
                            "de" -> "Standard"
                            "tr" -> "Standart"
                            else -> "Standard"
                        },
                        AchourSatelliteManager.MODE_SATELLITE_ONLINE to when (lang) {
                            "ar" -> "قمر صناعي مباشر"
                            "de" -> "Satellit Online"
                            "tr" -> "Çevrimiçi Uydu"
                            else -> "Sat Online"
                        },
                        AchourSatelliteManager.MODE_SATELLITE_OFFLINE to when (lang) {
                            "ar" -> "قمر صناعي أوفلاين"
                            "de" -> "Satellit Offline"
                            "tr" -> "Çevrimdışı Uydu"
                            else -> "Sat Offline"
                        }
                    )

                    modes.forEach { (modeKey, label) ->
                        val isActive = activeMode == modeKey
                        Button(
                            onClick = {
                                val applied = AchourSatelliteManager.applyMode(app, modeKey, selectedSource.id)
                                if (applied) {
                                    activeMode = modeKey
                                    statusBanner = when (modeKey) {
                                        AchourSatelliteManager.MODE_STANDARD -> when (lang) {
                                            "ar" -> "تم تفعيل الخريطة المتجهة العادية."
                                            "de" -> "Standard-Vektorkarte aktiviert."
                                            else -> "Standard vector map active."
                                        }
                                        AchourSatelliteManager.MODE_SATELLITE_ONLINE -> when (lang) {
                                            "ar" -> "تم تفعيل طبقة الأقمار الصناعية عبر الإنترنت."
                                            "de" -> "Online-Satellitenkarte auf OsmAnd aktiviert."
                                            else -> "Live online satellite layer active."
                                        }
                                        else -> when (lang) {
                                            "ar" -> "تم تفعيل وضع القمر الصناعي دون إنترنت (.sqlitedb)."
                                            "de" -> "Offline-Satellitenmodus (.sqlitedb) aktiv."
                                            else -> "Offline satellite archive (.sqlitedb) active."
                                        }
                                    }
                                } else {
                                    statusBanner = when (lang) {
                                        "ar" -> "لم يتم تنزيل أي حزمة أقمار صناعية لهذه المنطقة بعد. نزّلها أدناه أولاً."
                                        "de" -> "Keine Offline-Satellitenkacheln gespeichert. Bitte zuerst Region herunterladen."
                                        "tr" -> "Henüz çevrimdışı uydu arşivi indirilmedi. Önce aşağıdan indirin."
                                        else -> "No offline satellite archive downloaded yet. Download a region below first."
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isActive) Color(0xFF0B4DA2) else Color(0xFF1E293B),
                                contentColor = Color.White
                            )
                        ) {
                            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Source picker (open legal tile sources)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        AchourSatelliteSource.NRW_DOP to "NRW DOP",
                        AchourSatelliteSource.EOX_S2_2016 to "EOX S2",
                        AchourSatelliteSource.NASA_GIBS to "NASA GIBS"
                    ).forEach { (src, shortLabel) ->
                        val chosen = selectedSource.id == src.id
                        FilterChip(
                            selected = chosen,
                            onClick = { selectedSource = src },
                            label = { Text(shortLabel, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF0284C7),
                                selectedLabelColor = Color.White,
                                containerColor = Color(0xFF1E293B),
                                labelColor = Color(0xFFCBD5E1)
                            )
                        )
                    }
                }

                // Metadata + Offline SQLite status card
                Surface(
                    color = Color(0xFF0F172A),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(selectedSource.displayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("${selectedSource.license} · ${selectedSource.coverage}", color = Color(0xFF94A3B8), fontSize = 12.sp)

                        HorizontalDivider(color = Color(0xFF1E293B))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(region.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    text = String.format(Locale.US, "Zoom %d–%d · %,d tiles (~%.1f MB)", minZoom, maxZoom, estTiles, estMb),
                                    color = Color(0xFF94A3B8),
                                    fontSize = 12.sp
                                )
                            }
                            OutlinedButton(
                                onClick = { regionIndex = (regionIndex + 1) % PRESET_REGIONS.size },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(if (lang == "ar") "تغيير المنطقة" else "Next Region", fontSize = 12.sp)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Saved (.sqlitedb): %.1f MB · Free: %s",
                                    savedBytes / (1024.0 * 1024.0),
                                    if (freeBytes >= 0) String.format(Locale.US, "%.1f GB", freeBytes / (1024.0 * 1024.0 * 1024.0)) else "—"
                                ),
                                color = if (hasOfflineArchive) Color(0xFF34D399) else Color(0xFFFBBF24),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        maxZoom = (maxZoom - 1).coerceAtLeast(selectedSource.minZoom)
                                        minZoom = minZoom.coerceAtMost(maxZoom)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("-Z") }
                                OutlinedButton(
                                    onClick = {
                                        maxZoom = (maxZoom + 1).coerceAtMost(selectedSource.maxZoom)
                                        minZoom = (maxZoom - 2).coerceAtLeast(selectedSource.minZoom).coerceAtMost(minZoom)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("+Z") }
                            }
                        }
                    }
                }

                if (statusBanner.isNotBlank()) {
                    Surface(
                        color = Color(0xFF0C2A4D),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8))
                    ) {
                        Text(
                            text = statusBanner,
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (isDownloading) {
                    LinearProgressIndicator(
                        progress = { (progressDone.toFloat() / progressTotal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF38BDF8)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !isDownloading,
                        onClick = {
                            isDownloading = true
                            progressDone = 0
                            progressTotal = estTiles.coerceAtMost(8000L).toInt().coerceAtLeast(1)
                            statusBanner = if (lang == "ar") "جارٍ تنزيل مربعات القمر الصناعي..." else "Downloading tiles…"
                            AchourSatelliteManager.downloadRegionToSqlite(
                                app,
                                selectedSource,
                                region.north,
                                region.south,
                                region.west,
                                region.east,
                                minZoom,
                                maxZoom,
                                object : AchourSatelliteManager.ProgressListener {
                                    override fun onProgress(completed: Int, total: Int, bytesSaved: Long, status: String) {
                                        app.runInUIThread {
                                            progressDone = completed
                                            progressTotal = total.coerceAtLeast(1)
                                            statusBanner = String.format(
                                                Locale.US,
                                                "%s (%d/%d · %.1f MB)",
                                                status,
                                                completed,
                                                total,
                                                bytesSaved / (1024.0 * 1024.0)
                                            )
                                        }
                                    }

                                    override fun onFinished(
                                        cancelled: Boolean,
                                        savedTiles: Int,
                                        skippedTiles: Int,
                                        failedTiles: Int,
                                        bytesSaved: Long
                                    ) {
                                        app.runInUIThread {
                                            isDownloading = false
                                            storageRefreshTick++
                                            statusBanner = String.format(
                                                Locale.US,
                                                "%s: saved %d, skipped %d, failed %d (%.1f MB)",
                                                if (cancelled) "Cancelled" else "Completed",
                                                savedTiles,
                                                skippedTiles,
                                                failedTiles,
                                                bytesSaved / (1024.0 * 1024.0)
                                            )
                                        }
                                    }
                                }
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (lang == "ar") "تنزيل أوفلاين" else "Download Offline", fontWeight = FontWeight.Bold)
                    }

                    if (isDownloading) {
                        Button(
                            onClick = { AchourSatelliteManager.cancelDownload() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (lang == "ar") "إيقاف" else "Cancel")
                        }
                    } else if (hasOfflineArchive) {
                        OutlinedButton(
                            onClick = {
                                AchourSatelliteManager.deleteSavedArchive(app, selectedSource)
                                if (activeMode == AchourSatelliteManager.MODE_SATELLITE_OFFLINE) {
                                    activeMode = AchourSatelliteManager.MODE_STANDARD
                                }
                                storageRefreshTick++
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
