package com.achour.navigation.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.achour.navigation.AchourSatelliteManager
import com.achour.navigation.AchourSatelliteSource
import com.achour.navigation.AchourVoiceHelper
import com.achour.navigation.cars.AchourCarModels
import com.achour.navigation.voice.AchourVoiceCommandController
import com.achour.navigation.voice.VoiceUiState
import net.osmand.plus.OsmandApplication
import net.osmand.plus.activities.MapActivity
import java.util.Locale

/**
 * Unified Jetpack Compose overlay attached once directly over OsmAnd's MapActivity.
 * Does NOT render any Search button (preventing duplicate search buttons alongside
 * OsmAnd's native single search button in MapControlsLayer).
 */
@Composable
fun AchourMapHudOverlay(
    mapActivity: MapActivity,
    voiceController: AchourVoiceCommandController,
    refreshTick: Int
) {
    val app = mapActivity.application as OsmandApplication
    var satMode by remember(refreshTick) { mutableStateOf(AchourSatelliteManager.getMode(app)) }
    var selectedSatSourceId by remember(refreshTick) { mutableStateOf(AchourSatelliteManager.getSelectedSourceId(app)) }
    var showSatQuickMenu by remember { mutableStateOf(false) }

    val activeLang = remember(refreshTick) {
        val pref: String? = app.settings.PREFERRED_LOCALE.get()
        AchourVoiceHelper.normalizeLang(if (pref.isNullOrBlank()) Locale.getDefault().language else pref)
    }

    val activeCarSpec = remember(refreshTick) {
        AchourCarModels.byId(AchourCarModels.getSelectedModelId(app))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        // Right-edge compact automotive rail (kept clear of top-left Search & bottom zoom controls)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showSatQuickMenu) {
                Surface(
                    color = Color(0xEE0B1220),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E3A5F)),
                    shadowElevation = 12.dp
                ) {
                    Column(
                        modifier = Modifier
                            .width(220.dp)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val satSrc = AchourSatelliteSource.byId(selectedSatSourceId)
                        val hasOffline = AchourSatelliteManager.hasOfflineTiles(app, satSrc)

                        SatelliteMenuRow(
                            label = when (activeLang) {
                                "ar" -> "خريطة عادية"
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
                                showSatQuickMenu = false
                            }
                        )

                        SatelliteMenuRow(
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
                                showSatQuickMenu = false
                            }
                        )

                        SatelliteMenuRow(
                            label = when (activeLang) {
                                "ar" -> if (hasOffline) "قمر أوفلاين" else "أوفلاين (غير محمّل)"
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
                                    showSatQuickMenu = false
                                } else {
                                    Toast.makeText(
                                        mapActivity,
                                        when (activeLang) {
                                            "ar" -> "نزّل حزمة الأقمار الصناعية أولاً للعمل دون إنترنت"
                                            "de" -> "Bitte zuerst Satellitenkacheln herunterladen"
                                            else -> "Download offline satellite tiles first"
                                        },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    showSatQuickMenu = false
                                    mapActivity.startActivity(Intent(mapActivity, AchourSatelliteManagerActivity::class.java))
                                }
                            }
                        )

                        HorizontalDivider(color = Color(0xFF1E293B))

                        TextButton(
                            onClick = {
                                showSatQuickMenu = false
                                mapActivity.startActivity(Intent(mapActivity, AchourSatelliteManagerActivity::class.java))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (activeLang) {
                                    "ar" -> "إدارة وتنزيل المناطق"
                                    "de" -> "Satelliten-Manager"
                                    "tr" -> "Uydu Yöneticisi"
                                    else -> "Download & Sources"
                                },
                                color = Color(0xFF38BDF8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Surface(
                color = Color(0xE60B1220),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, Color(0xFF1E3A5F)),
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 1. Live In-Map Microphone button (opens overlay directly over MapActivity)
                    DockActionButton(
                        icon = Icons.Default.Mic,
                        contentDescription = "Voice Command",
                        tint = Color.White,
                        containerColor = if (voiceController.uiState == VoiceUiState.LISTENING) Color(0xFFDC2626) else Color(0xFF0B4DA2),
                        onClick = {
                            showSatQuickMenu = false
                            voiceController.openAndListen()
                        }
                    )

                    // 2. Satellite Layer switcher + offline manager
                    DockActionButton(
                        icon = Icons.Default.SatelliteAlt,
                        contentDescription = "Satellite Layer",
                        tint = if (satMode == AchourSatelliteManager.MODE_STANDARD) Color(0xFFCBD5E1) else Color(0xFF38BDF8),
                        containerColor = if (satMode == AchourSatelliteManager.MODE_STANDARD) Color(0xFF162238) else Color(0xFF0C356A),
                        onClick = { showSatQuickMenu = !showSatQuickMenu }
                    )

                    // 3. 3D Vehicle Garage (Chevrolet / BMW / Ford)
                    DockActionButton(
                        icon = Icons.Default.DirectionsCar,
                        contentDescription = activeCarSpec.modelName,
                        tint = Color(0xFF38BDF8),
                        containerColor = Color(0xFF162238),
                        onClick = {
                            showSatQuickMenu = false
                            mapActivity.startActivity(Intent(mapActivity, AchourCarGarageActivity::class.java))
                        }
                    )

                    // 4. Native Android TTS Voices (Male / Female)
                    DockActionButton(
                        icon = Icons.Default.RecordVoiceOver,
                        contentDescription = "Navigation Voices",
                        tint = Color(0xFF34D399),
                        containerColor = Color(0xFF162238),
                        onClick = {
                            showSatQuickMenu = false
                            val i = Intent(mapActivity, AchourVoiceSettingsActivity::class.java)
                            i.putExtra("lang", activeLang)
                            mapActivity.startActivity(i)
                        }
                    )
                }
            }
        }

        // Inline voice command sheet rendered over MapActivity without activity navigation
        AchourVoiceCommandOverlay(
            controller = voiceController,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun DockActionButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    containerColor: Color,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(44.dp)
            .background(containerColor, CircleShape)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun SatelliteMenuRow(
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
            containerColor = if (active) Color(0xFF0B4DA2) else if (enabled) Color(0xFF162238) else Color(0xFF111827),
            contentColor = if (enabled) Color.White else Color(0xFF64748B)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (active) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
            }
        }
    }
}
