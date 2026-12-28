package com.achour.navigation.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import com.achour.navigation.engine.AchourMapEngine
import com.achour.navigation.voice.AchourVoiceCommandController
import net.osmand.SecondSplashScreenFragment
import net.osmand.plus.OsmandApplication
import net.osmand.plus.R
import net.osmand.plus.utils.InsetsUtils
import net.osmand.plus.views.MapViewWithLayers

/**
 * Primary standalone launcher Activity for Achour Navigation.
 *
 * Architectural role:
 * - Independent `AppCompatActivity` that does NOT inherit from OsmAnd's `MapActivity`.
 * - Owns the standalone root layout (`R.layout.achour_main`) with `MapViewWithLayers` and
 *   Achour Navigation's Compose UI shell (`R.id.achour_compose_root`).
 * - Delegates all map rendering, GPS, layers, camera persistence, and routing lifecycle to
 *   [AchourMapEngine], keeping OsmAnd's drawer, menus, dialogs, and HUD chrome completely outside.
 */
class AchourMainActivity : AppCompatActivity() {

    private lateinit var mapEngine: AchourMapEngine
    private var voiceController: AchourVoiceCommandController? = null
    private val refreshTick = mutableIntStateOf(0)
    private var composeMounted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val app = application as OsmandApplication
        app.applyTheme(this)
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE)
        if (InsetsUtils.isEdgeToEdgeSupported()) {
            enableEdgeToEdge()
        }
        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
            or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )
        SecondSplashScreenFragment.SHOW = false
        super.onCreate(savedInstanceState)

        app.settings.SHOW_OSMAND_WELCOME_SCREEN.set(false)
        setContentView(R.layout.achour_main)

        val engine = AchourMapEngine(this)
        mapEngine = engine

        val mapViewWithLayers = findViewById<MapViewWithLayers>(R.id.map_view_with_layers)
        if (mapViewWithLayers != null) {
            engine.onCreate(mapViewWithLayers, savedInstanceState)
        }

        mountAchourUi(engine)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::mapEngine.isInitialized) {
            mapEngine.onNewIntent(intent)
        }
    }

    override fun onStart() {
        SecondSplashScreenFragment.SHOW = false
        super.onStart()
        if (::mapEngine.isInitialized) {
            mapEngine.onStart()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::mapEngine.isInitialized) {
            mapEngine.onResume()
            mountAchourUi(mapEngine)
        }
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
        if (::mapEngine.isInitialized) {
            mapEngine.onPause()
        }
        super.onPause()
    }

    override fun onStop() {
        voiceController?.pauseForBackground()
        if (::mapEngine.isInitialized) {
            mapEngine.onStop()
        }
        super.onStop()
    }

    override fun onDestroy() {
        voiceController?.destroy()
        voiceController = null
        composeMounted = false
        if (::mapEngine.isInitialized) {
            mapEngine.onDestroy()
        }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::mapEngine.isInitialized) {
            mapEngine.onConfigurationChanged()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (::mapEngine.isInitialized) {
            mapEngine.onRequestPermissionsResult(requestCode, grantResults)
        }
        if (requestCode == AchourVoiceCommandController.REQ_RECORD_AUDIO) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            voiceController?.onPermissionResult(granted)
        }
    }

    private fun mountAchourUi(engine: AchourMapEngine) {
        if (composeMounted) return
        val root = findViewById<FrameLayout>(R.id.achour_compose_root) ?: return

        val vc = voiceController ?: AchourVoiceCommandController(this, engine).also {
            voiceController = it
        }

        root.removeAllViews()
        val composeView = ComposeView(this).apply {
            isClickable = false
            isFocusable = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                AchourMapHudOverlay(
                    activity = this@AchourMainActivity,
                    mapEngine = engine,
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
