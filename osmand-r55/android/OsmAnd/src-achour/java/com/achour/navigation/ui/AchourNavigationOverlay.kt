package com.achour.navigation.ui

import android.content.Intent
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.appcompat.app.AppCompatActivity
import com.achour.navigation.AchourVoiceHelper
import com.achour.navigation.engine.AchourMapEngine
import kotlinx.coroutines.delay
import net.osmand.data.ValueHolder
import net.osmand.plus.OsmandApplication
import net.osmand.plus.routing.IRouteInformationListener
import net.osmand.plus.routing.NextDirectionInfo
import net.osmand.plus.settings.backend.ApplicationMode
import net.osmand.router.TurnType
import net.osmand.shared.settings.enums.SpeedConstants
import kotlin.math.roundToInt

private val NavSurface = Color(0xF508142B)
private val NavCard = Color(0xFF102242)
private val NavBorder = Color(0xFF1E3A5F)
private val NavBlue = Color(0xFF0B4DA2)
private val NavSky = Color(0xFF38BDF8)
private val NavGreen = Color(0xFF059669)
private val NavGreenLight = Color(0xFF34D399)
private val NavAmber = Color(0xFFFBBF24)
private val NavRed = Color(0xFFDC2626)
private val NavText = Color(0xFFF8FAFC)
private val NavMuted = Color(0xFF94A3B8)

private data class NavSnapshot(
    val isFollowing: Boolean = false,
    val isPlanning: Boolean = false,
    val isCalculating: Boolean = false,
    val isCalculated: Boolean = false,
    val wholeDistanceMeters: Int = 0,
    val leftDistanceMeters: Int = 0,
    val totalTimeSec: Int = 0,
    val leftTimeSec: Int = 0,
    val nextTurnDistMeters: Int = 0,
    val nextTurnType: TurnType? = null,
    val nextInstruction: String = "",
    val currentStreet: String = "",
    val destinationName: String = "",
    val routeError: String = "",
    val hasGps: Boolean = false,
    val hasLocalMaps: Boolean = false,
    val activeMode: ApplicationMode = ApplicationMode.CAR,
    val currentSpeedDisplay: Int? = null,
    val speedLimitDisplay: Int? = null,
    val speedUnitLabel: String = "km/h"
)

