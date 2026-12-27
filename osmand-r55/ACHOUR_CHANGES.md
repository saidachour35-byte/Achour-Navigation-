# Achour Navigation – OsmAnd r5.5 Integration Manifest

## 1. Upstream Sources Fetched (Verified 2026-12-27)
All repositories are vendored cleanly (without nested `.git` directories) so the entire source tree can be pushed directly to GitHub and built in GitHub Actions without re-cloning.

| Path | Official Repository | Branch | Exact Commit SHA | Disk Size |
| :--- | :--- | :--- | :--- | :--- |
| `osmand-r55/android/` | `https://github.com/osmandapp/Osmand.git` | `r5.5` | `51db3c7d9d1d5d0f6085cc8d6213c20079ff1b4d` | ~103 MB |
| `osmand-r55/resources/` | `https://github.com/osmandapp/OsmAnd-resources.git` | `r5.5` | `24c675b9385d84722f35a2992cb62d500d102d96` | ~302 MB |
| `osmand-r55/core-legacy/` | `https://github.com/osmandapp/OsmAnd-core-legacy.git` | `r5.5` | `1136ebc1ce72faf280c8b43e220c604b23b4b8ff` | ~7 MB |
| `osmand-r55/build/` | `https://github.com/osmandapp/OsmAnd-build.git` | `master` | `54356f2a6d1d07fe67510a25ec7912c0c63b277d` | ~134 KB |

## 2. Minimal Surgical Changes to Upstream Files
Only **5 upstream files** were edited to keep future upgrades effortless (all other 5 OsmAnd flavors remain 100% untouched):
1. `osmand-r55/android/OsmAnd/AndroidManifest.xml` (line 107)  
   Changed `android:authorities="net.osmand.plus.fileprovider"` → `android:authorities="${applicationId}.fileprovider"` so `FileProvider` matches `com.achour.navigation`.
2. `osmand-r55/android/OsmAnd/build.gradle`  
   - Allowed optional env vars in `signingConfigs.publishing` (`ACHOUR_KEYSTORE_PATH`, `ACHOUR_KEYSTORE_PASSWORD`, `ACHOUR_KEY_ALIAS`, `ACHOUR_KEY_PASSWORD`).
   - Added isolated `sourceSets.achour` with `java.srcDirs = ["src-google", "src-osmand", "src-nogplay", "src-achour/java"]`, `res.srcDirs = ["src-achour/res"]`, and `manifest.srcFile "AndroidManifest-achour.xml"`.
   - Added isolated `productFlavors.achour` with `applicationId "com.achour.navigation"`.
3. `osmand-r55/android/gradle.properties`  
   Enabled `org.gradle.jvmargs=-Xmx4096m -XX:+HeapDumpOnOutOfMemoryError -Dfile.encoding=UTF-8` for stable GitHub Actions builds.
4. `osmand-r55/android/OsmAnd/src/net/osmand/plus/OsmandApplication.java` (end of `onCreate()`)  
   Guarded reflection call invoking `com.achour.navigation.AchourBootstrap.init(this)` (catches `ClassNotFoundException` — zero effect on upstream flavors).
5. `osmand-r55/android/OsmAnd/src/net/osmand/plus/voice/JsTtsCommandPlayer.java` (`onSuccessfulTtsInit()`)  
   Guarded reflection call invoking `com.achour.navigation.AchourVoiceHelper.applySavedVoiceIfAvailable(app, mTts, locale)` so real turn-by-turn TTS speaks with the user's selected Male/Female voice (zero effect on upstream flavors).

