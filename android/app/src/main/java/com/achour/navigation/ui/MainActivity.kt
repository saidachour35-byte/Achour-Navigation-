package com.achour.navigation.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.achour.navigation.engine.OsmAndEngineManager
import com.achour.navigation.location.GpsFilterEngine
import com.achour.navigation.routing.AchourRoutingEngine
import com.achour.navigation.voice.VoiceGuidanceService

class MainActivity : ComponentActivity() {

    private lateinit var osmAndEngine: OsmAndEngineManager
    private lateinit var gpsFilter: GpsFilterEngine
    private lateinit var routingEngine: AchourRoutingEngine
    private lateinit var voiceService: VoiceGuidanceService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Automotive Essential: Keep screen on at all times during driving
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Initialize core engines
        osmAndEngine = OsmAndEngineManager(this)
        osmAndEngine.initializeEngine()

        gpsFilter = GpsFilterEngine()
        routingEngine = AchourRoutingEngine()
        voiceService = VoiceGuidanceService(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0B0F19),
                    surface = Color(0xFF131B2E),
                    primary = Color(0xFF0284C7),
                    secondary = Color(0xFF10B981)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    CarCockpitScreen(
                        osmAndEngine = osmAndEngine,
                        gpsFilter = gpsFilter,
                        routingEngine = routingEngine,
                        voiceService = voiceService
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        voiceService.shutdown()
    }
}
