# OsmAnd Map Download Servers, Licensing & Distribution Audit

Verified against `osmandapp/Osmand@r5.5` and OsmAnd official documentation (`osmand.net`).

## 1. Map Download Server (`download.osmand.net`)
- Defined in `OsmAnd-java/src/main/java/net/osmand/IndexConstants.java` (line 77):
  ```java
  public static final String INDEX_DOWNLOAD_DOMAIN = "download.osmand.net";
  ```
- **Usage Policy Findings:**
  - OsmAnd's Terms of Use authorize client access and map downloads from official OsmAnd servers for **private, personal, non-commercial use**.
  - Downloading maps transmits a randomized **UUID** plus technical metadata (IP address, app version, start count, requested region) for fair-usage tracking and traffic forecasting.
  - **Important for a rebranded fork (Achour Navigation):** You MUST NOT assume OsmAnd's official servers are permitted for distributing maps to users of a third-party/rebranded app. Before public distribution, you must either:
    1. Obtain written authorization from **OsmAnd B.V.**, **OR**
    2. Host your own `.obf` files (generated from OpenStreetMap PBF extracts via `OsmAnd-tools` / `OsmAndMapCreator`) and configure your own domain in `INDEX_DOWNLOAD_DOMAIN`, **OR**
    3. Allow users to sideload/import locally generated `.obf` files manually.
- **OpenStreetMap Data License:** Underlying map data is **ODbL** (free to use/redistribute with attribution: `© OpenStreetMap contributors`).

## 2. Software License (GNU GPLv3 + App Store Exception)
- OsmAnd source code is licensed under **GNU GPLv3**.
- Any modified/rebranded distribution of Achour Navigation built on OsmAnd **must remain open source under GPLv3** with source code made available to recipients.
- **App Store Exception:** Publishing an app derived from OsmAnd's GPLv3 source code to commercial app stores (**Google Play, Apple App Store, Huawei AppGallery, Samsung Galaxy Store**, etc.) requires **explicit written permission from OsmAnd B.V.** Independent APK distribution or open-source repositories (e.g., F-Droid, subject to their policies) do not violate this restriction once fully rebranded.

## 3. Artwork, Logos & Trademarks (CC BY-NC-ND 2.0)
- OsmAnd visual elements (logos, brand icons, banners, promotional graphics) are **NOT** GPLv3 — they are restricted under **Creative Commons Attribution-NonCommercial-NoDerivs 2.0 (CC BY-NC-ND 2.0)** and trademark ownership of OsmAnd B.V.
- **Required before any distribution of Achour Navigation:**
  - Replace the app name (`OsmAnd` / `OsmAnd~` / `OsmAnd+` / `OsmAnd Nightly`).
  - Replace all OsmAnd launcher icons (`ic_launcher*`), splash graphics, logos, and protected artwork with original assets owned/licensed by Achour Navigation.
  - Do NOT imply endorsement or sponsorship by OsmAnd B.V.
  - Note: For **Phase 1 (unmodified baseline verification)**, keep the app strictly for private local testing only.