private fun readNavSnapshot(app: OsmandApplication, activeLang: String): NavSnapshot {
    val rh = app.routingHelper
    val route = rh.route
    val isFollowing = rh.isFollowingMode
    val isPlanning = rh.isRoutePlanningMode
    val isCalc = rh.isRouteBeingCalculated
    val isReady = rh.isRouteCalculated && !route.isEmpty

    val nextInfo = NextDirectionInfo()
    val turnDir = if (isFollowing && isReady) {
        runCatching { rh.getNextRouteDirectionInfo(nextInfo, false) }.getOrNull()
    } else null

    val currentStreetObj = if (isFollowing && isReady) {
        runCatching { rh.getCurrentName(nextInfo, false) }.getOrNull()
    } else null

    val fallbackStreet = if (isFollowing && isReady) {
        runCatching { rh.currentSegmentResult?.getObject()?.getName(activeLang, false) }.getOrNull().orEmpty()
    } else ""

    val nextTurnStreet = turnDir?.directionInfo?.let { info ->
        listOfNotNull(
            info.streetName?.takeIf { it.isNotBlank() },
            info.ref?.takeIf { it.isNotBlank() },
            info.destinationName?.takeIf { it.isNotBlank() }
        ).distinct().joinToString(" · ").ifBlank {
            runCatching { info.getDescriptionRoute(app) }.getOrNull().orEmpty()
        }
    }.orEmpty()

    val destName = runCatching {
        app.targetPointsHelper.pointToNavigate?.getOnlyName()?.takeIf { it.isNotBlank() }
            ?: app.targetPointsHelper.pointToNavigate?.getPointDescription(app)?.name
    }.getOrNull().orEmpty()

    val routeError = runCatching {
        rh.lastRouteCalcErrorShort?.takeIf { it.isNotBlank() }
            ?: rh.lastRouteCalcError?.takeIf { it.isNotBlank() }
            ?: ""
    }.getOrDefault("")

    val speedUnit = app.settings.SPEED_SYSTEM.get() ?: SpeedConstants.KILOMETERS_PER_HOUR
    val (speedFactor, speedLabel) = when (speedUnit) {
        SpeedConstants.MILES_PER_HOUR -> 2.23694f to "mph"
        SpeedConstants.METERS_PER_SECOND -> 1.0f to "m/s"
        SpeedConstants.NAUTICALMILES_PER_HOUR -> 1.94384f to "kn"
        else -> 3.6f to "km/h"
    }
    val loc = app.locationProvider.lastKnownLocation
    val currentSpeed = if (loc != null) {
        if (loc.hasSpeed() && loc.speed >= 0f) (loc.speed * speedFactor).roundToInt() else 0
    } else null
    val rawMaxSpeed = if (isFollowing && isReady) {
        runCatching {
            val seg = rh.currentSegmentResult
            if (seg != null && seg.getObject() != null) {
                seg.getObject().getMaximumSpeed(seg.isForwardDirection)
            } else 0f
        }.getOrDefault(0f)
    } else 0f
    // OsmAnd stores maxSpeed in m/s; filter out NONE_MAX_SPEED (very large sentinel) and zero
    val speedLimit = if (rawMaxSpeed in 1f..90f) (rawMaxSpeed * speedFactor).roundToInt() else null

    return NavSnapshot(
        isFollowing = isFollowing,
        isPlanning = isPlanning,
        isCalculating = isCalc,
        isCalculated = isReady,
        wholeDistanceMeters = if (isReady) route.wholeDistance else 0,
        leftDistanceMeters = if (isReady) rh.leftDistance else 0,
        totalTimeSec = if (isReady) route.routingTime.toInt() else 0,
        leftTimeSec = if (isReady) rh.leftTime else 0,
        nextTurnDistMeters = turnDir?.distanceTo ?: 0,
        nextTurnType = turnDir?.directionInfo?.turnType,
        nextInstruction = nextTurnStreet,
        currentStreet = currentStreetObj?.text?.takeIf { it.isNotBlank() } ?: fallbackStreet,
        destinationName = destName,
        routeError = routeError,
        hasGps = loc != null,
        hasLocalMaps = runCatching { app.resourceManager.isAnyMapInstalled }.getOrDefault(false),
        activeMode = app.settings.applicationMode ?: ApplicationMode.CAR,
        currentSpeedDisplay = currentSpeed,
        speedLimitDisplay = speedLimit,
        speedUnitLabel = speedLabel
    )
}

/**
 * Achour Navigation Route Planning & Active Driving HUD rendered inside AchourMainActivity
 * using [AchourMapEngine] over OsmAnd r5.5's real route line, GPS tracking, turn-by-turn engine,
 * and Phase 4 voice settings WITHOUT modifying Phase 3 or Phase 4 code.
 */
