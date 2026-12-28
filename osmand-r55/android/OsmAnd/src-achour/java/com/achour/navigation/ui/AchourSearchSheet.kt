package com.achour.navigation.ui

import android.content.Intent
import android.content.res.Configuration
import android.location.Geocoder
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.osmand.ResultMatcher
import net.osmand.data.FavouritePoint
import net.osmand.data.LatLon
import net.osmand.data.PointDescription
import net.osmand.plus.OsmAndTaskManager
import net.osmand.plus.OsmandApplication
import net.osmand.plus.activities.MapActivity
import net.osmand.plus.download.DownloadActivity
import net.osmand.plus.search.ShowQuickSearchMode
import net.osmand.plus.settings.enums.HistorySource
import net.osmand.search.core.ObjectType
import net.osmand.search.core.SearchResult
import net.osmand.util.MapUtils
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private val SearchSurface = Color(0xF50B1220)
private val SearchCard = Color(0xFF132038)
private val SearchBorder = Color(0xFF1E3A5F)
private val SearchBlue = Color(0xFF0B4DA2)
private val SearchSky = Color(0xFF38BDF8)
private val SearchGreen = Color(0xFF34D399)
private val SearchAmber = Color(0xFFFBBF24)
private val SearchText = Color(0xFFF8FAFC)
private val SearchMuted = Color(0xFF94A3B8)

private enum class SearchEntrySource {
    SAVED_PLACE,
    HISTORY,
    OSMAND_OFFLINE_CONFIRMED,
    OSMAND_OFFLINE_OTHER,
    ONLINE_GEOCODER_UNVERIFIED
}

private data class AchourSearchEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
    val source: SearchEntrySource,
    val pointType: String,
    val favouritePoint: FavouritePoint? = null,
    val distanceMeters: Double = -1.0,
    val zoomHint: Int = 16
)

/**
 * Native Jetpack Compose Destination Search sheet wired directly to OsmAnd r5.5's real
 * SearchUICore (offline .obf streets, cities, German PLZ/postal codes, house numbers, POIs),
 * FavouritesHelper (saved places shown first), and SearchHistoryHelper (persisted locally).
 * Explicitly labels online Geocoder fallback results as unverified so approximate results are
 * never presented as confirmed addresses.
 */
