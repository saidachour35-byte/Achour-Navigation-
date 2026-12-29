#!/usr/bin/env python3
"""
Builds or updates achour-osm-catalog.json from real compiled OsmAnd .obf files
sourced from Geofabrik OpenStreetMap extracts.

Uses Python standard library only. Never fabricates sizes, checksums, or dates:
- sizeBytes & obfSha256 are computed from the actual local .obf file.
- osmDataDate comes from --osm-data-date, HTTP HEAD Last-Modified of the Geofabrik PBF,
  or is omitted if unavailable.
"""

from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import os
import sys
import urllib.error
import urllib.request
from email.utils import parsedate_to_datetime
from pathlib import Path
from typing import Any

GEOFABRIK_INDEX_URL = "https://download.geofabrik.de/index-v1-nogeom.json"
TIMEOUT_SECONDS = 30


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as fh:
        while True:
            chunk = fh.read(1024 * 1024)
            if not chunk:
                break
            digest.update(chunk)
    return digest.hexdigest()


def validate_obf_header(path: Path) -> None:
    if not path.is_file():
        raise FileNotFoundError(f"OBF file not found: {path}")
    size = path.stat().st_size
    if size < 1024:
        raise ValueError(f"OBF file is too small ({size} bytes): {path}")
    with path.open("rb") as fh:
        header = fh.read(64)
    if header.startswith(b"PK\x03\x04"):
        raise ValueError(f"File is a ZIP archive, not an extracted .obf map: {path}")
    if b"OSMHeader" in header or b"OSMData" in header:
        raise ValueError(f"File is a raw .osm.pbf extract, not an OsmAnd .obf map: {path}")
    if header[:1] not in (b"\x08", b"\x10", b"\x18", b"\x22"):
        raise ValueError(f"Unexpected binary header in .obf file ({header[:4].hex()}): {path}")


def fetch_geofabrik_region(region_id: str) -> dict[str, Any]:
    req = urllib.request.Request(
        GEOFABRIK_INDEX_URL,
        headers={"Accept": "application/json", "User-Agent": "AchourNavigation-CatalogBuilder/1.0"},
    )
    with urllib.request.urlopen(req, timeout=TIMEOUT_SECONDS) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    for feature in data.get("features", []):
        props = feature.get("properties") or {}
        if props.get("id") == region_id:
            return props
    return {}