## 3. Isolated Achour Files (Zero OsmAnd Engine/UI Simplification)
- `osmand-r55/android/OsmAnd/AndroidManifest-achour.xml` — Routes `MAIN/LAUNCHER` exclusively for `achour` flavor through `AchourLanguagePickerActivity` and registers `AchourVoiceSettingsActivity` (`exported="false"`).
- `osmand-r55/android/OsmAnd/src-achour/achour_logo_master.png` — Official user-approved transparent PNG logo (`1254×1254`).
- `osmand-r55/android/OsmAnd/src-achour/java/com/achour/navigation/AchourBootstrap.java` — One-time first-run OpenGL 3D defaults (`USE_OPENGL_RENDER`, `ENABLE_3D_MAPS`, `ENABLE_3D_MAP_OBJECTS`, `BUILDINGS_3D_VIEW_DISTANCE`, `AUTO_ZOOM_MAP`, `AUTO_ZOOM_3D_ANGLE=35`, `AUTO_FOLLOW_ROUTE=5`, `ROTATE_MAP_BEARING`) and starts `AchourNavigationRealismController`.
- `osmand-r55/android/OsmAnd/src-achour/java/com/achour/navigation/AchourNavigationRealismController.java` — Real OsmAnd `IRouteInformationListener` + `OsmAndLocationListener`: (a) auto-tilts (`25°–45°`) & zooms (`>=16`) the OpenGL 3D camera on navigation start (unlocking `MapViewTrackingUtilities` continuous tilt); (b) switches `DAYNIGHT_MODE` to `NIGHT` on real OSM `RouteDataObject.tunnel()` segments and restores the exact saved previous mode after exit (3s debounce + crash/restart recovery).
- `osmand-r55/android/OsmAnd/src-achour/java/com/achour/navigation/AchourVoiceHelper.java` — Saves/applies chosen Android `TextToSpeech` voice per language (`de`, `ar`, `en`, `tr`) with honest gender metadata classification (`female`/`male`/`unknown`) and offline check (`!voice.isNetworkConnectionRequired()`).
- `osmand-r55/android/OsmAnd/src-achour/java/com/achour/navigation/ui/AchourVoiceSettingsActivity.java` + `res/layout/activity_achour_voice_settings.xml` + `res/layout/item_achour_voice.xml` — Native Android voice picker with live preview and honest Offline/Online labels.
- `osmand-r55/android/OsmAnd/src-achour/java/com/achour/navigation/AchourSatelliteSource.java` — Legally open satellite/aerial imagery sources (`Geobasis NRW DOP` under `dl-de/zero-2-0`, `EOX Sentinel-2 Cloudless 2016` under `CC BY 4.0`, `NASA GIBS MODIS` Public Domain). Proprietary sources (Esri/Google/Bing) are intentionally excluded.
- `osmand-r55/android/OsmAnd/src-achour/java/com/achour/navigation/AchourSatelliteManager.java` — Real `SQLiteTileSource` downloader writing tiles persistently to `tiles/*.sqlitedb`, installs `.metainfo` templates in OsmAnd's native tiles folder, computes exact tile counts & `StatFs` free space, and switches OsmAnd between Standard, Satellite Online, and Satellite Offline modes.
- `osmand-r55/android/OsmAnd/src-achour/java/com/achour/navigation/ui/AchourSatelliteManagerActivity.java` + `res/layout/activity_achour_satellite_manager.xml` — Native Android satellite download manager UI.
- `osmand-r55/android/OsmAnd/src-achour/java/com/achour/navigation/ui/AchourLanguagePickerActivity.java` — First-launch-only language selector (`de`, `en`, `ar` RTL, `tr`) applying the choice via OsmAnd's real `PREFERRED_LOCALE` + `SupportedLocale.parseLocale` + `AppCompatDelegate.setApplicationLocales` (API 33+) + `LocaleHelper.checkPreferredLocale`.
- `osmand-r55/android/OsmAnd/src-achour/res/layout/activity_achour_language_picker.xml` — Automotive-grade dark-navy welcome screen with logo and 4 native-script buttons.
- `osmand-r55/android/OsmAnd/src-achour/res/drawable/bg_achour_lang_button.xml` — Ripple button background.
- `osmand-r55/android/OsmAnd/src-achour/res/values/styles_achour.xml` — `AchourLanguagePickerTheme`.
- `osmand-r55/android/OsmAnd/src-achour/res/values/colors.xml` & `values-night/colors.xml` — Brand color overrides wired to real OsmAnd tokens (`osmand_orange`, `osmand_orange_dark`, `map_widget_icon_color`, `active_color_primary_light/dark`, `active_color_primary_light_v2/dark_v2`, `splash_screen_background_color`).
- `osmand-r55/android/OsmAnd/src-achour/res/values/colors_achour.xml` — Brand palette tokens.
- `osmand-r55/android/OsmAnd/src-achour/res/values{,-ar,-de,-tr}/strings.xml` — Overrides `app_name`, `app_name_osmand`, `about_osmand`.
- `osmand-r55/android/OsmAnd/src-achour/res/mipmap-anydpi-v26/ic_achour_launcher.xml` & `res/drawable/ic_achour_launcher_{background,foreground}.xml` — Adaptive launcher icon matching the new faceted "A" logo.
- `osmand-r55/android/OsmAnd/src-achour/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_achour_launcher.png` — Launcher icons (`48`–`192` px).
- `osmand-r55/android/OsmAnd/src-achour/res/drawable/first_splash_screen_plus.xml` & `res/drawable-sw600dp/first_splash_screen_plus.xml` — Branded splash screens (phone, tablet, car head unit).
- `osmand-r55/android/OsmAnd/src-achour/res/drawable-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_logo_splash_osmand_plus.png` — Circular anti-aliased splash logo (`240`–`960` px).
- `osmand-r55/android/OsmAnd/src-achour/res/drawable/ic_action_osmand_logo.xml` — Internal 24dp vector mark override.
- `osmand-r55/android/OsmAnd/src-achour/res/drawable-xxhdpi/img_logo_38dp_osmand.png` — Internal 38dp logo override (`114×114` px).
- `osmand-r55/android/OsmAnd/src-achour/res/drawable-xxhdpi/ic_achour_brand_logo.png` — High-res emblem for language picker (`320×320` px).

## 4. Arabic, RTL & First-Launch Language Flow
- The app does **not** force Arabic automatically on first launch.
- On first launch only, `AchourLanguagePickerActivity` lets the user explicitly pick **Deutsch (`de`)**, **English (`en`)**, **العربية (`ar`, enables RTL)**, or **Türkçe (`tr`)**.
- Choice is committed to `SharedPreferences("achour_onboarding")`, so subsequent launches open `MapActivity` directly without overriding later changes made inside OsmAnd's own Settings screen.
- All other OsmAnd languages remain intact.

## 5. Preserved Legacy Files
- Existing web preview (`src/`) and previous Android prototype (`android/`) were NOT modified or deleted.
- Archive backup: `backups/achour-android-prototype-2026-12-27.tar.gz`.

## 6. Build & Runtime Verification Status
- **Default APK Build Target:** `:OsmAnd:assembleAchourOpenglArmonlyDebug` (real OpenGL 3D rendering, buildings, terrain, tilted camera). `legacy` 2D fallback remains selectable in `.github/workflows/osmand-baseline-apk.yml`.
- **Built APK inside AI Studio?** **NO** (JDK 17, Gradle, Android SDK 36, NDK r27, and sufficient RAM are not available in this container).
- **Device/Emulator runtime tested (3D OpenGL, real tunnel segments, Android TTS voices, logo, splash, RTL)?** **NO** — must be built via GitHub Actions and verified on a real Android device.
- **Static checks performed in AI Studio:** XML well-formedness, PNG dimensions, brace/paren balance, and API/resource symbol cross-checks against `osmand-r55/`.
