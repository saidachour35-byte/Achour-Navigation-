package com.achour.navigation.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import net.osmand.PlatformUtil
import net.osmand.SecondSplashScreenFragment
import net.osmand.plus.OsmandApplication
import net.osmand.plus.activities.MapActivity
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Compatibility redirect guard for legacy external intents targeting upstream `MapActivity`.
 *
 * `AchourMainActivity` now directly owns the Compose UI root and voice controller lifecycle,
 * so this listener no longer injects overlays onto `MapActivity`. Instead, if any external
 * `geo:` / file / deep-link intent ever launches raw `MapActivity`, it immediately redirects
 * to `AchourMainActivity` so the user never sees OsmAnd's native interface.
 */
object AchourMapHudController : Application.ActivityLifecycleCallbacks {

    private val LOG = PlatformUtil.getLog(AchourMapHudController::class.java)
    private val registered = AtomicBoolean(false)

    @JvmStatic
    fun register(app: OsmandApplication) {
        if (registered.compareAndSet(false, true)) {
            app.registerActivityLifecycleCallbacks(this)
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity is MapActivity && activity !is AchourMainActivity) {
            redirectToAchourMain(activity)
        }
    }

    override fun onActivityStarted(activity: Activity) {
        if (activity is AchourMainActivity) {
            SecondSplashScreenFragment.SHOW = false
            runCatching { activity.fragmentsHelper.dismissSecondSplashScreen() }
        }
    }

    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}

    private fun redirectToAchourMain(legacyActivity: MapActivity) {
        try {
            SecondSplashScreenFragment.SHOW = false
            val target = Intent(legacyActivity, AchourMainActivity::class.java).apply {
                legacyActivity.intent?.let { src ->
                    action = src.action
                    data = src.data
                    type = src.type
                    src.extras?.let { putExtras(it) }
                }
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            legacyActivity.startActivity(target)
            legacyActivity.overridePendingTransition(0, 0)
            legacyActivity.finish()
        } catch (t: Throwable) {
            LOG.warn("Failed redirecting legacy MapActivity intent to AchourMainActivity", t)
        }
    }
}
