package com.achour.navigation;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import com.achour.navigation.cars.AchourCarModels;
import com.achour.navigation.maps.AchourMapUpdateMonitor;
import com.achour.navigation.maps.AchourOsmGeofabrikManager;
import com.achour.navigation.safety.GermanStVOCompliance;
import com.achour.navigation.ui.AchourMapHudController;
import com.achour.navigation.ui.AchourPreferences;
import java.util.Arrays;
import java.util.Locale;
import net.osmand.PlatformUtil;
import net.osmand.SecondSplashScreenFragment;
import net.osmand.aidlapi.OsmAndCustomizationConstants;
import net.osmand.plus.OsmandApplication;
import net.osmand.plus.settings.backend.ApplicationMode;
import net.osmand.plus.settings.backend.OsmandSettings;
import net.osmand.plus.settings.enums.AutoZoomMap;
import org.apache.commons.logging.Log;

/**
 * Isolated startup bootstrap for the Achour Navigation flavor.
 * Invoked via guarded reflection from OsmandApplication.onCreate() so all other
 * upstream OsmAnd flavors remain completely unaffected.
 */
public final class AchourBootstrap {

	private static final Log LOG = PlatformUtil.getLog(AchourBootstrap.class);
	public static final String PREFS_NAME = "achour_realism_prefs";
	public static final String ONBOARDING_PREFS_NAME = "achour_onboarding";
	public static final String KEY_DEFAULTS_V1_APPLIED = "defaults_v1_applied";
	public static final String KEY_DEFAULT_LANG_DE_APPLIED = "default_lang_de_v1_applied";
	public static final String KEY_LANGUAGE_SELECTED = "language_selected";
	public static final String KEY_AUTO_3D_ON_NAV = "auto_3d_on_nav";
	public static final String KEY_TUNNEL_AUTO_NIGHT = "tunnel_auto_night";

	private static volatile boolean initialized = false;

	private AchourBootstrap() {
	}

	public static void init(@NonNull OsmandApplication app) {
		if (initialized) {
			return;
		}
		initialized = true;
		try {
			// Eliminate OsmAnd's secondary splash, welcome wizard, drawer, What's New dialog,
			// and native HUD buttons via OsmAnd's official AppCustomization API.
			SecondSplashScreenFragment.SHOW = false;
			app.getSettings().SHOW_OSMAND_WELCOME_SCREEN.set(false);
			try {
				app.getAppCustomization().setFeaturesDisabledIds(Arrays.asList(
						OsmAndCustomizationConstants.FRAGMENT_WHATS_NEW_ID,
						OsmAndCustomizationConstants.FRAGMENT_DRAWER_ID,
						OsmAndCustomizationConstants.LAYERS_HUD_ID,
						OsmAndCustomizationConstants.COMPASS_HUD_ID,
						OsmAndCustomizationConstants.QUICK_SEARCH_HUD_ID,
						OsmAndCustomizationConstants.BACK_TO_LOC_HUD_ID,
						OsmAndCustomizationConstants.MAP_3D_HUD_ID,
						OsmAndCustomizationConstants.MENU_HUD_ID,
						OsmAndCustomizationConstants.ROUTE_PLANNING_HUD_ID,
						OsmAndCustomizationConstants.ZOOM_IN_HUD_ID,
						OsmAndCustomizationConstants.ZOOM_OUT_HUD_ID,
						OsmAndCustomizationConstants.QUICK_ACTION_HUD_ID
				));
			} catch (Throwable ct) {
				LOG.warn("Failed applying OsmAnd UI feature suppression", ct);
			}

			applyOneTimeRealismDefaults(app);
			applyDefaultGermanLocaleIfUnset(app);
			ApplicationMode activeMode = app.getSettings().getApplicationMode();
			if (activeMode == null) {
				activeMode = ApplicationMode.CAR;
			}
			AchourPreferences.syncAppearanceSettingsToMode(app, activeMode);
			AchourVoiceHelper.applySavedMuteState(app);
			AchourCarModels.installBundledModels(app);
			GermanStVOCompliance.enforceOsmAndCompliance(app, null, null);
			AchourNavigationRealismController.getInstance(app).start();
			AchourMapUpdateMonitor.getInstance(app).start();
			AchourOsmGeofabrikManager.getInstance(app).startAutoUpdateMonitor();
			AchourMapHudController.register(app);
		} catch (Throwable t) {
			LOG.warn("AchourBootstrap init failed", t);
		}
	}

	private static void applyDefaultGermanLocaleIfUnset(@NonNull OsmandApplication app) {
		SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
		if (prefs.getBoolean(KEY_DEFAULT_LANG_DE_APPLIED, false)) {
			return;
		}
		SharedPreferences onboarding = app.getSharedPreferences(ONBOARDING_PREFS_NAME, Context.MODE_PRIVATE);
		OsmandSettings settings = app.getSettings();
		String currentPref = settings.PREFERRED_LOCALE.get();
		boolean userAlreadyChose = onboarding.getBoolean(KEY_LANGUAGE_SELECTED, false)
				|| (currentPref != null && !currentPref.trim().isEmpty());

		if (!userAlreadyChose) {
			settings.PREFERRED_LOCALE.set("de");
			Locale.setDefault(Locale.GERMAN);
			try {
				app.getLocaleHelper().checkPreferredLocale();
			} catch (Throwable t) {
				LOG.warn("Failed applying default German locale", t);
			}
			LOG.info("Applied default German ('de') locale on first launch.");
		}
		prefs.edit().putBoolean(KEY_DEFAULT_LANG_DE_APPLIED, true).apply();
	}

	private static void applyOneTimeRealismDefaults(@NonNull OsmandApplication app) {
		SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
		if (prefs.getBoolean(KEY_DEFAULTS_V1_APPLIED, false)) {
			return;
		}
		OsmandSettings settings = app.getSettings();

		// Enable OpenGL 3D renderer (effective on `opengl` flavor APK builds).
		if (!settings.hasOpenGlRendererChoice()) {
			settings.setOpenGlRendererEnabled(true);
		}
		settings.setOpenGlRendererDefault(true);

		// Realistic 3D terrain, buildings, and driving camera defaults for CAR profile.
		ApplicationMode car = ApplicationMode.CAR;
		settings.ENABLE_3D_MAPS.setModeValue(ApplicationMode.DEFAULT, true);
		settings.ENABLE_3D_MAPS.setModeValue(car, true);
		settings.ENABLE_3D_MAP_OBJECTS.setModeValue(car, true);
		settings.BUILDINGS_3D_VIEW_DISTANCE.setModeValue(car, 2);
		settings.AUTO_ZOOM_MAP.setModeValue(car, true);
		settings.AUTO_ZOOM_MAP_SCALE.setModeValue(car, AutoZoomMap.FAR);
		settings.AUTO_ZOOM_3D_ANGLE.setModeValue(car, 35);
		settings.AUTO_FOLLOW_ROUTE.setModeValue(car, 5);
		settings.ROTATE_MAP.setModeValue(car, OsmandSettings.ROTATE_MAP_BEARING);

		prefs.edit()
				.putBoolean(KEY_DEFAULTS_V1_APPLIED, true)
				.putBoolean(KEY_AUTO_3D_ON_NAV, true)
				.putBoolean(KEY_TUNNEL_AUTO_NIGHT, true)
				.apply();
		LOG.info("Applied one-time Achour Navigation 3D realism defaults.");
	}
}
