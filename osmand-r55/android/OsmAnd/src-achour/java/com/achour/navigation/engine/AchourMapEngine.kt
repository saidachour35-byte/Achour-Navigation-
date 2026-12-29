package com.achour.navigation.engine

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import net.osmand.PlatformUtil
import net.osmand.StateChangedListener
import net.osmand.data.LatLon
import net.osmand.data.PointDescription
import net.osmand.data.ValueHolder
import net.osmand.plus.AppInitEvents
import net.osmand.plus.AppInitializeListener
import net.osmand.plus.AppInitializer
import net.osmand.plus.OsmAndLocationProvider
import net.osmand.plus.OsmandApplication
import net.osmand.plus.base.MapViewTrackingUtilities
import net.osmand.plus.helpers.RestoreNavigationHelper
import net.osmand.plus.mapmarkers.MapMarker
import net.osmand.plus.mapmarkers.MapMarkersHelper.MapMarkerChangedListener
import com.achour.navigation.ui.AchourPreferences
import net.osmand.plus.render.RendererRegistry
import net.osmand.plus.routing.IRouteInformationListener
import net.osmand.plus.settings.backend.ApplicationMode
import net.osmand.plus.settings.backend.OsmandSettings
import net.osmand.plus.utils.AndroidUtils
import net.osmand.plus.views.AnimateDraggingMapThread
import net.osmand.plus.views.MapViewWithLayers
import net.osmand.plus.views.OsmandMap
import net.osmand.plus.views.OsmandMapTileView
import net.osmand.util.GeoPointParserUtil
import java.util.Locale

/**
 * Dedicated internal map, GPS, rendering, and routing lifecycle coordinator for Achour Navigation.
 *
 * Bridges OsmAnd r5.5's internal subsystems (`MapViewWithLayers`, `OsmandMap`,
 * `OsmandMapTileView`, `MapViewTrackingUtilities`, `OsmAndLocationProvider`,
 * `MapActions`, `RoutingHelper`, `RestoreNavigationHelper`) cleanly to an independent
 * `AppCompatActivity` (`AchourMainActivity`) without inheriting from `MapActivity`
 * and without inflating any OsmAnd UI/drawer/menu chrome.
 */
class AchourMapEngine(private val activity: AppCompatActivity) {

    companion object {
        private val LOG = PlatformUtil.getLog(AchourMapEngine::class.java)
    }

    val app: OsmandApplication = activity.application as OsmandApplication
    val settings: OsmandSettings = app.settings
    val mapView: OsmandMapTileView
        get() = app.osmandMap.mapView
    val trackingUtilities: MapViewTrackingUtilities
        get() = app.mapViewTrackingUtilities

    private var mapViewWithLayers: MapViewWithLayers? = null
    private var initListener: AppInitializeListener? = null
    private var renderingViewSetupListener: OsmandMap.RenderingViewSetupListener? = null
    private var restoreNavigationHelper: RestoreNavigationHelper? = null

    private var initializedRenderingOnce = false
    private var mapPositionRestoredOnce = false
    private var locationPermissionAskedThisSession = false
    private var isDestroyed = false
    private var routeListenerRegistered = false
    private var markerListenerRegistered = false
    private var settingsListenersRegistered = false

    private val applicationModeListener = StateChangedListener<ApplicationMode> { prevAppMode ->
        app.runInUIThread {
            if (isDestroyed) return@runInUIThread
            val currentMode = settings.applicationMode
            if (prevAppMode != null && currentMode != prevAppMode) {
                settings.executePreservingPrefTimestamp(prevAppMode) {
                    val rotateTarget = if (mapView.isAnimatingMapRotation) {
                        val t = mapView.animatedDraggingThread.targetRotate
                        if (t != AnimateDraggingMapThread.TARGET_NO_ROTATION.toFloat()) t else mapView.rotate
                    } else {
                        mapView.rotate
                    }
                    settings.setLastKnownMapRotation(prevAppMode, rotateTarget)
                    if (!mapView.animatedDraggingThread.isAnimating) {
                        app.osmandMap.saveLastKnownMapElevation(prevAppMode)
                    }
                }
                if (currentMode != null) {
                    AchourPreferences.syncAppearanceSettingsToMode(app, currentMode)
                }
                applyRendererSettings(refreshMapView = true)
            }
        }
    }

