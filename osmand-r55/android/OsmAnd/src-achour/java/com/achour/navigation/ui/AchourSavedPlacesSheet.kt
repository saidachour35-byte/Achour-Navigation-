package com.achour.navigation.ui

import android.content.Intent
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.osmand.data.FavouritePoint
import net.osmand.data.LatLon
import net.osmand.data.PointDescription
import net.osmand.plus.OsmandApplication
import net.osmand.plus.activities.MapActivity
import net.osmand.plus.myplaces.MyPlacesActivity
import net.osmand.util.MapUtils
import java.util.Locale

private val SavedSurface = Color(0xF50B1220)
private val SavedCard = Color(0xFF132038)
private val SavedBorder = Color(0xFF1E3A5F)
private val SavedBlue = Color(0xFF0B4DA2)
private val SavedSky = Color(0xFF38BDF8)
private val SavedGreen = Color(0xFF34D399)
private val SavedRed = Color(0xFFEF4444)
private val SavedText = Color(0xFFF8FAFC)
private val SavedMuted = Color(0xFF94A3B8)

/**
 * Verified OsmAnd r5.5 icon names (confirmed in OsmAnd-resources/rendering_styles/style-icons/mx_special_*).
 */
data class AchourPlaceIconOption(
    val osmandIconName: String,
    val vector: ImageVector,
    val labelDe: String,
    val labelAr: String,
    val labelTr: String,
    val labelEn: String
)

val ACHOUR_PLACE_ICONS: List<AchourPlaceIconOption> = listOf(
    AchourPlaceIconOption("special_star", Icons.Default.Star, "Stern", "نجمة", "Yıldız", "Star"),
    AchourPlaceIconOption("special_house", Icons.Default.Home, "Haus", "منزل", "Ev", "House"),
    AchourPlaceIconOption("special_building", Icons.Default.Business, "Gebäude", "مبنى", "Bina", "Building"),
    AchourPlaceIconOption("special_bookmark", Icons.Default.Bookmark, "Lesezeichen", "إشارة", "Yer imi", "Bookmark"),
    AchourPlaceIconOption("special_heart", Icons.Default.Favorite, "Favorit", "مفضل", "Favori", "Heart"),
    AchourPlaceIconOption("special_flag", Icons.Default.Flag, "Markierung", "علم", "Bayrak", "Flag"),
    AchourPlaceIconOption("special_marker", Icons.Default.Place, "Ort", "موقع", "Konum", "Pin"),
    AchourPlaceIconOption("special_parking_time_limited", Icons.Default.LocalParking, "Parkplatz", "موقف", "Otopark", "Parking")
)

fun achourIconForOsmAndName(name: String?): ImageVector {
    val normalized = name?.trim().orEmpty()
    return ACHOUR_PLACE_ICONS.firstOrNull { it.osmandIconName == normalized }?.vector
        ?: Icons.Default.Place
}

fun achourFormatDistance(meters: Double): String {
    if (meters.isNaN() || meters.isInfinite() || meters < 0.0) return ""
    return if (meters < 1000.0) {
        "${meters.toInt()} m"
    } else {
        String.format(Locale.US, "%.1f km", meters / 1000.0)
    }
}

fun achourReferenceCenter(app: OsmandApplication): LatLon {
    val lastLoc = app.locationProvider.lastKnownLocation
    return if (lastLoc != null) {
        LatLon(lastLoc.latitude, lastLoc.longitude)
    } else {
        app.osmandMap.mapView.currentRotatedTileBox.centerLatLon
    }
}

/**
 * Local-only Saved Places manager wired directly to OsmAnd's FavouritesHelper (favourites.gpx).
 * Zero accounts, zero cloud sync, practically unlimited entries (device storage limited),
 * completely customizable names and icons.
 */
