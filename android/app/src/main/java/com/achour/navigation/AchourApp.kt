package com.achour.navigation

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.io.File

/**
 * Achour Navigation Application Class
 * Handles initialization of OsmAnd core binaries, directory structures for .obf offline maps,
 * low-RAM limits for 1GB head units, and voice guidance engines.
 */
class AchourApp : Application() {

    lateinit var prefs: SharedPreferences
        private set

    companion object {
        const val TAG = "AchourNavApp"
        lateinit var instance: AchourApp
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = getSharedPreferences("achour_nav_settings", Context.MODE_PRIVATE)

        initializeOsmAndDirectories()
        configureMemoryOptimization()
        Log.i(TAG, "Achour Navigation Native Engine Initialized successfully.")
    }

    private fun initializeOsmAndDirectories() {
        try {
            // Setup local offline maps directory for .obf map vector bundles
            val mapsDir = File(getExternalFilesDir(null), "maps")
            if (!mapsDir.exists()) {
                mapsDir.mkdirs()
            }

            // Setup voice directory for offline TTs / pre-recorded prompts
            val voiceDir = File(getExternalFilesDir(null), "voice")
            if (!voiceDir.exists()) {
                voiceDir.mkdirs()
            }

            // Setup rendering styles directory
            val renderingDir = File(getExternalFilesDir(null), "rendering")
            if (!renderingDir.exists()) {
                renderingDir.mkdirs()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize directories: ${e.message}")
        }
    }

    private fun configureMemoryOptimization() {
        val runtime = Runtime.getRuntime()
        val maxMemoryMb = runtime.maxMemory() / (1024 * 1024)
        Log.i(TAG, "Max allocated JVM memory: ${maxMemoryMb}MB")

        // Auto-enable low RAM optimizations for head units with <= 1.5GB available memory
        if (maxMemoryMb <= 192) {
            prefs.edit().putBoolean("pref_low_ram_mode", true).apply()
            Log.w(TAG, "Low memory detected. Enabling 1GB RAM Car Head Unit optimizations.")
        }
    }
}