@Composable
fun AchourSearchSheet(
    mapActivity: MapActivity,
    app: OsmandApplication,
    activeLang: String,
    refreshTick: Int,
    onStartVoice: () -> Unit,
    onRouteOpened: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val searchToken = remember { AtomicInteger(0) }
    val focusRequester = remember { FocusRequester() }
    val refCenter = remember(refreshTick) { achourReferenceCenter(app) }
    val hasLocalMaps = remember(refreshTick) {
        runCatching { app.resourceManager.isAnyMapInstalled }.getOrDefault(false)
    }

    var query by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var onlineFallbackUsed by remember { mutableStateOf(false) }
    var liveResults by remember { mutableStateOf<List<AchourSearchEntry>>(emptyList()) }
    var selectedEntry by remember { mutableStateOf<AchourSearchEntry?>(null) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var entryToSave by remember { mutableStateOf<AchourSearchEntry?>(null) }
    var dataVersion by remember { mutableIntStateOf(0) }

    val savedPlaces = remember(refreshTick, dataVersion) {
        app.favoritesHelper.favouritePoints
            .mapIndexed { idx, fp ->
                val fpName = fp.name.orEmpty().ifBlank {
                    String.format(Locale.US, "%.4f, %.4f", fp.latitude, fp.longitude)
                }
                AchourSearchEntry(
                    id = "fav|$idx|${fpName}|${fp.category.orEmpty()}|${fp.latitude}|${fp.longitude}",
                    title = fpName,
                    subtitle = listOfNotNull(
                        fp.address?.takeIf { it.isNotBlank() },
                        fp.category?.takeIf { it.isNotBlank() }
                    ).joinToString(" · ").ifBlank {
                        String.format(Locale.US, "%.4f, %.4f", fp.latitude, fp.longitude)
                    },
                    lat = fp.latitude,
                    lon = fp.longitude,
                    source = SearchEntrySource.SAVED_PLACE,
                    pointType = PointDescription.POINT_TYPE_FAVORITE,
                    favouritePoint = fp,
                    distanceMeters = MapUtils.getDistance(refCenter.latitude, refCenter.longitude, fp.latitude, fp.longitude),
                    zoomHint = 16
                )
            }
            .sortedBy { it.title.lowercase(Locale.ROOT) }
    }

    val historyEntries = remember(refreshTick, dataVersion) {
        app.searchHistoryHelper.getHistoryEntries(HistorySource.SEARCH, true)
            .mapIndexed { idx, he ->
                val title = he.displayName?.takeIf { it.isNotBlank() }
                    ?: he.name?.name?.takeIf { it.isNotBlank() }
                    ?: String.format(Locale.US, "%.4f, %.4f", he.lat, he.lon)
                val sub = listOfNotNull(
                    he.address?.takeIf { it.isNotBlank() && it != title },
                    he.relatedObjectName?.takeIf { it.isNotBlank() && it != title }
                ).distinct().joinToString(" · ")
                AchourSearchEntry(
                    id = "hist|$idx|${he.lat}|${he.lon}",
                    title = title,
                    subtitle = sub,
                    lat = he.lat,
                    lon = he.lon,
                    source = SearchEntrySource.HISTORY,
                    pointType = he.name?.type ?: PointDescription.POINT_TYPE_ADDRESS,
                    distanceMeters = MapUtils.getDistance(refCenter.latitude, refCenter.longitude, he.lat, he.lon),
                    zoomHint = 16
                )
            }
    }

    val matchingSaved = remember(savedPlaces, query) {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) savedPlaces
        else savedPlaces.filter {
            it.title.lowercase(Locale.ROOT).contains(q) || it.subtitle.lowercase(Locale.ROOT).contains(q)
        }
    }

    @Suppress("DEPRECATION")
    fun runOnlineGeocoderFallback(q: String, token: Int) {
        if (!Geocoder.isPresent()) {
            mainHandler.post {
                if (searchToken.get() == token) {
                    isSearching = false
                }
            }
            return
        }
        OsmAndTaskManager.executeTask(object : android.os.AsyncTask<Void, Void, List<AchourSearchEntry>>() {
            override fun doInBackground(vararg params: Void?): List<AchourSearchEntry> {
                return try {
                    val locale = when (activeLang) {
                        "de" -> Locale.GERMANY
                        "ar" -> Locale("ar")
                        "tr" -> Locale("tr", "TR")
                        else -> Locale.ENGLISH
                    }
                    val geocoder = Geocoder(mapActivity, locale)
                    geocoder.getFromLocationName(q, 8).orEmpty().mapIndexed { idx, addr ->
                        val streetLine = listOfNotNull(addr.thoroughfare, addr.subThoroughfare).joinToString(" ").trim()
                        val title = streetLine.ifBlank { addr.featureName?.takeIf { it.isNotBlank() } ?: q }
                        val sub = listOfNotNull(addr.postalCode, addr.locality, addr.adminArea, addr.countryName)
                            .distinct().joinToString(" · ")
                        AchourSearchEntry(
                            id = "geo|$idx|${addr.latitude}|${addr.longitude}",
                            title = title,
                            subtitle = sub,
                            lat = addr.latitude,
                            lon = addr.longitude,
                            source = SearchEntrySource.ONLINE_GEOCODER_UNVERIFIED,
                            pointType = PointDescription.POINT_TYPE_LOCATION,
                            distanceMeters = MapUtils.getDistance(refCenter.latitude, refCenter.longitude, addr.latitude, addr.longitude),
                            zoomHint = if (streetLine.isNotEmpty()) 17 else 14
                        )
                    }
                } catch (_: Throwable) {
                    emptyList()
                }
            }

            override fun onPostExecute(result: List<AchourSearchEntry>) {
                if (searchToken.get() == token) {
                    onlineFallbackUsed = result.isNotEmpty()
                    liveResults = result
                    isSearching = false
                }
            }
        })
    }

    fun executeSearch(rawQuery: String) {
        val trimmed = rawQuery.trim()
        val token = searchToken.incrementAndGet()
        if (trimmed.length < 2) {
            isSearching = false
            onlineFallbackUsed = false
            liveResults = emptyList()
            return
        }
        isSearching = true
        onlineFallbackUsed = false
        liveResults = emptyList()

        val quickSearch = app.searchUICore
        val core = quickSearch.core
        quickSearch.setRepositoriesForSearchUICore(app)
        core.updateSettings(core.searchSettings.setOriginalLocation(refCenter))

        val collected = mutableListOf<AchourSearchEntry>()
        val finished = AtomicBoolean(false)

        val finalizeResults: () -> Unit = {
            if (searchToken.get() == token && finished.compareAndSet(false, true)) {
                val snapshot = synchronized(collected) { collected.toList() }
                mainHandler.post {
                    if (searchToken.get() == token) {
                        if (snapshot.isNotEmpty()) {
                            liveResults = snapshot
                            isSearching = false
                        } else {
                            runOnlineGeocoderFallback(trimmed, token)
                        }
                    }
                }
            }
        }

        core.search(trimmed, false, object : ResultMatcher<SearchResult> {
            override fun publish(sr: SearchResult?): Boolean {
                if (searchToken.get() != token) return false
                if (sr == null) return false
                if (sr.objectType == ObjectType.SEARCH_FINISHED) {
                    finalizeResults()
                    return false
                }
                val loc = sr.location ?: return true
                if (sr.objectType == ObjectType.FAVORITE) return true // Saved places shown first above
                if (collected.size >= 25) return true

                val title = sr.localeName?.takeIf { it.isNotBlank() } ?: return true
                val subtitle = listOfNotNull(
                    sr.cityName?.takeIf { it.isNotBlank() && it != title },
                    sr.addressName?.takeIf { it.isNotBlank() && it != title },
                    sr.localeRelatedObjectName?.takeIf { it.isNotBlank() && it != title }
                ).distinct().joinToString(" · ")

                val isConfirmedAddressOrPoi = when (sr.objectType) {
                    ObjectType.HOUSE,
                    ObjectType.STREET,
                    ObjectType.STREET_INTERSECTION,
                    ObjectType.POSTCODE,
                    ObjectType.CITY,
                    ObjectType.VILLAGE,
                    ObjectType.POI -> true
                    else -> false
                }

                val zoom = when (sr.objectType) {
                    ObjectType.HOUSE, ObjectType.STREET_INTERSECTION, ObjectType.POI -> 17
                    ObjectType.STREET -> 16
                    ObjectType.POSTCODE -> 14
                    ObjectType.CITY, ObjectType.VILLAGE -> 13
                    else -> 15
                }

                val ptType = when (sr.objectType) {
                    ObjectType.HOUSE, ObjectType.STREET, ObjectType.STREET_INTERSECTION,
                    ObjectType.POSTCODE, ObjectType.CITY, ObjectType.VILLAGE -> PointDescription.POINT_TYPE_ADDRESS
                    ObjectType.POI -> PointDescription.POINT_TYPE_POI
                    else -> PointDescription.POINT_TYPE_LOCATION
                }

                val snapshot: List<AchourSearchEntry>? = synchronized(collected) {
                    if (collected.size >= 25) {
                        null
                    } else if (collected.none { it.title == title && kotlin.math.abs(it.lat - loc.latitude) < 0.0003 }) {
                        collected.add(
                            AchourSearchEntry(
                                id = "osm|${collected.size}|${loc.latitude}|${loc.longitude}",
                                title = title,
                                subtitle = subtitle,
                                lat = loc.latitude,
                                lon = loc.longitude,
                                source = if (isConfirmedAddressOrPoi) {
                                    SearchEntrySource.OSMAND_OFFLINE_CONFIRMED
                                } else {
                                    SearchEntrySource.OSMAND_OFFLINE_OTHER
                                },
                                pointType = ptType,
                                distanceMeters = MapUtils.getDistance(refCenter.latitude, refCenter.longitude, loc.latitude, loc.longitude),
                                zoomHint = zoom
                            )
                        )
                        collected.toList()
                    } else {
                        null
                    }
                }
                if (snapshot != null) {
                    mainHandler.post {
                        if (searchToken.get() == token) {
                            liveResults = snapshot
                        }
                    }
                }
                return true
            }

            override fun isCancelled(): Boolean = searchToken.get() != token
        })

        // Guard timeout in case local OBF is absent or slow
        mainHandler.postDelayed({ finalizeResults() }, 3500L)
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            searchToken.incrementAndGet()
            isSearching = false
            onlineFallbackUsed = false
            liveResults = emptyList()
            return@LaunchedEffect
        }
        delay(260L)
        executeSearch(query)
    }

    fun recordHistory(entry: AchourSearchEntry) {
        if (entry.source == SearchEntrySource.SAVED_PLACE || entry.source == SearchEntrySource.HISTORY) return
        val pd = PointDescription(entry.pointType, entry.title)
        runCatching {
            app.searchHistoryHelper.addNewItemToHistory(entry.lat, entry.lon, pd, HistorySource.SEARCH)
            dataVersion += 1
        }
    }

    fun showOnMap(entry: AchourSearchEntry) {
        recordHistory(entry)
        val latLon = LatLon(entry.lat, entry.lon)
        val pd = PointDescription(entry.pointType, entry.title)
        mapActivity.mapView.setLatLon(entry.lat, entry.lon)
        mapActivity.mapView.setIntZoom(entry.zoomHint)
        mapActivity.contextMenu.show(latLon, pd, entry.favouritePoint)
        onDismiss()
    }

    fun startNavigationTo(entry: AchourSearchEntry) {
        recordHistory(entry)
        val latLon = LatLon(entry.lat, entry.lon)
        val pd = PointDescription(entry.pointType, entry.title)
        AchourRoutePlanner.openRoutePreview(mapActivity, app, latLon, pd)
        onRouteOpened()
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() }
    ) {
        Surface(
            color = SearchSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, SearchBorder),
            shadowElevation = 20.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    horizontal = if (isLandscapeCompact) 14.dp else 10.dp,
                    vertical = if (isLandscapeCompact) 8.dp else 12.dp
                )
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .fillMaxHeight(if (isLandscapeCompact) 0.86f else 0.82f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Search Input Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = {
                        if (selectedEntry != null) selectedEntry = null else onDismiss()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = SearchText)
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            selectedEntry = null
                        },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "شارع، مدينة، رمز بريدي أو عنوان…"
                                    "de" -> "Straße, Stadt, PLZ oder Adresse…"
                                    "tr" -> "Cadde, şehir, posta kodu veya adres…"
                                    else -> "Street, city, postal code or address…"
                                },
                                color = SearchMuted,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = {
                                    query = ""
                                    selectedEntry = null
                                }) {
                                    Icon(Icons.Default.Clear, contentDescription = null, tint = SearchMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SearchSky,
                            unfocusedBorderColor = SearchBorder,
                            focusedTextColor = SearchText,
                            unfocusedTextColor = SearchText,
                            cursorColor = SearchSky,
                            focusedContainerColor = SearchCard,
                            unfocusedContainerColor = SearchCard
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                    )

                    IconButton(
                        onClick = {
                            onDismiss()
                            onStartVoice()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .background(SearchBlue, CircleShape)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                // Transparent offline/online source note
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F1D35), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (hasLocalMaps) Icons.Default.OfflinePin else Icons.Default.Wifi,
                        contentDescription = null,
                        tint = if (hasLocalMaps) SearchGreen else SearchAmber,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = when (activeLang) {
                            "ar" -> if (hasLocalMaps) "البحث دون إنترنت يعتمد على خرائط OsmAnd المثبتة؛ البحث الاحتياطي عبر الشبكة يحتاج إنترنت."
                                    else "لا توجد خرائط أوفلاين مثبتة بعد — البحث الاحتياطي يعتمد على الإنترنت وقد لا يكون مؤكداً."
                            "de" -> if (hasLocalMaps) "Offline-Suche nutzt lokale OsmAnd-Karten; Online-Rückfall benötigt Internet."
                                    else "Keine Offline-Karten installiert — Online-Suche benötigt Internet (bitte prüfen)."
                            "tr" -> if (hasLocalMaps) "Çevrimdışı arama yüklü OsmAnd haritalarını kullanır; yedek arama internet ister."
                                    else "Çevrimdışı harita yüklü değil — yedek arama internet gerektirir."
                            else -> if (hasLocalMaps) "Offline search uses installed OsmAnd maps; fallback search needs internet."
                                    else "No offline maps installed yet — fallback search requires internet."
                        },
                        color = SearchMuted,
                        fontSize = 10.5.sp,
                        maxLines = 2
                    )
                }

                // Selected destination detail card (shows details, save, show on map, navigate)
                selectedEntry?.let { entry ->
                    Surface(
                        color = Color(0xFF102544),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, SearchSky),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        color = SearchText,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (entry.subtitle.isNotBlank()) {
                                        Text(
                                            text = entry.subtitle,
                                            color = SearchMuted,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val badge = sourceBadgeLabel(entry.source, activeLang)
                                    val dist = achourFormatDistance(entry.distanceMeters)
                                    Text(
                                        text = listOf(badge, dist, String.format(Locale.US, "%.4f, %.4f", entry.lat, entry.lon))
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        color = sourceBadgeColor(entry.source),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                IconButton(onClick = { selectedEntry = null }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = SearchMuted, modifier = Modifier.size(16.dp))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = { startNavigationTo(entry) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = SearchBlue),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = when (activeLang) {
                                            "ar" -> "بدء الملاحة"
                                            "de" -> "Navigation"
                                            "tr" -> "Başlat"
                                            else -> "Navigate"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showOnMap(entry) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, SearchBorder)
                                ) {
                                    Icon(Icons.Default.Map, contentDescription = null, tint = SearchGreen, modifier = Modifier.size(16.dp))
                                }
                                OutlinedButton(
                                    onClick = { entryToSave = entry },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, SearchBorder)
                                ) {
                                    Icon(
                                        imageVector = if (entry.source == SearchEntrySource.SAVED_PLACE) Icons.Default.Edit else Icons.Default.BookmarkAdd,
                                        contentDescription = null,
                                        tint = SearchSky,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isSearching) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = SearchSky,
                        trackColor = SearchCard
                    )
                }

                // Results list: Saved Places FIRST, then Recent History (when blank) or live results (when typing)
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Section 1: Saved Places (ALWAYS shown first)
                    if (matchingSaved.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = when (activeLang) {
                                    "ar" -> "الأماكن المحفوظة"
                                    "de" -> "Gespeicherte Orte"
                                    "tr" -> "Kayıtlı Yerler"
                                    else -> "Saved Places"
                                },
                                actionLabel = null,
                                onAction = null
                            )
                        }
                        itemsIndexed(matchingSaved, key = { idx, it -> "$idx|${it.id}" }) { _, entry ->
                            SearchEntryRow(
                                entry = entry,
                                activeLang = activeLang,
                                onClick = { selectedEntry = entry },
                                onNavigate = { startNavigationTo(entry) }
                            )
                        }
                    }

                    // Section 2a: Recent History (when query is blank)
                    if (query.trim().length < 2) {
                        if (historyEntries.isNotEmpty()) {
                            item {
                                SectionHeader(
                                    title = when (activeLang) {
                                        "ar" -> "عمليات البحث الأخيرة"
                                        "de" -> "Letzte Suchen"
                                        "tr" -> "Son Aramalar"
                                        else -> "Recent Searches"
                                    },
                                    actionLabel = when (activeLang) {
                                        "ar" -> "مسح السجل"
                                        "de" -> "Löschen"
                                        "tr" -> "Temizle"
                                        else -> "Clear"
                                    },
                                    onAction = { showClearHistoryDialog = true }
                                )
                            }
                            items(historyEntries, key = { it.id }) { entry ->
                                SearchEntryRow(
                                    entry = entry,
                                    activeLang = activeLang,
                                    onClick = { selectedEntry = entry },
                                    onNavigate = { startNavigationTo(entry) }
                                )
                            }
                        } else if (matchingSaved.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = when (activeLang) {
                                            "ar" -> "اكتب اسم شارع أو مدينة أو رمزاً بريدياً للبحث الحقيقي في OsmAnd."
                                            "de" -> "Straße, Stadt oder PLZ eingeben, um in OsmAnd zu suchen."
                                            "tr" -> "OsmAnd'da aramak için cadde, şehir veya posta kodu yazın."
                                            else -> "Type a street, city, or postal code to search OsmAnd."
                                        },
                                        color = SearchMuted,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    } else {
                        // Section 2b: Live OsmAnd / Fallback Search Results
                        if (liveResults.isNotEmpty()) {
                            item {
                                SectionHeader(
                                    title = when (activeLang) {
                                        "ar" -> if (onlineFallbackUsed) "نتائج احتياطية عبر الإنترنت (تحتاج تأكيد)" else "نتائج OsmAnd"
                                        "de" -> if (onlineFallbackUsed) "Online-Ergebnisse (bitte prüfen)" else "OsmAnd-Ergebnisse"
                                        "tr" -> if (onlineFallbackUsed) "Çevrimiçi sonuçlar (doğrulayın)" else "OsmAnd Sonuçları"
                                        else -> if (onlineFallbackUsed) "Online fallback results (verify)" else "OsmAnd Results"
                                    },
                                    actionLabel = null,
                                    onAction = null
                                )
                            }
                            items(liveResults, key = { it.id }) { entry ->
                                SearchEntryRow(
                                    entry = entry,
                                    activeLang = activeLang,
                                    onClick = { selectedEntry = entry },
                                    onNavigate = { startNavigationTo(entry) }
                                )
                            }
                        } else if (!isSearching) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = when (activeLang) {
                                            "ar" -> "لا توجد نتائج مؤكدة لـ «${query.trim()}»."
                                            "de" -> "Keine bestätigten Ergebnisse für „${query.trim()}“."
                                            "tr" -> "“${query.trim()}” için doğrulanmış sonuç yok."
                                            else -> "No confirmed results for \"${query.trim()}\"."
                                        },
                                        color = SearchText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val q = query.trim()
                                                onDismiss()
                                                mapActivity.fragmentsHelper.showQuickSearch(ShowQuickSearchMode.NEW, false, q, null)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, SearchBorder)
                                        ) {
                                            Text(
                                                when (activeLang) {
                                                    "ar" -> "بحث OsmAnd الكامل"
                                                    "de" -> "OsmAnd-Suche"
                                                    "tr" -> "OsmAnd Arama"
                                                    else -> "OsmAnd Search"
                                                },
                                                color = SearchSky,
                                                fontSize = 12.sp
                                            )
                                        }
                                        if (!hasLocalMaps) {
                                            Button(
                                                onClick = {
                                                    onDismiss()
                                                    val intent = Intent(mapActivity, DownloadActivity::class.java).apply {
                                                        putExtra(DownloadActivity.TAB_TO_OPEN, DownloadActivity.DOWNLOAD_TAB)
                                                    }
                                                    mapActivity.startActivity(intent)
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = SearchBlue)
                                            ) {
                                                Text(
                                                    when (activeLang) {
                                                        "ar" -> "تنزيل الخرائط"
                                                        "de" -> "Karten laden"
                                                        "tr" -> "Harita indir"
                                                        else -> "Download Maps"
                                                    },
                                                    fontSize = 12.sp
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
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = SearchSurface,
            titleContentColor = SearchText,
            textContentColor = SearchMuted,
            title = {
                Text(
                    when (activeLang) {
                        "ar" -> "مسح سجل البحث؟"
                        "de" -> "Suchverlauf löschen?"
                        "tr" -> "Arama geçmişi silinsin mi?"
                        else -> "Clear search history?"
                    }
                )
            },
            text = {
                Text(
                    when (activeLang) {
                        "ar" -> "سيتم مسح جميع عمليات البحث الأخيرة المحفوظة محلياً."
                        "de" -> "Alle lokal gespeicherten Suchanfragen werden entfernt."
                        "tr" -> "Yerel olarak kaydedilen tüm son aramalar silinecek."
                        else -> "All locally saved recent searches will be cleared."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        app.searchHistoryHelper.removeAll()
                        dataVersion += 1
                        showClearHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text(
                        when (activeLang) {
                            "ar" -> "مسح"
                            "de" -> "Löschen"
                            "tr" -> "Sil"
                            else -> "Clear"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(
                        when (activeLang) {
                            "ar" -> "إلغاء"
                            "de" -> "Abbrechen"
                            "tr" -> "İptal"
                            else -> "Cancel"
                        },
                        color = SearchSky
                    )
                }
            }
        )
    }

    entryToSave?.let { entry ->
        val existingFav = entry.favouritePoint
        AchourPlaceEditorDialog(
            activeLang = activeLang,
            isEditing = existingFav != null,
            initialName = existingFav?.name.orEmpty().ifBlank { entry.title },
            initialAddress = existingFav?.address.orEmpty().ifBlank { entry.subtitle },
            initialCategory = existingFav?.category.orEmpty(),
            initialIconName = existingFav?.iconName.orEmpty().ifBlank { "special_star" },
            latitude = entry.lat,
            longitude = entry.lon,
            onDismiss = { entryToSave = null },
            onSave = { name, address, category, iconName ->
                if (existingFav != null) {
                    existingFav.setIconIdFromName(iconName)
                    app.favoritesHelper.editFavouriteName(existingFav, name, category, existingFav.description.orEmpty(), address)
                } else {
                    val fp = FavouritePoint(entry.lat, entry.lon, name, category)
                    fp.address = address
                    fp.setIconIdFromName(iconName)
                    app.favoritesHelper.addFavourite(fp)
                }
                app.favoritesHelper.saveCurrentPointsIntoFile(true)
                dataVersion += 1
                entryToSave = null
            }
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String?,
    onAction: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = SearchMuted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                color = SearchSky,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onAction)
            )
        }
    }
}

@Composable
private fun SearchEntryRow(
    entry: AchourSearchEntry,
    activeLang: String,
    onClick: () -> Unit,
    onNavigate: () -> Unit
) {
    val icon = when (entry.source) {
        SearchEntrySource.SAVED_PLACE -> achourIconForOsmAndName(entry.favouritePoint?.iconName)
        SearchEntrySource.HISTORY -> Icons.Default.History
        SearchEntrySource.OSMAND_OFFLINE_CONFIRMED -> Icons.Default.LocationOn
        SearchEntrySource.OSMAND_OFFLINE_OTHER -> Icons.Default.Place
        SearchEntrySource.ONLINE_GEOCODER_UNVERIFIED -> Icons.Default.Public
    }
    val tint = sourceBadgeColor(entry.source)

    Surface(
        color = SearchCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SearchBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(Color(0xFF0C2340), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    color = SearchText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    entry.subtitle.takeIf { it.isNotBlank() },
                    sourceBadgeLabel(entry.source, activeLang),
                    achourFormatDistance(entry.distanceMeters).takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                Text(
                    text = meta,
                    color = SearchMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onNavigate,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(Icons.Default.Navigation, contentDescription = null, tint = SearchSky, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun sourceBadgeLabel(source: SearchEntrySource, lang: String): String = when (source) {
    SearchEntrySource.SAVED_PLACE -> when (lang) {
        "ar" -> "محفوظ"
        "de" -> "Gespeichert"
        "tr" -> "Kayıtlı"
        else -> "Saved"
    }
    SearchEntrySource.HISTORY -> when (lang) {
        "ar" -> "حديث"
        "de" -> "Verlauf"
        "tr" -> "Geçmiş"
        else -> "Recent"
    }
    SearchEntrySource.OSMAND_OFFLINE_CONFIRMED -> when (lang) {
        "ar" -> "مؤكد · أوفلاين"
        "de" -> "Bestätigt · Offline"
        "tr" -> "Doğrulandı · Çevrimdışı"
        else -> "Confirmed · Offline"
    }
    SearchEntrySource.OSMAND_OFFLINE_OTHER -> when (lang) {
        "ar" -> "أوفلاين"
        "de" -> "Offline"
        "tr" -> "Çevrimdışı"
        else -> "Offline"
    }
    SearchEntrySource.ONLINE_GEOCODER_UNVERIFIED -> when (lang) {
        "ar" -> "غير مؤكد · إنترنت"
        "de" -> "Unbestätigt · Online"
        "tr" -> "Doğrulanmadı · Çevrimiçi"
        else -> "Unverified · Online"
    }
}

private fun sourceBadgeColor(source: SearchEntrySource): Color = when (source) {
    SearchEntrySource.SAVED_PLACE -> SearchSky
    SearchEntrySource.HISTORY -> SearchMuted
    SearchEntrySource.OSMAND_OFFLINE_CONFIRMED -> SearchGreen
    SearchEntrySource.OSMAND_OFFLINE_OTHER -> SearchSky
    SearchEntrySource.ONLINE_GEOCODER_UNVERIFIED -> SearchAmber
}
