package com.achour.navigation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.achour.navigation.engine.OsmAndEngineManager
import com.achour.navigation.location.GpsFilterEngine
import com.achour.navigation.routing.AchourRoutingEngine
import com.achour.navigation.voice.VoiceGuidanceService

enum class CockpitMode {
    FREE_DRIVE,        // Full screen map with top search & action buttons
    ROUTE_PREVIEW,     // Route overview with destination card & Start button
    ACTIVE_NAVIGATION  // 3D driving perspective with turn-by-turn guidance
}

@Composable
fun CarCockpitScreen(
    osmAndEngine: OsmAndEngineManager,
    gpsFilter: GpsFilterEngine,
    routingEngine: AchourRoutingEngine,
    voiceService: VoiceGuidanceService
) {
    val context = LocalContext.current
    var cockpitMode by remember { mutableStateOf(CockpitMode.FREE_DRIVE) }

    var currentSpeedKmh by remember { mutableFloatStateOf(0f) }
    var currentStreet by remember { mutableStateOf("Kudamm Boulevard") }
    var destinationName by remember { mutableStateOf("Aral Tankstelle 24/7") }
    var nextTurnMeters by remember { mutableStateOf(280) }
    var remainingDistanceKm by remember { mutableStateOf(14.2f) }
    var remainingDurationMinutes by remember { mutableStateOf(18) }

    var searchQuery by remember { mutableStateOf("") }
    var is3DMode by remember { mutableStateOf(true) }
    var isNightMode by remember { mutableStateOf(true) }
    var isGpsSmootherActive by remember { mutableStateOf(true) }
    var isLowRamMode by remember { mutableStateOf(false) }

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showOfflineMapsDialog by remember { mutableStateOf(false) }
    var showNearbyPlacesDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {

        // =========================================================================
        // 1. FULL-SCREEN OSMAND MAP CANVAS (Always visible directly on launch)
        // =========================================================================
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0F172A))
                .clickable {
                    // Clicking on map in free-drive selects destination & previews route
                    if (cockpitMode == CockpitMode.FREE_DRIVE) {
                        destinationName = "موقع محدد على الخريطة"
                        cockpitMode = CockpitMode.ROUTE_PREVIEW
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "خريطة OsmAnd الحية — ملء الشاشة",
                color = Color(0xFF64748B),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // =========================================================================
        // 2. TOP FLOATING SEARCH BAR (Google Maps / Waze style — Free Drive & Preview)
        // =========================================================================
        if (cockpitMode != CockpitMode.ACTIVE_NAVIGATION) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .align(Alignment.TopCenter)
            ) {
                // Search Input Card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xF20F172A))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (searchQuery.isEmpty()) "ابحث عن وجهة، شارع، أو نقطة اهتمام..." else searchQuery,
                        color = if (searchQuery.isEmpty()) Color(0xFF94A3B8) else Color.White,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { showNearbyPlacesDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = "Nearby Places",
                            tint = Color(0xFFFBBF24)
                        )
                    }
                    IconButton(onClick = { showOfflineMapsDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.DownloadForOffline,
                            contentDescription = "Offline Maps",
                            tint = Color(0xFF10B981)
                        )
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        // =========================================================================
        // 3. TOP ACTIVE TURN-BY-TURN BANNER (Active Navigation only)
        // =========================================================================
        if (cockpitMode == CockpitMode.ACTIVE_NAVIGATION) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0284C7))
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.TurnRight,
                    contentDescription = "Turn Right",
                    tint = Color.White,
                    modifier = Modifier.size(46.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$nextTurnMeters م",
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "انعطف يميناً إلى $currentStreet",
                        color = Color(0xFFE0F2FE),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // =========================================================================
        // 4. SPEEDOMETER (Left Side)
        // =========================================================================
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xE60F172A))
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${currentSpeedKmh.toInt()}",
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "كم / س",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDC2626)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "50",
                            color = Color.Black,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // =========================================================================
        // 5. RIGHT FLOATING ACTION BUTTONS (Tactile & Car-friendly)
        // =========================================================================
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Recenter on My Location
            FloatingActionButton(
                onClick = { /* Recenter map camera on vehicle */ },
                containerColor = Color(0xFF1E293B),
                contentColor = Color(0xFF38BDF8),
                modifier = Modifier.size(52.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "My Location")
            }

            // Nearby Places Panel
            FloatingActionButton(
                onClick = { showNearbyPlacesDialog = true },
                containerColor = Color(0xFF1E293B),
                contentColor = Color(0xFFFBBF24),
                modifier = Modifier.size(52.dp)
            ) {
                Icon(Icons.Default.Place, contentDescription = "Nearby Places")
            }

            // 3D Tilt perspective toggle
            FloatingActionButton(
                onClick = {
                    is3DMode = !is3DMode
                    osmAndEngine.set3DCameraPerspective(is3DMode)
                },
                containerColor = Color(0xFF1E293B),
                contentColor = if (is3DMode) Color(0xFF38BDF8) else Color.White,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(Icons.Default.ThreeDRotation, contentDescription = "3D Mode")
            }

            // Day / Night map style toggle
            FloatingActionButton(
                onClick = {
                    isNightMode = !isNightMode
                    osmAndEngine.setMapStyle(isNightMode)
                },
                containerColor = Color(0xFF1E293B),
                contentColor = Color.White,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(Icons.Default.BrightnessMedium, contentDescription = "Day/Night")
            }

            // Offline Maps Manager
            FloatingActionButton(
                onClick = { showOfflineMapsDialog = true },
                containerColor = Color(0xFF1E293B),
                contentColor = Color(0xFF10B981),
                modifier = Modifier.size(52.dp)
            ) {
                Icon(Icons.Default.DownloadForOffline, contentDescription = "Offline Maps")
            }

            // Settings
            FloatingActionButton(
                onClick = { showSettingsDialog = true },
                containerColor = Color(0xFF1E293B),
                contentColor = Color.White,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Settings")
            }
        }

        // =========================================================================
        // 6. ROUTE PREVIEW CARD (Appears upon selecting destination)
        // =========================================================================
        if (cockpitMode == CockpitMode.ROUTE_PREVIEW) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.BottomCenter),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF20F172A))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "معاينة المسار المتاح",
                                color = Color(0xFF38BDF8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = destinationName,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        IconButton(onClick = { cockpitMode = CockpitMode.FREE_DRIVE }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Text(
                            text = "$remainingDurationMinutes دقيقة",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$remainingDistanceKm كم",
                            color = Color(0xFF94A3B8),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            cockpitMode = CockpitMode.ACTIVE_NAVIGATION
                            currentSpeedKmh = 54f
                            voiceService.speakRecalculating()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.Navigation, contentDescription = "Start Navigation", tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("بدء الملاحة", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // =========================================================================
        // 7. ACTIVE NAVIGATION BOTTOM STRIP (ETA & Stop Navigation button)
        // =========================================================================
        if (cockpitMode == CockpitMode.ACTIVE_NAVIGATION) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xF00F172A))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "14:25",
                        color = Color(0xFF38BDF8),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "وقت الوصول المقدر",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$remainingDistanceKm كم",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$remainingDurationMinutes دقيقة متبقية",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }

                Button(
                    onClick = {
                        cockpitMode = CockpitMode.FREE_DRIVE
                        currentSpeedKmh = 0f
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("إيقاف", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Settings Dialog
        if (showSettingsDialog) {
            AlertDialog(
                onDismissRequest = { showSettingsDialog = false },
                title = { Text("إعدادات Achour Navigation", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("منقي إشارة GPS الصينية (Anti-Lag)", color = Color.White)
                            Switch(checked = isGpsSmootherActive, onCheckedChange = { isGpsSmootherActive = it })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("وضع 1GB RAM للأجهزة المحدودة", color = Color.White)
                            Switch(checked = isLowRamMode, onCheckedChange = { isLowRamMode = it })
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSettingsDialog = false }) {
                        Text("إغلاق", color = Color(0xFF38BDF8))
                    }
                },
                containerColor = Color(0xFF1E293B)
            )
        }

        // Nearby Places Dialog (includes EV Charging)
        if (showNearbyPlacesDialog) {
            val categories = listOf(
                "محطات الوقود",
                "شحن السيارات الكهربائية (EV)",
                "المطاعم",
                "المقاهي",
                "المتاجر والسوبرماركت",
                "الصيدليات",
                "المستشفيات",
                "مواقف السيارات",
                "البنوك وأجهزة الصراف الآلي",
                "الفنادق"
            )
            AlertDialog(
                onDismissRequest = { showNearbyPlacesDialog = false },
                title = { Text("الأماكن القريبة منك", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        categories.forEach { category ->
                            TextButton(
                                onClick = {
                                    destinationName = category
                                    showNearbyPlacesDialog = false
                                    cockpitMode = CockpitMode.ROUTE_PREVIEW
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = category,
                                    color = if (category.contains("EV")) Color(0xFF2DD4BF) else Color.White,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showNearbyPlacesDialog = false }) {
                        Text("إغلاق", color = Color(0xFF38BDF8))
                    }
                },
                containerColor = Color(0xFF1E293B)
            )
        }

        // Offline Maps Dialog
        if (showOfflineMapsDialog) {
            AlertDialog(
                onDismissRequest = { showOfflineMapsDialog = false },
                title = { Text("الخرائط دون إنترنت (Offline Maps)", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("المساحة المستخدمة للخرائط: 1230 MB", color = Color(0xFF94A3B8), fontSize = 14.sp)
                        Text("• ألمانيا (شمال الراين - دورماغن، كولونيا، دوسلدورف) — تم التنزيل", color = Color(0xFF10B981), fontSize = 13.sp)
                        Text("• ألمانيا (برلين وبراندنبورغ) — تم التنزيل", color = Color(0xFF10B981), fontSize = 13.sp)
                        Text("• الجزائر (الوسط والعاصمة) — تم التنزيل", color = Color(0xFF10B981), fontSize = 13.sp)
                        Text("• تركيا (إسطنبول ومرمرة) — متاح للتنزيل", color = Color.White, fontSize = 13.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showOfflineMapsDialog = false }) {
                        Text("تم", color = Color(0xFF38BDF8))
                    }
                },
                containerColor = Color(0xFF1E293B)
            )
        }
    }
}
