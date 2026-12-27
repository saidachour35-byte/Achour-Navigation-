package com.achour.navigation.cars

import android.content.Context
import android.graphics.Color
import net.osmand.IndexConstants
import net.osmand.PlatformUtil
import net.osmand.plus.OsmandApplication
import net.osmand.plus.settings.backend.ApplicationMode
import java.io.File
import java.util.Locale

enum class CarBrand(val displayName: String) {
    CHEVROLET("Chevrolet"),
    BMW("BMW"),
    FORD("Ford")
}

enum class BodyClass(
    val labelEn: String,
    val labelDe: String,
    val labelAr: String,
    val labelTr: String
) {
    COMPACT_HATCH("City Hatchback", "Kleinwagen", "هاتشباك مدمجة", "Şehir Hatchback"),
    SEDAN("Sport Sedan", "Limousine", "سيدان رياضية", "Spor Sedan"),
    SUV("3D SUV", "SUV / Geländewagen", "دفع رباعي SUV", "SUV"),
    MPV("Family MPV", "Familien-Van (MPV)", "فان عائلية MPV", "Aile MPV"),
    FASTBACK("Touring Sedan", "Reiselimousine", "سيدان سياحية", "Touring Sedan")
}

data class AchourCarSpec(
    val id: String,
    val brand: CarBrand,
    val modelName: String,
    val bodyClass: BodyClass,
    val dimensionsLabel: String,
    val grilleStyle: String,
    val lengthRatio: Float,
    val widthRatio: Float,
    val roofRatio: Float,
    val hasRoofRails: Boolean,
    val isHatchOrSuv: Boolean
)

data class AchourPaintColor(
    val id: String,
    val nameEn: String,
    val nameDe: String,
    val nameAr: String,
    val nameTr: String,
    val argb: Int,
    val r: Float,
    val g: Float,
    val b: Float
)

object AchourCarModels {
    private val LOG = PlatformUtil.getLog(AchourCarModels::class.java)

    private const val PREFS_NAME = "achour_car_prefs"
    private const val KEY_MODEL_ID = "selected_car_model"
    private const val KEY_COLOR_ID = "selected_car_color"
    private const val KEY_ASSETS_VERSION = "bundled_models_version"
    private const val ASSETS_VERSION = 1

    val ALL_MODELS: List<AchourCarSpec> = listOf(
        // Chevrolet
        AchourCarSpec(
            id = "achour_chev_spark",
            brand = CarBrand.CHEVROLET,
            modelName = "Chevrolet Spark",
            bodyClass = BodyClass.COMPACT_HATCH,
            dimensionsLabel = "3.64m · Urban Compact",
            grilleStyle = "Split Dual-Port",
            lengthRatio = 0.78f,
            widthRatio = 0.80f,
            roofRatio = 0.56f,
            hasRoofRails = false,
            isHatchOrSuv = true
        ),
        AchourCarSpec(
            id = "achour_chev_cruze",
            brand = CarBrand.CHEVROLET,
            modelName = "Chevrolet Cruze",
            bodyClass = BodyClass.SEDAN,
            dimensionsLabel = "4.66m · Fastback Sedan",
            grilleStyle = "Split Dual-Port + Bowtie",
            lengthRatio = 0.92f,
            widthRatio = 0.86f,
            roofRatio = 0.45f,
            hasRoofRails = false,
            isHatchOrSuv = false
        ),
        AchourCarSpec(
            id = "achour_chev_captiva",
            brand = CarBrand.CHEVROLET,
            modelName = "Chevrolet Captiva",
            bodyClass = BodyClass.SUV,
            dimensionsLabel = "4.71m · 7-Seat SUV",
            grilleStyle = "Wide Dual-Port + Chrome Bars",
            lengthRatio = 0.94f,
            widthRatio = 0.95f,
            roofRatio = 0.62f,
            hasRoofRails = true,
            isHatchOrSuv = true
        ),
        // BMW
        AchourCarSpec(
            id = "achour_bmw_3",
            brand = CarBrand.BMW,
            modelName = "BMW 3er (Series 3)",
            bodyClass = BodyClass.SEDAN,
            dimensionsLabel = "4.71m · Sport Sedan",
            grilleStyle = "Twin-Kidney Active Grille",
            lengthRatio = 0.92f,
            widthRatio = 0.88f,
            roofRatio = 0.44f,
            hasRoofRails = false,
            isHatchOrSuv = false
        ),
        AchourCarSpec(
            id = "achour_bmw_5",
            brand = CarBrand.BMW,
            modelName = "BMW 5er (Series 5)",
            bodyClass = BodyClass.FASTBACK,
            dimensionsLabel = "4.96m · Executive Sedan",
            grilleStyle = "Wide Chrome Twin-Kidney",
            lengthRatio = 0.98f,
            widthRatio = 0.92f,
            roofRatio = 0.46f,
            hasRoofRails = false,
            isHatchOrSuv = false
        ),
        AchourCarSpec(
            id = "achour_bmw_x5",
            brand = CarBrand.BMW,
            modelName = "BMW X5",
            bodyClass = BodyClass.SUV,
            dimensionsLabel = "4.93m · SAV Luxury SUV",
            grilleStyle = "Sculpted Twin-Kidney",
            lengthRatio = 0.97f,
            widthRatio = 0.98f,
            roofRatio = 0.63f,
            hasRoofRails = true,
            isHatchOrSuv = true
        ),
        // Ford
        AchourCarSpec(
            id = "achour_ford_focus",
            brand = CarBrand.FORD,
            modelName = "Ford Focus",
            bodyClass = BodyClass.COMPACT_HATCH,
            dimensionsLabel = "4.38m · 5-Door Hatch",
            grilleStyle = "Hexagonal Trapezoidal",
            lengthRatio = 0.86f,
            widthRatio = 0.86f,
            roofRatio = 0.54f,
            hasRoofRails = false,
            isHatchOrSuv = true
        ),
        AchourCarSpec(
            id = "achour_ford_smax",
            brand = CarBrand.FORD,
            modelName = "Ford S-MAX",
            bodyClass = BodyClass.MPV,
            dimensionsLabel = "4.80m · Sport Activity MPV",
            grilleStyle = "Hexagonal + Swept Hood",
            lengthRatio = 0.95f,
            widthRatio = 0.94f,
            roofRatio = 0.66f,
            hasRoofRails = true,
            isHatchOrSuv = true
        ),
        AchourCarSpec(
            id = "achour_ford_mondeo",
            brand = CarBrand.FORD,
            modelName = "Ford Mondeo",
            bodyClass = BodyClass.FASTBACK,
            dimensionsLabel = "4.87m · Touring Fastback",
            grilleStyle = "Kinetic Hexagonal Grille",
            lengthRatio = 0.96f,
            widthRatio = 0.90f,
            roofRatio = 0.46f,
            hasRoofRails = false,
            isHatchOrSuv = false
        )
    )