    private val screenOrientationListener = StateChangedListener<Int> {
        app.runInUIThread {
            if (!isDestroyed) applyScreenOrientation()
        }
    }

    private val keepScreenOnListener = StateChangedListener<Boolean> {
        app.runInUIThread {
            if (!isDestroyed) applyKeepScreenOn()
        }
    }

    private val pinchZoomListener = StateChangedListener<Boolean> { enabled ->
        app.runInUIThread {
            if (!isDestroyed && enabled != null) {
                mapView.setPinchZoomMagnificationEnabled(enabled)
            }
        }
    }

    private val routeInfoListener = object : IRouteInformationListener {
        override fun newRouteIsCalculated(newRoute: Boolean, showToast: ValueHolder<Boolean>?) {
            if (isDestroyed) return
            mapView.refreshMap()
            val rh = app.routingHelper
            if (newRoute && rh.isRoutePlanningMode && !mapView.isCarView) {
                app.runInUIThread({
                    if (!isDestroyed) fitCurrentRouteToMap()
                }, 300L)
            }
            if (settings.simulateNavigation) {
                val sim = app.locationProvider.locationSimulation
                if (newRoute && rh.isFollowingMode && !sim.isRouteAnimating) {
                    sim.startStopRouteAnimation(activity)
                }
            }
        }

        override fun routeWasCancelled() {
            if (!isDestroyed) {
                applyKeepScreenOn()
                mapView.refreshMap()
            }
        }

        override fun routeWasFinished() {
            if (!isDestroyed) {
                applyKeepScreenOn()
                mapView.refreshMap()
            }
        }
    }

    private val mapMarkerListener = object : MapMarkerChangedListener {
        override fun onMapMarkerChanged(mapMarker: MapMarker?) {
            if (!isDestroyed) mapView.refreshMap()
        }

        override fun onMapMarkersChanged() {
            if (!isDestroyed) mapView.refreshMap()
        }
    }

    fun onCreate(viewWithLayers: MapViewWithLayers, savedInstanceState: Bundle?) {
        this.mapViewWithLayers = viewWithLayers
        isDestroyed = false
        restoreNavigationHelper = RestoreNavigationHelper(app, null)

        // Ensure stale non-following routes don't linger on a fresh start.
        if ((app.routingHelper.isRouteCalculated || app.routingHelper.isRouteBeingCalculated) &&
            !app.routingHelper.isRoutePlanningMode &&
            !settings.FOLLOW_THE_ROUTE.get() &&
            app.targetPointsHelper.allPoints.isNotEmpty()
        ) {
            app.routingHelper.clearCurrentRoute(null, ArrayList())
            app.targetPointsHelper.removeAllWayPoints(false, false)
        }

        // Bind MapView to MapViewTrackingUtilities early.
        trackingUtilities.setMapView(mapView)

        if (!settings.isLastKnownMapLocation) {
            val defaultLoc = app.locationProvider.getFirstTimeRunDefaultLocation { loc ->
                if (!isDestroyed && loc != null && app.locationProvider.lastKnownLocation == null) {
                    app.runInUIThread {
                        if (!isDestroyed) {
                            mapView.setLatLon(loc.latitude, loc.longitude)
                            mapView.setIntZoom(14)
                        }
                    }
                }
            }
            trackingUtilities.setMapLinkedToLocation(true)
            if (defaultLoc != null) {
                mapView.setLatLon(defaultLoc.latitude, defaultLoc.longitude)
                mapView.setIntZoom(14)
            }
        }

        // Register AFTER MapViewWithLayers constructor so we re-attach trackingUtilities in both
        // OpenGL 3D and legacy 2D modes (OsmandMap.setupRenderingView detaches when mapActivity == null).
        val setupListener = OsmandMap.RenderingViewSetupListener {
            if (isDestroyed) return@RenderingViewSetupListener
            app.runInUIThread {
                if (!isDestroyed) {
                    reattachTrackingAndRefresh(refreshVector = true)
                }
            }
        }
        renderingViewSetupListener = setupListener
        app.osmandMap.addRenderingViewSetupListener(setupListener)

        initializeRenderingOnce()
        viewWithLayers.onCreate(savedInstanceState)
        handleIncomingIntent(activity.intent)
    }

