package com.achour.navigation.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import com.achour.navigation.voice.AchourVoiceCommandController
import net.osmand.PlatformUtil
import net.osmand.SecondSplashScreenFragment
import net.osmand.plus.OsmandApplication
import net.osmand.plus.R
import net.osmand.plus.activities.MapActivity
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Safely attaches exactly ONE Jetpack Compose HUD overlay over OsmAnd's real MapActivity.
 * Guards strictly against duplicate view attachment across lifecycle events and suppresses
 * OsmAnd's duplicate SecondSplashScreenFragment without modifying upstream MapActivity.java.
 */
object AchourMapHudController : Application.ActivityLifecycleCallbacks {

    private val LOG = PlatformUtil.getLog(AchourMapHudController::class.java)
    private const val HUD_VIEW_TAG = "achour_compose_hud"
    private val registered = AtomicBoolean(false)
    private val controllers = WeakHashMap<MapActivity, AchourVoiceCommandController>()
    private val refreshTicks = WeakHashMap<MapActivity, androidx.compose.runtime.MutableIntState>()

    @JvmStatic
    fun register(app: OsmandApplication) {
        if (registered.compareAndSet(false, true)) {
            app.registerActivityLifecycleCallbacks(this)
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity is MapActivity) {
            SecondSplashScreenFragment.SHOW = false
            runCatching { activity.fragmentsHelper.dismissSecondSplashScreen() }
            attachOnce(activity)
        }
    }

    override fun onActivityStarted(activity: Activity) {
        if (activity is MapActivity) {
            SecondSplashScreenFragment.SHOW = false
            runCatching { activity.fragmentsHelper.dismissSecondSplashScreen() }
            attachOnce(activity)
        }
    }

    override fun onActivityResumed(activity: Activity) {
        if (activity is MapActivity) {
            attachOnce(activity)
            refreshTicks[activity]?.let { it.intValue += 1 }
            val controller = controllers[activity]
            if (controller != null && controller.awaitingAudioPermission) {
                val granted = ContextCompat.checkSelfPermission(
                    activity,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                controller.onPermissionResult(granted)
            }
        }
    }

    override fun onActivityPaused(activity: Activity) {
        if (activity is MapActivity) {
            controllers[activity]?.pauseForBackground()
        }
    }

    override fun onActivityStopped(activity: Activity) {
        if (activity is MapActivity) {
            controllers[activity]?.pauseForBackground()
        }
    }
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {
        if (activity is MapActivity) {
            controllers.remove(activity)?.destroy()
            refreshTicks.remove(activity)
        }
    }

    private fun attachOnce(mapActivity: MapActivity) {
        try {
            val hudContainer = mapActivity.findViewById<View>(R.id.map_hud_container) ?: return
            val mapParent = hudContainer.parent as? FrameLayout ?: return

            // Remove any unexpected duplicate overlays sharing our tag
            var existingComposeView: ComposeView? = null
            for (i in mapParent.childCount - 1 downTo 0) {
                val child = mapParent.getChildAt(i)
                if (child.tag == HUD_VIEW_TAG) {
                    if (existingComposeView == null && child is ComposeView) {
                        existingComposeView = child
                    } else {
                        mapParent.removeViewAt(i)
                    }
                }
            }
            if (existingComposeView != null) {
                return
            }

            val voiceController = controllers.getOrPut(mapActivity) {
                AchourVoiceCommandController(mapActivity)
            }
            val tickState = refreshTicks.getOrPut(mapActivity) {
                mutableIntStateOf(0)
            }

            val composeView = ComposeView(mapActivity).apply {
                tag = HUD_VIEW_TAG
                isClickable = false
                isFocusable = false
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent {
                    AchourMapHudOverlay(
                        mapActivity = mapActivity,
                        voiceController = voiceController,
                        refreshTick = tickState.intValue
                    )
                }
            }

            val params = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            mapParent.addView(composeView, params)
        } catch (t: Throwable) {
            LOG.warn("Failed attaching Achour Compose HUD onto MapActivity", t)
        }
    }
}