@Composable
fun AchourSavedPlacesSheet(
    mapActivity: MapActivity,
    app: OsmandApplication,
    activeLang: String,
    refreshTick: Int,
    onRouteOpened: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540
    val refCenter = remember(refreshTick) { achourReferenceCenter(app) }

    var savedVersion by remember { mutableIntStateOf(0) }
    val savedPlaces = remember(refreshTick, savedVersion) {
        app.favoritesHelper.favouritePoints
            .sortedBy { it.name.orEmpty().lowercase(Locale.ROOT) }
    }

    var filterQuery by remember { mutableStateOf("") }
    val filteredPlaces = remember(savedPlaces, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) savedPlaces
        else savedPlaces.filter { fp ->
            fp.name.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                fp.address.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                fp.category.orEmpty().lowercase(Locale.ROOT).contains(q)
        }
    }

    var editingPoint by remember { mutableStateOf<FavouritePoint?>(null) }
    var creatingAtMapCenter by remember { mutableStateOf(false) }
    var deletingPoint by remember { mutableStateOf<FavouritePoint?>(null) }

    fun navigateToPlace(fp: FavouritePoint) {
        val latLon = LatLon(fp.latitude, fp.longitude)
        val pd = PointDescription(PointDescription.POINT_TYPE_FAVORITE, fp.name)
        AchourRoutePlanner.openRoutePreview(mapActivity, app, latLon, pd)
        onRouteOpened()
        onDismiss()
    }

    fun showPlaceOnMap(fp: FavouritePoint) {
        val latLon = LatLon(fp.latitude, fp.longitude)
        val pd = PointDescription(PointDescription.POINT_TYPE_FAVORITE, fp.name)
        mapActivity.mapView.setLatLon(fp.latitude, fp.longitude)
        mapActivity.mapView.setIntZoom(16)
        mapActivity.contextMenu.show(latLon, pd, fp)
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() }
    ) {
        Surface(
            color = SavedSurface,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            border = BorderStroke(1.dp, SavedBorder),
            shadowElevation = 20.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = if (isLandscapeCompact) 16.dp else 8.dp,
                    end = if (isLandscapeCompact) 16.dp else 8.dp,
                    bottom = if (isLandscapeCompact) 54.dp else 68.dp,
                    top = if (isLandscapeCompact) 10.dp else 36.dp
                )
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .fillMaxHeight(if (isLandscapeCompact) 0.88f else 0.82f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (activeLang) {
                                "ar" -> "الأماكن المحفوظة"
                                "de" -> "Gespeicherte Orte"
                                "tr" -> "Kayıtlı Yerler"
                                else -> "Saved Places"
                            },
                            color = SavedText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (activeLang) {
                                "ar" -> "محفوظة محلياً على الجهاز (${savedPlaces.size}) — دون حساب"
                                "de" -> "Lokal gespeichert (${savedPlaces.size}) — ohne Konto"
                                "tr" -> "Cihazda kayıtlı (${savedPlaces.size}) — hesap gerekmez"
                                else -> "Stored locally on device (${savedPlaces.size}) — no account"
                            },
                            color = SavedMuted,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = SavedMuted)
                    }
                }

                // Primary action row: save current map center + open full OsmAnd My Places
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { creatingAtMapCenter = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SavedBlue),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when (activeLang) {
                                "ar" -> "حفظ موقع الخريطة"
                                "de" -> "Kartenpunkt speichern"
                                "tr" -> "Harita noktasını kaydet"
                                else -> "Save Map Location"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(mapActivity, MyPlacesActivity::class.java).apply {
                                putExtra(MyPlacesActivity.TAB_ID, MyPlacesActivity.FAV_TAB)
                            }
                            mapActivity.startActivity(intent)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SavedBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = SavedSky, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "OsmAnd",
                            color = SavedSky,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Local filter field (only shown when there are saved places)
                if (savedPlaces.isNotEmpty()) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "تصفية الأماكن المحفوظة…"
                                    "de" -> "Gespeicherte Orte filtern…"
                                    "tr" -> "Kayıtlı yerlerde ara…"
                                    else -> "Filter saved places…"
                                },
                                color = SavedMuted,
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = SavedSky, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { filterQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = null, tint = SavedMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SavedSky,
                            unfocusedBorderColor = SavedBorder,
                            focusedTextColor = SavedText,
                            unfocusedTextColor = SavedText,
                            cursorColor = SavedSky,
                            focusedContainerColor = SavedCard,
                            unfocusedContainerColor = SavedCard
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (filteredPlaces.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BookmarkBorder,
                                contentDescription = null,
                                tint = SavedMuted,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = when (activeLang) {
                                    "ar" -> if (savedPlaces.isEmpty()) "لا توجد أماكن محفوظة بعد" else "لا توجد نتائج مطابقة"
                                    "de" -> if (savedPlaces.isEmpty()) "Noch keine gespeicherten Orte" else "Keine passenden Orte"
                                    "tr" -> if (savedPlaces.isEmpty()) "Henüz kayıtlı yer yok" else "Eşleşen yer yok"
                                    else -> if (savedPlaces.isEmpty()) "No saved places yet" else "No matching places"
                                },
                                color = SavedText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "احفظ أي موقع أو نتيجة بحث بالاسم والرمز الذي تريده."
                                    "de" -> "Speichern Sie beliebige Orte mit eigenem Namen und Symbol."
                                    "tr" -> "Herhangi bir konumu kendi adınız ve simgenizle kaydedin."
                                    else -> "Save any location or search result with your own name and icon."
                                },
                                color = SavedMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            filteredPlaces,
                            key = { idx, it -> "$idx|${it.name.orEmpty()}|${it.category.orEmpty()}|${it.latitude}|${it.longitude}" }
                        ) { _, fp ->
                            val distText = achourFormatDistance(
                                MapUtils.getDistance(refCenter.latitude, refCenter.longitude, fp.latitude, fp.longitude)
                            )
                            Surface(
                                color = SavedCard,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, SavedBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showPlaceOnMap(fp) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .background(Color(0xFF0C356A), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = achourIconForOsmAndName(fp.iconName),
                                                contentDescription = null,
                                                tint = SavedSky,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fp.name,
                                                color = SavedText,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val subtitle = listOfNotNull(
                                                fp.address?.takeIf { it.isNotBlank() },
                                                fp.category?.takeIf { it.isNotBlank() },
                                                distText.takeIf { it.isNotBlank() }
                                            ).joinToString(" · ").ifBlank {
                                                String.format(Locale.US, "%.4f, %.4f", fp.latitude, fp.longitude)
                                            }
                                            Text(
                                                text = subtitle,
                                                color = SavedMuted,
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = { navigateToPlace(fp) },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = SavedBlue),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = when (activeLang) {
                                                    "ar" -> "ملاحة"
                                                    "de" -> "Starten"
                                                    "tr" -> "Başlat"
                                                    else -> "Navigate"
                                                },
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { showPlaceOnMap(fp) },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, SavedBorder),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Default.Map, contentDescription = null, tint = SavedGreen, modifier = Modifier.size(15.dp))
                                        }
                                        OutlinedButton(
                                            onClick = { editingPoint = fp },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, SavedBorder),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, tint = SavedSky, modifier = Modifier.size(15.dp))
                                        }
                                        OutlinedButton(
                                            onClick = { deletingPoint = fp },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, Color(0xFF7F1D1D)),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = null, tint = SavedRed, modifier = Modifier.size(15.dp))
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

    if (creatingAtMapCenter) {
        val center = mapActivity.mapView.currentRotatedTileBox.centerLatLon
        val defaultAddr = String.format(Locale.US, "%.5f, %.5f", center.latitude, center.longitude)
        AchourPlaceEditorDialog(
            activeLang = activeLang,
            isEditing = false,
            initialName = "",
            initialAddress = defaultAddr,
            initialCategory = "",
            initialIconName = "special_star",
            latitude = center.latitude,
            longitude = center.longitude,
            onDismiss = { creatingAtMapCenter = false },
            onSave = { name, address, category, iconName ->
                val fp = FavouritePoint(center.latitude, center.longitude, name, category)
                fp.address = address
                fp.setIconIdFromName(iconName)
                app.favoritesHelper.addFavourite(fp)
                app.favoritesHelper.saveCurrentPointsIntoFile(true)
                savedVersion += 1
                creatingAtMapCenter = false
            }
        )
    }

    editingPoint?.let { fp ->
        AchourPlaceEditorDialog(
            activeLang = activeLang,
            isEditing = true,
            initialName = fp.name.orEmpty(),
            initialAddress = fp.address.orEmpty(),
            initialCategory = fp.category.orEmpty(),
            initialIconName = fp.iconName.orEmpty(),
            latitude = fp.latitude,
            longitude = fp.longitude,
            onDismiss = { editingPoint = null },
            onSave = { name, address, category, iconName ->
                fp.setIconIdFromName(iconName)
                app.favoritesHelper.editFavouriteName(fp, name, category, fp.description.orEmpty(), address)
                app.favoritesHelper.saveCurrentPointsIntoFile(true)
                savedVersion += 1
                editingPoint = null
            }
        )
    }

    deletingPoint?.let { fp ->
        AlertDialog(
            onDismissRequest = { deletingPoint = null },
            containerColor = SavedSurface,
            titleContentColor = SavedText,
            textContentColor = SavedMuted,
            title = {
                Text(
                    when (activeLang) {
                        "ar" -> "حذف المكان المحفوظ؟"
                        "de" -> "Gespeicherten Ort löschen?"
                        "tr" -> "Kayıtlı yer silinsin mi?"
                        else -> "Delete saved place?"
                    }
                )
            },
            text = { Text(fp.name) },
            confirmButton = {
                Button(
                    onClick = {
                        app.favoritesHelper.deleteFavourite(fp, true)
                        savedVersion += 1
                        deletingPoint = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SavedRed)
                ) {
                    Text(
                        when (activeLang) {
                            "ar" -> "حذف"
                            "de" -> "Löschen"
                            "tr" -> "Sil"
                            else -> "Delete"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPoint = null }) {
                    Text(
                        when (activeLang) {
                            "ar" -> "إلغاء"
                            "de" -> "Abbrechen"
                            "tr" -> "İptal"
                            else -> "Cancel"
                        },
                        color = SavedSky
                    )
                }
            }
        )
    }
}

