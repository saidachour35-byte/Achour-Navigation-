package com.achour.navigation.ui

import android.content.Intent
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.appcompat.app.AppCompatActivity
import com.achour.navigation.AchourSatelliteManager
import com.achour.navigation.AchourSatelliteSource
import com.achour.navigation.AchourVoiceHelper
import com.achour.navigation.engine.AchourMapEngine
import com.achour.navigation.voice.AchourVoiceCommandController
import net.osmand.plus.OsmandApplication
import net.osmand.plus.R

private val AchourDeepNavy = Color(0xEE061B44)
private val AchourSurface = Color(0xF00B1220)
private val AchourCard = Color(0xFF132038)
private val AchourBorder = Color(0xFF1E3A5F)
private val AchourBlue = Color(0xFF0B4DA2)
private val AchourSky = Color(0xFF38BDF8)
private val AchourGreen = Color(0xFF34D399)
private val AchourText = Color(0xFFF8FAFC)
private val AchourMuted = Color(0xFF94A3B8)

/**
 * Unified native Jetpack Compose main interface owned by AchourMainActivity over the internal
 * map rendering engine. Provides Achour Navigation branding (no account or login system),
 * responsive phone + landscape car head unit sizing, RTL support, and integrated search, voice,
 * layers, compass, GPS recenter, saved places, offline maps, and settings.
 */
