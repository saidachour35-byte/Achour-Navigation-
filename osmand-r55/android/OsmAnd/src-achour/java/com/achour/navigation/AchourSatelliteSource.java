package com.achour.navigation;

import androidx.annotation.NonNull;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Defines legally permissible open-data satellite / aerial imagery sources
 * that allow attribution-compliant downloading and offline storage.
 *
 * Proprietary sources such as Esri World Imagery / Google Satellite / Bing Aerial
 * are intentionally excluded because their standard terms prohibit bulk offline caching.
 */
public final class AchourSatelliteSource {

	public final String id;
	public final String displayName;
	public final String sqliteBaseName;
	public final String license;
	public final String attribution;
	public final String coverage;
	public final int minZoom;
	public final int maxZoom;
	public final int avgTileBytes;
	public final boolean usesNrwZoomOffset;
	public final boolean isTemplateCompatible;
	public final String osmandUrlTemplate;

	public AchourSatelliteSource(
			@NonNull String id,
			@NonNull String displayName,
			@NonNull String sqliteBaseName,
			@NonNull String license,
			@NonNull String attribution,
			@NonNull String coverage,
			int minZoom,
			int maxZoom,
			int avgTileBytes,
			boolean usesNrwZoomOffset,
			boolean isTemplateCompatible,
			@NonNull String osmandUrlTemplate
	) {
		this.id = id;
		this.displayName = displayName;
		this.sqliteBaseName = sqliteBaseName;
		this.license = license;
		this.attribution = attribution;
		this.coverage = coverage;
		this.minZoom = minZoom;
		this.maxZoom = maxZoom;
		this.avgTileBytes = avgTileBytes;
		this.usesNrwZoomOffset = usesNrwZoomOffset;
		this.isTemplateCompatible = isTemplateCompatible;
		this.osmandUrlTemplate = osmandUrlTemplate;
	}

	@NonNull
	public String buildTileUrl(int z, int x, int y) {
		if (usesNrwZoomOffset) {
			String matrix = String.format(Locale.US, "%02d", Math.max(0, z - 5));
			return "https://www.wmts.nrw.de/geobasis/wmts_nw_dop/tiles/nw_dop/EPSG_3857_16/"
					+ matrix + "/" + x + "/" + y;
		}
		return osmandUrlTemplate
				.replace("{0}", String.valueOf(z))
				.replace("{1}", String.valueOf(x))
				.replace("{2}", String.valueOf(y));
	}

	public static final AchourSatelliteSource EOX_S2_2016 = new AchourSatelliteSource(
			"eox_s2_2016",
			"EOX Sentinel-2 Cloudless (2016)",
			"Achour_EOX_S2_2016",
			"CC BY 4.0",
			"Sentinel-2 cloudless - https://s2maps.eu by EOX IT Services GmbH (Contains modified Copernicus Sentinel data 2016)",
			"Global (~10m/px native up to z13)",
			0,
			13,
			18000,
			false,
			true,
			"https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/g/{0}/{2}/{1}.jpg"
	);

	public static final AchourSatelliteSource NRW_DOP = new AchourSatelliteSource(
			"nrw_dop",
			"Geobasis NRW DOP (High-Res Aerial)",
			"Achour_NRW_DOP",
			"dl-de/zero-2-0 (CC0-eq)",
			"Geobasis NRW / Land NRW - dl-de/zero-2-0",
			"North Rhine-Westphalia, Germany (z5–z19)",
			5,
			19,
			32000,
			true,
			false,
			"https://www.wmts.nrw.de/geobasis/wmts_nw_dop/tiles/nw_dop/EPSG_3857_16/{0}/{1}/{2}"
	);

	public static final AchourSatelliteSource NASA_GIBS = new AchourSatelliteSource(
			"nasa_gibs",
			"NASA GIBS MODIS True Color",
			"Achour_NASA_GIBS",
			"Public Domain (US Gov)",
			"NASA Earthdata Global Imagery Browse Services (GIBS)",
			"Global (overview up to z9)",
			0,
			9,
			19000,
			false,
			true,
			"https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/MODIS_Terra_CorrectedReflectance_TrueColor/default/2024-06-01/GoogleMapsCompatible_Level9/{0}/{2}/{1}.jpg"
	);

	@NonNull
	public static List<AchourSatelliteSource> all() {
		return Arrays.asList(NRW_DOP, EOX_S2_2016, NASA_GIBS);
	}

	@NonNull
	public static AchourSatelliteSource byId(@NonNull String id) {
		for (AchourSatelliteSource s : all()) {
			if (s.id.equals(id)) {
				return s;
			}
		}
		return EOX_S2_2016;
	}
}
