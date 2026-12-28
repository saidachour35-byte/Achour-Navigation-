package com.achour.navigation.cars

import android.content.Context
import android.graphics.Color
import android.net.Uri
import net.osmand.IndexConstants
import net.osmand.PlatformUtil
import net.osmand.plus.OsmandApplication
import net.osmand.plus.helpers.Model3dHelper
import net.osmand.plus.settings.backend.ApplicationMode
import java.io.File
import java.util.Locale

enum class CarBrand(val displayName: String) {
    CHEVROLET("Chevrolet"),
    FORD("Ford"),
    HYUNDAI("Hyundai"),
    VOLKSWAGEN("Volkswagen"),
    MERCEDES("Mercedes-Benz"),
    BMW("BMW"),
    AUDI("Audi")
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
    val hasRoofRails: Boolean
)

data class AchourCustomCarModel(
    val dirName: String,
    val displayName: String,
    val modelKey: String,
    val hasMtl: Boolean,
    val sizeBytes: Long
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

data class AchourImportResult(
    val success: Boolean,
    val model: AchourCustomCarModel? = null,
    val errorCode: String? = null
)

object AchourCarModels {
    private val LOG = PlatformUtil.getLog(AchourCarModels::class.java)

    private const val PREFS_NAME = "achour_car_prefs"
    private const val KEY_MODEL_ID = "selected_car_model"
    private const val KEY_COLOR_ID = "selected_car_color"
    private const val KEY_ASSETS_VERSION = "bundled_models_version"
    private const val KEY_CUSTOM_PREFIX = "custom:"
    // Bumped to v2 for upgraded 14-model sculpted smooth-normal OBJ catalog (no unused PNGs).
    private const val ASSETS_VERSION = 2

    val ALL_MODELS: List<AchourCarSpec> = listOf(
        // Chevrolet
        AchourCarSpec("achour_chev_spark", CarBrand.CHEVROLET, "Chevrolet Spark", BodyClass.COMPACT_HATCH, "3.64m · Urban Compact", "Split Dual-Port + Bowtie", false),
        AchourCarSpec("achour_chev_cruze", CarBrand.CHEVROLET, "Chevrolet Cruze", BodyClass.SEDAN, "4.66m · Fastback Sedan", "Split Dual-Port + Bowtie", false),
        AchourCarSpec("achour_chev_captiva", CarBrand.CHEVROLET, "Chevrolet Captiva", BodyClass.SUV, "4.71m · 7-Seat SUV", "Wide Dual-Port + Chrome Bars", true),
        // Ford
        AchourCarSpec("achour_ford_galaxy", CarBrand.FORD, "Ford Galaxy", BodyClass.MPV, "4.85m · Full-Size 7-Seat MPV", "Trapezoidal Chrome Grille", true),
        AchourCarSpec("achour_ford_smax", CarBrand.FORD, "Ford S-MAX", BodyClass.MPV, "4.80m · Sport Activity MPV", "Hexagonal + Swept Hood", true),
        AchourCarSpec("achour_ford_focus", CarBrand.FORD, "Ford Focus", BodyClass.COMPACT_HATCH, "4.38m · 5-Door Hatch", "Hexagonal Trapezoidal", false),
        AchourCarSpec("achour_ford_mondeo", CarBrand.FORD, "Ford Mondeo", BodyClass.FASTBACK, "4.87m · Touring Fastback", "Kinetic Hexagonal Grille", false),
        // Hyundai
        AchourCarSpec("achour_hyundai_tucson", CarBrand.HYUNDAI, "Hyundai Tucson", BodyClass.SUV, "4.50m · Sculpted SUV", "Parametric Grille + Wing DRLs", true),
        // Volkswagen
        AchourCarSpec("achour_vw_golf", CarBrand.VOLKSWAGEN, "Volkswagen Golf", BodyClass.COMPACT_HATCH, "4.28m · Classic Hatchback", "Slim Chrome Grille Bar", false),
        // Mercedes-Benz
        AchourCarSpec("achour_mercedes_c", CarBrand.MERCEDES, "Mercedes-Benz C-Class", BodyClass.SEDAN, "4.75m · Executive Sedan", "Single-Louvre Chrome Grille", false),
        // BMW
        AchourCarSpec("achour_bmw_3", CarBrand.BMW, "BMW 3er (Series 3)", BodyClass.SEDAN, "4.71m · Sport Sedan", "Twin-Kidney Active Grille", false),
        AchourCarSpec("achour_bmw_5", CarBrand.BMW, "BMW 5er (Series 5)", BodyClass.FASTBACK, "4.96m · Executive Sedan", "Wide Chrome Twin-Kidney", false),
        AchourCarSpec("achour_bmw_x5", CarBrand.BMW, "BMW X5", BodyClass.SUV, "4.93m · SAV Luxury SUV", "Sculpted Twin-Kidney", true),
        // Audi
        AchourCarSpec("achour_audi_a4", CarBrand.AUDI, "Audi A4", BodyClass.SEDAN, "4.76m · Sport Sedan", "Singleframe Hexagonal Grille", false)
    )

    private val BUNDLED_IDS: Set<String> = ALL_MODELS.mapTo(HashSet()) { it.id }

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
        val defaultId = ALL_MODELS.firstOrNull { it.id == "achour_bmw_3" }?.id ?: ALL_MODELS[0].id
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MODEL_ID, defaultId) ?: defaultId
    }

    @JvmStatic
    fun getSelectedColorId(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_COLOR_ID, PAINT_COLORS[0].id) ?: PAINT_COLORS[0].id
    }

    @JvmStatic
    fun isCustomSelection(modelId: String?): Boolean {
        return modelId != null && modelId.startsWith(KEY_CUSTOM_PREFIX)
    }

    @JvmStatic
    fun getActiveVehicleLabel(context: Context): String {
        val raw = getSelectedModelId(context)
        return if (isCustomSelection(raw)) {
            formatCustomName(raw.removePrefix(KEY_CUSTOM_PREFIX))
        } else {
            byId(raw).modelName
        }
    }

    @JvmStatic
    fun byId(modelId: String?): AchourCarSpec {
        return ALL_MODELS.firstOrNull { it.id == modelId }
            ?: ALL_MODELS.firstOrNull { it.id == "achour_bmw_3" }
            ?: ALL_MODELS[0]
    }

    @JvmStatic
    fun colorById(colorId: String?): AchourPaintColor {
        return PAINT_COLORS.firstOrNull { it.id == colorId } ?: PAINT_COLORS[0]
    }

    /**
     * On-demand lazy installer: copies ONLY the active selected vehicle `.obj` + `.mtl`
     * at startup (fixing the previous bug that tried to copy nonexistent `.png` files and
     * avoiding eager copying of every model into user storage).
     */
    @JvmStatic
    fun installBundledModels(app: OsmandApplication) {
        try {
            val currentModelId = getSelectedModelId(app)
            if (!isCustomSelection(currentModelId)) {
                ensureModelInstalled(app, currentModelId)
                val modelsRoot = app.getAppPath(IndexConstants.MODEL_3D_DIR)
                if (modelsRoot != null) {
                    writePaintColorToMtl(modelsRoot, currentModelId, colorById(getSelectedColorId(app)))
                }
            }
        } catch (t: Throwable) {
            LOG.warn("Failed syncing active Achour 3D vehicle model", t)
        }
    }

    @JvmStatic
    fun ensureModelInstalled(app: OsmandApplication, modelId: String): Boolean {
        if (!BUNDLED_IDS.contains(modelId)) return false
        return try {
            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val installedVersion = prefs.getInt("$KEY_ASSETS_VERSION:$modelId", 0)
            val modelsRoot = app.getAppPath(IndexConstants.MODEL_3D_DIR) ?: return false
            if (!modelsRoot.exists() && !modelsRoot.mkdirs()) return false

            val targetDir = File(modelsRoot, modelId)
            val objFile = File(targetDir, "$modelId.obj")
            val mtlFile = File(targetDir, "$modelId.mtl")
            val needsCopy = installedVersion < ASSETS_VERSION ||
                !objFile.exists() || objFile.length() == 0L ||
                !mtlFile.exists() || mtlFile.length() == 0L

            if (!needsCopy) return true
            if (!targetDir.exists() && !targetDir.mkdirs()) return false

            for (ext in listOf(".obj", ".mtl")) {
                val assetPath = "achour_models/$modelId/$modelId$ext"
                val outFile = File(targetDir, "$modelId$ext")
                app.assets.open(assetPath).use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            prefs.edit().putInt("$KEY_ASSETS_VERSION:$modelId", ASSETS_VERSION).apply()
            true
        } catch (t: Throwable) {
            LOG.warn("Failed installing 3D model $modelId", t)
            false
        }
    }

    @JvmStatic
    fun applyVehicleSelection(app: OsmandApplication, modelId: String, colorId: String) {
        val spec = byId(modelId)
        val paint = colorById(colorId)

        if (!ensureModelInstalled(app, spec.id)) {
            LOG.warn("Model ${spec.id} could not be installed before selection")
            return
        }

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
        activateModelInEngine(app, IndexConstants.MODEL_NAME_PREFIX + spec.id)
    }

    @JvmStatic
    fun applyCustomModel(app: OsmandApplication, dirName: String) {
        val modelsRoot = app.getAppPath(IndexConstants.MODEL_3D_DIR) ?: return
        val dir = File(modelsRoot, dirName)
        if (!Model3dHelper.isModelExist(dir)) return

        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODEL_ID, KEY_CUSTOM_PREFIX + dirName)
            .apply()

        evictCached3dModel(app, dirName)
        activateModelInEngine(app, IndexConstants.MODEL_NAME_PREFIX + dirName)
    }

    /**
     * Lists custom user-imported `.obj` (+ optional `.mtl`) models stored inside the
     * engine's `models/` directory so future licensed vehicles work without rebuilding the APK.
     */
    @JvmStatic
    fun listCustomModels(app: OsmandApplication): List<AchourCustomCarModel> {
        val result = ArrayList<AchourCustomCarModel>()
        val modelsRoot = app.getAppPath(IndexConstants.MODEL_3D_DIR) ?: return result
        val keys = runCatching { Model3dHelper.listModels(app) }.getOrDefault(emptyList())
        for (modelKey in keys) {
            val dirName = modelKey.removePrefix(IndexConstants.MODEL_NAME_PREFIX)
            if (BUNDLED_IDS.contains(dirName)) continue
            val dir = File(modelsRoot, dirName)
            val objFile = File(dir, "$dirName.obj")
            if (!objFile.exists()) continue
            val mtlFile = File(dir, "$dirName.mtl")
            result.add(
                AchourCustomCarModel(
                    dirName = dirName,
                    displayName = formatCustomName(dirName),
                    modelKey = modelKey,
                    hasMtl = mtlFile.exists(),
                    sizeBytes = objFile.length() + (if (mtlFile.exists()) mtlFile.length() else 0L)
                )
            )
        }
        return result.sortedBy { it.displayName.lowercase(Locale.ROOT) }
    }

    /**
     * Imports a user-provided Wavefront `.obj` (and optional `.mtl`) via Android SAF URI.
     * Validates that the `.obj` contains vertices (`v`), normals (`vn`), and faces (`f`)
     * required by OsmAnd r5.5's `ObjParser.cpp`.
     */
    @JvmStatic
    fun importCustomModel(
        app: OsmandApplication,
        rawName: String,
        objUri: Uri,
        mtlUri: Uri?
    ): AchourImportResult {
        return try {
            val sanitized = rawName.trim()
                .removeSuffix(".obj")
                .removeSuffix(".OBJ")
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9_]+"), "_")
                .trim('_')
                .ifBlank { "custom_vehicle_${System.currentTimeMillis() / 1000}" }

            if (BUNDLED_IDS.contains(sanitized)) {
                return AchourImportResult(false, errorCode = "reserved_name")
            }

            val modelsRoot = app.getAppPath(IndexConstants.MODEL_3D_DIR)
                ?: return AchourImportResult(false, errorCode = "storage_unavailable")
            val targetDir = File(modelsRoot, sanitized)
            if (!targetDir.exists() && !targetDir.mkdirs()) {
                return AchourImportResult(false, errorCode = "storage_unavailable")
            }

            val objOut = File(targetDir, "$sanitized.obj")
            app.contentResolver.openInputStream(objUri)?.use { input ->
                objOut.outputStream().use { output -> input.copyTo(output) }
            } ?: return AchourImportResult(false, errorCode = "read_failed")

            var hasV = false
            var hasVn = false
            var hasF = false
            objOut.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val t = line.trimStart()
                    if (t.startsWith("v ")) hasV = true
                    else if (t.startsWith("vn ")) hasVn = true
                    else if (t.startsWith("f ")) hasF = true
                    if (hasV && hasVn && hasF) break
                }
            }
            if (!hasV || !hasVn || !hasF) {
                objOut.delete()
                if (targetDir.listFiles().isNullOrEmpty()) targetDir.delete()
                return AchourImportResult(false, errorCode = "invalid_obj")
            }

            val mtlOut = File(targetDir, "$sanitized.mtl")
            var copiedMtl = false
            if (mtlUri != null) {
                app.contentResolver.openInputStream(mtlUri)?.use { input ->
                    mtlOut.outputStream().use { output -> input.copyTo(output) }
                    copiedMtl = mtlOut.exists() && mtlOut.length() > 0L
                }
            }
            evictCached3dModel(app, sanitized)

            val model = AchourCustomCarModel(
                dirName = sanitized,
                displayName = formatCustomName(sanitized),
                modelKey = IndexConstants.MODEL_NAME_PREFIX + sanitized,
                hasMtl = copiedMtl,
                sizeBytes = objOut.length() + (if (copiedMtl) mtlOut.length() else 0L)
            )
            AchourImportResult(true, model = model)
        } catch (t: Throwable) {
            LOG.warn("Failed importing custom 3D OBJ model", t)
            AchourImportResult(false, errorCode = "io_error")
        }
    }

    @JvmStatic
    fun deleteCustomModel(app: OsmandApplication, dirName: String): Boolean {
        if (BUNDLED_IDS.contains(dirName)) return false
        val modelsRoot = app.getAppPath(IndexConstants.MODEL_3D_DIR) ?: return false
        val dir = File(modelsRoot, dirName)
        if (!dir.exists()) return false
        evictCached3dModel(app, dirName)
        val ok = dir.deleteRecursively()
        if (ok && getSelectedModelId(app) == KEY_CUSTOM_PREFIX + dirName) {
            applyVehicleSelection(app, ALL_MODELS[0].id, getSelectedColorId(app))
        }
        return ok
    }

    private fun activateModelInEngine(app: OsmandApplication, modelKey: String) {
        val settings = app.settings
        settings.NAVIGATION_ICON.setModeValue(ApplicationMode.CAR, modelKey)
        settings.LOCATION_ICON.setModeValue(ApplicationMode.CAR, modelKey)
        settings.NAVIGATION_ICON.setModeValue(ApplicationMode.DEFAULT, modelKey)
        settings.LOCATION_ICON.setModeValue(ApplicationMode.DEFAULT, modelKey)
        settings.ENABLE_3D_MAPS.setModeValue(ApplicationMode.CAR, true)
        settings.ENABLE_3D_MAP_OBJECTS.setModeValue(ApplicationMode.CAR, true)
        // Smooth interpolated vehicle motion & rotation along GPS heading
        settings.ANIMATE_MY_LOCATION.set(true)

        app.runInUIThread {
            app.osmandMap?.refreshMap(true)
        }
    }

    private fun formatCustomName(dirName: String): String {
        return dirName.replace('_', ' ').split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }
            .ifBlank { dirName }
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
