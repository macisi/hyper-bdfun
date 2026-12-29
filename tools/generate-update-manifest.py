#!/usr/bin/env python3
"""从 GitHub Releases 汇总静态 update-manifest.json（零外部账号依赖）。"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import os
import re
import subprocess
import sys
import urllib.request
from pathlib import Path
from typing import Any

OFFICIAL_DOWNLOAD_PREFIX = "https://github.com/macisi/hyper-bdfun/releases/download/"
DEFAULT_MIRROR_PREFIXES = [
    "https://ghfast.top/",
    "https://gh-proxy.com/",
    "https://hk.gh-proxy.com/",
    "https://ghproxy.net/",
]
PREVIEW_RE = re.compile(r"^preview-(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)$")
STABLE_RE = re.compile(r"^(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)$")
SHA256_LINE_RE = re.compile(r"^([0-9a-fA-F]{64})\s+\*?(.+)$")
MIRROR_PREFIX_RE = re.compile(
    r"^https://[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+(?::[0-9]{1,5})?(?:/[A-Za-z0-9._~/-]*)?$"
)


def parse_version(tag: str) -> tuple[str, int]:
    name = tag[1:] if tag.startswith("v") else tag
    preview = PREVIEW_RE.fullmatch(name)
    if preview:
        return name, int(preview.group(1)) * 100 + int(preview.group(2))
    stable = STABLE_RE.fullmatch(name)
    if stable:
        return name, int(stable.group(1)) * 10000 + int(stable.group(2)) * 100 + int(stable.group(3))
    return name, -1


def normalize_mirror_prefixes(raw_prefixes: list[str]) -> list[str]:
    result: list[str] = []
    seen: set[str] = set()
    for raw in raw_prefixes:
        value = raw.strip()
        if not value or not MIRROR_PREFIX_RE.fullmatch(value):
            continue
        normalized = value if value.endswith("/") else value + "/"
        if normalized not in seen:
            seen.add(normalized)
            result.append(normalized)
    return result or list(DEFAULT_MIRROR_PREFIXES)


def parse_sha256_sums(content: str) -> dict[str, str]:
    mapping: dict[str, str] = {}
    for raw_line in content.splitlines():
        line = raw_line.strip()
        if not line:
            continue
        match = SHA256_LINE_RE.fullmatch(line)
        if not match:
            continue
        digest = match.group(1).lower()
        filename = Path(match.group(2).strip()).name
        if filename:
            mapping[filename] = digest
    return mapping


def fetch_text_url(url: str, token: str | None = None) -> str | None:
    headers = {"User-Agent": "hyper-bdfun-manifest-generator"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    request = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            if response.status != 200:
                return None
            return response.read().decode("utf-8", errors="replace")
    except Exception:
        return None


def fetch_github_releases(repo: str) -> list[dict[str, Any]]:
    proc = subprocess.run(
        ["gh", "api", "--paginate", "--slurp", f"repos/{repo}/releases?per_page=100"],
        check=True,
        capture_output=True,
        text=True,
    )
    pages = json.loads(proc.stdout)
    releases: list[dict[str, Any]] = []
    for page in pages:
        if isinstance(page, list):
            releases.extend(page)
    return releases


def load_update_policy(
    policy_file: str = "",
    min_supported_override: str = "",
    force_message_override: str = "",
) -> dict[str, Any]:
    raw_policy: dict[str, Any] = {}
    if policy_file:
        path = Path(policy_file)
        if path.is_file():
            loaded = json.loads(path.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                raw_policy = loaded
    raw_min = min_supported_override.strip() if min_supported_override.strip() else str(raw_policy.get("minSupportedVersion") or "").strip()
    raw_msg = force_message_override.strip() if force_message_override.strip() else str(raw_policy.get("forceUpdateMessage") or "").strip()
    if not raw_min:
        return {}
    version_name, version_code = parse_version(raw_min)
    if version_code < 0:
        raise ValueError(f"Invalid minSupportedVersion: {raw_min}")
    return {
        "minSupportedVersion": version_name,
        "minSupportedVersionCode": version_code,
        "forceUpdateMessage": raw_msg,
    }


def build_manifest(
    raw_releases: list[dict[str, Any]],
    mirror_prefixes: list[str] | None = None,
    local_sha256_map: dict[str, str] | None = None,
    sha256_fetcher: Any = None,
    generated_at: str | None = None,
    policy: dict[str, Any] | None = None,
) -> dict[str, Any]:
    local_sums = dict(local_sha256_map or {})
    entries: list[dict[str, Any]] = []
    for item in raw_releases:
        if item.get("draft"):
            continue
        tag = str(item.get("tag_name") or "").strip()
        if not tag:
            continue
        version_name, version_code = parse_version(tag)
        assets = item.get("assets") or []
        apks = [
            asset
            for asset in assets
            if str(asset.get("name") or "").endswith(".apk")
            and "debug" not in str(asset.get("name") or "").lower()
        ]
        apk_asset = apks[0] if len(apks) == 1 else None
        apk_url = None
        apk_name = None
        apk_size = None
        if apk_asset is not None:
            candidate_url = str(apk_asset.get("browser_download_url") or "")
            if candidate_url.startswith(OFFICIAL_DOWNLOAD_PREFIX):
                apk_url = candidate_url
                apk_name = str(apk_asset.get("name") or "")
                size_val = apk_asset.get("size")
                if isinstance(size_val, int) and size_val > 0:
                    apk_size = size_val

        sha256 = local_sums.get(apk_name) if apk_name else None
        if apk_name and not sha256 and sha256_fetcher is not None:
            sums_asset = next(
                (asset for asset in assets if str(asset.get("name") or "") == "SHA256SUMS.txt"),
                None,
            )
            sums_url = str(sums_asset.get("browser_download_url") or "") if sums_asset else ""
            if sums_url.startswith(OFFICIAL_DOWNLOAD_PREFIX):
                sums_text = sha256_fetcher(sums_url)
                if sums_text:
                    sha256 = parse_sha256_sums(sums_text).get(apk_name)

        entry: dict[str, Any] = {
            "tag": tag,
            "version": version_name,
            "versionCode": version_code,
            "prerelease": bool(item.get("prerelease")) or version_name.startswith("preview-"),
            "publishedAt": str(item.get("published_at") or ""),
            "notes": str(item.get("body") or ""),
            "pageUrl": str(item.get("html_url") or ""),
            "apkName": apk_name,
            "apkSize": apk_size,
            "apkUrl": apk_url,
            "sha256": sha256,
        }
        entries.append(entry)

    entries.sort(key=lambda r: (r["versionCode"], r["publishedAt"]), reverse=True)
    timestamp = generated_at or dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    manifest: dict[str, Any] = {
        "schemaVersion": 1,
        "generatedAt": timestamp,
        "mirrorPrefixes": normalize_mirror_prefixes(mirror_prefixes or DEFAULT_MIRROR_PREFIXES),
        "releases": entries,
    }
    if policy and policy.get("minSupportedVersion") and int(policy.get("minSupportedVersionCode", -1)) > 0:
        manifest["minSupportedVersion"] = policy["minSupportedVersion"]
        manifest["minSupportedVersionCode"] = int(policy["minSupportedVersionCode"])
        if policy.get("forceUpdateMessage"):
            manifest["forceUpdateMessage"] = str(policy["forceUpdateMessage"])
    return manifest


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Generate static update-manifest.json from GitHub Releases")
    parser.add_argument("--repo", default=os.environ.get("GH_REPO", "macisi/hyper-bdfun"))
    parser.add_argument("--output", required=True, help="Output path for update-manifest.json")
    parser.add_argument("--mirrors", default=os.environ.get("UPDATE_MIRROR_PREFIXES", ""))
    parser.add_argument("--local-sha256-file", default="", help="Optional local SHA256SUMS.txt for newest release")
    parser.add_argument("--releases-json", default="", help="Optional local releases JSON file for offline testing")
    parser.add_argument("--policy-file", default="config/update-policy.json", help="Persistent update policy JSON")
    parser.add_argument("--min-supported-version", default=os.environ.get("UPDATE_MIN_SUPPORTED_VERSION", ""))
    parser.add_argument("--force-update-message", default=os.environ.get("UPDATE_FORCE_MESSAGE", ""))
    args = parser.parse_args(argv)

    raw_releases = (
        json.loads(Path(args.releases_json).read_text(encoding="utf-8"))
        if args.releases_json
        else fetch_github_releases(args.repo)
    )
    mirror_list = [p.strip() for p in args.mirrors.split(",") if p.strip()] if args.mirrors else DEFAULT_MIRROR_PREFIXES
    local_sums = (
        parse_sha256_sums(Path(args.local_sha256_file).read_text(encoding="utf-8"))
        if args.local_sha256_file and Path(args.local_sha256_file).exists()
        else {}
    )
    policy = load_update_policy(
        policy_file=args.policy_file,
        min_supported_override=args.min_supported_version,
        force_message_override=args.force_update_message,
    )
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    manifest = build_manifest(
        raw_releases=raw_releases,
        mirror_prefixes=mirror_list,
        local_sha256_map=local_sums,
        sha256_fetcher=lambda url: fetch_text_url(url, token),
        policy=policy,
    )
    out_path = Path(args.output)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {out_path} with {len(manifest['releases'])} releases and {len(manifest['mirrorPrefixes'])} mirrors")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
