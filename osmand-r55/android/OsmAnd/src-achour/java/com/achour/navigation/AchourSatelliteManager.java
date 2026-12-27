package com.achour.navigation;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.StatFs;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.osmand.IndexConstants;
import net.osmand.PlatformUtil;
import net.osmand.map.TileSourceManager;
import net.osmand.map.TileSourceManager.TileSourceTemplate;
import net.osmand.plus.OsmandApplication;
import net.osmand.plus.resources.SQLiteTileSource;
import net.osmand.plus.views.OsmandMapTileView;

import org.apache.commons.logging.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Real offline satellite imagery manager backed by OsmAnd r5.5's native SQLiteTileSource
 * (`tiles/<name>.sqlitedb`) and MapLayers.updateMapSource(...).
 * Supports Standard vector map, Live Online Satellite, and verified Offline Satellite playback.
 */
public final class AchourSatelliteManager {

	private static final Log LOG = PlatformUtil.getLog(AchourSatelliteManager.class);

	public static final String PREFS_NAME = "achour_satellite_prefs";
	public static final String MODE_STANDARD = "standard";
	public static final String MODE_SATELLITE_ONLINE = "satellite_online";
	public static final String MODE_SATELLITE_OFFLINE = "satellite_offline";

	private static final String KEY_MODE = "satellite_mode";
	private static final String KEY_SOURCE = "satellite_source_id";
	private static final int MAX_SINGLE_DOWNLOAD_TILES = 8000;
	private static final int NRW_TRANSPARENT_PLACEHOLDER_BYTES = 854;
	private static final int REQUEST_TIMEOUT_MS = 12000;

	private static final ExecutorService DOWNLOAD_EXECUTOR = Executors.newSingleThreadExecutor();
	private static final AtomicBoolean CANCEL_FLAG = new AtomicBoolean(false);
	private static final AtomicBoolean DOWNLOADING = new AtomicBoolean(false);

	public interface ProgressListener {
		void onProgress(int completed, int total, long bytesSaved, @NonNull String status);
		void onFinished(boolean cancelled, int savedTiles, int skippedTiles, int failedTiles, long bytesSaved);
	}

	private AchourSatelliteManager() {
	}

	/**
	 * Registers open-source .metainfo definitions in OsmAnd's native tiles directory so
	 * users can also browse/download them directly inside OsmAnd's built-in Map Source menu.
	 */
	public static void installOpenSourceDefinitions(@NonNull OsmandApplication app) {
		try {
			File tilesDir = app.getAppPath(IndexConstants.TILES_INDEX_DIR);
			if (tilesDir == null) {
				return;
			}
			if (!tilesDir.exists() && !tilesDir.mkdirs()) {
				return;
			}
			for (AchourSatelliteSource src : AchourSatelliteSource.all()) {
				if (!src.isTemplateCompatible) {
					continue;
				}
				File dir = new File(tilesDir, src.sqliteBaseName);
				if (!dir.exists() && !dir.mkdirs()) {
					continue;
				}
				TileSourceTemplate template = new TileSourceTemplate(
						src.sqliteBaseName,
						src.osmandUrlTemplate,
						".jpg",
						src.maxZoom,
						src.minZoom,
						256,
						16,
						src.avgTileBytes
				);
				template.setExpirationTimeMinutes(60 * 24 * 30);
				TileSourceManager.createMetaInfoFile(dir, template, false);
			}
		} catch (Throwable t) {
			LOG.warn("Could not register Achour open satellite definitions", t);
		}
	}

	@NonNull
	public static String getMode(@NonNull Context context) {
		return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.getString(KEY_MODE, MODE_STANDARD);
	}

	@NonNull
	public static String getSelectedSourceId(@NonNull Context context) {
		return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
				.getString(KEY_SOURCE, AchourSatelliteSource.EOX_S2_2016.id);
	}

	public static boolean hasOfflineTiles(@NonNull OsmandApplication app, @NonNull AchourSatelliteSource source) {
		return getSavedBytes(app, source) > 0L;
	}