/**
 * Reusable local place save/edit dialog (used by both AchourSearchSheet and AchourSavedPlacesSheet).
 * Does NOT impose fixed names such as "Home" or "Work" — user enters any custom name freely.
 */
@Composable
fun AchourPlaceEditorDialog(
    activeLang: String,
    isEditing: Boolean,
    initialName: String,
    initialAddress: String,
    initialCategory: String,
    initialIconName: String,
    latitude: Double,
    longitude: Double,
    onDismiss: () -> Unit,
    onSave: (name: String, address: String, category: String, iconName: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var address by remember { mutableStateOf(initialAddress) }
    var category by remember { mutableStateOf(initialCategory) }
    var selectedIcon by remember { mutableStateOf(initialIconName.ifBlank { "special_star" }) }
    var showNameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SavedSurface,
        titleContentColor = SavedText,
        title = {
            Text(
                text = when (activeLang) {
                    "ar" -> if (isEditing) "تعديل المكان" else "حفظ المكان"
                    "de" -> if (isEditing) "Ort bearbeiten" else "Ort speichern"
                    "tr" -> if (isEditing) "Yeri düzenle" else "Yeri kaydet"
                    else -> if (isEditing) "Edit Place" else "Save Place"
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (showNameError && it.isNotBlank()) showNameError = false
                    },
                    singleLine = true,
                    isError = showNameError,
                    label = {
                        Text(
                            when (activeLang) {
                                "ar" -> "اسم المكان (حر)"
                                "de" -> "Ortsname (frei wählbar)"
                                "tr" -> "Yer adı (özelleştirilebilir)"
                                else -> "Custom name"
                            }
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SavedSky,
                        unfocusedBorderColor = SavedBorder,
                        focusedTextColor = SavedText,
                        unfocusedTextColor = SavedText,
                        focusedLabelColor = SavedSky,
                        unfocusedLabelColor = SavedMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    maxLines = 2,
                    label = {
                        Text(
                            when (activeLang) {
                                "ar" -> "العنوان أو الوصف"
                                "de" -> "Adresse"
                                "tr" -> "Adres"
                                else -> "Address"
                            }
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SavedSky,
                        unfocusedBorderColor = SavedBorder,
                        focusedTextColor = SavedText,
                        unfocusedTextColor = SavedText,
                        focusedLabelColor = SavedSky,
                        unfocusedLabelColor = SavedMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    singleLine = true,
                    label = {
                        Text(
                            when (activeLang) {
                                "ar" -> "مجموعة (اختياري)"
                                "de" -> "Gruppe (optional)"
                                "tr" -> "Grup (isteğe bağlı)"
                                else -> "Group (optional)"
                            }
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SavedSky,
                        unfocusedBorderColor = SavedBorder,
                        focusedTextColor = SavedText,
                        unfocusedTextColor = SavedText,
                        focusedLabelColor = SavedSky,
                        unfocusedLabelColor = SavedMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = when (activeLang) {
                        "ar" -> "اختر رمزاً"
                        "de" -> "Symbol wählen"
                        "tr" -> "Simge seç"
                        else -> "Choose icon"
                    },
                    color = SavedMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ACHOUR_PLACE_ICONS, key = { it.osmandIconName }) { opt ->
                        val active = selectedIcon == opt.osmandIconName
                        Surface(
                            onClick = { selectedIcon = opt.osmandIconName },
                            color = if (active) SavedBlue else SavedCard,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, if (active) SavedSky else SavedBorder),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = opt.vector,
                                    contentDescription = when (activeLang) {
                                        "ar" -> opt.labelAr
                                        "de" -> opt.labelDe
                                        "tr" -> opt.labelTr
                                        else -> opt.labelEn
                                    },
                                    tint = if (active) Color.White else SavedSky,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = String.format(Locale.US, "%.5f, %.5f", latitude, longitude),
                    color = SavedMuted,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        showNameError = true
                        return@Button
                    }
                    onSave(trimmed, address.trim(), category.trim(), selectedIcon)
                },
                colors = ButtonDefaults.buttonColors(containerColor = SavedBlue)
            ) {
                Text(
                    when (activeLang) {
                        "ar" -> "حفظ"
                        "de" -> "Speichern"
                        "tr" -> "Kaydet"
                        else -> "Save"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    when (activeLang) {
                        "ar" -> "إلغاء"
                        "de" -> "Abbrechen"
                        "tr" -> "İptal"
                        else -> "Cancel"
                    },
                    color = SavedSky
                )
            }
        }
    )
}