    fun onNewIntent(intent: Intent?) {
        handleIncomingIntent(intent)
    }

    fun onStart() {
        app.notificationHelper.showNotifications()
    }

    fun onResume() {
        isDestroyed = false

        app.localeHelper.setLanguage(activity)
        applyScreenOrientation()
        applyKeepScreenOn()
        applyAudioStream()

        // Mark map screen active for NavigationService telemetry & background notifications.
        settings.MAP_ACTIVITY_ENABLED = true

        // Request location permission once per session if not yet granted, otherwise resume GPS.
        if (OsmAndLocationProvider.isLocationPermissionAvailable(activity)) {
            app.locationProvider.resumeAllUpdates()
            app.locationProvider.ensureLatestLocation()
        } else {
            if (!locationPermissionAskedThisSession) {
                locationPermissionAskedThisSession = true
                OsmAndLocationProvider.requestFineLocationPermissionIfNeeded(activity)
            }
            app.locationProvider.resumeAllUpdates()
        }

        // Restore saved camera state once (subsequent pauses/resumes keep live OpenGL camera).
        if (!mapPositionRestoredOnce && settings.isLastKnownMapLocation) {
            mapPositionRestoredOnce = true
            val l = settings.lastKnownMapLocation
            if (l != null) {
                mapView.setLatLon(l.latitude, l.longitude)
                mapView.setHeight(settings.lastKnownMapHeight)
                mapView.setZoomWithFloatPart(settings.lastKnownMapZoom, settings.lastKnownMapZoomFloatPart)
                mapView.initMapRotationByCompassMode()
            }
        }

        // Reconcile target points if navigation state diverged while in background.
        if (app.routingHelper.isFollowingMode) {
            val targetPoint = app.targetPointsHelper.pointToNavigate
            val targetLatLon = targetPoint?.latLon
            if (targetLatLon != app.routingHelper.finalLocation ||
                app.targetPointsHelper.intermediatePointsLatLonNavigation != app.routingHelper.intermediatePoints
            ) {
                app.targetPointsHelper.updateRouteAndRefresh(true)
            }
        }

        // Ensure tracking stays attached (especially after external screens or car sessions).
        reattachTrackingAndRefresh(refreshVector = true)
        mapViewWithLayers?.onResume()

        registerActiveListeners()
        app.daynightHelper.startSensorIfNeeded {
            app.runInUIThread {
                if (!isDestroyed) mapView.refreshMap(true)
            }
        }
        mapView.animatedDraggingThread.toggleAnimations()
        app.notificationHelper.refreshNotifications()
    }

    fun onPause() {
        settings.LAST_MAP_ACTIVITY_PAUSED_TIME.set(System.currentTimeMillis())
        settings.MAP_ACTIVITY_ENABLED = false

        unregisterActiveListeners()

        mapViewWithLayers?.onPause()
        app.locationProvider.pauseAllUpdates()
        app.daynightHelper.stopSensorIfNeeded()

        persistCameraState()
        mapView.animatedDraggingThread.toggleAnimations()
        app.resourceManager.interruptRendering()
    }

    fun onStop() {
        app.notificationHelper.removeNotifications(true)
    }

    fun onDestroy() {
        isDestroyed = true
        unregisterActiveListeners()

        initListener?.let { listener ->
            app.unsubscribeInitListener(listener)
            initListener = null
        }
        renderingViewSetupListener?.let { listener ->
            app.osmandMap.removeRenderingViewSetupListener(listener)
            renderingViewSetupListener = null
        }

        val carNavigationSession = app.carNavigationSession
        if (carNavigationSession == null || !carNavigationSession.hasStarted()) {
            trackingUtilities.setMapView(null)
            mapView.setView(null)
        }
        mapViewWithLayers?.onDestroy()
        mapViewWithLayers = null
    }

    fun onConfigurationChanged() {
        app.localeHelper.setLanguage(activity)
        app.notificationHelper.refreshNotifications()
    }

    fun onRequestPermissionsResult(requestCode: Int, grantResults: IntArray) {
        if (requestCode == OsmAndLocationProvider.REQUEST_LOCATION_PERMISSION &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            app.locationProvider.resumeAllUpdates()
            app.locationProvider.ensureLatestLocation()
            trackingUtilities.backToLocationImpl()
            mapView.refreshMap(true)
        }
    }

