package com.achour.navigation.ui

import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ThreeDRotation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.achour.navigation.AchourVoiceHelper
import com.achour.navigation.cars.AchourCarModels
import com.achour.navigation.cars.AchourCarSpec
import com.achour.navigation.cars.AchourCustomCarModel
import com.achour.navigation.cars.AchourPaintColor
import com.achour.navigation.cars.CarBrand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.osmand.IndexConstants
import net.osmand.plus.OsmandApplication
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private class ObjPreviewTri(
    val mat: String,
    val x0: Float, val y0: Float, val z0: Float,
    val x1: Float, val y1: Float, val z1: Float,
    val x2: Float, val y2: Float, val z2: Float,
    val nx: Float, val ny: Float, val nz: Float
)

private class ObjPreviewMesh(
    val triangles: List<ObjPreviewTri>,
    val materials: Map<String, Color>,
    val radius: Float,
    val centerY: Float
)

private enum class GarageTab { BUNDLED, CUSTOM }

class AchourCarGarageActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OsmandApplication
        AchourCarModels.installBundledModels(app)

        val prefLang = app.settings.PREFERRED_LOCALE.get()
        val lang = AchourVoiceHelper.normalizeLang(
            if (prefLang.isNullOrBlank()) Locale.getDefault().language else prefLang
        )

        setContent {
            AchourCarGarageScreen(
                app = app,
                lang = lang,
                initialModelId = AchourCarModels.getSelectedModelId(this),
                initialColorId = AchourCarModels.getSelectedColorId(this),
                onApplyBundled = { modelId, colorId ->
                    AchourCarModels.applyVehicleSelection(app, modelId, colorId)
                },
                onApplyCustom = { dirName ->
                    AchourCarModels.applyCustomModel(app, dirName)
                },
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AchourCarGarageScreen(
    app: OsmandApplication,
    lang: String,
    initialModelId: String,
    initialColorId: String,
    onApplyBundled: (String, String) -> Unit,
    onApplyCustom: (String) -> Unit,
    onBack: () -> Unit
) {
    val isCustomInit = AchourCarModels.isCustomSelection(initialModelId)
    val initialSpec = remember(initialModelId) { AchourCarModels.byId(initialModelId) }
    var activeTab by remember { mutableStateOf(if (isCustomInit) GarageTab.CUSTOM else GarageTab.BUNDLED) }
    var selectedBrand by remember { mutableStateOf(initialSpec.brand) }
    var selectedModelId by remember { mutableStateOf(if (isCustomInit) initialSpec.id else initialModelId) }
    var selectedColorId by remember { mutableStateOf(initialColorId) }
    var activeSelectionId by remember { mutableStateOf(initialModelId) }
    var activeColorId by remember { mutableStateOf(initialColorId) }
    var customModelsTick by remember { mutableIntStateOf(0) }
    var selectedCustomDir by remember {
        mutableStateOf(if (isCustomInit) initialModelId.removePrefix("custom:") else null)
    }

    var yawDeg by remember { mutableFloatStateOf(38f) }
    var pitchDeg by remember { mutableFloatStateOf(24f) }

    var pendingObjUri by remember { mutableStateOf<Uri?>(null) }
    var pendingName by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val customModels = remember(customModelsTick) { AchourCarModels.listCustomModels(app) }
    val selectedSpec = remember(selectedModelId) { AchourCarModels.byId(selectedModelId) }
    val selectedColor = remember(selectedColorId) { AchourCarModels.colorById(selectedColorId) }
    val brandModels = remember(selectedBrand) {
        AchourCarModels.ALL_MODELS.filter { it.brand == selectedBrand }
    }

    val previewMesh by produceState<ObjPreviewMesh?>(
        initialValue = null,
        key1 = activeTab,
        key2 = selectedModelId,
        key3 = selectedCustomDir
    ) {
        value = withContext(Dispatchers.IO) {
            if (activeTab == GarageTab.CUSTOM && !selectedCustomDir.isNullOrBlank()) {
                loadCustomObjPreview(app, selectedCustomDir!!)
            } else {
                loadBundledObjPreview(app, selectedModelId)
            }
        }
    }

    val objPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingObjUri = uri
            pendingName = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringAfterLast(':')
                ?.removeSuffix(".obj")
                ?.removeSuffix(".OBJ")
                .orEmpty()
            showImportDialog = true
        }
    }

    val mtlPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { mtlUri ->
        val objUri = pendingObjUri
        if (objUri != null) {
            val res = AchourCarModels.importCustomModel(app, pendingName, objUri, mtlUri)
            pendingObjUri = null
            if (res.success && res.model != null) {
                customModelsTick += 1
                selectedCustomDir = res.model.dirName
                activeTab = GarageTab.CUSTOM
                statusMessage = when (lang) {
                    "ar" -> "تم استيراد ${res.model.displayName} بنجاح."
                    "de" -> "${res.model.displayName} erfolgreich importiert."
                    "tr" -> "${res.model.displayName} başarıyla içe aktarıldı."
                    else -> "Imported ${res.model.displayName}."
                }
            } else {
                statusMessage = when (lang) {
                    "ar" -> "تعذر الاستيراد (${res.errorCode}). تأكد من وجود الرؤوس v والمتجهات vn والوجوه f."
                    "de" -> "Import fehlgeschlagen (${res.errorCode}). OBJ benötigt v, vn und f."
                    "tr" -> "İçe aktarma başarısız (${res.errorCode}). OBJ dosyası v, vn ve f içermelidir."
                    else -> "Import failed (${res.errorCode}). OBJ must include v, vn, and f."
                }
            }
        }
    }

    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 640
    val layoutDir = if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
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
                                        "ar" -> "المركبات ثلاثية الأبعاد"
                                        "de" -> "3D-Fahrzeuggarage"
                                        "tr" -> "3D Araç Garajı"
                                        else -> "3D Vehicle Garage"
                                    },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Chevrolet · Ford · Hyundai · VW · Mercedes · BMW · Audi",
                                    fontSize = 10.sp,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    )
                }
            ) { innerPadding ->
                val stageBlock: @Composable (Modifier) -> Unit = { mod ->
                    Surface(
                        color = Color(0xFF0C1526),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E3A5F)),
                        modifier = mod
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val titleText = if (activeTab == GarageTab.CUSTOM && !selectedCustomDir.isNullOrBlank()) {
                                customModels.firstOrNull { it.dirName == selectedCustomDir }?.displayName ?: selectedCustomDir!!
                            } else {
                                selectedSpec.modelName
                            }
                            val isActiveNow = if (activeTab == GarageTab.CUSTOM && !selectedCustomDir.isNullOrBlank()) {
                                activeSelectionId == "custom:$selectedCustomDir"
                            } else {
                                activeSelectionId == selectedModelId && activeColorId == selectedColorId
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = titleText,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (activeTab == GarageTab.CUSTOM) {
                                            "Custom .OBJ / .MTL"
                                        } else {
                                            "${selectedSpec.dimensionsLabel} · ${selectedSpec.grilleStyle}"
                                        },
                                        color = Color(0xFF94A3B8),
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isActiveNow) {
                                    Surface(
                                        color = Color(0xFF065F46),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = when (lang) {
                                                "ar" -> "مفعّل"
                                                "de" -> "Aktiv"
                                                "tr" -> "Etkin"
                                                else -> "Active"
                                            },
                                            color = Color(0xFFA7F3D0),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            // Interactive real-mesh 3D preview (drag to orbit 360°)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isLandscape) 180.dp else 196.dp)
                                    .background(Color(0xFF070D18), RoundedCornerShape(14.dp))
                                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                                    .pointerInput(Unit) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            yawDeg = (yawDeg + dragAmount.x * 0.65f) % 360f
                                            pitchDeg = (pitchDeg + dragAmount.y * 0.45f).coerceIn(8f, 89f)
                                        }
                                    }
                            ) {
                                val mesh = previewMesh
                                if (mesh != null) {
                                    RealObjPreviewCanvas(
                                        mesh = mesh,
                                        paintOverride = if (activeTab == GarageTab.BUNDLED) Color(selectedColor.argb) else null,
                                        yawDeg = yawDeg,
                                        pitchDeg = pitchDeg,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        color = Color(0xFF38BDF8),
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                }

                                // View-mode buttons (3D / Top-Down)
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MiniViewChip(
                                        label = "3D",
                                        selected = pitchDeg < 65f,
                                        onClick = { yawDeg = 38f; pitchDeg = 24f }
                                    )
                                    MiniViewChip(
                                        label = when (lang) { "ar" -> "من أعلى"; "de" -> "Oben"; "tr" -> "Üstten"; else -> "Top" },
                                        selected = pitchDeg >= 65f,
                                        onClick = { yawDeg = 0f; pitchDeg = 88f }
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.ThreeDRotation, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(13.dp))
                                    Text(
                                        text = when (lang) {
                                            "ar" -> "اسحب للتدوير 360° (معاينة مجسّم OBJ الفعلي)"
                                            "de" -> "Ziehen für 360°-Ansicht (echtes OBJ-Modell)"
                                            "tr" -> "360° döndürmek için sürükleyin (gerçek OBJ)"
                                            else -> "Drag to orbit 360° (live OBJ mesh)"
                                        },
                                        color = Color(0xFF64748B),
                                        fontSize = 9.5.sp
                                    )
                                }
                            }

                            // Paint colors (bundled models) + Apply button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (activeTab == GarageTab.BUNDLED) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AchourCarModels.PAINT_COLORS.forEach { paint ->
                                            val chosen = paint.id == selectedColorId
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .background(Color(paint.argb), CircleShape)
                                                    .border(
                                                        width = if (chosen) 2.5.dp else 1.dp,
                                                        color = if (chosen) Color(0xFF38BDF8) else Color(0xFF475569),
                                                        shape = CircleShape
                                                    )
                                                    .clickable { selectedColorId = paint.id },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (chosen) {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = if (paint.id == "pearl_white") Color.Black else Color.White,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.width(4.dp))
                                }

                                Button(
                                    onClick = {
                                        if (activeTab == GarageTab.CUSTOM && !selectedCustomDir.isNullOrBlank()) {
                                            onApplyCustom(selectedCustomDir!!)
                                            activeSelectionId = "custom:$selectedCustomDir"
                                        } else {
                                            onApplyBundled(selectedModelId, selectedColorId)
                                            activeSelectionId = selectedModelId
                                            activeColorId = selectedColorId
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0B4DA2)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    enabled = activeTab == GarageTab.BUNDLED || !selectedCustomDir.isNullOrBlank()
                                ) {
                                    Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when (lang) {
                                            "ar" -> "تفعيل على الخريطة"
                                            "de" -> "Auf Karte aktivieren"
                                            "tr" -> "Haritada Uygula"
                                            else -> "Apply on Map"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Honest notice about procedural OBJ vs licensed OEM CAD models & engine format
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(13.dp))
                                Text(
                                    text = when (lang) {
                                        "ar" -> "المجسّمات المدمجة تقريبية ثلاثية الأبعاد (OBJ/MTL) وليست مسحاً تصويرياً مرخصاً من الشركات. يدعم المحرك OBJ+MTL فقط (وليس GLB/glTF)، ويمكنك استيراد نماذجك المرخصة من تبويب مخصّص."
                                        "de" -> "Die eingebauten Modelle sind angenäherte 3D-OBJ/MTL-Miniaturen (keine OEM-CAD-Scans). Die Engine unterstützt OBJ+MTL (kein GLB/glTF); lizenzierte Modelle lassen sich unter Eigene importieren."
                                        "tr" -> "Dahili modeller yaklaşık 3D OBJ/MTL modelleridir (lisanslı OEM taraması değil). Motor yalnızca OBJ+MTL destekler (GLB/glTF değil); lisanslı modeller Özel sekmesinden eklenebilir."
                                        else -> "Built-in models are sculpted approximate 3D OBJ/MTL miniatures (not OEM CAD scans). The engine supports OBJ+MTL (not GLB/glTF); import licensed models via the Custom tab."
                                    },
                                    color = Color(0xFF94A3B8),
                                    fontSize = 9.5.sp,
                                    lineHeight = 12.5.sp
                                )
                            }
                        }
                    }
                }

                val listBlock: @Composable (Modifier) -> Unit = { mod ->
                    Column(
                        modifier = mod,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        statusMessage?.let { msg ->
                            Surface(
                                color = Color(0xFF132038),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(msg, color = Color(0xFFE2E8F0), fontSize = 11.sp, modifier = Modifier.padding(10.dp))
                            }
                        }

                        // Brand selector strip + Custom (.obj) tab
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CarBrand.entries.forEach { brand ->
                                val active = activeTab == GarageTab.BUNDLED && selectedBrand == brand
                                Surface(
                                    onClick = {
                                        activeTab = GarageTab.BUNDLED
                                        selectedBrand = brand
                                        if (AchourCarModels.byId(selectedModelId).brand != brand) {
                                            selectedModelId = AchourCarModels.ALL_MODELS.first { it.brand == brand }.id
                                        }
                                    },
                                    color = if (active) Color(0xFF0B4DA2) else Color(0xFF1E293B),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (active) Color(0xFF38BDF8) else Color(0xFF334155))
                                ) {
                                    Text(
                                        text = brand.displayName,
                                        color = Color.White,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            val customActive = activeTab == GarageTab.CUSTOM
                            Surface(
                                onClick = { activeTab = GarageTab.CUSTOM },
                                color = if (customActive) Color(0xFF0B4DA2) else Color(0xFF1E293B),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (customActive) Color(0xFF34D399) else Color(0xFF334155))
                            ) {
                                Text(
                                    text = when (lang) {
                                        "ar" -> "مخصّص (${customModels.size})"
                                        "de" -> "Eigene (${customModels.size})"
                                        "tr" -> "Özel (${customModels.size})"
                                        else -> "Custom (${customModels.size})"
                                    },
                                    color = Color.White,
                                    fontWeight = if (customActive) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        if (activeTab == GarageTab.BUNDLED) {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(brandModels, key = { it.id }) { spec ->
                                    BundledModelRow(
                                        spec = spec,
                                        lang = lang,
                                        isSelected = spec.id == selectedModelId,
                                        isActive = spec.id == activeSelectionId,
                                        onClick = { selectedModelId = spec.id }
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = { objPicker.launch(arrayOf("*/*")) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = when (lang) {
                                        "ar" -> "استيراد ملف سيارة (.obj + .mtl)"
                                        "de" -> "Eigenes Modell importieren (.obj + .mtl)"
                                        "tr" -> "Özel model içe aktar (.obj + .mtl)"
                                        else -> "Import Vehicle Model (.obj + .mtl)"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (customModels.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = when (lang) {
                                            "ar" -> "لا توجد موديلات مضافة بعد. يمكنك استيراد أي ملف .obj مرخص (يتطلب رؤوس v ومتجهات vn ووجوه f)."
                                            "de" -> "Noch keine eigenen Modelle. Importiere lizenzierte .obj-Dateien (mit v, vn und f)."
                                            "tr" -> "Henüz özel model yok. Lisanslı .obj dosyalarını içe aktarabilirsiniz (v, vn ve f gerekli)."
                                            else -> "No custom models imported yet. Import any licensed .obj file (with v, vn, and f)."
                                        },
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp
                                    )
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(customModels, key = { it.dirName }) { item ->
                                        CustomModelRow(
                                            item = item,
                                            isSelected = selectedCustomDir == item.dirName,
                                            isActive = activeSelectionId == "custom:${item.dirName}",
                                            onClick = { selectedCustomDir = item.dirName },
                                            onDelete = {
                                                AchourCarModels.deleteCustomModel(app, item.dirName)
                                                customModelsTick += 1
                                                if (selectedCustomDir == item.dirName) selectedCustomDir = null
                                                activeSelectionId = AchourCarModels.getSelectedModelId(app)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isLandscape) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        stageBlock(Modifier.weight(1.05f).fillMaxHeight())
                        listBlock(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        stageBlock(Modifier.fillMaxWidth())
                        listBlock(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
    }

    if (showImportDialog && pendingObjUri != null) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false; pendingObjUri = null },
            containerColor = Color(0xFF0F172A),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFCBD5E1),
            title = {
                Text(
                    when (lang) {
                        "ar" -> "تسمية الموديل وإضافة MTL"
                        "de" -> "Modellname & optionale MTL"
                        "tr" -> "Model adı ve isteğe bağlı MTL"
                        else -> "Model Name & Optional MTL"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = pendingName,
                    onValueChange = { pendingName = it },
                    singleLine = true,
                    label = { Text(when (lang) { "ar" -> "اسم الموديل"; "de" -> "Modellname"; "tr" -> "Model adı"; else -> "Model name" }) }
                )
            },
            confirmButton = {
                Button(onClick = {
                    showImportDialog = false
                    mtlPicker.launch(arrayOf("*/*"))
                }) {
                    Text(when (lang) { "ar" -> "اختيار ملف MTL"; "de" -> "MTL wählen"; "tr" -> "MTL seç"; else -> "Pick MTL" })
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showImportDialog = false
                    val objUri = pendingObjUri
                    pendingObjUri = null
                    if (objUri != null) {
                        val res = AchourCarModels.importCustomModel(app, pendingName, objUri, null)
                        if (res.success && res.model != null) {
                            customModelsTick += 1
                            selectedCustomDir = res.model.dirName
                            activeTab = GarageTab.CUSTOM
                            statusMessage = "${res.model.displayName} imported."
                        } else {
                            statusMessage = "Import failed (${res.errorCode})."
                        }
                    }
                }) {
                    Text(when (lang) { "ar" -> "تخطي MTL"; "de" -> "Ohne MTL"; "tr" -> "MTL olmadan"; else -> "Skip MTL" }, color = Color(0xFF38BDF8))
                }
            }
        )
    }
}

@Composable
private fun MiniViewChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) Color(0xFF0B4DA2) else Color(0xCC1E293B),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (selected) Color(0xFF38BDF8) else Color(0xFF475569))
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun BundledModelRow(
    spec: AchourCarSpec,
    lang: String,
    isSelected: Boolean,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val bodyLabel = when (lang) {
        "ar" -> spec.bodyClass.labelAr
        "de" -> spec.bodyClass.labelDe
        "tr" -> spec.bodyClass.labelTr
        else -> spec.bodyClass.labelEn
    }
    Surface(
        color = if (isSelected) Color(0xFF0E294B) else Color(0xFF0F172A),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isSelected) Color(0xFF38BDF8) else Color(0xFF1E293B)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Default.DirectionsCar,
                contentDescription = null,
                tint = if (isSelected) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(spec.modelName, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$bodyLabel · ${spec.dimensionsLabel}", color = Color(0xFF94A3B8), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(spec.grilleStyle, color = Color(0xFF38BDF8), fontSize = 10.sp)
            }
            if (isActive) {
                Icon(Icons.Default.Check, contentDescription = "Active", tint = Color(0xFF10B981))
            }
        }
    }
}

@Composable
private fun CustomModelRow(
    item: AchourCustomCarModel,
    isSelected: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = if (isSelected) Color(0xFF0E294B) else Color(0xFF0F172A),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isSelected) Color(0xFF34D399) else Color(0xFF1E293B)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.displayName, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${item.sizeBytes / 1024} KB · ${if (item.hasMtl) "OBJ + MTL" else "OBJ"}", color = Color(0xFF94A3B8), fontSize = 10.5.sp)
            }
            if (isActive) {
                Icon(Icons.Default.Check, contentDescription = "Active", tint = Color(0xFF10B981))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Lightweight painter's-algorithm software renderer displaying the ACTUAL Wavefront `.obj`
 * vertices, triangles, normals, and `.mtl` colors directly on Compose Canvas with zero extra libs.
 */
@Composable
private fun RealObjPreviewCanvas(
    mesh: ObjPreviewMesh,
    paintOverride: Color?,
    yawDeg: Float,
    pitchDeg: Float,
    modifier: Modifier = Modifier
) {
    val yaw = Math.toRadians(yawDeg.toDouble()).toFloat()
    val pitch = Math.toRadians(pitchDeg.toDouble()).toFloat()
    val cy = cos(yaw)
    val sy = sin(yaw)
    val cp = cos(pitch)
    val sp = sin(pitch)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val scale = min(w, h) * 0.44f / max(0.5f, mesh.radius)
        val cx = w * 0.5f
        val cyScr = h * 0.54f

        // Light vector (normalized)
        val lx = 0.40f
        val ly = 0.80f
        val lz = 0.44f

        data class Projected(val depth: Float, val sx0: Float, val sy0: Float, val sx1: Float, val sy1: Float, val sx2: Float, val sy2: Float, val color: Color)

        val projected = ArrayList<Projected>(mesh.triangles.size / 2 + 16)
        val camDist = mesh.radius * 4.5f

        for (tri in mesh.triangles) {
            fun rx(x: Float, z: Float) = x * cy + z * sy
            fun rz(x: Float, z: Float) = -x * sy + z * cy

            val y0c = tri.y0 - mesh.centerY
            val y1c = tri.y1 - mesh.centerY
            val y2c = tri.y2 - mesh.centerY

            val x0r = rx(tri.x0, tri.z0); val z0r = rz(tri.x0, tri.z0)
            val x1r = rx(tri.x1, tri.z1); val z1r = rz(tri.x1, tri.z1)
            val x2r = rx(tri.x2, tri.z2); val z2r = rz(tri.x2, tri.z2)

            val y0p = y0c * cp - z0r * sp; val z0p = y0c * sp + z0r * cp
            val y1p = y1c * cp - z1r * sp; val z1p = y1c * sp + z1r * cp
            val y2p = y2c * cp - z2r * sp; val z2p = y2c * sp + z2r * cp

            // Backface cull in screen space
            val nzr = rz(tri.nx, tri.nz)
            val nzp = tri.ny * sp + nzr * cp
            if (nzp < -0.15f) continue

            val f0 = camDist / max(0.8f, camDist - z0p)
            val f1 = camDist / max(0.8f, camDist - z1p)
            val f2 = camDist / max(0.8f, camDist - z2p)

            val sx0 = cx + x0r * scale * f0; val sy0 = cyScr - y0p * scale * f0
            val sx1 = cx + x1r * scale * f1; val sy1 = cyScr - y1p * scale * f1
            val sx2 = cx + x2r * scale * f2; val sy2 = cyScr - y2p * scale * f2

            val avgZ = (z0p + z1p + z2p) / 3f
            val baseCol = if (tri.mat == "car_paint" && paintOverride != null) {
                paintOverride
            } else {
                mesh.materials[tri.mat] ?: Color(0xFF94A3B8)
            }

            // Simple diffuse + specular matching OsmAnd's Model3D OpenGL shader feel
            val nxr = rx(tri.nx, tri.nz)
            val nyp = tri.ny * cp - nzr * sp
            val ndl = (nxr * lx + nyp * ly + nzp * lz).coerceIn(0f, 1f)
            val lit = 0.42f + ndl * 0.62f
            val spec = if (tri.mat == "car_paint" || tri.mat == "glass" || tri.mat == "chrome") {
                val hdot = ((nyp * 0.65f + nzp * 0.76f).coerceIn(0f, 1f))
                hdot * hdot * hdot * 0.28f
            } else 0f

            val r = (baseCol.red * lit + spec).coerceIn(0f, 1f)
            val g = (baseCol.green * lit + spec).coerceIn(0f, 1f)
            val b = (baseCol.blue * lit + spec).coerceIn(0f, 1f)
            projected.add(Projected(avgZ, sx0, sy0, sx1, sy1, sx2, sy2, Color(r, g, b, baseCol.alpha)))
        }

        projected.sortBy { it.depth }
        val path = Path()
        for (p in projected) {
            path.reset()
            path.moveTo(p.sx0, p.sy0)
            path.lineTo(p.sx1, p.sy1)
            path.lineTo(p.sx2, p.sy2)
            path.close()
            drawPath(path, p.color, style = Fill)
        }
    }
}

private fun loadBundledObjPreview(app: OsmandApplication, modelId: String): ObjPreviewMesh? {
    return runCatching {
        val mtlColors = app.assets.open("achour_models/$modelId/$modelId.mtl").use {
            parseMtl(BufferedReader(InputStreamReader(it)))
        }
        app.assets.open("achour_models/$modelId/$modelId.obj").use {
            parseObj(BufferedReader(InputStreamReader(it)), mtlColors)
        }
    }.getOrNull()
}

private fun loadCustomObjPreview(app: OsmandApplication, dirName: String): ObjPreviewMesh? {
    return runCatching {
        val root = app.getAppPath(IndexConstants.MODEL_3D_DIR) ?: return null
        val dir = File(root, dirName)
        val mtlFile = File(dir, "$dirName.mtl")
        val objFile = File(dir, "$dirName.obj")
        val mtlColors = if (mtlFile.exists()) mtlFile.bufferedReader().use { parseMtl(it) } else emptyMap()
        if (!objFile.exists()) return null
        objFile.bufferedReader().use { parseObj(it, mtlColors) }
    }.getOrNull()
}

private fun parseMtl(reader: BufferedReader): Map<String, Color> {
    val map = HashMap<String, Color>()
    var cur: String? = null
    reader.forEachLine { raw ->
        val line = raw.trim()
        if (line.startsWith("newmtl ")) {
            cur = line.substring(7).trim()
        } else if (cur != null && line.startsWith("Kd ")) {
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 4) {
                val r = parts[1].toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.7f
                val g = parts[2].toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.7f
                val b = parts[3].toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.7f
                map[cur!!] = Color(r, g, b, 1f)
            }
        }
    }
    return map
}

private fun parseObj(reader: BufferedReader, mtlColors: Map<String, Color>): ObjPreviewMesh {
    val vx = ArrayList<Float>(4096)
    val vy = ArrayList<Float>(4096)
    val vz = ArrayList<Float>(4096)
    val nx = ArrayList<Float>(4096)
    val ny = ArrayList<Float>(4096)
    val nz = ArrayList<Float>(4096)
    val tris = ArrayList<ObjPreviewTri>(3400)

    var curMat = "car_paint"
    var minY = Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    var maxR = 1f

    reader.forEachLine { raw ->
        val line = raw.trim()
        if (line.startsWith("v ")) {
            val p = line.split(Regex("\\s+"))
            if (p.size >= 4) {
                val x = p[1].toFloatOrNull() ?: 0f
                val y = p[2].toFloatOrNull() ?: 0f
                val z = p[3].toFloatOrNull() ?: 0f
                vx.add(x); vy.add(y); vz.add(z)
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                val r = kotlin.math.sqrt(x * x + z * z)
                if (r > maxR) maxR = r
            }
        } else if (line.startsWith("vn ")) {
            val p = line.split(Regex("\\s+"))
            if (p.size >= 4) {
                nx.add(p[1].toFloatOrNull() ?: 0f)
                ny.add(p[2].toFloatOrNull() ?: 1f)
                nz.add(p[3].toFloatOrNull() ?: 0f)
            }
        } else if (line.startsWith("usemtl ")) {
            curMat = line.substring(7).trim()
        } else if (line.startsWith("f ")) {
            val p = line.split(Regex("\\s+"))
            if (p.size >= 4) {
                fun parseIdx(tok: String): Pair<Int, Int> {
                    val s = tok.split('/')
                    val vi = (s[0].toIntOrNull() ?: 1) - 1
                    val ni = if (s.size >= 3) (s[2].toIntOrNull() ?: 1) - 1 else vi
                    return vi to ni
                }
                val (v0, n0) = parseIdx(p[1])
                val (v1, n1) = parseIdx(p[2])
                val (v2, n2) = parseIdx(p[3])
                if (v0 in vx.indices && v1 in vx.indices && v2 in vx.indices) {
                    val anx = if (n0 in nx.indices && n1 in nx.indices && n2 in nx.indices) (nx[n0] + nx[n1] + nx[n2]) / 3f else 0f
                    val any = if (n0 in ny.indices && n1 in ny.indices && n2 in ny.indices) (ny[n0] + ny[n1] + ny[n2]) / 3f else 1f
                    val anz = if (n0 in nz.indices && n1 in nz.indices && n2 in nz.indices) (nz[n0] + nz[n1] + nz[n2]) / 3f else 0f
                    tris.add(ObjPreviewTri(curMat, vx[v0], vy[v0], vz[v0], vx[v1], vy[v1], vz[v1], vx[v2], vy[v2], vz[v2], anx, any, anz))
                }
            }
        }
    }

    val centerY = if (minY < maxY) (minY + maxY) * 0.5f else 0.7f
    return ObjPreviewMesh(tris, mtlColors, maxR, centerY)
}
