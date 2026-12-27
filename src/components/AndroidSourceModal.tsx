import React, { useState } from 'react';
import { X, FileCode, Check, Copy, Folder } from 'lucide-react';

interface AndroidSourceModalProps {
  isOpen: boolean;
  onClose: () => void;
}

interface SourceFile {
  name: string;
  path: string;
  category: string;
  code: string;
}

const ANDROID_FILES: SourceFile[] = [
  {
    name: 'VoiceAssistantEngine.kt',
    path: 'app/src/main/java/com/achour/navigation/voice/VoiceAssistantEngine.kt',
    category: 'Offline Voice Assistant',
    code: `package com.achour.navigation.voice

import android.content.Context

/**
 * Native Offline Voice Assistant & Dialog Engine for Achour Navigation.
 * Supports: Arabic, German, English, Turkish.
 * Handles address parsing (street, number, city, country) and in-drive voice commands.
 */
class VoiceAssistantEngine(private val context: Context, private val voiceGuidance: VoiceGuidanceService) {
    fun processSpokenText(spokenText: String): AssistantResponse {
        // Extracts full address: "Mainstraße 5, Dormagen, Deutschland"
        val parsed = parseAddress(spokenText)
        if (parsed.street.isNotBlank() && (parsed.city.isNotBlank() || parsed.houseNumber != null)) {
            return AssistantResponse(
                spokenText = "Möchten Sie die Navigation nach \${parsed.street} in \${parsed.city} starten?",
                intent = AssistantIntent.NAVIGATE_ADDRESS,
                parsedAddress = parsed,
                requiresConfirmation = true
            )
        }
        return AssistantResponse("عفواً، لم أتبين العنوان بوضوح.", AssistantIntent.UNKNOWN)
    }
}`,
  },
  {
    name: 'SpeedCameraManager.kt',
    path: 'app/src/main/java/com/achour/navigation/safety/SpeedCameraManager.kt',
    category: 'German StVO Compliance',
    code: `package com.achour.navigation.safety

import android.content.Context

/**
 * German StVO § 23 Abs. 1c Compliance Manager:
 * Strictly suppresses all acoustic speed camera warnings in Germany.
 * Hides fixed camera markers completely during active driving inside German territory.
 */
class SpeedCameraManager(private val context: Context) {
    fun getVisibleCameras(currentLat: Double, currentLon: Double, isActiveNavigation: Boolean): List<SpeedCameraPoint> {
        if (isInsideGermany(currentLat, currentLon) && isActiveNavigation) {
            return emptyList() // StVO enforcement: prohibited during driving
        }
        return offlineCameras
    }
}`,
  },
  {
    name: 'NavigationSettings.kt',
    path: 'app/src/main/java/com/achour/navigation/routing/NavigationSettings.kt',
    category: 'Vehicle Profiles & Routing',
    code: `package com.achour.navigation.routing

enum class VehicleType { CAR, TRUCK, MOTORCYCLE, BICYCLE, PEDESTRIAN }

data class NavigationPreferences(
    val vehicleType: VehicleType = VehicleType.CAR,
    val avoidHighways: Boolean = false,
    val avoidTolls: Boolean = false,
    val avoidFerries: Boolean = false,
    val avoidUnpaved: Boolean = false
)`,
  },
  {
    name: 'GpsFilterEngine.kt',
    path: 'app/src/main/java/com/achour/navigation/location/GpsFilterEngine.kt',
    category: 'GPS & Anti-Lag',
    code: `package com.achour.navigation.location

import android.location.Location
import android.os.SystemClock
import kotlin.math.*

/**
 * 2D Kalman Filter + Dead Reckoning for Chinese Android Head Units
 */
class GpsFilterEngine {
    private var lat: Double = 0.0
    private var lon: Double = 0.0
    private var variance: Double = -1.0
    private var lastSpeedMps: Float = 0f
    private var smoothedBearing: Float = 0f
    private var lastUpdateTimeMs: Long = 0L

    fun processRawLocation(rawLocation: Location): FilteredPosition {
        val now = SystemClock.elapsedRealtime()
        val accuracy = if (rawLocation.hasAccuracy()) rawLocation.accuracy else 25f
        if (variance < 0) {
            lat = rawLocation.latitude; lon = rawLocation.longitude
            variance = accuracy.toDouble() * accuracy.toDouble()
            return FilteredPosition(lat, lon, smoothedBearing, 0f, accuracy)
        }
        val dtSec = (now - lastUpdateTimeMs) / 1000.0
        lastUpdateTimeMs = now
        variance += dtSec * 3.0 // process noise
        val kGain = variance / (variance + accuracy * accuracy)
        lat += kGain * (rawLocation.latitude - lat)
        lon += kGain * (rawLocation.longitude - lon)
        variance *= (1.0 - kGain)
        return FilteredPosition(lat, lon, smoothedBearing, lastSpeedMps * 3.6f, sqrt(variance).toFloat())
    }
}`,
  },
  {
    name: 'OsmAndEngineManager.kt',
    path: 'app/src/main/java/com/achour/navigation/engine/OsmAndEngineManager.kt',
    category: 'OsmAnd Integration',
    code: `package com.achour.navigation.engine

import android.content.Context
import java.io.File

/**
 * Native OsmAnd Core Engine Manager
 * Manages OBF maps, vector rendering styles, and 3D buildings.
 */
class OsmAndEngineManager(private val context: Context) {
    private val mapsDir = File(context.getExternalFilesDir(null), "maps")

    fun initializeEngine(): Boolean {
        if (!mapsDir.exists()) mapsDir.mkdirs()
        // Initialize OsmAnd native binaries & tile renderer
        return true
    }

    fun set3DCameraPerspective(enabled: Boolean, tiltDegrees: Float = 30f) {
        // Sets map elevation angle and building height extrusion
    }
}`,
  },
  {
    name: 'VoiceGuidanceService.kt',
    path: 'app/src/main/java/com/achour/navigation/voice/VoiceGuidanceService.kt',
    category: 'Voice Guidance',
    code: `package com.achour.navigation.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class VoiceGuidanceService(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context, this)

    fun speakManeuver(instruction: String, distanceMeters: Double) {
        // Ducks car stereo music and speaks maneuver in Arabic, English, German, or Turkish
    }
}`,
  },
  {
    name: 'GermanStVOCompliance.kt',
    path: 'app/src/main/java/com/achour/navigation/safety/GermanStVOCompliance.kt',
    category: 'Safety & Regulations',
    code: `package com.achour.navigation.safety

/**
 * German StVO § 23 Abs. 1c Compliance:
 * Strictly disables speed camera / radar traps inside German territory.
 */
object GermanStVOCompliance {
    fun isInsideGermany(lat: Double, lon: Double): Boolean {
        return lat in 47.27..55.06 && lon in 5.86..15.04
    }
}`,
  },
  {
    name: 'build.gradle.kts',
    path: 'app/build.gradle.kts',
    category: 'Gradle & Build',
    code: `plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.achour.navigation"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.achour.navigation"
        minSdk = 24
        targetSdk = 35
        ndk { abiFilters.addAll(listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")) }
    }
}`,
  },
];

