package com.achour.navigation.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.achour.navigation.voice.AchourVoiceCommandController
import com.achour.navigation.voice.VoiceUiState

@Composable
fun AchourVoiceCommandOverlay(
    controller: AchourVoiceCommandController,
    modifier: Modifier = Modifier
) {
    val state = controller.uiState
    if (state == VoiceUiState.HIDDEN) return

    val lang = controller.currentLang()
    var typedDestination by remember(state) { mutableStateOf(controller.recognizedText) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x88040812))
            .clickable(onClick = { controller.dismiss() }),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = Color(0xFF0B1220),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
            border = BorderStroke(1.dp, Color(0xFF1E3A5F)),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(12.dp)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    if (state == VoiceUiState.LISTENING) Color(0xFFDC2626) else Color(0xFF0B4DA2),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = when (lang) {
                                    "ar" -> "الأوامر الصوتية المباشرة"
                                    "de" -> "Sprachsteuerung (Direkt auf Karte)"
                                    "tr" -> "Sesli Navigasyon Komutu"
                                    else -> "Voice Navigation Command"
                                },
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = controller.statusMessage,
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                    }

                    IconButton(onClick = { controller.dismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                    }
                }

                if (controller.recognizedText.isNotBlank()) {
                    Surface(
                        color = Color(0xFF111C30),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E293B))
                    ) {
                        Text(
                            text = "«${controller.recognizedText}»",
                            color = Color(0xFF38BDF8),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                if (state == VoiceUiState.SEARCHING) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color(0xFF38BDF8),
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = controller.statusMessage,
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }
                }

                if (state == VoiceUiState.CONFIRM_DESTINATION && controller.candidates.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        controller.candidates.forEach { item ->
                            val isSelected = controller.selectedCandidate == item
                            Surface(
                                color = if (isSelected) Color(0xFF0E2A4D) else Color(0xFF111827),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) Color(0xFF38BDF8) else Color(0xFF1F2937)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { controller.selectCandidate(item) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Place,
                                        contentDescription = null,
                                        tint = if (isSelected) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.subtitle,
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981))
                                    }
                                }
                            }
                        }

                        controller.selectedCandidate?.let { chosen ->
                            Button(
                                onClick = { controller.confirmAndStartNavigation(chosen) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                contentPadding = PaddingValues(vertical = 13.dp)
                            ) {
                                Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when (lang) {
                                        "ar" -> "تأكيد وحساب المسار وبدء الملاحة"
                                        "de" -> "Bestätigen & Navigation starten"
                                        "tr" -> "Onayla ve Navigasyonu Başlat"
                                        else -> "Confirm & Start Navigation"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }

                // Retry Mic + Text fallback bar right inside the same overlay
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = typedDestination,
                        onValueChange = { typedDestination = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                text = when (lang) {
                                    "ar" -> "أو اكتب المدينة/الشارع هنا..."
                                    "de" -> "Oder Ziel eingeben..."
                                    "tr" -> "Veya hedef yazın..."
                                    else -> "Or type destination..."
                                },
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF334155)
                        )
                    )

                    IconButton(
                        onClick = { controller.submitManualOrSpokenQuery(typedDestination) },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF0B4DA2), RoundedCornerShape(12.dp))
                    ) {
                        Icon(Icons.Default.Send, contentDescription = "Go", tint = Color.White)
                    }

                    IconButton(
                        onClick = { controller.openAndListen() },
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                if (state == VoiceUiState.LISTENING) Color(0xFFDC2626) else Color(0xFF1E293B),
                                RoundedCornerShape(12.dp)
                            )
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Listen", tint = Color.White)
                    }
                }
            }
        }
    }
}
