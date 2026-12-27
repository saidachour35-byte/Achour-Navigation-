# Achour Navigation Overlay Strategy (Future Phase — NOT Applied Yet)

This directory is intentionally kept empty of UI/branding overrides until the **unmodified OsmAnd `r5.5` baseline APK** has been built and verified on real Android hardware (map rendering, offline `.obf` search for `Mainstraße 5, Dormagen`, offline routing, rerouting, and voice guidance).

## Strict Separation Rule
1. **Upstream (`osmand-workspace/android`):** Clean checkout of `osmandapp/Osmand.git` at branch/tag `r5.5` (`51db3c7d9d1d5d0f6085cc8d6213c20079ff1b4d`). Never edit upstream core routing/map/search logic directly.
2. **Achour Branch (`achour/branding`):** Branched off the verified upstream commit. Only contains:
   - Custom `applicationId` (`com.achour.navigation`).
   - App name (`Achour Navigation – عاشور للملاحة`) in localized `strings.xml`.
   - Original, licensed launcher icons, logo, and theme colors (zero OsmAnd trademarked/CC BY-NC-ND assets).
   - Self-hosted `.obf` download domain override (once server is ready).
   - Optional automotive-friendly UI refinements and future local offline STT integration (e.g., Vosk/whisper.cpp) and German StVO rules.
3. **Future Upgrades:**
   ```bash
   git fetch upstream
   git checkout achour/branding
   git rebase upstream/r5.6   # or desired release branch
   ```
4. **Legacy Prototype Preservation:** The previous prototype remains untouched in `android/` and archived in `backups/achour-android-prototype-2026-12-27.tar.gz`.