@Composable
fun AchourMapHudOverlay(
    activity: AppCompatActivity,
    mapEngine: AchourMapEngine,
    voiceController: AchourVoiceCommandController,
    refreshTick: Int
) {
    val app = mapEngine.app
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540

    var satMode by remember(refreshTick) { mutableStateOf(AchourSatelliteManager.getMode(app)) }
    val selectedSatSourceId by remember(refreshTick) {
        mutableStateOf(AchourSatelliteManager.getSelectedSourceId(app))
    }
    var showLayersMenu by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showSavedPlacesSheet by remember { mutableStateOf(false) }
    val uiColors = AchourPreferences.resolveColors(app, isSystemInDarkTheme())
    val uiScale = remember(refreshTick) { AchourPreferences.getUiTextScale(app) }
    var isRoutingActive by remember {
        mutableStateOf(app.routingHelper.isRoutePlanningMode || app.routingHelper.isFollowingMode)
    }
    var routeTriggerTick by remember { mutableIntStateOf(0) }
    var isMapLinkedToGps by remember(refreshTick) {
        mutableStateOf(mapEngine.isMapLinkedToLocation())
    }

    val activeLang = remember(refreshTick) {
        val pref: String? = app.settings.PREFERRED_LOCALE.get()
        AchourVoiceHelper.normalizeLang(if (pref.isNullOrBlank()) "de" else pref)
    }
    val layoutDir = if (activeLang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr

    fun closePopups() {
        showLayersMenu = false
        showSearchSheet = false
        showSavedPlacesSheet = false
    }

    fun openQuickSearch() {
        closePopups()
        showSearchSheet = true
    }

    LaunchedEffect(voiceController) {
        voiceController.setReturnToSearchCallback {
            closePopups()
            showSearchSheet = true
        }
    }

    fun openSavedPlaces() {
        closePopups()
        showSavedPlacesSheet = true
    }

    fun openOfflineMaps() {
        closePopups()
        activity.startActivity(Intent(activity, AchourOfflineMapsActivity::class.java))
    }

    fun openMapAppearanceSettings() {
        closePopups()
        val intent = Intent(activity, AchourSettingsActivity::class.java).apply {
            putExtra(AchourSettingsActivity.EXTRA_INITIAL_SECTION, AchourSettingsSection.MAP_APPEARANCE.name)
        }
        activity.startActivity(intent)
    }

    fun openAchourSettings() {
        closePopups()
        activity.startActivity(Intent(activity, AchourSettingsActivity::class.java))
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            // Optional dim backdrop only when layers popup is open
            if (showLayersMenu) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x66000000))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { closePopups() }
                )
            }

            // 1. TOP BAR: Static Achour logo badge + Search pill + Mic + independent Settings button
            // Hidden during route planning / active driving so the map and turn banner stay uncluttered
            if (!isRoutingActive) Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isLandscapeCompact) 14.dp else 12.dp,
                        vertical = if (isLandscapeCompact) 6.dp else 8.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Static Achour Navigation brand emblem (identity only — NOT an account button)
                Surface(
                    color = AchourDeepNavy,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AchourBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(if (isLandscapeCompact) 42.dp else 46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_achour_brand_logo),
                            contentDescription = "Achour Navigation",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                }

                // Search bar + integrated Voice Microphone button
                Surface(
                    color = uiColors.surface,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, uiColors.border),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(if (isLandscapeCompact) 42.dp else 48.dp)
                        .clickable { openQuickSearch() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = uiColors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = when (activeLang) {
                                "ar" -> "ابحث عن مكان أو عنوان…"
                                "de" -> "In Achour suchen…"
                                "tr" -> "Achour'da ara…"
                                else -> "Search here…"
                            },
                            color = uiColors.muted,
                            fontSize = ((if (isLandscapeCompact) 13f else 14f) * uiScale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                closePopups()
                                voiceController.openAndListen()
                            },
                            modifier = Modifier
                                .size(if (isLandscapeCompact) 32.dp else 36.dp)
                                .background(
                                    color = if (voiceController.isActivelyListening) {
                                        Color(0xFFDC2626)
                                    } else {
                                        uiColors.primary
                                    },
                                    shape = CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = when (activeLang) {
                                    "ar" -> "بحث صوتي"
                                    "de" -> "Sprachsuche"
                                    "tr" -> "Sesli arama"
                                    else -> "Voice search"
                                },
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Independent Settings button
                Surface(
                    color = uiColors.surface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, uiColors.border),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(if (isLandscapeCompact) 42.dp else 46.dp)
                ) {
                    IconButton(
                        onClick = { openAchourSettings() }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = when (activeLang) {
                                "ar" -> "الإعدادات"
                                "de" -> "Einstellungen"
                                "tr" -> "Ayarlar"
                                else -> "Settings"
                            },
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 2. FLOATING MAP CONTROLS: Layers, Compass, My Location
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        end = if (isLandscapeCompact) 14.dp else 12.dp,
                        top = if (isLandscapeCompact) 36.dp else 44.dp,
                        bottom = if (isLandscapeCompact) 48.dp else 64.dp
                    ),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(if (isLandscapeCompact) 8.dp else 10.dp)
            ) {
                FloatingMapButton(
                    icon = Icons.Default.Layers,
                    contentDescription = when (activeLang) {
                        "ar" -> "الطبقات"
                        "de" -> "Ebenen"
                        "tr" -> "Katmanlar"
                        else -> "Layers"
                    },
                    tint = if (satMode == AchourSatelliteManager.MODE_STANDARD && !showLayersMenu) {
                        AchourText
                    } else {
                        AchourSky
                    },
                    containerColor = if (showLayersMenu) AchourBlue else AchourSurface,
                    sizeDp = if (isLandscapeCompact) 42 else 46,
                    onClick = {
                        showLayersMenu = !showLayersMenu
                    }
                )

                FloatingMapButton(
                    icon = Icons.Default.Explore,
                    contentDescription = when (activeLang) {
                        "ar" -> "البوصلة"
                        "de" -> "Kompass"
                        "tr" -> "Pusula"
                        else -> "Compass"
                    },
                    tint = AchourText,
                    containerColor = AchourSurface,
                    sizeDp = if (isLandscapeCompact) 42 else 46,
                    onClick = {
                        closePopups()
                        mapEngine.cycleCompassMode()
                    }
                )

                FloatingMapButton(
                    icon = Icons.Default.MyLocation,
                    contentDescription = when (activeLang) {
                        "ar" -> "موقعي الحالي"
                        "de" -> "Mein Standort"
                        "tr" -> "Konumum"
                        else -> "My location"
                    },
                    tint = if (isMapLinkedToGps) AchourSky else AchourText,
                    containerColor = if (isMapLinkedToGps) Color(0xFF0C356A) else AchourSurface,
                    sizeDp = if (isLandscapeCompact) 42 else 46,
                    onClick = {
                        closePopups()
                        mapEngine.recenterToLocation()
                        isMapLinkedToGps = true
                    }
                )
            }

            // Floating Layers Quick Menu
            if (showLayersMenu) {
                Surface(
                    color = AchourSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, AchourBorder),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = if (isLandscapeCompact) 64.dp else 66.dp)
                        .width(240.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "طبقات الخريطة"
                                    "de" -> "Kartenebenen"
                                    "tr" -> "Harita Katmanları"
                                    else -> "Map Layers"
                                },
                                color = AchourText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { showLayersMenu = false },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = AchourMuted, modifier = Modifier.size(16.dp))
                            }
                        }

                        val satSrc = AchourSatelliteSource.byId(selectedSatSourceId)
                        val hasOffline = AchourSatelliteManager.hasOfflineTiles(app, satSrc)

                        LayerOptionRow(
                            label = when (activeLang) {
                                "ar" -> "خريطة قياسية"
                                "de" -> "Standard-Karte"
                                "tr" -> "Standart Harita"
                                else -> "Standard Map"
                            },
                            active = satMode == AchourSatelliteManager.MODE_STANDARD,
                            enabled = true,
                            onClick = {
                                if (AchourSatelliteManager.applyMode(app, AchourSatelliteManager.MODE_STANDARD, selectedSatSourceId)) {
                                    satMode = AchourSatelliteManager.MODE_STANDARD
                                }
                                showLayersMenu = false
                            }
                        )

                        LayerOptionRow(
                            label = when (activeLang) {
                                "ar" -> "قمر صناعي مباشر"
                                "de" -> "Satellit Online"
                                "tr" -> "Çevrimiçi Uydu"
                                else -> "Satellite Online"
                            },
                            active = satMode == AchourSatelliteManager.MODE_SATELLITE_ONLINE,
                            enabled = true,
                            onClick = {
                                if (AchourSatelliteManager.applyMode(app, AchourSatelliteManager.MODE_SATELLITE_ONLINE, selectedSatSourceId)) {
                                    satMode = AchourSatelliteManager.MODE_SATELLITE_ONLINE
                                }
                                showLayersMenu = false
                            }
                        )

                        LayerOptionRow(
                            label = when (activeLang) {
                                "ar" -> if (hasOffline) "قمر صناعي أوفلاين" else "أوفلاين (غير محمّل)"
                                "de" -> if (hasOffline) "Satellit Offline" else "Offline (nicht geladen)"
                                "tr" -> if (hasOffline) "Çevrimdışı Uydu" else "Çevrimdışı (yüklü değil)"
                                else -> if (hasOffline) "Satellite Offline" else "Offline (not cached)"
                            },
                            active = satMode == AchourSatelliteManager.MODE_SATELLITE_OFFLINE,
                            enabled = hasOffline,
                            onClick = {
                                val applied = AchourSatelliteManager.applyMode(
                                    app,
                                    AchourSatelliteManager.MODE_SATELLITE_OFFLINE,
                                    selectedSatSourceId
                                )
                                if (applied) {
                                    satMode = AchourSatelliteManager.MODE_SATELLITE_OFFLINE
                                    showLayersMenu = false
                                } else {
                                    Toast.makeText(
                                        activity,
                                        when (activeLang) {
                                            "ar" -> "نزّل حزمة الأقمار الصناعية أولاً للعمل دون إنترنت"
                                            "de" -> "Bitte zuerst Satellitenkacheln herunterladen"
                                            "tr" -> "Önce çevrimdışı uydu döşemelerini indirin"
                                            else -> "Download offline satellite tiles first"
                                        },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    showLayersMenu = false
                                    activity.startActivity(Intent(activity, AchourSatelliteManagerActivity::class.java))
                                }
                            }
                        )

                        HorizontalDivider(color = AchourBorder)

                        TextButton(
                            onClick = {
                                showLayersMenu = false
                                activity.startActivity(Intent(activity, AchourSatelliteManagerActivity::class.java))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = AchourSky, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "تنزيل وإدارة الأقمار الصناعية"
                                    "de" -> "Satelliten-Manager"
                                    "tr" -> "Uydu Yöneticisi"
                                    else -> "Satellite Manager"
                                },
                                color = AchourSky,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        TextButton(
                            onClick = { openMapAppearanceSettings() },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = AchourGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "إعدادات مظهر الخريطة"
                                    "de" -> "Kartendarstellung"
                                    "tr" -> "Harita Görünümü"
                                    else -> "Map Appearance"
                                },
                                color = AchourGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // 3. BOTTOM NAVIGATION BAR: 4 real sections (Map / Saved / Offline Maps / Settings)
            if (!isRoutingActive) Surface(
                color = uiColors.surface,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                border = BorderStroke(1.dp, uiColors.border),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(if (isLandscapeCompact) 50.dp else 62.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BottomTabItem(
                        icon = Icons.Default.Map,
                        label = when (activeLang) {
                            "ar" -> "الخريطة"
                            "de" -> "Karte"
                            "tr" -> "Harita"
                            else -> "Map"
                        },
                        selected = !showSavedPlacesSheet && !showSearchSheet,
                        compact = isLandscapeCompact,
                        modifier = Modifier.weight(1f),
                        onClick = { closePopups() }
                    )

                    BottomTabItem(
                        icon = Icons.Default.Bookmark,
                        label = when (activeLang) {
                            "ar" -> "المحفوظة"
                            "de" -> "Gespeichert"
                            "tr" -> "Kayıtlı"
                            else -> "Saved"
                        },
                        selected = showSavedPlacesSheet,
                        compact = isLandscapeCompact,
                        modifier = Modifier.weight(1f),
                        onClick = { openSavedPlaces() }
                    )

                    BottomTabItem(
                        icon = Icons.Default.CloudDownload,
                        label = when (activeLang) {
                            "ar" -> "أوفلاين"
                            "de" -> "Offline"
                            "tr" -> "Çevrimdışı"
                            else -> "Offline"
                        },
                        selected = false,
                        compact = isLandscapeCompact,
                        modifier = Modifier.weight(1f),
                        onClick = { openOfflineMaps() }
                    )

                    BottomTabItem(
                        icon = Icons.Default.Settings,
                        label = when (activeLang) {
                            "ar" -> "الإعدادات"
                            "de" -> "Einstell."
                            "tr" -> "Ayarlar"
                            else -> "Settings"
                        },
                        selected = false,
                        compact = isLandscapeCompact,
                        modifier = Modifier.weight(1f),
                        onClick = { openAchourSettings() }
                    )
                }
            }

            if (showSavedPlacesSheet) {
                AchourSavedPlacesSheet(
                    mapEngine = mapEngine,
                    app = app,
                    activeLang = activeLang,
                    refreshTick = refreshTick,
                    onRouteOpened = { routeTriggerTick += 1 },
                    onDismiss = { showSavedPlacesSheet = false }
                )
            }

            if (showSearchSheet) {
                AchourSearchSheet(
                    activity = activity,
                    mapEngine = mapEngine,
                    app = app,
                    activeLang = activeLang,
                    refreshTick = refreshTick,
                    onStartVoice = { voiceController.openAndListen() },
                    onRouteOpened = { routeTriggerTick += 1 },
                    onDismiss = { showSearchSheet = false }
                )
            }

            // Real OsmAnd r5.5 Route Planning & Turn-by-Turn Driving HUD
            AchourNavigationOverlay(
                activity = activity,
                mapEngine = mapEngine,
                app = app,
                activeLang = activeLang,
                refreshTick = refreshTick,
                routeTriggerTick = routeTriggerTick,
                onStateChanged = { active -> isRoutingActive = active },
                modifier = Modifier.fillMaxSize()
            )

            // Inline voice command sheet rendered over AchourMainActivity without leaving the map
            AchourVoiceCommandOverlay(
                controller = voiceController,
                onOpenSearch = { openQuickSearch() },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun FloatingMapButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    containerColor: Color,
    sizeDp: Int,
    onClick: () -> Unit
) {
    Surface(
        color = containerColor,
        shape = CircleShape,
        border = BorderStroke(1.dp, AchourBorder),
        shadowElevation = 8.dp,
        modifier = Modifier.size(sizeDp.dp)
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun BottomTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val activeColor = if (selected) AchourSky else AchourMuted
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = activeColor,
            modifier = Modifier.size(if (compact) 19.dp else 22.dp)
        )
        Spacer(Modifier.height(if (compact) 1.dp else 2.dp))
        Text(
            text = label,
            color = activeColor,
            fontSize = if (compact) 10.sp else 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LayerOptionRow(
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (active) AchourBlue else if (enabled) AchourCard else Color(0xFF0F172A),
            contentColor = if (enabled) Color.White else Color(0xFF64748B)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (active) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
            }
        }
    }
}