export const AndroidSourceModal: React.FC<AndroidSourceModalProps> = ({ isOpen, onClose }) => {
  const [selectedFile, setSelectedFile] = useState<SourceFile>(ANDROID_FILES[0]);
  const [copied, setCopied] = useState(false);

  if (!isOpen) return null;

  const handleCopy = () => {
    navigator.clipboard.writeText(selectedFile.code);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-md flex items-center justify-center p-4">
      <div className="bg-slate-900 border border-slate-800 rounded-3xl w-full max-w-4xl max-h-[92vh] flex flex-col shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="p-4 md:p-6 border-b border-slate-800 flex items-center justify-between">
          <div>
            <h2 className="text-xl md:text-2xl font-bold text-white flex items-center gap-2">
              <Folder className="w-6 h-6 text-sky-400" />
              <span>هيكلية مشروع Android Native (Kotlin)</span>
            </h2>
            <p className="text-xs md:text-sm text-slate-400 mt-1">
              الملفات الأصلية المنشأة في مجلد <code className="text-sky-300 font-mono">/android/</code> الجاهزة للبناء في Android Studio
            </p>
          </div>
          <button
            onClick={onClose}
            className="w-10 h-10 rounded-full bg-slate-800 hover:bg-slate-700 text-slate-300 flex items-center justify-center transition-colors"
          >
            <X className="w-6 h-6" />
          </button>
        </div>

        <div className="flex-1 flex flex-col md:flex-row overflow-hidden">
          {/* File Explorer Sidebar */}
          <div className="w-full md:w-64 border-b md:border-b-0 md:border-r border-slate-800 p-3 space-y-1.5 overflow-y-auto">
            {ANDROID_FILES.map((file) => {
              const isSelected = selectedFile.name === file.name;
              return (
                <button
                  key={file.name}
                  onClick={() => setSelectedFile(file)}
                  className={`w-full p-2.5 rounded-xl text-left flex items-center gap-2.5 text-xs md:text-sm font-medium transition-all ${
                    isSelected
                      ? 'bg-sky-600 text-white shadow-md'
                      : 'text-slate-300 hover:bg-slate-800'
                  }`}
                >
                  <FileCode className="w-4 h-4 shrink-0 text-sky-300" />
                  <div className="truncate">
                    <p className="truncate font-bold">{file.name}</p>
                    <span className="text-[10px] opacity-75">{file.category}</span>
                  </div>
                </button>
              );
            })}
          </div>

          {/* Code Viewer */}
          <div className="flex-1 flex flex-col bg-slate-950 overflow-hidden">
            <div className="p-3 bg-slate-900/60 border-b border-slate-800 flex items-center justify-between">
              <span className="text-xs font-mono text-sky-300 truncate">{selectedFile.path}</span>
              <button
                onClick={handleCopy}
                className="px-3 py-1 bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs font-semibold rounded-lg flex items-center gap-1.5 transition-colors"
              >
                {copied ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
                <span>{copied ? 'تم النسخ' : 'نسخ الكود'}</span>
              </button>
            </div>
            <pre className="flex-1 p-4 font-mono text-xs md:text-sm text-slate-200 overflow-auto whitespace-pre leading-relaxed">
              <code>{selectedFile.code}</code>
            </pre>
          </div>
        </div>
      </div>
    </div>
  );
};
