#!/usr/bin/env bash
set -euo pipefail

# Sets up or refreshes an independent OsmAnd Android r5.5 workspace
# matching official osmandapp/OsmAnd-manifest (r55_release.xml) plus
# osmandapp/OsmAnd-build (required by core-legacy/externals/*/configure.sh).
# Does NOT delete or modify the existing Achour prototype in ./android/.

WORKSPACE_DIR="${1:-../osmand-r55-workspace}"
PIN_SHAS="${PIN_SHAS:-1}"

# Exact revisions verified from GitHub on 2026-12-27
OSMAND_BRANCH="r5.5"
OSMAND_SHA="51db3c7d9d1d5d0f6085cc8d6213c20079ff1b4d"
CORE_LEGACY_SHA="1136ebc1ce72faf280c8b43e220c604b23b4b8ff"
RESOURCES_SHA="24c675b9385d84722f35a2992cb62d500d102d96"
BUILD_BRANCH="master"
BUILD_SHA="54356f2a6d1d07fe67510a25ec7912c0c63b277d"

echo "=== Achour Navigation: OsmAnd r5.5 Workspace Setup ==="
echo "Target workspace: ${WORKSPACE_DIR}"

command -v git >/dev/null 2>&1 || { echo "ERROR: Missing required tool: git"; exit 1; }

if ! command -v java >/dev/null 2>&1; then
  echo "WARNING: JDK 17 not found in this environment. Cloning works, building APK requires JDK 17 + Android SDK 36 + NDK r27."
fi

mkdir -p "${WORKSPACE_DIR}"

clone_or_update() {
  local name="$1"
  local url="$2"
  local branch="$3"
  local sha="$4"
  local dest="${WORKSPACE_DIR}/${name}"

  if [ -d "${dest}/.git" ]; then
    echo "-> Updating existing repo: ${name}"
    git -C "${dest}" fetch origin "${sha}" || git -C "${dest}" fetch origin "${branch}"
  else
    echo "-> Cloning ${url} (branch ${branch}) into ${dest}"
    git init "${dest}"
    git -C "${dest}" remote add origin "${url}"
    if [ "${PIN_SHAS}" = "1" ]; then
      git -C "${dest}" fetch --depth 1 origin "${sha}"
    else
      git -C "${dest}" fetch --depth 1 origin "${branch}"
    fi
  fi

  if [ "${PIN_SHAS}" = "1" ]; then
    git -C "${dest}" checkout FETCH_HEAD
  else
    git -C "${dest}" checkout FETCH_HEAD
  fi

  echo "   HEAD: $(git -C "${dest}" rev-parse HEAD)"
}

clone_or_update "android"     "https://github.com/osmandapp/Osmand.git"             "${OSMAND_BRANCH}" "${OSMAND_SHA}"
clone_or_update "core-legacy" "https://github.com/osmandapp/OsmAnd-core-legacy.git" "${OSMAND_BRANCH}" "${CORE_LEGACY_SHA}"
clone_or_update "resources"   "https://github.com/osmandapp/OsmAnd-resources.git"   "${OSMAND_BRANCH}" "${RESOURCES_SHA}"
clone_or_update "build"       "https://github.com/osmandapp/OsmAnd-build.git"       "${BUILD_BRANCH}"  "${BUILD_SHA}"

echo ""
echo "=== Workspace Ready ==="
echo "Path: $(cd "${WORKSPACE_DIR}" && pwd)"
echo "Next step (requires JDK 17 + Android SDK 36 + Build-Tools 36.0.0 + NDK r27):"
echo "  ./osmand-prep/scripts/build_baseline_apk.sh \"$(cd "${WORKSPACE_DIR}" && pwd)\""