@Composable
fun AchourNavigationOverlay(
    activity: AppCompatActivity,
    mapEngine: AchourMapEngine,
    app: OsmandApplication,
    activeLang: String,
    refreshTick: Int,
    routeTriggerTick: Int,
    onStateChanged: (isPlanningOrFollowing: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val prefsVersion = AchourPreferences.getVersion(app)
    val showSpeedo = remember(refreshTick, prefsVersion) { AchourPreferences.isShowSpeedometer(app) }
    val showSpeedLimit = remember(refreshTick, prefsVersion) { AchourPreferences.isShowSpeedLimit(app) }
    val showStreet = remember(refreshTick, prefsVersion) { AchourPreferences.isShowCurrentStreet(app) }
    val showEtaBar = remember(refreshTick, prefsVersion) { AchourPreferences.isShowEtaBar(app) }
    val uiColors = AchourPreferences.resolveColors(app, isSystemInDarkTheme())
    val uiScale = remember(refreshTick, prefsVersion) { AchourPreferences.getUiTextScale(app) }

    var routeEventTick by remember { mutableIntStateOf(0) }
    var previousRouteMetrics by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var currentRouteMetrics by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var optionsExpanded by remember { mutableStateOf(false) }
    var showStopConfirm by remember { mutableStateOf(false) }
    var isVoiceMuted by remember(refreshTick) { mutableStateOf(AchourVoiceHelper.isGuidanceMuted(app)) }
    var voiceVolume by remember(refreshTick) { mutableFloatStateOf(AchourVoiceHelper.getGuidanceVolume(app)) }
    var showVolumeSlider by remember { mutableStateOf(false) }

    // Listen to real OsmAnd route lifecycle callbacks (zero heavy idle polling)
    DisposableEffect(app) {
        val listener = object : IRouteInformationListener {
            override fun newRouteIsCalculated(newRoute: Boolean, showToast: ValueHolder<Boolean>?) {
                mainHandler.post {
                    val route = app.routingHelper.route
                    if (!route.isEmpty) {
                        val metrics = route.wholeDistance to route.routingTime.toInt()
                        if (currentRouteMetrics != null && currentRouteMetrics != metrics) {
                            previousRouteMetrics = currentRouteMetrics
                        }
                        currentRouteMetrics = metrics
                    }
                    routeEventTick += 1
                }
            }

            override fun routeWasCancelled() {
                mainHandler.post {
                    previousRouteMetrics = null
                    currentRouteMetrics = null
                    optionsExpanded = false
                    showStopConfirm = false
                    routeEventTick += 1
                }
            }

            override fun routeWasFinished() {
                mainHandler.post {
                    previousRouteMetrics = null
                    currentRouteMetrics = null
                    optionsExpanded = false
                    showStopConfirm = false
                    routeEventTick += 1
                }
            }
        }
        app.routingHelper.addListener(listener)
        onDispose {
            app.routingHelper.removeListener(listener)
        }
    }

    var snap by remember { mutableStateOf(readNavSnapshot(app, activeLang)) }

    // Reset comparison baseline when a brand-new destination preview is requested
    LaunchedEffect(routeTriggerTick) {
        if (routeTriggerTick > 0) {
            previousRouteMetrics = null
            currentRouteMetrics = null
        }
    }

    // Refresh immediately on route events, manual preview trigger, or resume tick
    LaunchedEffect(routeEventTick, routeTriggerTick, refreshTick, activeLang) {
        snap = readNavSnapshot(app, activeLang)
        onStateChanged(snap.isPlanning || snap.isFollowing)
    }

    // Lightweight 1-second tick ONLY while actively navigating or calculating
    LaunchedEffect(snap.isFollowing, snap.isCalculating) {
        while (snap.isFollowing || snap.isCalculating) {
            delay(1000L)
            snap = readNavSnapshot(app, activeLang)
            onStateChanged(snap.isPlanning || snap.isFollowing)
        }
    }

    if (!snap.isPlanning && !snap.isFollowing) return

    Box(modifier = modifier.fillMaxSize()) {
        if (snap.isFollowing) {
            // ================= ACTIVE DRIVING NAVIGATION HUD =================
            // Top Maneuver Banner (high-contrast, clear turn instruction)
            Surface(
                color = NavSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, NavBorder),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        horizontal = if (isLandscapeCompact) 14.dp else 10.dp,
                        vertical = if (isLandscapeCompact) 6.dp else 8.dp
                    )
                    .widthIn(max = if (isLandscapeCompact) 560.dp else 520.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = 14.dp,
                        vertical = if (isLandscapeCompact) 9.dp else 12.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Turn Icon Box (with roundabout exit number if applicable)
                    Box(
                        modifier = Modifier
                            .size(if (isLandscapeCompact) 48.dp else 54.dp)
                            .background(NavGreen, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val exitOut = snap.nextTurnType?.exitOut ?: 0
                        if (snap.nextTurnType?.isRoundAbout == true && exitOut > 0) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = turnIconForType(snap.nextTurnType),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "$exitOut",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Icon(
                                imageVector = turnIconForType(snap.nextTurnType),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (snap.nextTurnDistMeters > 0) {
                                achourFormatDistance(snap.nextTurnDistMeters.toDouble())
                            } else if (snap.isCalculating) {
                                when (activeLang) {
                                    "ar" -> "جارٍ إعادة الحساب…"
                                    "de" -> "Neuberechnung…"
                                    "tr" -> "Yeniden hesaplanıyor…"
                                    else -> "Recalculating…"
                                }
                            } else {
                                achourFormatDistance(snap.leftDistanceMeters.toDouble())
                            },
                            color = Color.White,
                            fontSize = if (isLandscapeCompact) 21.sp else 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        if (snap.nextInstruction.isNotBlank()) {
                            Text(
                                text = snap.nextInstruction,
                                color = NavSky,
                                fontSize = if (isLandscapeCompact) 13.sp else 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (showStreet && snap.currentStreet.isNotBlank()) {
                            Text(
                                text = snap.currentStreet,
                                color = uiColors.muted,
                                fontSize = (11.5f * uiScale).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Real current GPS speed & road speed limit badges (only when real data exists)
                    val curSpeed = snap.currentSpeedDisplay
                    val limitSpeed = snap.speedLimitDisplay
                    if ((showSpeedo && curSpeed != null) || (showSpeedLimit && limitSpeed != null)) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (showSpeedLimit && limitSpeed != null) {
                                Surface(
                                    color = Color.White,
                                    shape = CircleShape,
                                    border = BorderStroke(3.dp, Color(0xFFDC2626)),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "$limitSpeed",
                                            color = Color(0xFF0F172A),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                            if (showSpeedo && curSpeed != null) {
                                val overLimit = limitSpeed != null && curSpeed > limitSpeed
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$curSpeed",
                                        color = if (overLimit) Color(0xFFF87171) else uiColors.text,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = snap.speedUnitLabel,
                                        color = uiColors.muted,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Compact Navigation Metrics & Stop Control (respects showEtaBar toggle)
            if (showEtaBar) Surface(
                color = uiColors.surface,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                border = BorderStroke(1.dp, uiColors.border),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (showVolumeSlider) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isVoiceMuted || voiceVolume <= 0.01f) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = null,
                                tint = uiColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "صوت الإرشاد"
                                    "de" -> "Ansage"
                                    "tr" -> "Ses"
                                    else -> "Voice"
                                },
                                color = uiColors.text,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Slider(
                                value = if (isVoiceMuted) 0f else voiceVolume,
                                onValueChange = { v ->
                                    voiceVolume = v
                                    AchourVoiceHelper.saveGuidanceVolume(app, v)
                                    val shouldMute = v <= 0.01f
                                    if (isVoiceMuted != shouldMute) {
                                        isVoiceMuted = shouldMute
                                        AchourVoiceHelper.setGuidanceMuted(app, shouldMute)
                                    }
                                },
                                valueRange = 0f..1f,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${((if (isVoiceMuted) 0f else voiceVolume) * 100).roundToInt()}%",
                                color = uiColors.accent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = 14.dp,
                                vertical = if (isLandscapeCompact) 8.dp else 11.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // ETA
                        MetricBlock(
                            value = AchourRoutePlanner.formatEta(snap.leftTimeSec),
                            label = when (activeLang) {
                                "ar" -> "الوصول"
                                "de" -> "Ankunft"
                                "tr" -> "Varış"
                                else -> "ETA"
                            },
                            valueColor = NavGreenLight,
                            modifier = Modifier.weight(1f)
                        )
                        // Remaining Duration
                        MetricBlock(
                            value = AchourRoutePlanner.formatDuration(snap.leftTimeSec, activeLang),
                            label = when (activeLang) {
                                "ar" -> "المتبقي"
                                "de" -> "Dauer"
                                "tr" -> "Süre"
                                else -> "Time"
                            },
                            valueColor = uiColors.text,
                            modifier = Modifier.weight(1f)
                        )
                        // Remaining Distance
                        MetricBlock(
                            value = achourFormatDistance(snap.leftDistanceMeters.toDouble()).ifBlank { "--" },
                            label = when (activeLang) {
                                "ar" -> "المسافة"
                                "de" -> "Distanz"
                                "tr" -> "Mesafe"
                                else -> "Dist"
                            },
                            valueColor = uiColors.accent,
                            modifier = Modifier.weight(1f)
                        )

                        // Independent Guidance Volume slider toggle
                        IconButton(
                            onClick = { showVolumeSlider = !showVolumeSlider },
                            modifier = Modifier
                                .size(if (isLandscapeCompact) 36.dp else 40.dp)
                                .background(if (showVolumeSlider) uiColors.primary else uiColors.card, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = if (showVolumeSlider) Color.White else uiColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Independent Guidance Mute / Unmute toggle
                        IconButton(
                            onClick = {
                                val nextMuted = !isVoiceMuted
                                isVoiceMuted = nextMuted
                                AchourVoiceHelper.setGuidanceMuted(app, nextMuted)
                                if (!nextMuted && voiceVolume <= 0.05f) {
                                    voiceVolume = 0.7f
                                    AchourVoiceHelper.saveGuidanceVolume(app, 0.7f)
                                }
                            },
                            modifier = Modifier
                                .size(if (isLandscapeCompact) 36.dp else 40.dp)
                                .background(if (isVoiceMuted) Color(0xFF7F1D1D) else uiColors.card, CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isVoiceMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = null,
                                tint = if (isVoiceMuted) Color(0xFFFCA5A5) else uiColors.accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        // Manual Recalculate button
                        IconButton(
                            onClick = {
                                mapEngine.recalculateRoute()
                                routeEventTick += 1
                            },
                            modifier = Modifier
                                .size(if (isLandscapeCompact) 36.dp else 40.dp)
                                .background(uiColors.card, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = uiColors.accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        // Stop Navigation button
                        Button(
                            onClick = { showStopConfirm = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NavRed),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "إيقاف"
                                    "de" -> "Stopp"
                                    "tr" -> "Durdur"
                                    else -> "Stop"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                // Minimal stop control even when ETA bar is hidden
                Button(
                    onClick = { showStopConfirm = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NavRed),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = when (activeLang) {
                            "ar" -> "إيقاف"
                            "de" -> "Stopp"
                            "tr" -> "Durdur"
                            else -> "Stop"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            // ================= ROUTE PLANNING & REVIEW SHEET =================
            val modes = remember { AchourRoutePlanner.supportedModes(app) }
            val avoidOptions = remember(snap.activeMode) {
                AchourRoutePlanner.supportedAvoidOptions(app, snap.activeMode)
            }
            val hasFastShort = remember(snap.activeMode) {
                AchourRoutePlanner.supportsFastestShortest(app, snap.activeMode)
            }
            var optionsVersion by remember { mutableIntStateOf(0) }

            Surface(
                color = NavSurface,
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                border = BorderStroke(1.dp, NavBorder),
                shadowElevation = 18.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = if (isLandscapeCompact) 660.dp else 560.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = 14.dp,
                        vertical = if (isLandscapeCompact) 10.dp else 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (isLandscapeCompact) 7.dp else 9.dp)
                ) {
                    // Origin -> Destination summary + close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "مراجعة المسار (GPS ← الوجهة)"
                                    "de" -> "Routenvorschau (GPS → Ziel)"
                                    "tr" -> "Rota Özeti (GPS → Hedef)"
                                    else -> "Route Preview (GPS → Destination)"
                                },
                                color = NavMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = snap.destinationName.ifBlank {
                                    when (activeLang) {
                                        "ar" -> "الوجهة المحددة"
                                        "de" -> "Gewähltes Ziel"
                                        "tr" -> "Seçilen hedef"
                                        else -> "Selected destination"
                                    }
                                },
                                color = NavText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                mapEngine.stopNavigation()
                                routeEventTick += 1
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = NavMuted)
                        }
                    }

                    // Navigation Mode Row (only real router-backed OsmAnd modes)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        modes.forEach { mode ->
                            val selected = snap.activeMode == mode
                            Surface(
                                onClick = {
                                    if (!selected) {
                                        AchourRoutePlanner.switchModeAndRecalculate(app, mode)
                                        optionsVersion += 1
                                        routeEventTick += 1
                                    }
                                },
                                color = if (selected) NavBlue else NavCard,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) NavSky else NavBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = modeIcon(mode),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = AchourRoutePlanner.modeLabel(mode, activeLang),
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    // Route metrics or real calculating/error state
                    if (snap.isCalculating) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = NavSky,
                            trackColor = NavCard
                        )
                        Text(
                            text = when (activeLang) {
                                "ar" -> "جارٍ حساب المسار الفعلي…"
                                "de" -> "Echte Route wird berechnet…"
                                "tr" -> "Gerçek rota hesaplanıyor…"
                                else -> "Calculating real route…"
                            },
                            color = NavSky,
                            fontSize = 12.sp
                        )
                    } else if (snap.isCalculated) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NavCard, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MetricBlock(
                                value = achourFormatDistance(snap.wholeDistanceMeters.toDouble()),
                                label = when (activeLang) {
                                    "ar" -> "المسافة"
                                    "de" -> "Distanz"
                                    "tr" -> "Mesafe"
                                    else -> "Distance"
                                },
                                valueColor = NavSky,
                                modifier = Modifier.weight(1f)
                            )
                            MetricBlock(
                                value = AchourRoutePlanner.formatDuration(snap.totalTimeSec, activeLang),
                                label = when (activeLang) {
                                    "ar" -> "المدة"
                                    "de" -> "Dauer"
                                    "tr" -> "Süre"
                                    else -> "Duration"
                                },
                                valueColor = NavText,
                                modifier = Modifier.weight(1f)
                            )
                            MetricBlock(
                                value = AchourRoutePlanner.formatEta(snap.totalTimeSec),
                                label = when (activeLang) {
                                    "ar" -> "الوصول"
                                    "de" -> "Ankunft"
                                    "tr" -> "Varış"
                                    else -> "ETA"
                                },
                                valueColor = NavGreenLight,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Real impact delta when avoid/fastest toggles recalculated the route
                        val prev = previousRouteMetrics
                        val curr = currentRouteMetrics
                        if (prev != null && curr != null) {
                            val delta = AchourRoutePlanner.formatRouteDelta(
                                curr.first - prev.first,
                                curr.second - prev.second,
                                activeLang
                            )
                            if (delta != null) {
                                Text(
                                    text = when (activeLang) {
                                        "ar" -> "التغيير بعد تعديل الخيارات: $delta"
                                        "de" -> "Änderung durch Optionen: $delta"
                                        "tr" -> "Seçenek etkisi: $delta"
                                        else -> "Impact of route options: $delta"
                                    },
                                    color = NavAmber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        // Honest missing data / error banner (never show fake route!)
                        Surface(
                            color = Color(0xFF2B1C10),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, NavAmber),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = NavAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = when {
                                        !snap.hasLocalMaps -> when (activeLang) {
                                            "ar" -> "لا توجد خرائط أوفلاين (.obf) مثبتة لحساب المسار دون إنترنت. نزّل خريطة المنطقة أولاً."
                                            "de" -> "Keine Offline-Karten (.obf) installiert. Bitte Region zuerst herunterladen."
                                            "tr" -> "Çevrimdışı harita (.obf) yüklü değil. Önce bölge haritasını indirin."
                                            else -> "No offline (.obf) maps installed for routing. Download the region map first."
                                        }
                                        !snap.hasGps -> when (activeLang) {
                                            "ar" -> "لم يتم تحديد موقع GPS الحالي بعد لحساب المسار."
                                            "de" -> "Noch kein GPS-Standort für die Routenberechnung verfügbar."
                                            "tr" -> "Rota hesabı için henüz GPS konumu alınamadı."
                                            else -> "Waiting for current GPS position to calculate the route."
                                        }
                                        snap.routeError.isNotBlank() -> snap.routeError
                                        else -> when (activeLang) {
                                            "ar" -> "تعذر حساب المسار بهذه الإعدادات. تأكد من توفر خرائط المنطقة."
                                            "de" -> "Route konnte nicht berechnet werden. Bitte Kartenabdeckung prüfen."
                                            "tr" -> "Bu ayarlarla rota hesaplanamadı. Harita verilerini kontrol edin."
                                            else -> "Could not calculate route. Check local map coverage."
                                        }
                                    },
                                    color = NavText,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!snap.hasLocalMaps) {
                                    TextButton(onClick = {
                                        val intent = Intent(activity, AchourOfflineMapsActivity::class.java)
                                        activity.startActivity(intent)
                                    }) {
                                        Text(
                                            when (activeLang) {
                                                "ar" -> "تنزيل"
                                                "de" -> "Laden"
                                                "tr" -> "İndir"
                                                else -> "Maps"
                                            },
                                            color = NavSky,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Expandable Real Route Options (Avoid / Fastest vs Shortest)
                    if (optionsExpanded && (hasFastShort || avoidOptions.isNotEmpty())) {
                        val dummyVersion = optionsVersion // Force recomposition on toggle
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (hasFastShort && dummyVersion >= 0) {
                                val fastest = AchourRoutePlanner.isFastestMode(app, snap.activeMode)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OptionChip(
                                        label = when (activeLang) {
                                            "ar" -> "الأسرع"
                                            "de" -> "Schnellste"
                                            "tr" -> "En hızlı"
                                            else -> "Fastest"
                                        },
                                        selected = fastest,
                                        onClick = {
                                            AchourRoutePlanner.setFastestMode(app, snap.activeMode, true)
                                            optionsVersion += 1
                                            routeEventTick += 1
                                        }
                                    )
                                    OptionChip(
                                        label = when (activeLang) {
                                            "ar" -> "الأقصر"
                                            "de" -> "Kürzeste"
                                            "tr" -> "En kısa"
                                            else -> "Shortest"
                                        },
                                        selected = !fastest,
                                        onClick = {
                                            AchourRoutePlanner.setFastestMode(app, snap.activeMode, false)
                                            optionsVersion += 1
                                            routeEventTick += 1
                                        }
                                    )
                                }
                            }

                            if (avoidOptions.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    avoidOptions.forEach { opt ->
                                        val enabled = AchourRoutePlanner.isAvoidEnabled(app, snap.activeMode, opt.key)
                                        OptionChip(
                                            label = opt.label(activeLang),
                                            selected = enabled,
                                            onClick = {
                                                AchourRoutePlanner.setAvoidEnabled(app, snap.activeMode, opt.key, !enabled)
                                                optionsVersion += 1
                                                routeEventTick += 1
                                            }
                                        )
                                    }
                                }
                            }

                            // Honest offline single primary route note
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "محرك التوجيه أوفلاين يحسب مساراً أساسياً واحداً لكل إعداد (دون بدائل وهمية). بدّل خيارات التجنب لحساب مسار بديل حقيقي."
                                    "de" -> "Offline-Routing berechnet eine Hauptroute je Einstellung. Optionen ändern, um eine echte Alternative zu berechnen."
                                    "tr" -> "Çevrimdışı rota motoru ayar başına tek ana rota hesaplar; alternatif için seçenekleri değiştirin."
                                    else -> "Offline routing computes one primary route per configuration. Toggle options to compute a real alternative."
                                },
                                color = NavMuted,
                                fontSize = 10.sp
                            )
                        }
                    }

                    // Action row: Options toggle + Start Navigation
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasFastShort || avoidOptions.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { optionsExpanded = !optionsExpanded },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (optionsExpanded) NavSky else NavBorder)
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, tint = NavSky, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = when (activeLang) {
                                        "ar" -> "الخيارات"
                                        "de" -> "Optionen"
                                        "tr" -> "Seçenekler"
                                        else -> "Options"
                                    },
                                    color = NavSky,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                mapEngine.startNavigation()
                                mapEngine.startSimulation()
                                routeEventTick += 1
                            },
                            enabled = snap.isCalculated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, NavSky)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = NavSky, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "محاكاة"
                                    "de" -> "Simulieren"
                                    "tr" -> "Simüle"
                                    else -> "Simulate"
                                },
                                color = NavSky,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                mapEngine.startNavigation()
                                routeEventTick += 1
                            },
                            enabled = snap.isCalculated,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NavGreen,
                                disabledContainerColor = Color(0xFF1E293B)
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "بدء الملاحة"
                                    "de" -> "Navigation starten"
                                    "tr" -> "Navigasyonu Başlat"
                                    else -> "Start Navigation"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showStopConfirm) {
        AlertDialog(
            onDismissRequest = { showStopConfirm = false },
            containerColor = NavSurface,
            titleContentColor = NavText,
            textContentColor = NavMuted,
            title = {
                Text(
                    when (activeLang) {
                        "ar" -> "إيقاف الملاحة؟"
                        "de" -> "Navigation beenden?"
                        "tr" -> "Navigasyon durdurulsun mu?"
                        else -> "Stop navigation?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStopConfirm = false
                        mapEngine.stopNavigation()
                        routeEventTick += 1
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavRed)
                ) {
                    Text(
                        when (activeLang) {
                            "ar" -> "إيقاف"
                            "de" -> "Beenden"
                            "tr" -> "Durdur"
                            else -> "Stop"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirm = false }) {
                    Text(
                        when (activeLang) {
                            "ar" -> "متابعة"
                            "de" -> "Weiter"
                            "tr" -> "Devam"
                            else -> "Continue"
                        },
                        color = NavSky
                    )
                }
            }
        )
    }
}

@Composable
private fun MetricBlock(
    value: String,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = valueColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            color = NavMuted,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) NavBlue else NavCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) NavSky else NavBorder),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

private fun modeIcon(mode: ApplicationMode): ImageVector = when (mode) {
    ApplicationMode.TRUCK -> Icons.Default.LocalShipping
    ApplicationMode.MOTORCYCLE -> Icons.Default.TwoWheeler
    ApplicationMode.BICYCLE -> Icons.AutoMirrored.Filled.DirectionsBike
    ApplicationMode.PEDESTRIAN -> Icons.AutoMirrored.Filled.DirectionsWalk
    else -> Icons.Default.DirectionsCar
}

private fun turnIconForType(turnType: TurnType?): ImageVector {
    val v = turnType?.value ?: return Icons.Default.ArrowUpward
    return when (v) {
        TurnType.TL, TurnType.TSHL -> Icons.Default.TurnLeft
        TurnType.TSLL -> Icons.Default.TurnSlightLeft
        TurnType.TR, TurnType.TSHR -> Icons.Default.TurnRight
        TurnType.TSLR -> Icons.Default.TurnSlightRight
        TurnType.KL -> Icons.Default.TurnSlightLeft
        TurnType.KR -> Icons.Default.TurnSlightRight
        TurnType.TU -> Icons.Default.UTurnLeft
        TurnType.TRU -> Icons.Default.UTurnRight
        TurnType.RNDB, TurnType.RNLB -> Icons.Default.RoundaboutRight
        TurnType.OFFR -> Icons.Default.Refresh
        else -> Icons.Default.ArrowUpward
    }
}
