package com.achour.navigation.ui

import android.content.res.Configuration
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.achour.navigation.voice.AchourVoiceCommandController
import com.achour.navigation.voice.VoiceRecognitionMode
import com.achour.navigation.voice.VoiceUiState
import com.achour.navigation.voice.VoiceUncertaintyReason

private val VoiceSurface = Color(0xF50B1220)
private val VoiceCard = Color(0xFF132038)
private val VoiceBorder = Color(0xFF1E3A5F)
private val VoiceBlue = Color(0xFF0B4DA2)
private val VoiceSky = Color(0xFF38BDF8)
private val VoiceRed = Color(0xFFDC2626)
private val VoiceGreen = Color(0xFF34D399)
private val VoiceAmber = Color(0xFFFBBF24)
private val VoiceText = Color(0xFFF8FAFC)
private val VoiceMuted = Color(0xFF94A3B8)

/**
 * Interactive Voice Assistant overlay matching Achour Navigation identity.
 * Supports phone portrait and landscape car head units, RTL Arabic, live RMS listening indicator,
 * live recognized speech display, honest offline/online SpeechRecognizer notice, and NO manual
 * navigation confirmation button (confirmation is strictly voice-driven).
 */
@Composable
fun AchourVoiceCommandOverlay(
    controller: AchourVoiceCommandController,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state = controller.uiState
    if (state == VoiceUiState.HIDDEN) return

    val lang = controller.currentLang()
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540
    val listening = controller.isActivelyListening
    val speaking = controller.isSpeaking

    val pulseTransition = rememberInfiniteTransition(label = "voicePulse")
    val pulseFactor by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseFactor"
    )
    val ringScale = when {
        listening -> (1.02f + controller.rmsLevel * 0.34f).coerceAtLeast(pulseFactor * 0.94f)
        speaking -> pulseFactor * 0.98f
        else -> 1f
    }

    val accentColor = when {
        listening -> VoiceRed
        speaking -> VoiceSky
        state == VoiceUiState.STARTING_NAVIGATION -> VoiceGreen
        state == VoiceUiState.ERROR -> VoiceAmber
        else -> VoiceBlue
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x99040812))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                // Tapping outside stops & cancels cleanly so microphone never stays open.
                controller.dismiss()
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = VoiceSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
            border = BorderStroke(1.dp, if (listening) Color(0xFF7F1D1D) else VoiceBorder),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isLandscapeCompact) 660.dp else 560.dp)
                .padding(
                    horizontal = if (isLandscapeCompact) 14.dp else 10.dp,
                    vertical = if (isLandscapeCompact) 8.dp else 12.dp
                )
                .heightIn(max = if (isLandscapeCompact) 310.dp else 540.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = if (isLandscapeCompact) 12.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (isLandscapeCompact) 8.dp else 11.dp)
            ) {
                // Header: Live pulsing mic/speaker badge + Title + Language badge + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.size(if (isLandscapeCompact) 44.dp else 50.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (listening || speaking) {
                                Box(
                                    modifier = Modifier
                                        .size(if (isLandscapeCompact) 40.dp else 46.dp)
                                        .scale(ringScale)
                                        .background(accentColor.copy(alpha = 0.28f), CircleShape)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(if (isLandscapeCompact) 36.dp else 40.dp)
                                    .background(accentColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        speaking -> Icons.Default.RecordVoiceOver
                                        state == VoiceUiState.PAUSED -> Icons.Default.MicOff
                                        state == VoiceUiState.STARTING_NAVIGATION -> Icons.Default.Navigation
                                        state == VoiceUiState.ERROR -> Icons.Default.Warning
                                        else -> Icons.Default.Mic
                                    },
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = headerLabel(state, lang),
                                    color = VoiceText,
                                    fontSize = if (isLandscapeCompact) 14.sp else 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    color = VoiceCard,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, VoiceBorder)
                                ) {
                                    Text(
                                        text = lang.uppercase(),
                                        color = VoiceSky,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = controller.statusMessage,
                                color = VoiceMuted,
                                fontSize = if (isLandscapeCompact) 11.5.sp else 12.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(onClick = { controller.dismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = VoiceMuted)
                    }
                }

                // Live audio bar while listening
                if (listening) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val barFactors = listOf(0.45f, 0.78f, 1.0f, 0.85f, 0.6f, 0.92f, 0.5f)
                        barFactors.forEachIndexed { idx, base ->
                            val dynamic = (0.28f + controller.rmsLevel * base * 0.72f).coerceIn(0.22f, 1f)
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .width(5.dp)
                                    .height((10 + dynamic * (if (isLandscapeCompact) 14f else 20f)).dp)
                                    .background(VoiceRed.copy(alpha = 0.65f + dynamic * 0.35f), RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }

                // Live recognized / partial transcript
                if (controller.recognizedText.isNotBlank()) {
                    Surface(
                        color = VoiceCard,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (listening) VoiceRed.copy(alpha = 0.5f) else VoiceBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (controller.partialText.isNotBlank()) Icons.Default.GraphicEq else Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = VoiceSky,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "«${controller.recognizedText}»",
                                color = VoiceSky,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Searching progress
                if (state == VoiceUiState.SEARCHING) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = VoiceSky,
                        trackColor = VoiceCard
                    )
                }

                // Destination confirmation or clarification display (STRICTLY read-only: NO manual confirm button!)
                val showCandidates = state == VoiceUiState.SPEAKING_CONFIRMATION ||
                    state == VoiceUiState.LISTENING_CONFIRMATION ||
                    state == VoiceUiState.SPEAKING_CLARIFICATION ||
                    state == VoiceUiState.LISTENING_CLARIFICATION ||
                    state == VoiceUiState.STARTING_NAVIGATION ||
                    (state == VoiceUiState.PAUSED && controller.candidates.isNotEmpty())

                if (showCandidates && controller.candidates.isNotEmpty()) {
                    val isUncertain = controller.uncertaintyReason != VoiceUncertaintyReason.NONE
                    val displayedList = if (isUncertain) controller.candidates.take(3) else controller.candidates.take(1)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        displayedList.forEachIndexed { idx, item ->
                            Surface(
                                color = if (isUncertain) Color(0xFF231F14) else Color(0xFF0E2A4D),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (isUncertain) VoiceAmber else VoiceSky),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .background(if (isUncertain) VoiceAmber.copy(alpha = 0.2f) else VoiceBlue, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isUncertain && displayedList.size > 1) {
                                            Text(
                                                text = "${idx + 1}",
                                                color = VoiceAmber,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (item.isSavedPlace) Icons.Default.Bookmark else Icons.Default.Place,
                                                contentDescription = null,
                                                tint = if (isUncertain) VoiceAmber else Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            color = VoiceText,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val dist = achourFormatDistance(item.distanceMeters)
                                        val sourceTag = when {
                                            item.isSavedPlace -> when (lang) {
                                                "ar" -> "مكان محفوظ"
                                                "de" -> "Gespeichert"
                                                "tr" -> "Kayıtlı"
                                                else -> "Saved"
                                            }
                                            item.fromOfflineOsmAnd && item.isConfirmedType -> when (lang) {
                                                "ar" -> "مؤكد · أوفلاين"
                                                "de" -> "Bestätigt · Offline"
                                                "tr" -> "Doğrulandı · Çevrimdışı"
                                                else -> "Confirmed · Offline"
                                            }
                                            !item.fromOfflineOsmAnd -> when (lang) {
                                                "ar" -> "غير مؤكد · إنترنت"
                                                "de" -> "Unbestätigt · Online"
                                                "tr" -> "Doğrulanmadı · Online"
                                                else -> "Unverified · Online"
                                            }
                                            else -> when (lang) {
                                                "ar" -> "غير مؤكد · يحتاج توضيح"
                                                "de" -> "Unklar · bitte klären"
                                                "tr" -> "Belirsiz · netleştirin"
                                                else -> "Uncertain · clarify"
                                            }
                                        }
                                        val meta = listOfNotNull(
                                            item.subtitle.takeIf { it.isNotBlank() },
                                            sourceTag,
                                            dist.takeIf { it.isNotBlank() }
                                        ).joinToString(" · ")
                                        Text(
                                            text = meta,
                                            color = if (isUncertain) VoiceAmber else VoiceMuted,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Voice command hint banner (replaces manual confirm button)
                        Surface(
                            color = Color(0xFF0F1D35),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, VoiceBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isUncertain) {
                                    when (lang) {
                                        "ar" -> "التوضيح الصوتي مطلوب: قل رقم الخيار أو اسم المكان بدقة · «لا» للبحث · «إلغاء» للإغلاق"
                                        "de" -> "Sprachklärung nötig: Nummer oder Ortsnamen nennen · „Nein“ Suche · „Abbrechen“"
                                        "tr" -> "Sesli netleştirme gerekli: numara veya yer adı · “Hayır” arama · “İptal”"
                                        else -> "Voice clarification required: say number or place name · “No” search · “Cancel”"
                                    }
                                } else {
                                    when (lang) {
                                        "ar" -> "التأكيد بالصوت فقط: قل «نعم» لبدء الملاحة · «لا» للعودة للبحث · «إلغاء»"
                                        "de" -> "Bestätigung nur per Sprache: „Ja“ starten · „Nein“ Suche · „Abbrechen“"
                                        "tr" -> "Sadece sesli onay: “Evet” başlat · “Hayır” arama · “İptal”"
                                        else -> "Voice confirmation only: say “Yes” to start · “No” to search · “Cancel”"
                                    }
                                },
                                color = if (isUncertain) VoiceAmber else VoiceGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Honest Offline / Online speech recognition notice
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0D182B), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val offlineSupported = controller.recognitionMode == VoiceRecognitionMode.ON_DEVICE_AVAILABLE
                    Icon(
                        imageVector = when {
                            offlineSupported -> Icons.Default.OfflinePin
                            !controller.hasInternet -> Icons.Default.WifiOff
                            else -> Icons.Default.Wifi
                        },
                        contentDescription = null,
                        tint = when {
                            offlineSupported -> VoiceGreen
                            !controller.hasInternet -> VoiceAmber
                            else -> VoiceMuted
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = honestyNotice(controller.recognitionMode, controller.hasInternet, controller.ttsAvailable, lang),
                        color = VoiceMuted,
                        fontSize = 10.sp,
                        maxLines = 2
                    )
                }

                // Controls: Stop Listening / Retry Voice / Open App Settings (permission) / Open Search / Cancel
                // NO manual "Confirm & Start Navigation" button!
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (listening || speaking || state == VoiceUiState.SEARCHING) {
                        Button(
                            onClick = { controller.stopListeningKeepOverlay() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (lang) {
                                    "ar" -> "إيقاف الاستماع"
                                    "de" -> "Stopp"
                                    "tr" -> "Durdur"
                                    else -> "Stop Listening"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    } else if (controller.permissionPermanentlyDenied) {
                        Button(
                            onClick = { controller.openAppSettingsForPermission() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VoiceBlue),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (lang) {
                                    "ar" -> "فتح الإعدادات"
                                    "de" -> "Einstellungen"
                                    "tr" -> "Ayarları aç"
                                    else -> "App Settings"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (controller.recognitionUnavailable) {
                        Button(
                            onClick = {
                                controller.dismiss()
                                onOpenSearch()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VoiceBlue),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (lang) {
                                    "ar" -> "فتح البحث"
                                    "de" -> "Suche öffnen"
                                    "tr" -> "Aramayı aç"
                                    else -> "Open Search"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Button(
                            onClick = { controller.retryCurrentStage() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VoiceBlue),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (lang) {
                                    "ar" -> "تحدث مرة أخرى"
                                    "de" -> "Erneut sprechen"
                                    "tr" -> "Tekrar konuş"
                                    else -> "Speak Again"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { controller.dismiss() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, VoiceBorder)
                    ) {
                        Text(
                            text = when (lang) {
                                "ar" -> "إلغاء"
                                "de" -> "Abbrechen"
                                "tr" -> "İptal"
                                else -> "Cancel"
                            },
                            color = VoiceText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun headerLabel(state: VoiceUiState, lang: String): String = when (state) {
    VoiceUiState.LISTENING_DESTINATION -> when (lang) {
        "ar" -> "أستمع إلى الوجهة..."
        "de" -> "Ziel sprechen..."
        "tr" -> "Hedef dinleniyor..."
        else -> "Listening for destination..."
    }
    VoiceUiState.SEARCHING -> when (lang) {
        "ar" -> "جارٍ البحث في OsmAnd"
        "de" -> "Suche in OsmAnd"
        "tr" -> "OsmAnd'da aranıyor"
        else -> "Searching OsmAnd"
    }
    VoiceUiState.SPEAKING_CLARIFICATION -> when (lang) {
        "ar" -> "توضيح الوجهة بالصوت"
        "de" -> "Ziel wird geklärt"
        "tr" -> "Hedef netleştiriliyor"
        else -> "Clarifying destination"
    }
    VoiceUiState.LISTENING_CLARIFICATION -> when (lang) {
        "ar" -> "أنتظر التوضيح الصوتي..."
        "de" -> "Warte auf Klärung..."
        "tr" -> "Netleştirme bekleniyor..."
        else -> "Listening for clarification..."
    }
    VoiceUiState.SPEAKING_CONFIRMATION -> when (lang) {
        "ar" -> "تأكيد الوجهة بالصوت"
        "de" -> "Sprachbestätigung"
        "tr" -> "Sesli onay"
        else -> "Confirming destination"
    }
    VoiceUiState.LISTENING_CONFIRMATION -> when (lang) {
        "ar" -> "أنتظر «نعم» أو «لا»..."
        "de" -> "Warte auf „Ja“ / „Nein“..."
        "tr" -> "“Evet” / “Hayır” bekleniyor..."
        else -> "Waiting for “Yes” / “No”..."
    }
    VoiceUiState.STARTING_NAVIGATION -> when (lang) {
        "ar" -> "بدء الملاحة"
        "de" -> "Navigation startet"
        "tr" -> "Navigasyon başlıyor"
        else -> "Starting navigation"
    }
    VoiceUiState.PAUSED -> when (lang) {
        "ar" -> "الاستماع متوقف"
        "de" -> "Pausiert"
        "tr" -> "Duraklatıldı"
        else -> "Paused"
    }
    else -> when (lang) {
        "ar" -> "تنبيه المساعد الصوتي"
        "de" -> "Sprachassistent"
        "tr" -> "Sesli Asistan"
        else -> "Voice Assistant"
    }
}

private fun honestyNotice(
    mode: VoiceRecognitionMode,
    hasInternet: Boolean,
    ttsAvailable: Boolean,
    lang: String
): String {
    val recPart = when (mode) {
        VoiceRecognitionMode.ON_DEVICE_AVAILABLE -> when (lang) {
            "ar" -> "الجهاز يدعم التعرف الصوتي المحلي (Offline)، وخرائط OsmAnd تعمل دون إنترنت."
            "de" -> "Gerät unterstützt Offline-Spracherkennung; OsmAnd-Karten sind lokal."
            "tr" -> "Cihaz çevrimdışı ses tanımayı destekliyor; OsmAnd haritaları yereldir."
            else -> "Device supports on-device speech recognition; OsmAnd maps are local."
        }
        VoiceRecognitionMode.REQUIRES_SERVICE_OR_ONLINE -> when (lang) {
            "ar" -> if (hasInternet) "التعرف الصوتي يعتمد على خدمة الجهاز/الإنترنت، بينما البحث في خرائط OsmAnd محلي."
                    else "لا يوجد إنترنت؛ خدمة التعرف الصوتي قد تتعطل ما لم تتوفر حزمة لغة محلية."
            "de" -> if (hasInternet) "Spracherkennung nutzt ggf. Internetdienst; OsmAnd-Suche ist offline."
                    else "Kein Internet: Spracherkennung funktioniert evtl. nicht ohne Offline-Paket."
            "tr" -> if (hasInternet) "Ses tanıma çevrimiçi servis kullanabilir; OsmAnd araması çevrimdışıdır."
                    else "İnternet yok: çevrimdışı dil paketi olmadan ses tanıma çalışmayabilir."
            else -> if (hasInternet) "Speech recognition may require an online service; OsmAnd search is offline."
                    else "No internet: speech recognition may fail without an offline language pack."
        }
        VoiceRecognitionMode.UNKNOWN -> when (lang) {
            "ar" -> "قد يحتاج التعرف الصوتي للإنترنت حسب خدمة Android؛ البحث والملاحة في OsmAnd محليان."
            "de" -> "Spracherkennung benötigt je nach Android-Dienst Internet; OsmAnd arbeitet offline."
            "tr" -> "Ses tanıma Android servisine göre internet isteyebilir; OsmAnd çevrimdışı çalışır."
            else -> "Speech recognition may need internet depending on the device service; OsmAnd is offline."
        }
    }
    if (ttsAvailable) return recPart
    val ttsNote = when (lang) {
        "ar" -> " · النطق الصوتي (TTS) غير متوفر لهذه اللغة."
        "de" -> " · Sprachausgabe (TTS) fehlt für diese Sprache."
        "tr" -> " · Bu dil için TTS sesi eksik."
        else -> " · TTS voice missing for this language."
    }
    return recPart + ttsNote
}
