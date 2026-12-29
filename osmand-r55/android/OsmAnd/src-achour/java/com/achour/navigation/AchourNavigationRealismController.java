package com.achour.navigation;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.achour.navigation.safety.GermanStVOCompliance;
import com.achour.navigation.ui.AchourPreferences;

import net.osmand.Location;
import net.osmand.PlatformUtil;
import net.osmand.data.ValueHolder;
import net.osmand.plus.OsmAndLocationProvider.OsmAndLocationListener;
import net.osmand.plus.OsmandApplication;
import net.osmand.plus.routing.IRouteInformationListener;
import net.osmand.plus.routing.RoutingHelper;
import net.osmand.plus.settings.backend.ApplicationMode;
import net.osmand.plus.settings.backend.OsmandSettings;
import net.osmand.plus.settings.enums.DayNightMode;
import net.osmand.plus.views.OsmandMapTileView;
import net.osmand.router.RouteSegmentResult;

import org.apache.commons.logging.Log;

/**
 * Coordinates two real OsmAnd r5.5 navigation realism behaviors for Achour Navigation:
 *  1) Automatic 3D zoom-in and camera tilt when active navigation starts
 *     (requires the `opengl` flavor APK with OsmAndCore OpenGL renderer).
 *  2) Automatic Night Mode when entering a real OSM tunnel segment
 *     (RouteDataObject.tunnel() == true), restoring the exact previous Day/Night/Auto
 *     setting upon exit (with hysteresis debounce and process-restart recovery).
 */