def head_last_modified_iso(url: str) -> str | None:
    req = urllib.request.Request(
        url,
        method="HEAD",
        headers={"User-Agent": "AchourNavigation-CatalogBuilder/1.0"},
    )
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT_SECONDS) as resp:
            raw = resp.headers.get("Last-Modified")
            if not raw:
                return None
            return parsedate_to_datetime(raw).astimezone(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    except (urllib.error.URLError, ValueError, OSError):
        return None


def load_existing_catalog(path: Path) -> dict[str, Any]:
    if not path.exists():
        return {
            "schemaVersion": 1,
            "source": "geofabrik-osmandmapcreator",
            "regions": [],
        }
    with path.open("r", encoding="utf-8") as fh:
        payload = json.load(fh)
    if not isinstance(payload, dict):
        raise ValueError(f"Invalid catalog JSON root in {path}")
    payload.setdefault("schemaVersion", 1)
    payload.setdefault("source", "geofabrik-osmandmapcreator")
    if not isinstance(payload.get("regions"), list):
        payload["regions"] = []
    return payload


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Build or update achour-osm-catalog.json")
    parser.add_argument("--catalog", required=True, type=Path, help="Path to achour-osm-catalog.json")
    parser.add_argument("--region-id", required=True, help="Geofabrik region id (e.g. europe/germany/nordrhein-westfalen)")
    parser.add_argument("--obf-file", required=True, type=Path, help="Path to compiled .obf file")
    parser.add_argument("--obf-url", required=True, help="Public HTTPS download URL for the .obf file")
    parser.add_argument("--name", default="", help="Optional human-readable region name override")
    parser.add_argument("--parent", default="", help="Optional parent region id override")
    parser.add_argument("--pbf-url", default="", help="Optional Geofabrik .osm.pbf URL")
    parser.add_argument("--updates-url", default="", help="Optional Geofabrik updates diff URL")
    parser.add_argument("--osm-data-date", default="", help="Optional ISO-8601 OSM data timestamp (never fabricated)")
    parser.add_argument("--osm-resources-sha", default="", help="Optional pinned OsmAnd-resources commit SHA used for rendering_types.xml")
    parser.add_argument("--creator-source", default="", help="Optional OsmAndMapCreator download URL/version used")
    parser.add_argument("--indexes-verified", action="store_true", help="True only when BinaryInspector verified Map/Address/Routing indexes")
    parser.add_argument("--verified-indexes", default="", help="Comma-separated list of verified BinaryInspector sections")
    parser.add_argument("--skip-network", action="store_true", help="Do not query Geofabrik index/HEAD")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    obf_path: Path = args.obf_file
    validate_obf_header(obf_path)

    size_bytes = obf_path.stat().st_size
    obf_sha256 = sha256_file(obf_path)

    name = args.name.strip()
    parent = args.parent.strip() or None
    pbf_url = args.pbf_url.strip() or None
    updates_url = args.updates_url.strip() or None
    osm_data_date = args.osm_data_date.strip() or None

    if not args.skip_network:
        try:
            props = fetch_geofabrik_region(args.region_id)
            if props:
                name = name or str(props.get("name") or "").strip()
                parent = parent or (str(props.get("parent") or "").strip() or None)
                urls = props.get("urls") or {}
                pbf_url = pbf_url or (str(urls.get("pbf") or "").strip() or None)
                updates_url = updates_url or (str(urls.get("updates") or "").strip() or None)
        except Exception as exc:  # noqa: BLE001
            print(f"Warning: could not fetch Geofabrik index metadata: {exc}", file=sys.stderr)

        if not osm_data_date and pbf_url:
            osm_data_date = head_last_modified_iso(pbf_url)

    if not name:
        name = args.region_id.split("/")[-1].replace("-", " ").title()

    entry: dict[str, Any] = {
        "id": args.region_id,
        "name": name,
        "fileName": obf_path.name,
        "obfUrl": args.obf_url.strip(),
        "sizeBytes": size_bytes,
        "obfSha256": obf_sha256,
    }
    if parent:
        entry["parent"] = parent
    if osm_data_date:
        entry["osmDataDate"] = osm_data_date
    if pbf_url:
        entry["pbfUrl"] = pbf_url
    if updates_url:
        entry["updatesUrl"] = updates_url
    if args.osm_resources_sha.strip():
        entry["osmAndResourcesSha"] = args.osm_resources_sha.strip()
    if args.creator_source.strip():
        entry["mapCreatorSource"] = args.creator_source.strip()
    if args.indexes_verified:
        entry["obfIndexesVerified"] = True
        if args.verified_indexes.strip():
            entry["verifiedIndexes"] = [s.strip() for s in args.verified_indexes.split(",") if s.strip()]

    catalog = load_existing_catalog(args.catalog)
    prior_regions = [r for r in catalog["regions"] if isinstance(r, dict)]
    prior_other_ids = {r.get("id") for r in prior_regions if r.get("id") and r.get("id") != args.region_id}
    regions = [r for r in prior_regions if r.get("id") != args.region_id]
    regions.append(entry)
    regions.sort(key=lambda r: str(r.get("name") or r.get("id") or "").lower())

    # Safety assertion: never drop previously published regions
    resulting_ids = {r.get("id") for r in regions}
    if not prior_other_ids.issubset(resulting_ids):
        missing = sorted(prior_other_ids - resulting_ids)
        raise RuntimeError(f"Refusing to write catalog: would drop existing regions {missing}")

    catalog["schemaVersion"] = 1
    catalog["source"] = "geofabrik-osmandmapcreator"
    catalog["generatedAt"] = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog["regions"] = regions

    args.catalog.parent.mkdir(parents=True, exist_ok=True)
    tmp_path = args.catalog.with_suffix(args.catalog.suffix + ".tmp")
    with tmp_path.open("w", encoding="utf-8") as fh:
        json.dump(catalog, fh, indent=2, ensure_ascii=False)
        fh.write("\n")
    os.replace(tmp_path, args.catalog)

    print(
        f"Updated {args.catalog} with {args.region_id}: "
        f"{obf_path.name} ({size_bytes} bytes, sha256={obf_sha256[:12]}...)"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
