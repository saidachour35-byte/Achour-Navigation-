package com.achour.navigation.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import com.achour.navigation.voice.AchourVoiceCommandController
import net.osmand.SecondSplashScreenFragment
import net.osmand.plus.R
import net.osmand.plus.activities.MapActivity

/**
 * Primary standalone launcher Activity for Achour Navigation.
 *
 * Architectural role:
 * - Extends OsmAnd r5.5's `MapActivity` purely as the internal headless map/GPS/routing engine
 *   host (preserving full compatibility with `MapViewWithLayers`, OpenGL 3D rendering, GPS
 *   tracking, offline routing, and the untouched Phase 3/4 voice controller).
 * - Owns the app's root Compose UI container (`R.id.achour_compose_root`) directly inside
 *   `src-achour/res/layout/main.xml`.
 * - Permanently locks and suppresses OsmAnd's legacy drawer, second splash screen, and HUD chrome.
 */
class AchourMainActivity : MapActivity() {

    private var voiceController: AchourVoiceCommandController? = null
    private val refreshTick = mutableIntStateOf(0)
    private var composeMounted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        SecondSplashScreenFragment.SHOW = false
        super.onCreate(savedInstanceState)

        app.settings.SHOW_OSMAND_WELCOME_SCREEN.set(false)
        runCatching { fragmentsHelper.dismissSecondSplashScreen() }
        runCatching { disableDrawer() }
        runCatching { mapContextMenu.close() }

        mountAchourUi()
    }

    override fun onStart() {
        SecondSplashScreenFragment.SHOW = false
        super.onStart()
        runCatching { fragmentsHelper.dismissSecondSplashScreen() }
        runCatching { disableDrawer() }
    }

    override fun onResume() {
        super.onResume()
        runCatching { disableDrawer() }
        mountAchourUi()
        refreshTick.intValue += 1

        val vc = voiceController
        if (vc != null && vc.awaitingAudioPermission) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            vc.onPermissionResult(granted)
        }
    }

    override fun onPause() {
        voiceController?.pauseForBackground()
        super.onPause()
    }

    override fun onStop() {
        voiceController?.pauseForBackground()
        super.onStop()
    }

    override fun onDestroy() {
        voiceController?.destroy()
        voiceController = null
        composeMounted = false
        super.onDestroy()
    }

    // Permanently block OsmAnd's native navigation drawer in Achour Navigation.
    override fun openDrawer() {
        // Intentional no-op: Achour Navigation does not expose OsmAnd's drawer UI.
    }

    override fun toggleDrawer() {
        // Intentional no-op.
    }

    override fun enableDrawer() {
        // Intentional no-op: keep drawer permanently locked closed.
        runCatching { disableDrawer() }
    }

    private fun mountAchourUi() {
        if (composeMounted) return
        val root = findViewById<FrameLayout>(R.id.achour_compose_root) ?: return

        val vc = voiceController ?: AchourVoiceCommandController(this).also {
            voiceController = it
        }

        root.removeAllViews()
        val composeView = ComposeView(this).apply {
            isClickable = false
            isFocusable = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                AchourMapHudOverlay(
                    mapActivity = this@AchourMainActivity,
                    voiceController = vc,
                    refreshTick = refreshTick.intValue
                )
            }
        }
        root.addView(
            composeView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        composeMounted = true
    }
}