    val PAINT_COLORS: List<AchourPaintColor> = listOf(
        AchourPaintColor("achour_blue", "Achour Blue", "Achour Blau", "أزرق عاشور", "Achour Mavi", Color.rgb(3, 132, 199), 0.01f, 0.52f, 0.78f),
        AchourPaintColor("midnight_black", "Midnight Black", "Nachtschwarz", "أسود ليلي", "Gece Siyahı", Color.rgb(28, 34, 44), 0.11f, 0.13f, 0.17f),
        AchourPaintColor("pearl_white", "Pearl White", "Perlweiß", "أبيض لؤلؤي", "İnci Beyazı", Color.rgb(232, 238, 245), 0.91f, 0.93f, 0.96f),
        AchourPaintColor("crimson_red", "Crimson Red", "Karminrot", "أحمر قرمزي", "Kızıl Kırmızı", Color.rgb(198, 32, 46), 0.78f, 0.13f, 0.18f),
        AchourPaintColor("metallic_silver", "Metallic Silver", "Silber Metallic", "فضي معدني", "Metalik Gümüş", Color.rgb(154, 168, 184), 0.60f, 0.66f, 0.72f),
        AchourPaintColor("emerald_green", "Emerald Green", "Smaragdgrün", "أخضر زمردي", "Zümrüt Yeşili", Color.rgb(16, 138, 92), 0.06f, 0.54f, 0.36f)
    )

