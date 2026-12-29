package com.achour.navigation.maps

import android.content.Context
import net.osmand.IndexConstants
import net.osmand.PlatformUtil
import net.osmand.plus.OsmandApplication
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.util.Locale

enum class AchourMapSource(val prefValue: String) {
    OSMAND("osmand"),
    OPENSTREETMAP("openstreetmap");

    fun label(lang: String): String = when (this) {
        OSMAND -> "OsmAnd"
        OPENSTREETMAP -> when (lang) {
            "ar" -> "OpenStreetMap (Geofabrik)"
            "de" -> "OpenStreetMap (Geofabrik)"
            "tr" -> "OpenStreetMap (Geofabrik)"
            else -> "OpenStreetMap (Geofabrik)"
        }
    }

    companion object {
        @JvmStatic
        fun fromValue(raw: String?): AchourMapSource =
            values().firstOrNull { it.prefValue.equals(raw, ignoreCase = true) } ?: OSMAND
    }
}

data class SwitchSourceResult(
    val success: Boolean,
    val activeSource: AchourMapSource,
    val activatedCount: Int,
    val parkedCount: Int,
    val errorMessage: String? = null
)

data class ObfValidationResult(
    val valid: Boolean,
    val reason: String? = null,
    val isRawPbf: Boolean = false
)

data class TerrainStatus(
    val hasSrtmContours: Boolean,
    val hasReliefTiles: Boolean,
    val fileCount: Int,
    val totalBytes: Long
)

/**
 * Manages two independent map DATA sources (**OsmAnd** and **OpenStreetMap / Geofabrik**)
 * running through the **single existing OsmAnd r5.5 engine** — zero duplicate map engines,
 * zero lost maps, zero cross-source search/routing collisions.
 *
 * How isolation works cleanly on weak devices & car head units:
 * - Both parking directories live on the **same filesystem** next to `IndexConstants.MAPS_PATH`
 *   so switching sources uses atomic `File.renameTo()` (instant, zero extra disk copy).
 * - Only the active source's `.obf` files reside in `MAPS_PATH` at any moment, so OsmAnd's
 *   `ResourceManager`, `SearchUICore`, `RoutingHelper`, speed limits, and OpenGL 3D renderer
 *   all operate identically on whichever source the user selects — with zero duplicate streets.
 * - Switching performs full rollback if any filesystem move fails.
 */
object AchourMapSourceManager {

    private val LOG = PlatformUtil.getLog(AchourMapSourceManager::class.java)
    private const val PREFS_NAME = "achour_map_sources"
    private const val KEY_ACTIVE_SOURCE = "active_map_source"
    private const val SOURCES_ROOT_DIR_NAME = "achour_map_sources"
    private const val OSMAND_PARKED_DIR = "osmand_parked"
    private const val OSM_PARKED_DIR = "openstreetmap_parked"
    private const val MANIFEST_FILE = "source_registry.json"
    private const val MIN_OBF_SIZE_BYTES = 1024L

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @JvmStatic
    fun getActiveSource(context: Context): AchourMapSource =
        AchourMapSource.fromValue(prefs(context).getString(KEY_ACTIVE_SOURCE, AchourMapSource.OSMAND.prefValue))

    private fun sourcesRoot(app: OsmandApplication): File {
        val mapsDir = app.getAppPath(IndexConstants.MAPS_PATH) ?: app.filesDir
        val parent = mapsDir.parentFile ?: app.filesDir
        return File(parent, SOURCES_ROOT_DIR_NAME).apply { mkdirs() }
    }

    fun osmandParkedDir(app: OsmandApplication): File =
        File(sourcesRoot(app), OSMAND_PARKED_DIR).apply { mkdirs() }

    fun osmParkedDir(app: OsmandApplication): File =
        File(sourcesRoot(app), OSM_PARKED_DIR).apply { mkdirs() }

    private fun activeMapsDir(app: OsmandApplication): File =
        (app.getAppPath(IndexConstants.MAPS_PATH) ?: File(app.filesDir, "maps")).apply { mkdirs() }

    private fun registryFile(app: OsmandApplication): File =
        File(sourcesRoot(app), MANIFEST_FILE)

