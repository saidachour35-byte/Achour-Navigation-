# Achour Navigation – Official Branding & Visual Assets

All Achour-specific visual assets live inside `osmand-r55/android/OsmAnd/src-achour/` so upstream OsmAnd `r5.5` stays clean and upgradeable.

## Official Approved Logo Assets
- `achour_logo_master.png` — Official 1254×1254 transparent PNG emblem approved by the project owner.
- `res/mipmap-anydpi-v26/ic_achour_launcher.xml` — Adaptive launcher icon (API 26+).
- `res/drawable/ic_achour_launcher_background.xml` — Royal-blue adaptive background (`#061B44` / `#082A68` / `#0B3B8C`).
- `res/drawable-xxxhdpi/ic_achour_launcher_foreground.png` — Centered 304×304 emblem inside 432×432 safe zone (preserves exact logo artwork without clipping on circle/squircle/square masks).
- `res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_achour_launcher.png` — Raster launcher icons (`48`, `72`, `96`, `144`, `192` px).
- `res/drawable/first_splash_screen_plus.xml` & `res/drawable-sw600dp/first_splash_screen_plus.xml` — Branded splash screens (phones, tablets, car head units).
- `res/drawable-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_logo_splash_osmand_plus.png` — Transparent splash emblem (`240`, `360`, `480`, `720`, `960` px).
- `res/drawable/ic_action_osmand_logo.xml` — Compact 24dp vector compass arrow matching the official emblem's center symbol.
- `res/drawable-xxhdpi/img_logo_38dp_osmand.png` — Internal 38dp emblem (`114×114` px).
- `res/drawable-xxhdpi/ic_achour_brand_logo.png` — First-launch language picker emblem (`360×360` px).
- `res/values/colors.xml` & `res/values-night/colors.xml` — Royal-blue OsmAnd theme overrides.
- `res/values{,-ar,-de,-tr}/strings.xml` — `app_name` and `app_name_osmand` strictly set to **`Achour Navigation`** in English across all locales.