public final class AchourNavigationRealismController
		implements IRouteInformationListener, OsmAndLocationListener {

	private static final Log LOG = PlatformUtil.getLog(AchourNavigationRealismController.class);

	private static final String KEY_SAVED_PREV_MODE = "saved_prev_daynight_mode";
	private static final String KEY_SAVED_PREV_APP_MODE = "saved_prev_daynight_app_mode";
	private static final long TUNNEL_EXIT_DEBOUNCE_MS = 3000L;
	private static final int MIN_DRIVING_TILT_DEG = 25;
	private static final int MAX_DRIVING_TILT_DEG = 45;
	private static final int NAV_START_MIN_ZOOM = 16;

	private static volatile AchourNavigationRealismController instance;

	private final OsmandApplication app;
	private final Handler uiHandler = new Handler(Looper.getMainLooper());
	private final Runnable exitTunnelRunnable = this::restoreLightingAfterTunnel;

	private boolean started = false;
	private boolean wasFollowing = false;
	private boolean tunnelNightActive = false;
	private boolean exitRestoreScheduled = false;

	@Nullable
	private DayNightMode previousDayNightMode;
	@Nullable
	private ApplicationMode previousAppMode;

	private AchourNavigationRealismController(@NonNull OsmandApplication app) {
		this.app = app;
	}

	@NonNull
	public static AchourNavigationRealismController getInstance(@NonNull OsmandApplication app) {
		if (instance == null) {
			synchronized (AchourNavigationRealismController.class) {
				if (instance == null) {
					instance = new AchourNavigationRealismController(app);
				}
			}
		}
		return instance;
	}

	public synchronized void start() {
		if (started) {
			return;
		}
		started = true;
		recoverLightingIfKilledInTunnel();
		app.getRoutingHelper().addListener(this);
		app.getLocationProvider().addLocationListener(this);
	}

	@Override
	public void newRouteIsCalculated(boolean newRoute, ValueHolder<Boolean> showToast) {
		RoutingHelper routingHelper = app.getRoutingHelper();
		if (routingHelper.isFollowingMode()) {
			if (!wasFollowing || newRoute) {
				wasFollowing = true;
				applyAuto3dCameraForNavigation();
			}
		}
	}

	@Override
	public void routeWasCancelled() {
		wasFollowing = false;
		uiHandler.removeCallbacks(exitTunnelRunnable);
		exitRestoreScheduled = false;
		if (tunnelNightActive) {
			restoreLightingAfterTunnel();
		}
	}

	@Override
	public void routeWasFinished() {
		wasFollowing = false;
		uiHandler.removeCallbacks(exitTunnelRunnable);
		exitRestoreScheduled = false;
		if (tunnelNightActive) {
			restoreLightingAfterTunnel();
		}
	}

	@Override
	public void updateLocation(@Nullable Location location) {
		if (location != null) {
			GermanStVOCompliance.enforceOsmAndCompliance(app, location.getLatitude(), location.getLongitude());
		}
		RoutingHelper routingHelper = app.getRoutingHelper();
		boolean following = routingHelper.isFollowingMode();

		if (following && !wasFollowing) {
			wasFollowing = true;
			applyAuto3dCameraForNavigation();
		} else if (!following && wasFollowing) {
			wasFollowing = false;
			uiHandler.removeCallbacks(exitTunnelRunnable);
			exitRestoreScheduled = false;
			if (tunnelNightActive) {
				restoreLightingAfterTunnel();
			}
		}

		if (!following || !isTunnelAutoNightEnabled()) {
			if (tunnelNightActive && !isTunnelAutoNightEnabled()) {
				uiHandler.removeCallbacks(exitTunnelRunnable);
				exitRestoreScheduled = false;
				restoreLightingAfterTunnel();
			}
			return;
		}

		RouteSegmentResult currentSegment = routingHelper.getCurrentSegmentResult();
		boolean inTunnelNow = currentSegment != null
				&& currentSegment.getObject() != null
				&& currentSegment.getObject().tunnel();

		if (inTunnelNow) {
			if (exitRestoreScheduled) {
				uiHandler.removeCallbacks(exitTunnelRunnable);
				exitRestoreScheduled = false;
			}
			if (!tunnelNightActive) {
				enterTunnelNightMode();
			}
		} else if (tunnelNightActive && !exitRestoreScheduled) {
			exitRestoreScheduled = true;
			uiHandler.postDelayed(exitTunnelRunnable, TUNNEL_EXIT_DEBOUNCE_MS);
		}
	}

	private void applyAuto3dCameraForNavigation() {
		if (!isAuto3dOnNavEnabled()) {
			return;
		}
		app.runInUIThread(() -> {
			try {
				OsmandSettings settings = app.getSettings();
				OsmandMapTileView mapView = app.getOsmandMap().getMapView();
				if (mapView == null || !mapView.hasMapRenderer() || !settings.isOpenGlRendererEnabled()) {
					return;
				}
				ApplicationMode mode = settings.getApplicationMode();
				Boolean userEnable3d = AchourPreferences.INSTANCE.getUserEnable3D(app);
				boolean enable3d = userEnable3d != null ? userEnable3d : settings.ENABLE_3D_MAPS.getModeValue(mode);
				if (!enable3d) {
					return;
				}
				int configuredAngle = Math.round(AchourPreferences.INSTANCE.getUserTiltAngle(app));
				if (configuredAngle >= 85) {
					configuredAngle = settings.AUTO_ZOOM_3D_ANGLE.getModeValue(mode);
				}
				int targetTilt = Math.max(MIN_DRIVING_TILT_DEG, Math.min(MAX_DRIVING_TILT_DEG, configuredAngle));
				// Leaving DEFAULT_ELEVATION_ANGLE (90 deg flat) also activates OsmAnd's
				// continuous AUTO_ZOOM_3D_ANGLE tracking in MapViewTrackingUtilities.
				mapView.setElevationAngle(targetTilt);
				if (mapView.getZoom() < NAV_START_MIN_ZOOM) {
					mapView.setIntZoom(NAV_START_MIN_ZOOM);
				}
				mapView.refreshMap();
				LOG.info("Applied 3D driving camera tilt=" + targetTilt + "deg, zoom=" + mapView.getZoom());
			} catch (Throwable t) {
				LOG.warn("Failed to apply 3D camera on navigation start", t);
			}
		});
	}

	private void enterTunnelNightMode() {
		app.runInUIThread(() -> {
			if (tunnelNightActive) {
				return;
			}
			OsmandSettings settings = app.getSettings();
			ApplicationMode mode = settings.getApplicationMode();
			DayNightMode currentMode = settings.DAYNIGHT_MODE.getModeValue(mode);
			if (currentMode == DayNightMode.NIGHT) {
				return;
			}
			previousDayNightMode = currentMode;
			previousAppMode = mode;
			tunnelNightActive = true;

			app.getSharedPreferences(AchourBootstrap.PREFS_NAME, Context.MODE_PRIVATE)
					.edit()
					.putString(KEY_SAVED_PREV_MODE, currentMode.name())
					.putString(KEY_SAVED_PREV_APP_MODE, mode.getStringKey())
					.apply();

			settings.DAYNIGHT_MODE.setModeValue(mode, DayNightMode.NIGHT);
			app.getOsmandMap().refreshMap(true);
			LOG.info("Entered OSM tunnel segment -> switched DayNightMode to NIGHT (saved " + currentMode + ")");
		});
	}

	private void restoreLightingAfterTunnel() {
		app.runInUIThread(() -> {
			exitRestoreScheduled = false;
			if (!tunnelNightActive) {
				return;
			}
			OsmandSettings settings = app.getSettings();
			ApplicationMode modeToRestore = previousAppMode != null ? previousAppMode : settings.getApplicationMode();
			DayNightMode userSavedDayNight = AchourPreferences.INSTANCE.getUserDayNightMode(app);
			DayNightMode modeValue = userSavedDayNight != null
					? userSavedDayNight
					: (previousDayNightMode != null ? previousDayNightMode : DayNightMode.AUTO);

			settings.DAYNIGHT_MODE.setModeValue(modeToRestore, modeValue);
			tunnelNightActive = false;
			previousDayNightMode = null;
			previousAppMode = null;

			app.getSharedPreferences(AchourBootstrap.PREFS_NAME, Context.MODE_PRIVATE)
					.edit()
					.remove(KEY_SAVED_PREV_MODE)
					.remove(KEY_SAVED_PREV_APP_MODE)
					.apply();

			app.getOsmandMap().refreshMap(true);
			LOG.info("Exited OSM tunnel segment -> restored DayNightMode to " + modeValue);
		});
	}

	private void recoverLightingIfKilledInTunnel() {
		SharedPreferences prefs = app.getSharedPreferences(AchourBootstrap.PREFS_NAME, Context.MODE_PRIVATE);
		String savedMode = prefs.getString(KEY_SAVED_PREV_MODE, null);
		if (savedMode == null) {
			return;
		}
		String savedAppModeKey = prefs.getString(KEY_SAVED_PREV_APP_MODE, null);
		try {
			DayNightMode restored = DayNightMode.valueOf(savedMode);
			ApplicationMode appMode = savedAppModeKey != null
					? ApplicationMode.valueOfStringKey(savedAppModeKey, ApplicationMode.CAR)
					: app.getSettings().getApplicationMode();
			app.getSettings().DAYNIGHT_MODE.setModeValue(appMode, restored);
		} catch (IllegalArgumentException ignored) {
			// Ignore invalid persisted enum value
		}
		prefs.edit()
				.remove(KEY_SAVED_PREV_MODE)
				.remove(KEY_SAVED_PREV_APP_MODE)
				.apply();
	}

	private boolean isAuto3dOnNavEnabled() {
		return app.getSharedPreferences(AchourBootstrap.PREFS_NAME, Context.MODE_PRIVATE)
				.getBoolean(AchourBootstrap.KEY_AUTO_3D_ON_NAV, true);
	}

	private boolean isTunnelAutoNightEnabled() {
		return app.getSharedPreferences(AchourBootstrap.PREFS_NAME, Context.MODE_PRIVATE)
				.getBoolean(AchourBootstrap.KEY_TUNNEL_AUTO_NIGHT, true);
	}
}