    // =========================================================================
    // Public Map & Navigation API for Achour UI & Voice Controller
    // =========================================================================

    fun currentMapCenter(): LatLon {
        return mapView.currentRotatedTileBox.centerLatLon
    }

    fun focusMapLocation(latitude: Double, longitude: Double, zoom: Int) {
        trackingUtilities.setMapLinkedToLocation(false)
        mapView.setLatLon(latitude, longitude)
        mapView.setIntZoom(zoom)
        mapView.refreshMap()
    }

    fun recenterToLocation() {
        if (!OsmAndLocationProvider.isLocationPermissionAvailable(activity)) {
            OsmAndLocationProvider.requestFineLocationPermissionIfNeeded(activity)
        } else {
            app.locationProvider.resumeAllUpdates()
            app.locationProvider.ensureLatestLocation()
        }
        trackingUtilities.backToLocationImpl()
    }

    fun cycleCompassMode() {
        trackingUtilities.requestSwitchCompassToNextMode()
    }

    fun isMapLinkedToLocation(): Boolean {
        return trackingUtilities.isMapLinkedToLocation
    }

    fun openRoutePreview(destination: LatLon, description: PointDescription) {
        val targets = app.targetPointsHelper
        targets.clearStartPoint(false)
        targets.navigateToPoint(destination, false, -1, description)
        retainUserMapStyle()
        app.osmandMap.mapActions.enterRoutePlanningModeGivenGpx(null, null, null, true, false)
    }

    fun recalculateRoute() {
        app.osmandMap.mapActions.recalculateRoute(false)
    }

    fun startNavigation() {
        AndroidUtils.requestNotificationPermissionIfNeeded(activity)
        retainUserMapStyle()
        app.osmandMap.mapActions.startNavigation()
        applyAudioStream()
        applyKeepScreenOn()
    }

    fun stopNavigation() {
        app.osmandMap.mapActions.stopNavigationWithoutConfirm()
        applyKeepScreenOn()
    }

    fun startSimulation() {
        val sim = app.locationProvider.locationSimulation
        if (sim != null && !sim.isRouteAnimating) {
            sim.startStopRouteAnimation(activity)
        }
    }

    fun stopSimulation() {
        val sim = app.locationProvider.locationSimulation
        if (sim != null && sim.isRouteAnimating) {
            sim.stop()
        }
    }

    fun isSimulationActive(): Boolean {
        val sim = app.locationProvider.locationSimulation
        return sim != null && sim.isRouteAnimating
    }

    fun updateRendererAndRefresh() {
        if (isDestroyed) return
        if (initializedRenderingOnce) {
            app.osmandMap.setupRenderingView()
        } else {
            applyRendererSettings(refreshMapView = true)
        }
    }

    fun apply3DMode(enabled: Boolean, tiltAngle: Float = AchourPreferences.getUserTiltAngle(app)) {
        val activeMode = settings.applicationMode ?: ApplicationMode.CAR
        AchourPreferences.setUserEnable3D(app, enabled)
        if (enabled && !settings.isOpenGlRendererEnabled) {
            settings.setOpenGlRendererEnabled(true)
        }
        val targetTilt = if (enabled) tiltAngle.coerceIn(20f, 65f) else 90f
        AchourPreferences.setUserTiltAngle(app, targetTilt)
        AchourPreferences.ALL_DRIVING_MODES.forEach { m ->
            runCatching { settings.setLastKnownMapElevation(m, targetTilt) }
        }
        if (enabled && !mapView.hasMapRenderer() && initializedRenderingOnce) {
            runCatching { app.osmandMap.setupRenderingView() }
        }
        runCatching { mapView.setElevationAngle(targetTilt) }
        runCatching { mapView.refreshMap(true) }
        LOG.info("Applied 3D mode=$enabled, tilt=$targetTilt, hasMapRenderer=${mapView.hasMapRenderer()}, mode=$activeMode")
    }