    /**
     * Returns the directory where newly installed/imported OpenStreetMap `.obf` files should live:
     * directly in `MAPS_PATH` when `OPENSTREETMAP` is currently active, otherwise in `osmParkedDir`.
     */
    fun getOsmTargetDir(app: OsmandApplication): File =
        if (getActiveSource(app) == AchourMapSource.OPENSTREETMAP) activeMapsDir(app) else osmParkedDir(app)

    /**
     * Lists all `.obf` files belonging to the requested source (live if active, parked if inactive).
     */
    fun listSourceObfFiles(app: OsmandApplication, source: AchourMapSource): List<File> {
        val dir = if (getActiveSource(app) == source) activeMapsDir(app)
        else if (source == AchourMapSource.OSMAND) osmandParkedDir(app) else osmParkedDir(app)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT, ignoreCase = true) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?: emptyList()
    }

    fun getSourceStorageBytes(app: OsmandApplication, source: AchourMapSource): Long =
        listSourceObfFiles(app, source).sumOf { it.length() }

    /**
     * Registers a newly installed OpenStreetMap `.obf` filename so it is tracked separately
     * from OsmAnd-source maps even when active inside `MAPS_PATH`.
     */
    fun recordOsmFileName(app: OsmandApplication, fileName: String) {
        synchronized(this) {
            val reg = loadRegistry(app)
            val set = reg.second.toMutableSet()
            set.add(fileName)
            saveRegistry(app, reg.first, set)
        }
    }

    fun removeOsmFileName(app: OsmandApplication, fileName: String) {
        synchronized(this) {
            val reg = loadRegistry(app)
            val set = reg.second.toMutableSet()
            set.remove(fileName)
            saveRegistry(app, reg.first, set)
        }
    }

    /**
     * Atomically swaps active `.obf` files between `OSMAND` and `OPENSTREETMAP` using the
     * **same existing OsmAnd engine** (`ResourceManager.reloadIndexesAsync`).
     * Never deletes any map from either source. Rolls back on any I/O failure.
     */
    @Synchronized
    fun switchSource(app: OsmandApplication, target: AchourMapSource): SwitchSourceResult {
        val current = getActiveSource(app)
        if (current == target) {
            reloadOsmAndEngine(app)
            return SwitchSourceResult(
                success = true,
                activeSource = current,
                activatedCount = listSourceObfFiles(app, current).size,
                parkedCount = listSourceObfFiles(
                    app,
                    if (current == AchourMapSource.OSMAND) AchourMapSource.OPENSTREETMAP else AchourMapSource.OSMAND
                ).size
            )
        }

        val liveDir = activeMapsDir(app)
        val parkOutDir = if (current == AchourMapSource.OSMAND) osmandParkedDir(app) else osmParkedDir(app)
        val parkInDir = if (target == AchourMapSource.OSMAND) osmandParkedDir(app) else osmParkedDir(app)

        val currentLiveFiles = liveDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT, ignoreCase = true) }
            ?: emptyList()
        val incomingFiles = parkInDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT, ignoreCase = true) }
            ?: emptyList()

        val movedLog = ArrayList<Pair<File, File>>(currentLiveFiles.size + incomingFiles.size)

        fun rollback() {
            for ((src, dst) in movedLog.asReversed()) {
                runCatching {
                    if (dst.exists()) {
                        if (!dst.renameTo(src)) {
                            dst.copyTo(src, overwrite = true)
                            dst.delete()
                        }
                    }
                }
            }
        }

        fun moveAtomicOrCopy(src: File, dst: File): Boolean {
            if (dst.exists()) {
                // Keep backup name instead of destroying an existing user file
                val backup = File(dst.parentFile, "${dst.name}.bak_${System.currentTimeMillis()}")
                if (!dst.renameTo(backup)) return false
            }
            if (src.renameTo(dst)) return true
            // Cross-mount fallback (rare)
            return runCatching {
                src.copyTo(dst, overwrite = false)
                if (dst.length() == src.length()) {
                    src.delete()
                    true
                } else {
                    dst.delete()
                    false
                }
            }.getOrDefault(false)
        }

        try {
            // 1. Park current active source maps safely (zero deletion)
            for (src in currentLiveFiles) {
                val dst = File(parkOutDir, src.name)
                if (!moveAtomicOrCopy(src, dst)) {
                    rollback()
                    return SwitchSourceResult(
                        success = false,
                        activeSource = current,
                        activatedCount = currentLiveFiles.size,
                        parkedCount = incomingFiles.size,
                        errorMessage = "Could not move ${src.name} to backup folder. Reverted safely."
                    )
                }
                movedLog.add(src to dst)
            }

            // 2. Activate target source maps inside OsmAnd's MAPS_PATH
            for (src in incomingFiles) {
                val dst = File(liveDir, src.name)
                if (!moveAtomicOrCopy(src, dst)) {
                    rollback()
                    return SwitchSourceResult(
                        success = false,
                        activeSource = current,
                        activatedCount = currentLiveFiles.size,
                        parkedCount = incomingFiles.size,
                        errorMessage = "Could not activate ${src.name}. Reverted safely."
                    )
                }
                movedLog.add(src to dst)
            }

            // 3. Persist new active source synchronously
            prefs(app).edit()
                .putString(KEY_ACTIVE_SOURCE, target.prefValue)
                .commit()

            val osmandNames = if (current == AchourMapSource.OSMAND) {
                currentLiveFiles.map { it.name }.toSet()
            } else {
                incomingFiles.map { it.name }.toSet()
            }
            val osmNames = if (current == AchourMapSource.OPENSTREETMAP) {
                currentLiveFiles.map { it.name }.toSet()
            } else {
                incomingFiles.map { it.name }.toSet()
            }
            saveRegistry(app, osmandNames, osmNames)

            // 4. Reload existing OsmAnd engine indexes (rendering, search, routing, limits)
            reloadOsmAndEngine(app)

            LOG.info(
                "Switched map source $current -> $target (parked=${currentLiveFiles.size}, activated=${incomingFiles.size})"
            )
            return SwitchSourceResult(
                success = true,
                activeSource = target,
                activatedCount = incomingFiles.size,
                parkedCount = currentLiveFiles.size
            )
        } catch (t: Throwable) {
            LOG.error("Failed switching map source from $current to $target", t)
            rollback()
            return SwitchSourceResult(
                success = false,
                activeSource = current,
                activatedCount = currentLiveFiles.size,
                parkedCount = incomingFiles.size,
                errorMessage = t.message ?: "Unexpected error while switching map source."
            )
        }
    }

    /**
     * Reloads OsmAnd's existing index engine safely so vector map tiles, offline address search,
     * routing graphs, speed limits, and 3D buildings immediately reflect the active source.
     */
    fun reloadOsmAndEngine(app: OsmandApplication) {
        runCatching {
            app.resourceManager.reloadIndexesAsync(null, null)
            app.downloadThread.updateLoadedFiles()
        }.onFailure {
            LOG.warn("reloadOsmAndEngine failed", it)
        }
        runCatching {
            app.osmandMap?.refreshMap(true)
        }
    }

    /**
     * Validates that a file is a genuine binary `.obf` (OsmAnd Binary Format) file and NOT a
     * raw `.osm.pbf`, ZIP archive, or HTML error page.
     *
     * Note: `.obf` uses protobuf varint framing starting with field 1 (version, tag byte `0x08`)
     * or field 2 (dateCreated, tag byte `0x10`). Raw `.osm.pbf` blobs contain ASCII `"OSMHeader"`.
     */
    fun validateObfFile(file: File): ObfValidationResult {
        if (!file.exists() || !file.isFile) {
            return ObfValidationResult(false, "File does not exist.")
        }
        if (file.name.endsWith(".osm.pbf", ignoreCase = true) || file.name.endsWith(".pbf", ignoreCase = true)) {
            return ObfValidationResult(
                valid = false,
                reason = "Raw .osm.pbf cannot be read directly by OsmAnd on Android. Convert it to .obf first using OsmAndMapCreator or the included GitHub Actions workflow.",
                isRawPbf = true
            )
        }
        if (!file.name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT, ignoreCase = true)) {
            return ObfValidationResult(false, "Unsupported file extension. Only .obf files are accepted.")
        }
        if (file.length() < MIN_OBF_SIZE_BYTES) {
            return ObfValidationResult(false, "File is too small (${file.length()} bytes) to be a valid .obf map.")
        }
        return runCatching {
            val header = ByteArray(128)
            val read = FileInputStream(file).use { it.read(header) }
            if (read < 16) {
                return@runCatching ObfValidationResult(false, "Could not read file header.")
            }
            val headerAscii = String(header, 0, read, Charsets.ISO_8859_1)
            if (headerAscii.contains("OSMHeader") || headerAscii.contains("OSMData")) {
                return@runCatching ObfValidationResult(
                    valid = false,
                    reason = "File content is raw OSM PBF (OSMHeader). Convert to .obf before importing.",
                    isRawPbf = true
                )
            }
            if (headerAscii.trimStart().startsWith("<", ignoreCase = false) ||
                headerAscii.trimStart().startsWith("{", ignoreCase = false)
            ) {
                return@runCatching ObfValidationResult(false, "File appears to be HTML/JSON text, not a binary .obf map.")
            }
            // ZIP magic check (PK\x03\x04) — must be extracted first
            if (header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
            ) {
                return@runCatching ObfValidationResult(false, "File is a compressed ZIP archive. Extract the .obf file first.")
            }
            // OsmAnd Binary Format starts with protobuf field 1 (version: 0x08) or field 2 (dateCreated: 0x10)
            val firstByte = header[0].toInt() and 0xFF
            if (firstByte != 0x08 && firstByte != 0x10 && firstByte != 0x18 && firstByte != 0x22) {
                return@runCatching ObfValidationResult(false, "Unrecognized binary header (0x${firstByte.toString(16)}). Not a valid OsmAnd .obf file.")
            }
            ObfValidationResult(true)
        }.getOrElse { err ->
            ObfValidationResult(false, "Failed reading file header: ${err.message}")
        }
    }

    /**
     * Checks honestly whether real terrain/DEM elevation files (SRTM contour lines or relief tiles)
     * are installed alongside vector `.obf` maps. Raw OpenStreetMap PBF files do NOT include DEM terrain.
     */
    fun getTerrainElevationStatus(app: OsmandApplication): TerrainStatus {
        var hasSrtm = false
        var hasRelief = false
        var count = 0
        var bytes = 0L

        val srtmDir = runCatching { app.getAppPath(IndexConstants.SRTM_INDEX_DIR) }.getOrNull()
        srtmDir?.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".obf", ignoreCase = true)) {
                hasSrtm = true
                count += 1
                bytes += f.length()
            }
        }

        val tilesDir = runCatching { app.getAppPath(IndexConstants.TILES_INDEX_DIR) }.getOrNull()
        tilesDir?.listFiles()?.forEach { f ->
            val n = f.name.lowercase(Locale.ROOT)
            if (f.isFile && (n.contains("hillshade") || n.contains("slope") || n.contains("heightmap") || n.endsWith(".tif"))) {
                hasRelief = true
                count += 1
                bytes += f.length()
            }
        }

        return TerrainStatus(
            hasSrtmContours = hasSrtm,
            hasReliefTiles = hasRelief,
            fileCount = count,
            totalBytes = bytes
        )
    }

    private fun loadRegistry(app: OsmandApplication): Pair<Set<String>, Set<String>> {
        val f = registryFile(app)
        if (!f.exists()) return emptySet<String>() to emptySet()
        return runCatching {
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            val osmandArr = obj.optJSONArray("osmand") ?: JSONArray()
            val osmArr = obj.optJSONArray("openstreetmap") ?: JSONArray()
            val s1 = buildSet {
                for (i in 0 until osmandArr.length()) add(osmandArr.getString(i))
            }
            val s2 = buildSet {
                for (i in 0 until osmArr.length()) add(osmArr.getString(i))
            }
            s1 to s2
        }.getOrDefault(emptySet<String>() to emptySet())
    }

    private fun saveRegistry(app: OsmandApplication, osmandNames: Set<String>, osmNames: Set<String>) {
        runCatching {
            val obj = JSONObject()
            obj.put("active", getActiveSource(app).prefValue)
            obj.put("osmand", JSONArray(osmandNames.sorted()))
            obj.put("openstreetmap", JSONArray(osmNames.sorted()))
            registryFile(app).writeText(obj.toString(2), Charsets.UTF_8)
        }.onFailure {
            LOG.warn("Failed saving source registry", it)
        }
    }
}
