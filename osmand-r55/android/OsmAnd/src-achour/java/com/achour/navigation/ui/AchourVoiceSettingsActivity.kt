package com.achour.navigation.ui

import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.achour.navigation.AchourVoiceHelper
import java.util.Locale

class AchourVoiceSettingsActivity : ComponentActivity() {

    private var tts: TextToSpeech? = null
    private val ttsReadyState = mutableStateOf(false)
    private val ttsErrorState = mutableStateOf(false)
    private val installedVoicesState = mutableStateOf<List<Voice>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialLang = intent.getStringExtra("lang")?.takeIf { it.isNotBlank() }
            ?.let { AchourVoiceHelper.normalizeLang(it) }
            ?: AchourVoiceHelper.normalizeLang(Locale.getDefault().language)

        tts = TextToSpeech(this) { status ->
            runOnUiThread {
                if (status == TextToSpeech.SUCCESS) {
                    ttsReadyState.value = true
                    installedVoicesState.value = tts?.voices?.toList().orEmpty()
                } else {
                    ttsErrorState.value = true
                }
            }
        }

        setContent {
            AchourVoiceSettingsScreen(
                initialLang = initialLang,
                ttsReady = ttsReadyState.value,
                ttsError = ttsErrorState.value,
                allInstalledVoices = installedVoicesState.value,
                onPreview = { lang, voice -> previewVoice(lang, voice) },
                onSelect = { lang, voice ->
                    AchourVoiceHelper.saveSelectedVoice(this, lang, voice.name)
                    previewVoice(lang, voice)
                },
                onOpenAndroidTtsInstaller = {
                    runCatching {
                        startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                    }
                },
                onBack = { finish() }
            )
        }
    }

    private fun previewVoice(lang: String, voice: Voice) {
        val engine = tts ?: return
        if (!ttsReadyState.value) return
        engine.stop()
        engine.voice = voice
        engine.setSpeechRate(0.96f)
        engine.speak(
            AchourVoiceHelper.getSamplePhrase(lang),
            TextToSpeech.QUEUE_FLUSH,
            null,
            "achour_preview_${System.currentTimeMillis()}"
        )
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AchourVoiceSettingsScreen(
    initialLang: String,
    ttsReady: Boolean,
    ttsError: Boolean,
    allInstalledVoices: List<Voice>,
    onPreview: (String, Voice) -> Unit,
    onSelect: (String, Voice) -> Unit,
    onOpenAndroidTtsInstaller: () -> Unit,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedLang by remember { mutableStateOf(initialLang) }
    var genderFilter by remember { mutableStateOf("all") }
    var savedVoiceName by remember(selectedLang) {
        mutableStateOf(AchourVoiceHelper.getSelectedVoiceName(context, selectedLang))
    }

    val voicesForLang = remember(allInstalledVoices, selectedLang) {
        allInstalledVoices
            .filter { AchourVoiceHelper.normalizeLang(it.locale?.language) == selectedLang }
            .sortedWith(
                compareBy<Voice> { !AchourVoiceHelper.isOfflineVoice(it) }
                    .thenByDescending { it.quality }
                    .thenBy { AchourVoiceHelper.getFriendlyVoiceTitle(it) }
            )
    }

    val filteredVoices = remember(voicesForLang, genderFilter) {
        if (genderFilter == "all") voicesForLang
        else voicesForLang.filter { AchourVoiceHelper.classifyGender(it) == genderFilter }
    }

    val langTabs = listOf(
        "de" to "Deutsch",
        "ar" to "العربية",
        "en" to "English",
        "tr" to "Türkçe"
    )

    val genderTabs = listOf(
        "all" to if (selectedLang == "ar") "الكل" else if (selectedLang == "de") "Alle" else if (selectedLang == "tr") "Tümü" else "All",
        AchourVoiceHelper.GENDER_MALE to if (selectedLang == "ar") "رجالي" else if (selectedLang == "de") "Männlich" else if (selectedLang == "tr") "Erkek" else "Male",
        AchourVoiceHelper.GENDER_FEMALE to if (selectedLang == "ar") "نسائي" else if (selectedLang == "de") "Weiblich" else if (selectedLang == "tr") "Kadın" else "Female"
    )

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
                                text = when (selectedLang) {
                                    "ar" -> "أصوات الملاحة الحقيقية"
                                    "de" -> "Navigationsstimmen (Android TTS)"
                                    "tr" -> "Navigasyon Sesleri"
                                    else -> "Navigation Voices"
                                },
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Deutsch · العربية · English · Türkçe",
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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Language selector tabs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    langTabs.forEach { (code, label) ->
                        val active = selectedLang == code
                        Button(
                            onClick = {
                                selectedLang = code
                                savedVoiceName = AchourVoiceHelper.getSelectedVoiceName(context, code)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(vertical = 10.dp, horizontal = 4.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) Color(0xFF0B4DA2) else Color(0xFF1E293B),
                                contentColor = Color.White
                            )
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Gender filter chips + Android TTS pack installer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        genderTabs.forEach { (id, label) ->
                            FilterChip(
                                selected = genderFilter == id,
                                onClick = { genderFilter = id },
                                label = { Text(label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF0284C7),
                                    selectedLabelColor = Color.White,
                                    containerColor = Color(0xFF1E293B),
                                    labelColor = Color(0xFFCBD5E1)
                                )
                            )
                        }
                    }

                    TextButton(onClick = onOpenAndroidTtsInstaller) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF38BDF8))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (selectedLang == "ar") "حزم TTS" else "TTS Packs",
                            color = Color(0xFF38BDF8),
                            fontSize = 12.sp
                        )
                    }
                }

                // Honest status banner
                Surface(
                    color = Color(0xFF0F172A),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                        Text(
                            text = when (selectedLang) {
                                "ar" -> "تُعرض هنا الأصوات المثبتة فعلياً في محرك النطق بالهاتف دون أسماء وهمية. شارة «دون إنترنت» تعني عملاً محلياً كاملاً."
                                "de" -> "Zeigt ausschließlich real installierte Android-TTS-Stimmen (z. B. Thomas, Andreas, Marina). Offline = ohne Internet nutzbar."
                                "tr" -> "Yalnızca cihazınızda yüklü gerçek Android TTS sesleri listelenir. Çevrimdışı etiketi internet olmadan çalışır."
                                else -> "Lists only real voices installed in your Android TTS engine. Offline voices work without internet."
                            },
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                if (ttsError) {
                    Text(
                        text = "Could not initialize Android Text-to-Speech engine.",
                        color = Color(0xFFF87171),
                        fontSize = 14.sp
                    )
                } else if (!ttsReady) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFF38BDF8))
                    }
                } else if (filteredVoices.isEmpty()) {
                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = when (selectedLang) {
                                    "ar" -> "لا توجد أصوات مطابقة مثبتة حالياً لهذه الفئة على الجهاز."
                                    "de" -> "Keine passenden installierten Stimmen für diesen Filter gefunden."
                                    else -> "No installed voices match this filter on the device."
                                },
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Button(
                                onClick = onOpenAndroidTtsInstaller,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0B4DA2))
                            ) {
                                Text(if (selectedLang == "ar") "تنزيل أصوات من إعدادات Android" else "Install Android TTS Voices")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredVoices, key = { it.name }) { voice ->
                            val isSelected = voice.name == savedVoiceName
                            val isOffline = AchourVoiceHelper.isOfflineVoice(voice)
                            val gender = AchourVoiceHelper.classifyGender(voice)
                            val title = AchourVoiceHelper.getFriendlyVoiceTitle(voice)

                            Surface(
                                color = if (isSelected) Color(0xFF0C2A4D) else Color(0xFF0F172A),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, if (isSelected) Color(0xFF38BDF8) else Color(0xFF1E293B))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(
                                                if (gender == AchourVoiceHelper.GENDER_MALE) Color(0xFF0284C7).copy(alpha = 0.2f)
                                                else if (gender == AchourVoiceHelper.GENDER_FEMALE) Color(0xFFEC4899).copy(alpha = 0.2f)
                                                else Color(0xFF334155),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.RecordVoiceOver,
                                            contentDescription = null,
                                            tint = if (gender == AchourVoiceHelper.GENDER_MALE) Color(0xFF38BDF8)
                                            else if (gender == AchourVoiceHelper.GENDER_FEMALE) Color(0xFFF472B6)
                                            else Color(0xFF94A3B8),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = voice.locale?.toLanguageTag().orEmpty(),
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                            Text(
                                                text = when (gender) {
                                                    AchourVoiceHelper.GENDER_MALE -> if (selectedLang == "ar") "رجالي" else "Male"
                                                    AchourVoiceHelper.GENDER_FEMALE -> if (selectedLang == "ar") "نسائي" else "Female"
                                                    else -> "Device"
                                                },
                                                color = Color(0xFFCBD5E1),
                                                fontSize = 11.sp
                                            )
                                            Text(
                                                text = if (isOffline) (if (selectedLang == "ar") "دون إنترنت" else "Offline") else "Online",
                                                color = if (isOffline) Color(0xFF34D399) else Color(0xFFFBBF24),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    IconButton(onClick = { onPreview(selectedLang, voice) }) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Preview", tint = Color(0xFF38BDF8))
                                    }

                                    Button(
                                        onClick = {
                                            onSelect(selectedLang, voice)
                                            savedVoiceName = voice.name
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isSelected) Color(0xFF10B981) else Color(0xFF0B4DA2)
                                        )
                                    ) {
                                        Text(
                                            text = if (isSelected) (if (selectedLang == "ar") "مفعّل" else "Active") else (if (selectedLang == "ar") "اختيار" else "Use"),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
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
