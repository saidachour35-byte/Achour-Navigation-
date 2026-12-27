package com.achour.navigation.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.achour.navigation.AchourVoiceHelper
import com.achour.navigation.cars.AchourCarModels
import com.achour.navigation.cars.AchourCarSpec
import com.achour.navigation.cars.AchourPaintColor
import com.achour.navigation.cars.CarBrand
import net.osmand.plus.OsmandApplication
import java.util.Locale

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
                lang = lang,
                initialModelId = AchourCarModels.getSelectedModelId(this),
                initialColorId = AchourCarModels.getSelectedColorId(this),
                onApply = { modelId, colorId ->
                    AchourCarModels.applyVehicleSelection(app, modelId, colorId)
                },
                onBack = { finish() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AchourCarGarageScreen(
    lang: String,
    initialModelId: String,
    initialColorId: String,
    onApply: (String, String) -> Unit,
    onBack: () -> Unit
) {
    val initialSpec = remember(initialModelId) { AchourCarModels.byId(initialModelId) }
    var selectedBrand by remember { mutableStateOf(initialSpec.brand) }
    var selectedModelId by remember { mutableStateOf(initialModelId) }
    var selectedColorId by remember { mutableStateOf(initialColorId) }
    var activeModelId by remember { mutableStateOf(initialModelId) }
    var activeColorId by remember { mutableStateOf(initialColorId) }

    val selectedSpec = remember(selectedModelId) { AchourCarModels.byId(selectedModelId) }
    val selectedColor = remember(selectedColorId) { AchourCarModels.colorById(selectedColorId) }
    val brandModels = remember(selectedBrand) {
        AchourCarModels.ALL_MODELS.filter { it.brand == selectedBrand }
    }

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
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Chevrolet · BMW · Ford (OsmAnd 3D)",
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
                // Featured 3D Stage Card showing exact distinct geometry + brand grille
                Surface(
                    color = Color(0xFF0C1526),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E3A5F)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = selectedSpec.modelName,
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${selectedSpec.dimensionsLabel} · ${selectedSpec.grilleStyle}",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp
                                )
                            }
                            if (selectedModelId == activeModelId && selectedColorId == activeColorId) {
                                Surface(
                                    color = Color(0xFF065F46),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = when (lang) {
                                            "ar" -> "مفعّل على الخريطة"
                                            "de" -> "Auf Karte aktiv"
                                            "tr" -> "Haritada Etkin"
                                            else -> "Active on Map"
                                        },
                                        color = Color(0xFFA7F3D0),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // Custom dual-view (Top-down + Front Grille) preview distinguishing all 9 models
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(116.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CarTopDownCanvas(
                                spec = selectedSpec,
                                paint = selectedColor,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .fillMaxHeight()
                            )
                            CarFrontGrilleCanvas(
                                spec = selectedSpec,
                                paint = selectedColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }

                        // Paint color swatches
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AchourCarModels.PAINT_COLORS.forEach { paint ->
                                    val chosen = paint.id == selectedColorId
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .background(Color(paint.argb), CircleShape)
                                            .border(
                                                width = if (chosen) 2.5.dp else 1.dp,
                                                color = if (chosen) Color(0xFF38BDF8) else Color(0xFF475569),
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                selectedColorId = paint.id
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (chosen) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = if (paint.id == "pearl_white") Color.Black else Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    onApply(selectedModelId, selectedColorId)
                                    activeModelId = selectedModelId
                                    activeColorId = selectedColorId
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0B4DA2)),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = when (lang) {
                                        "ar" -> "تفعيل 3D"
                                        "de" -> "3D Übernehmen"
                                        "tr" -> "3D Uygula"
                                        else -> "Apply 3D"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Brand selector row (Chevrolet | BMW | Ford)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    CarBrand.entries.forEach { brand ->
                        val active = selectedBrand == brand
                        Button(
                            onClick = {
                                selectedBrand = brand
                                val firstForBrand = AchourCarModels.ALL_MODELS.first { it.brand == brand }
                                if (AchourCarModels.byId(selectedModelId).brand != brand) {
                                    selectedModelId = firstForBrand.id
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) Color(0xFF0B4DA2) else Color(0xFF1E293B),
                                contentColor = Color.White
                            )
                        ) {
                            Text(brand.displayName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }

                // Brand's 3 distinct models
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(brandModels, key = { it.id }) { spec ->
                        val isSelected = spec.id == selectedModelId
                        val isActive = spec.id == activeModelId
                        val bodyLabel = when (lang) {
                            "ar" -> spec.bodyClass.labelAr
                            "de" -> spec.bodyClass.labelDe
                            "tr" -> spec.bodyClass.labelTr
                            else -> spec.bodyClass.labelEn
                        }

                        Surface(
                            color = if (isSelected) Color(0xFF0E294B) else Color(0xFF0F172A),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, if (isSelected) Color(0xFF38BDF8) else Color(0xFF1E293B)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedModelId = spec.id
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CarTopDownCanvas(
                                    spec = spec,
                                    paint = if (isSelected) selectedColor else AchourCarModels.colorById(activeColorId),
                                    modifier = Modifier.size(width = 64.dp, height = 64.dp)
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = spec.modelName,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$bodyLabel · ${spec.dimensionsLabel}",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = spec.grilleStyle,
                                        color = Color(0xFF38BDF8),
                                        fontSize = 11.sp
                                    )
                                }

                                if (isActive) {
                                    Icon(Icons.Default.Check, contentDescription = "Active", tint = Color(0xFF10B981))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CarTopDownCanvas(
    spec: AchourCarSpec,
    paint: AchourPaintColor,
    modifier: Modifier = Modifier
) {
    val bodyColor = Color(paint.argb)
    Canvas(
        modifier = modifier
            .background(Color(0xFF070D18), RoundedCornerShape(14.dp))
            .padding(6.dp)
    ) {
        val w = size.width
        val h = size.height
        val carW = w * 0.42f * spec.widthRatio
        val carH = h * 0.84f * spec.lengthRatio
        val left = (w - carW) / 2f
        val top = (h - carH) / 2f

        // Ground shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.55f),
            topLeft = Offset(left + 3f, top + 4f),
            size = Size(carW, carH),
            cornerRadius = CornerRadius(carW * 0.28f, carW * 0.28f)
        )

        // Wheel arches / tires
        val tireW = carW * 0.12f
        val tireH = carH * 0.17f
        listOf(
            Offset(left - tireW * 0.35f, top + carH * 0.14f),
            Offset(left + carW - tireW * 0.65f, top + carH * 0.14f),
            Offset(left - tireW * 0.35f, top + carH * 0.70f),
            Offset(left + carW - tireW * 0.65f, top + carH * 0.70f)
        ).forEach { pos ->
            drawRoundRect(Color(0xFF111827), pos, Size(tireW, tireH), CornerRadius(4f, 4f))
        }

        // Main sculpted chassis
        drawRoundRect(
            brush = Brush.horizontalGradient(
                listOf(bodyColor.copy(alpha = 0.86f), bodyColor, bodyColor.copy(alpha = 0.82f))
            ),
            topLeft = Offset(left, top),
            size = Size(carW, carH),
            cornerRadius = CornerRadius(
                x = carW * (if (spec.isHatchOrSuv) 0.24f else 0.34f),
                y = carW * 0.32f
            )
        )

        // Side mirrors
        drawCircle(bodyColor, radius = carW * 0.08f, center = Offset(left - carW * 0.05f, top + carH * 0.32f))
        drawCircle(bodyColor, radius = carW * 0.08f, center = Offset(left + carW + carW * 0.05f, top + carH * 0.32f))

        // Windshield & cabin glass
        val glassW = carW * 0.74f
        val glassH = carH * spec.roofRatio
        val glassLeft = left + (carW - glassW) / 2f
        val glassTop = top + carH * (if (spec.isHatchOrSuv) 0.26f else 0.28f)
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(glassLeft, glassTop),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(glassW * 0.22f, glassW * 0.22f)
        )

        // Roof panel inside glass
        val roofW = glassW * 0.80f
        val roofH = glassH * (if (spec.isHatchOrSuv) 0.62f else 0.50f)
        drawRoundRect(
            color = bodyColor.copy(alpha = 0.94f),
            topLeft = Offset(glassLeft + (glassW - roofW) / 2f, glassTop + glassH * 0.22f),
            size = Size(roofW, roofH),
            cornerRadius = CornerRadius(roofW * 0.16f, roofW * 0.16f)
        )

        // SUV / MPV roof rails
        if (spec.hasRoofRails) {
            val railX1 = glassLeft + glassW * 0.10f
            val railX2 = glassLeft + glassW * 0.90f
            drawLine(Color(0xFFCBD5E1), Offset(railX1, glassTop + glassH * 0.25f), Offset(railX1, glassTop + glassH * 0.88f), strokeWidth = 2.5f)
            drawLine(Color(0xFFCBD5E1), Offset(railX2, glassTop + glassH * 0.25f), Offset(railX2, glassTop + glassH * 0.88f), strokeWidth = 2.5f)
        }

        // LED Headlights
        val hlW = carW * 0.20f
        val hlH = carH * 0.05f
        drawRoundRect(Color(0xFFFEF08A), Offset(left + carW * 0.10f, top + 2f), Size(hlW, hlH), CornerRadius(3f, 3f))
        drawRoundRect(Color(0xFFFEF08A), Offset(left + carW * 0.70f, top + 2f), Size(hlW, hlH), CornerRadius(3f, 3f))

        // LED Taillights
        drawRoundRect(Color(0xFFEF4444), Offset(left + carW * 0.10f, top + carH - hlH - 2f), Size(hlW, hlH), CornerRadius(3f, 3f))
        drawRoundRect(Color(0xFFEF4444), Offset(left + carW * 0.70f, top + carH - hlH - 2f), Size(hlW, hlH), CornerRadius(3f, 3f))
    }
}

@Composable
private fun CarFrontGrilleCanvas(
    spec: AchourCarSpec,
    paint: AchourPaintColor,
    modifier: Modifier = Modifier
) {
    val bodyColor = Color(paint.argb)
    Canvas(
        modifier = modifier
            .background(Color(0xFF070D18), RoundedCornerShape(14.dp))
            .padding(8.dp)
    ) {
        val w = size.width
        val h = size.height
        val bodyTop = h * 0.44f
        val bodyH = h * (if (spec.bodyClass.name == "SUV" || spec.bodyClass.name == "MPV") 0.42f else 0.34f)
        val bodyW = w * 0.84f * spec.widthRatio
        val left = (w - bodyW) / 2f

        // Cabin windshield front view
        val roofPath = Path().apply {
            moveTo(left + bodyW * 0.18f, bodyTop * 0.48f)
            lineTo(left + bodyW * 0.82f, bodyTop * 0.48f)
            lineTo(left + bodyW * 0.92f, bodyTop + 4f)
            lineTo(left + bodyW * 0.08f, bodyTop + 4f)
            close()
        }
        drawPath(roofPath, Color(0xFF0F172A))
        drawPath(roofPath, Color(0xFF334155), style = Stroke(width = 2f))

        // Lower front bumper
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(left, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(14f, 14f)
        )

        // Brand-distinct grille geometry
        val cx = w / 2f
        val gy = bodyTop + bodyH * 0.34f
        when (spec.brand) {
            CarBrand.BMW -> {
                // Signature BMW twin-kidney grille
                val kw = bodyW * 0.14f
                val kh = bodyH * 0.46f
                drawRoundRect(Color(0xFF0F172A), Offset(cx - kw - 3f, gy), Size(kw, kh), CornerRadius(6f, 6f))
                drawRoundRect(Color(0xFF0F172A), Offset(cx + 3f, gy), Size(kw, kh), CornerRadius(6f, 6f))
                drawRoundRect(Color(0xFFE2E8F0), Offset(cx - kw - 3f, gy), Size(kw, kh), CornerRadius(6f, 6f), style = Stroke(width = 2f))
                drawRoundRect(Color(0xFFE2E8F0), Offset(cx + 3f, gy), Size(kw, kh), CornerRadius(6f, 6f), style = Stroke(width = 2f))
            }
            CarBrand.CHEVROLET -> {
                // Split dual-port grille + gold bowtie bar
                val gw = bodyW * 0.36f
                drawRoundRect(Color(0xFF111827), Offset(cx - gw / 2f, gy), Size(gw, bodyH * 0.18f), CornerRadius(4f, 4f))
                drawRoundRect(Color(0xFF111827), Offset(cx - gw * 0.44f, gy + bodyH * 0.24f), Size(gw * 0.88f, bodyH * 0.24f), CornerRadius(5f, 5f))
                drawRoundRect(Color(0xFFEAB308), Offset(cx - gw * 0.14f, gy + bodyH * 0.08f), Size(gw * 0.28f, bodyH * 0.16f), CornerRadius(2f, 2f))
            }
            CarBrand.FORD -> {
                // Wide hexagonal trapezoidal grille + blue oval
                val gw = bodyW * 0.38f
                val gh = bodyH * 0.42f
                val hex = Path().apply {
                    moveTo(cx - gw * 0.36f, gy)
                    lineTo(cx + gw * 0.36f, gy)
                    lineTo(cx + gw * 0.50f, gy + gh * 0.5f)
                    lineTo(cx + gw * 0.36f, gy + gh)
                    lineTo(cx - gw * 0.36f, gy + gh)
                    lineTo(cx - gw * 0.50f, gy + gh * 0.5f)
                    close()
                }
                drawPath(hex, Color(0xFF111827))
                drawPath(hex, Color(0xFFCBD5E1), style = Stroke(width = 2f))
                drawOval(Color(0xFF1D4ED8), Offset(cx - gw * 0.13f, gy - bodyH * 0.16f), Size(gw * 0.26f, bodyH * 0.14f))
            }
        }

        // Headlights
        val hlW = bodyW * 0.18f
        val hlH = bodyH * 0.18f
        drawRoundRect(Color(0xFFFEF08A), Offset(left + bodyW * 0.05f, bodyTop + bodyH * 0.22f), Size(hlW, hlH), CornerRadius(6f, 6f))
        drawRoundRect(Color(0xFFFEF08A), Offset(left + bodyW * 0.77f, bodyTop + bodyH * 0.22f), Size(hlW, hlH), CornerRadius(6f, 6f))
    }
}