    @JvmStatic
    fun getSelectedModelId(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MODEL_ID, ALL_MODELS[3].id) ?: ALL_MODELS[3].id // Default BMW 3er
    }

    @JvmStatic
    fun getSelectedColorId(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_COLOR_ID, PAINT_COLORS[0].id) ?: PAINT_COLORS[0].id
    }

    @JvmStatic
    fun byId(modelId: String?): AchourCarSpec {
        return ALL_MODELS.firstOrNull { it.id == modelId } ?: ALL_MODELS[3]
    }

    @JvmStatic
    fun colorById(colorId: String?): AchourPaintColor {
        return PAINT_COLORS.firstOrNull { it.id == colorId } ?: PAINT_COLORS[0]
    }

    @JvmStatic
    fun installBundledModels(app: OsmandApplication) {
        try {
            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val installedVersion = prefs.getInt(KEY_ASSETS_VERSION, 0)
            val modelsRoot = app.getAppPath(IndexConstants.MODEL_3D_DIR) ?: return
            if (!modelsRoot.exists() && !modelsRoot.mkdirs()) {
                return
            }

            val assetManager = app.assets
            var allPresent = true
            for (spec in ALL_MODELS) {
                val targetDir = File(modelsRoot, spec.id)
                val objFile = File(targetDir, "${spec.id}.obj")
                val mtlFile = File(targetDir, "${spec.id}.mtl")
                val pngFile = File(targetDir, "${spec.id}.png")
                val needsCopy = installedVersion < ASSETS_VERSION ||
                    !objFile.exists() || !mtlFile.exists() || !pngFile.exists()
                if (!needsCopy) {
                    continue
                }
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    allPresent = false
                    continue
                }
                for (ext in listOf(".obj", ".mtl", ".png")) {
                    val assetPath = "achour_models/${spec.id}/${spec.id}$ext"
                    val outFile = File(targetDir, "${spec.id}$ext")
                    assetManager.open(assetPath).use { input ->
                        outFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }

            if (allPresent && installedVersion < ASSETS_VERSION) {
                prefs.edit().putInt(KEY_ASSETS_VERSION, ASSETS_VERSION).apply()
            }

            // Ensure currently selected car paint color & icon setting stay synchronized.
            val currentModelId = getSelectedModelId(app)
            val currentColorId = getSelectedColorId(app)
            writePaintColorToMtl(modelsRoot, currentModelId, colorById(currentColorId))
        } catch (t: Throwable) {
            LOG.warn("Failed installing Achour 3D vehicle models", t)
        }
    }

    @JvmStatic
    fun applyVehicleSelection(app: OsmandApplication, modelId: String, colorId: String) {
        installBundledModels(app)

        val spec = byId(modelId)
        val paint = colorById(colorId)

        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODEL_ID, spec.id)
            .putString(KEY_COLOR_ID, paint.id)
            .apply()

        val modelsRoot = app.getAppPath(IndexConstants.MODEL_3D_DIR)
        if (modelsRoot != null) {
            writePaintColorToMtl(modelsRoot, spec.id, paint)
        }

        evictCached3dModel(app, spec.id)

        val modelKey = IndexConstants.MODEL_NAME_PREFIX + spec.id
        val settings = app.settings
        settings.NAVIGATION_ICON.setModeValue(ApplicationMode.CAR, modelKey)
        settings.LOCATION_ICON.setModeValue(ApplicationMode.CAR, modelKey)
        settings.NAVIGATION_ICON.setModeValue(ApplicationMode.DEFAULT, modelKey)
        settings.LOCATION_ICON.setModeValue(ApplicationMode.DEFAULT, modelKey)
        settings.ENABLE_3D_MAPS.setModeValue(ApplicationMode.CAR, true)
        settings.ENABLE_3D_MAP_OBJECTS.setModeValue(ApplicationMode.CAR, true)

        app.runInUIThread {
            app.osmandMap?.refreshMap(true)
        }
    }

    private fun writePaintColorToMtl(modelsRoot: File, modelId: String, paint: AchourPaintColor) {
        try {
            val mtlFile = File(File(modelsRoot, modelId), "$modelId.mtl")
            if (!mtlFile.exists()) return
            val lines = mtlFile.readLines()
            val out = ArrayList<String>(lines.size + 4)
            var inCarPaint = false
            var updatedKd = false
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.startsWith("newmtl ")) {
                    inCarPaint = trimmed.equals("newmtl car_paint", ignoreCase = true)
                    out.add(line)
                } else if (inCarPaint && trimmed.startsWith("Kd ")) {
                    out.add(String.format(Locale.US, "Kd %.4f %.4f %.4f", paint.r, paint.g, paint.b))
                    updatedKd = true
                } else {
                    out.add(line)
                }
            }
            if (updatedKd) {
                mtlFile.writeText(out.joinToString("\n") + "\n")
            }
        } catch (t: Throwable) {
            LOG.warn("Could not update MTL paint color for $modelId", t)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun evictCached3dModel(app: OsmandApplication, pureModelName: String) {
        try {
            val helper = app.model3dHelper ?: return
            val cls = helper.javaClass
            runCatching {
                val cacheField = cls.getDeclaredField("modelsCache")
                cacheField.isAccessible = true
                val map = cacheField.get(helper) as? MutableMap<String, Any?>
                map?.remove(pureModelName)
            }
            runCatching {
                val failedField = cls.getDeclaredField("failedModels")
                failedField.isAccessible = true
                val set = failedField.get(helper) as? MutableSet<String>
                set?.remove(pureModelName)
            }
        } catch (t: Throwable) {
            LOG.warn("Failed evicting 3D model cache for $pureModelName", t)
        }
    }
}
