# OsmAnd Android Compatibility Lock (Verified 2026-12-27)

Source manifest repository: `https://github.com/osmandapp/OsmAnd-manifest`  
Recommended stable baseline: **`r55_release.xml` (branch `r5.5`)** — all three required repositories share a synchronized `r5.5` release branch.

## 1. Pinned Release Revisions (`r5.5`)

| Local Path | Official Repository | Branch | Verified Commit SHA | Date (UTC) |
| :--- | :--- | :--- | :--- | :--- |
| `android/` | `https://github.com/osmandapp/Osmand.git` | `r5.5` | `51db3c7d9d1d5d0f6085cc8d6213c20079ff1b4d` | 2026-12-24 |
| `core-legacy/` | `https://github.com/osmandapp/OsmAnd-core-legacy.git` | `r5.5` | `1136ebc1ce72faf280c8b43e220c604b23b4b8ff` | Verified |
| `resources/` | `https://github.com/osmandapp/OsmAnd-resources.git` | `r5.5` | `24c675b9385d84722f35a2992cb62d500d102d96` | Verified |

### Alternative `master` revisions (for reference only — NOT mixed with `r5.5`)
| Repository | Branch | Commit SHA | Date (UTC) |
| :--- | :--- | :--- | :--- |
| `osmandapp/OsmAnd-manifest` | `master` | `f38b38295d926f3867922ce56509b765daaa467c` | 2026-11-19 |
| `osmandapp/Osmand` | `master` | `1355fa3a8356e8e5cd8ddf001f9f866d033046e7` | 2026-12-26 |
| `osmandapp/OsmAnd-resources` | `master` | `1079238b93aa45874ee08901d682c07a3a53c5a9` | 2026-12-25 |
| `osmandapp/OsmAnd-core-legacy` | `master` | `47f021ed86fdc0288ca763b0d7e359779714c670` | 2026-12-22 |
| `osmandapp/OsmAnd-core` | `master` | `9b33bb536120a9c52348935a339bbee2dbe39591` | 2026-12-25 |
| `osmandapp/OsmAnd-build` | `master` | `54356f2a6d1d07fe67510a25ec7912c0c63b277d` | 2026-08-19 |
| `osmandapp/OsmAnd-tools` | `master` | `89289bde8f63b9f7bf0e1a93eb56158da2466394` | 2026-12-24 |

## 2. Build Toolchain Requirements (`r5.5`)
Verified directly from `osmandapp/Osmand@r5.5`:
- **Gradle Wrapper:** `gradle-8.11.1-bin.zip` (`gradle/wrapper/gradle-wrapper.properties`)
- **Java / Kotlin Target:** Java **17** (`coreLibraryDesugaringEnabled true`)
- **Android SDK (`versions.gradle`):**
  - `osmand_minSdk = 24`
  - `osmand_targetSdk = 36`
  - `osmand_compileSdk = 36`
  - `osmand_buildToolsVersion = "36.0.0"`
- **Modules (`settings.gradle`):**
  - `:OsmAnd`, `:OsmAnd-java`, `:OsmAnd-api`, `:OsmAnd-telegram`, `:OsmAnd-shared`
  - `:plugins:Osmand-Nautical`, `:plugins:Osmand-SRTMPlugin`, `:plugins:Osmand-Skimaps`, `:plugins:OsmAnd-AIConnector`

## 3. Verified Product Flavors (`r5.5`)
- **Version dimension:** `androidFull` (`net.osmand.plus`, no Google Play dependency), `nightlyFree` (`net.osmand.dev`), `gplayFree`, `gplayFull`, `huawei`
- **Core version dimension:** `legacy` (recommended baseline — no C++/OpenGL native build required), `opengl` (downloads remote AAR snapshot `net.osmand:OsmAndCore_androidNativeRelease:master-snapshot@aar` + `OsmAndCore_android:master-snapshot@aar`), `opengldebug`
- **ABI dimension:** `arm64`, `armv7`, `armonly`, `x86`, `fat`

**Recommended unmodified baseline build task:**
```bash
./gradlew :OsmAnd:assembleAndroidFullLegacyFatDebug
```
(Or `:OsmAnd:assembleAndroidFullLegacyArmonlyDebug` for smaller APK on ARM phones & car head units.)