    /**
     * Validates and applies the selected OsmAnd map style across all driving modes.
     * Falls back safely to RendererRegistry.DEFAULT_RENDER if the requested style fails
     * to load so the map cannot become blank/black/white.
     */
    fun applyMapStyle(rendererKey: String): Boolean {
        val fallbackKey = RendererRegistry.DEFAULT_RENDER
        val rules = runCatching { app.rendererRegistry.getRenderer(rendererKey) }.getOrNull()
        val appliedKey = if (rules != null) {
            val ok = runCatching {
                app.rendererRegistry.setCurrentSelectedRender(rules)
                true
            }.getOrDefault(false)
            if (ok) rendererKey else fallbackKey
        } else {
            runCatching {
                app.rendererRegistry.getRenderer(fallbackKey)?.let {
                    app.rendererRegistry.setCurrentSelectedRender(it)
                }
            }
            fallbackKey
        }
        AchourPreferences.setUserRenderer(app, appliedKey)
        runCatching {
            mapView.updateMapSettings(true, null)
            mapView.refreshMap(true)
        }
        return appliedKey == rendererKey
    }

    private fun retainUserMapStyle() {
        val preferred = AchourPreferences.getUserRenderer(app) ?: return
        applyMapStyle(preferred)
    }

    // =========================================================================
    // Internal lifecycle & settings helpers
    // =========================================================================

    private fun initializeRenderingOnce() {
        if (app.isApplicationInitializing) {
            val listener = object : AppInitializeListener {
                override fun onProgress(init: AppInitializer, event: AppInitEvents) {
                    if (isDestroyed) return
                    if (event == AppInitEvents.NATIVE_OPEN_GL_INITIALIZED ||
                        event == AppInitEvents.NATIVE_INITIALIZED
                    ) {
                        app.runInUIThread {
                            if (!isDestroyed && !initializedRenderingOnce) {
                                initializedRenderingOnce = true
                                app.osmandMap.setupRenderingView()
                            }
                        }
                    }
                }

                override fun onFinish(init: AppInitializer) {
                    if (isDestroyed) return
                    app.runInUIThread {
                        if (isDestroyed) return@runInUIThread
                        if (!initializedRenderingOnce) {
                            initializedRenderingOnce = true
                            app.osmandMap.setupRenderingView()
                        }
                        restoreNavigationHelper?.checkRestoreRoutingMode()
                        if (app.routingHelper.isFollowingMode) {
                            AndroidUtils.requestNotificationPermissionIfNeeded(activity)
                        }
                        mapView.refreshMap(true)
                    }
                }
            }
            initListener = listener
            app.checkApplicationIsBeingInitialized(listener)
        } else {
            initializedRenderingOnce = true
            app.osmandMap.setupRenderingView()
            restoreNavigationHelper?.checkRestoreRoutingMode()
            if (app.routingHelper.isFollowingMode) {
                AndroidUtils.requestNotificationPermissionIfNeeded(activity)
            }
        }
    }

    private fun reattachTrackingAndRefresh(refreshVector: Boolean) {
        val carNavigationSession = app.carNavigationSession
        if (carNavigationSession == null || !carNavigationSession.hasStarted()) {
            trackingUtilities.setMapView(mapView)
        }
        applyRendererSettings(refreshMapView = refreshVector)
    }

    private fun applyRendererSettings(refreshMapView: Boolean) {
        try {
            app.poiFilters.loadSelectedPoiFilters()
            app.searchUICore.refreshCustomPoiFilters()
        } catch (t: Throwable) {
            LOG.warn("Failed refreshing POI filters in AchourMapEngine", t)
        }

        trackingUtilities.appModeChanged()
        mapView.setPinchZoomMagnificationEnabled(settings.ACCESSIBILITY_PINCH_ZOOM_MAGNIFICATION.get())
        mapView.updateMapSettings(false, null)
        app.osmandMap.mapLayers.updateLayers(null)
        mapView.setMapDensity(mapView.settingsMapDensity)
        applyScreenOrientation()
        if (refreshMapView) {
            mapView.refreshMap(true)
        }
    }