	public static boolean hasAnyOfflineTiles(@NonNull OsmandApplication app) {
		for (AchourSatelliteSource source : AchourSatelliteSource.all()) {
			if (hasOfflineTiles(app, source)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Applies Standard vector map, Online Satellite, or Offline Satellite (.sqlitedb) to OsmAnd.
	 * Returns false without mutating map state if MODE_SATELLITE_OFFLINE is requested when no
	 * offline .sqlitedb archive has been downloaded yet (no fake offline mode).
	 */
	public static boolean applyMode(
			@NonNull OsmandApplication app,
			@NonNull String mode,
			@NonNull String sourceId
	) {
		AchourSatelliteSource requested = AchourSatelliteSource.byId(sourceId);
		AchourSatelliteSource effective = requested;

		if (MODE_SATELLITE_OFFLINE.equals(mode)) {
			if (!hasOfflineTiles(app, requested)) {
				return false;
			}
			app.getSettings().MAP_TILE_SOURCES.set(requested.sqliteBaseName + IndexConstants.SQLITE_EXT);
			app.getSettings().MAP_ONLINE_DATA.set(true);
		} else if (MODE_SATELLITE_ONLINE.equals(mode)) {
			if (!requested.isTemplateCompatible && !hasOfflineTiles(app, requested)) {
				// NRW_DOP uses a non-standard zoom matrix URL; fall back to global EOX Sentinel-2 for online streaming.
				effective = AchourSatelliteSource.EOX_S2_2016;
			}
			app.getSettings().MAP_TILE_SOURCES.set(
					effective.isTemplateCompatible
							? effective.sqliteBaseName
							: effective.sqliteBaseName + IndexConstants.SQLITE_EXT
			);
			app.getSettings().MAP_ONLINE_DATA.set(true);
		} else {
			mode = MODE_STANDARD;
			app.getSettings().MAP_ONLINE_DATA.set(false);
		}

		SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
		prefs.edit()
				.putString(KEY_MODE, mode)
				.putString(KEY_SOURCE, effective.id)
				.apply();

		syncOsmAndMapLayers(app);
		return true;
	}

	@NonNull
	public static String toggleQuickSatellite(@NonNull OsmandApplication app) {
		String currentMode = getMode(app);
		String sourceId = getSelectedSourceId(app);
		AchourSatelliteSource source = AchourSatelliteSource.byId(sourceId);

		String nextMode;
		if (MODE_STANDARD.equals(currentMode)) {
			nextMode = hasOfflineTiles(app, source) ? MODE_SATELLITE_OFFLINE : MODE_SATELLITE_ONLINE;
		} else {
			nextMode = MODE_STANDARD;
		}
		applyMode(app, nextMode, source.id);
		return nextMode;
	}

	public static void syncOsmAndMapLayers(@NonNull OsmandApplication app) {
		app.runInUIThread(() -> {
			try {
				if (app.getOsmandMap() == null) {
					return;
				}
				OsmandMapTileView mapView = app.getOsmandMap().getMapView();
				if (mapView != null && app.getOsmandMap().getMapLayers() != null) {
					app.getOsmandMap().getMapLayers().updateMapSource(
							mapView,
							app.getSettings().MAP_TILE_SOURCES
					);
				}
				app.getOsmandMap().refreshMap(true);
			} catch (Throwable t) {
				LOG.warn("Failed updating OsmAnd raster/vector map source", t);
			}
		});
	}

	@NonNull
	public static File getSqliteFile(@NonNull OsmandApplication app, @NonNull AchourSatelliteSource source) {
		File tilesDir = app.getAppPath(IndexConstants.TILES_INDEX_DIR);
		return new File(tilesDir, source.sqliteBaseName + IndexConstants.SQLITE_EXT);
	}

	public static long getSavedBytes(@NonNull OsmandApplication app, @NonNull AchourSatelliteSource source) {
		File file = getSqliteFile(app, source);
		return file.exists() ? file.length() : 0L;
	}

	public static boolean deleteSavedArchive(@NonNull OsmandApplication app, @NonNull AchourSatelliteSource source) {
		File file = getSqliteFile(app, source);
		boolean deleted = file.exists() && file.delete();
		if (deleted && MODE_SATELLITE_OFFLINE.equals(getMode(app))
				&& source.id.equals(getSelectedSourceId(app))) {
			applyMode(app, MODE_STANDARD, source.id);
		}
		return deleted;
	}

	public static long getAvailableStorageBytes(@NonNull OsmandApplication app) {
		try {
			File dir = app.getAppPath(IndexConstants.TILES_INDEX_DIR);
			if (dir != null && !dir.exists()) {
				dir.mkdirs();
			}
			StatFs statFs = new StatFs((dir != null ? dir : app.getFilesDir()).getAbsolutePath());
			return statFs.getAvailableBytes();
		} catch (Throwable t) {
			return -1L;
		}
	}

	public static long estimateTileCount(
			double north,
			double south,
			double west,
			double east,
			int minZoom,
			int maxZoom
	) {
		long total = 0L;
		for (int z = minZoom; z <= maxZoom; z++) {
			int x1 = lonToTileX(west, z);
			int x2 = lonToTileX(east, z);
			int y1 = latToTileY(north, z);
			int y2 = latToTileY(south, z);
			int minX = Math.min(x1, x2);
			int maxX = Math.max(x1, x2);
			int minY = Math.min(y1, y2);
			int maxY = Math.max(y1, y2);
			total += (long) (maxX - minX + 1) * (long) (maxY - minY + 1);
		}
		return total;
	}

	public static long estimateBytes(@NonNull AchourSatelliteSource source, long tileCount) {
		return tileCount * (long) source.avgTileBytes;
	}

	public static boolean isDownloading() {
		return DOWNLOADING.get();
	}

	public static void cancelDownload() {
		CANCEL_FLAG.set(true);
	}

	public static void downloadRegionToSqlite(
			@NonNull OsmandApplication app,
			@NonNull AchourSatelliteSource source,
			double north,
			double south,
			double west,
			double east,
			int minZoom,
			int maxZoom,
			@Nullable ProgressListener listener
	) {
		if (!DOWNLOADING.compareAndSet(false, true)) {
			return;
		}
		CANCEL_FLAG.set(false);

		final int clampedMin = Math.max(source.minZoom, Math.min(minZoom, source.maxZoom));
		final int clampedMax = Math.max(clampedMin, Math.min(maxZoom, source.maxZoom));
		final long totalEstimated = estimateTileCount(north, south, west, east, clampedMin, clampedMax);
		final int totalTiles = (int) Math.min(totalEstimated, MAX_SINGLE_DOWNLOAD_TILES);

		DOWNLOAD_EXECUTOR.execute(() -> {
			int completed = 0;
			int saved = 0;
			int skipped = 0;
			int failed = 0;
			long bytesSaved = 0L;

			SQLiteTileSource sqlite = null;
			try {
				File dbFile = getSqliteFile(app, source);
				File parent = dbFile.getParentFile();
				if (parent != null && !parent.exists()) {
					parent.mkdirs();
				}
				sqlite = new SQLiteTileSource(app, dbFile, Collections.emptyList());
				sqlite.initDatabaseIfNeeded();

				outer:
				for (int z = clampedMin; z <= clampedMax; z++) {
					int x1 = Math.min(lonToTileX(west, z), lonToTileX(east, z));
					int x2 = Math.max(lonToTileX(west, z), lonToTileX(east, z));
					int y1 = Math.min(latToTileY(north, z), latToTileY(south, z));
					int y2 = Math.max(latToTileY(north, z), latToTileY(south, z));

					for (int x = x1; x <= x2; x++) {
						for (int y = y1; y <= y2; y++) {
							if (CANCEL_FLAG.get() || completed >= MAX_SINGLE_DOWNLOAD_TILES) {
								break outer;
							}
							completed++;
							if (sqlite.exists(x, y, z)) {
								skipped++;
								if (listener != null && (completed % 10 == 0 || completed == totalTiles)) {
									listener.onProgress(completed, totalTiles, bytesSaved, "Skipping cached tiles…");
								}
								continue;
							}

							byte[] data = fetchTileBytes(source.buildTileUrl(z, x, y));
							if (data != null && data.length > 0) {
								if (source.usesNrwZoomOffset && data.length == NRW_TRANSPARENT_PLACEHOLDER_BYTES) {
									skipped++;
								} else {
									sqlite.insertImage(x, y, z, data);
									saved++;
									bytesSaved += data.length;
								}
							} else {
								failed++;
							}

							if (listener != null && (completed % 5 == 0 || completed == totalTiles)) {
								listener.onProgress(completed, totalTiles, bytesSaved, "Downloading zoom " + z + "…");
							}
							try {
								Thread.sleep(60L);
							} catch (InterruptedException ignored) {
								CANCEL_FLAG.set(true);
								break outer;
							}
						}
					}
				}
			} catch (Throwable t) {
				LOG.error("Satellite offline download failed", t);
			} finally {
				if (sqlite != null) {
					sqlite.closeConnection();
				}
				DOWNLOADING.set(false);
				boolean cancelled = CANCEL_FLAG.get();
				if (listener != null) {
					listener.onFinished(cancelled, saved, skipped, failed, bytesSaved);
				}
			}
		});
	}

	@Nullable
	private static byte[] fetchTileBytes(@NonNull String urlStr) {
		HttpURLConnection conn = null;
		try {
			URL url = new URL(urlStr);
			conn = (HttpURLConnection) url.openConnection();
			conn.setConnectTimeout(REQUEST_TIMEOUT_MS);
			conn.setReadTimeout(REQUEST_TIMEOUT_MS);
			conn.setRequestProperty("User-Agent", "AchourNavigation/5.5 (OsmAnd fork)");
			int code = conn.getResponseCode();
			if (code != HttpURLConnection.HTTP_OK) {
				return null;
			}
			try (InputStream is = conn.getInputStream();
				 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
				byte[] buf = new byte[8192];
				int read;
				while ((read = is.read(buf)) != -1) {
					bos.write(buf, 0, read);
				}
				return bos.toByteArray();
			}
		} catch (Throwable t) {
			return null;
		} finally {
			if (conn != null) {
				conn.disconnect();
			}
		}
	}

	public static int lonToTileX(double lon, int zoom) {
		int n = 1 << zoom;
		return Math.max(0, Math.min(n - 1, (int) Math.floor((lon + 180.0) / 360.0 * n)));
	}

	public static int latToTileY(double lat, int zoom) {
		double clamped = Math.max(-85.05112878, Math.min(85.05112878, lat));
		double rad = Math.toRadians(clamped);
		int n = 1 << zoom;
		int y = (int) Math.floor((1.0 - Math.log(Math.tan(rad) + 1.0 / Math.cos(rad)) / Math.PI) / 2.0 * n);
		return Math.max(0, Math.min(n - 1, y));
	}
}