    private fun registerActiveListeners() {
        if (!routeListenerRegistered) {
            app.routingHelper.addListener(routeInfoListener)
            routeListenerRegistered = true
        }
        if (!markerListenerRegistered) {
            app.mapMarkersHelper.addListener(mapMarkerListener)
            markerListenerRegistered = true
        }
        if (!settingsListenersRegistered) {
            settings.APPLICATION_MODE.addListener(applicationModeListener)
            settings.MAP_SCREEN_ORIENTATION.addListener(screenOrientationListener)
            settings.USE_SYSTEM_SCREEN_TIMEOUT.addListener(keepScreenOnListener)
            settings.ACCESSIBILITY_PINCH_ZOOM_MAGNIFICATION.addListener(pinchZoomListener)
            settingsListenersRegistered = true
        }
    }

    private fun unregisterActiveListeners() {
        if (routeListenerRegistered) {
            app.routingHelper.removeListener(routeInfoListener)
            routeListenerRegistered = false
        }
        if (markerListenerRegistered) {
            app.mapMarkersHelper.removeListener(mapMarkerListener)
            markerListenerRegistered = false
        }
        if (settingsListenersRegistered) {
            settings.APPLICATION_MODE.removeListener(applicationModeListener)
            settings.MAP_SCREEN_ORIENTATION.removeListener(screenOrientationListener)
            settings.USE_SYSTEM_SCREEN_TIMEOUT.removeListener(keepScreenOnListener)
            settings.ACCESSIBILITY_PINCH_ZOOM_MAGNIFICATION.removeListener(pinchZoomListener)
            settingsListenersRegistered = false
        }
    }

    private fun persistCameraState() {
        val animatedThread = mapView.animatedDraggingThread
        if (animatedThread.isAnimating &&
            animatedThread.targetIntZoom != 0 &&
            !trackingUtilities.isMapLinkedToLocation
        ) {
            settings.setMapLocationToShow(
                animatedThread.targetLatitude,
                animatedThread.targetLongitude,
                animatedThread.targetIntZoom
            )
        }
        settings.setLastKnownMapLocation(LatLon(mapView.latitude, mapView.longitude))
        mapView.syncRotate()
        val mapRenderer = mapView.mapRenderer
        if (mapRenderer != null) {
            settings.setLastKnownMapHeight(mapRenderer.mapTargetHeightInMeters)
        }
        settings.setLastKnownMapZoom(mapView.zoom)
        settings.setLastKnownMapZoomFloatPart(mapView.zoomFloatPart)
        settings.setLastKnownMapRotation(mapView.rotate)
        settings.applicationMode?.let { mode ->
            app.osmandMap.saveLastKnownMapElevation(mode)
        }
    }

    private fun applyScreenOrientation() {
        val desired = settings.MAP_SCREEN_ORIENTATION.get()
        if (desired != null && desired != activity.requestedOrientation) {
            activity.requestedOrientation = desired
        }
    }

    private fun applyKeepScreenOn() {
        val keepScreenOn = !settings.USE_SYSTEM_SCREEN_TIMEOUT.get()
        mapViewWithLayers?.keepScreenOn = keepScreenOn
        if (keepScreenOn) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun applyAudioStream() {
        val mode = app.routingHelper.appMode ?: settings.applicationMode ?: return
        val stream = settings.AUDIO_MANAGER_STREAM.getModeValue(mode)
        if (stream != null) {
            activity.volumeControlStream = stream
        } else {
            activity.volumeControlStream = AudioManager.STREAM_MUSIC
        }
    }

    private fun fitCurrentRouteToMap() {
        val metrics = activity.resources.displayMetrics
        val isPortrait = activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        val bottomPadPx = if (isPortrait) (220 * metrics.density).toInt() else 0
        app.osmandMap.fitCurrentRouteToMap(isPortrait, bottomPadPx)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val uriString = intent?.dataString ?: return
        val parsed = try {
            GeoPointParserUtil.parse(uriString)
        } catch (t: Throwable) {
            LOG.warn("Failed parsing geo intent URI: $uriString", t)
            null
        } ?: return

        if (parsed.isGeoPoint) {
            val zoom = if (parsed.zoom > 0) parsed.zoom else 16
            val latLon = LatLon(parsed.latitude, parsed.longitude)
            val label = parsed.label?.takeIf { it.isNotBlank() }
                ?: String.format(Locale.US, "%.5f, %.5f", parsed.latitude, parsed.longitude)
            focusMapLocation(parsed.latitude, parsed.longitude, zoom)
            openRoutePreview(latLon, PointDescription(PointDescription.POINT_TYPE_LOCATION, label))
        }
    }
}
