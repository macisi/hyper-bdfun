#!/usr/bin/env python3
"""Unit tests for tools/generate-update-manifest.py."""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path

MODULE_PATH = Path(__file__).with_name("generate-update-manifest.py")
SPEC = importlib.util.spec_from_file_location("generate_update_manifest", MODULE_PATH)
assert SPEC and SPEC.loader
MOD = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MOD)


class UpdateManifestGeneratorTest(unittest.TestCase):
    def test_parse_version_matches_app_version_codes(self) -> None:
        self.assertEqual(MOD.parse_version("v2.1.0"), ("2.1.0", 20100))
        self.assertEqual(MOD.parse_version("vpreview-5.1"), ("preview-5.1", 501))
        self.assertEqual(MOD.parse_version("preview-3.9.4"), ("preview-3.9.4", -1))

    def test_parse_sha256_sums_handles_binary_and_text_formats(self) -> None:
        digest = "a" * 64
        text = f"{digest}  hyper-bdfun-v2.1.0.apk\n{'B' * 64} *./release/other.apk\ninvalid line\n"
        parsed = MOD.parse_sha256_sums(text)
        self.assertEqual(parsed["hyper-bdfun-v2.1.0.apk"], digest)
        self.assertEqual(parsed["other.apk"], "b" * 64)

    def test_normalize_mirror_prefixes_filters_unsafe_entries(self) -> None:
        cleaned = MOD.normalize_mirror_prefixes([
            "https://ghfast.top",
            "http://insecure.example.com/",
            "https://user@evil.example.com/",
            "https://gh-proxy.com/?next=1",
            "https://hk.gh-proxy.com/",
            "https://ghfast.top/",
        ])
        self.assertEqual(cleaned, ["https://ghfast.top/", "https://hk.gh-proxy.com/"])

    def test_build_manifest_excludes_drafts_foreign_urls_and_resolves_sha256(self) -> None:
        digest_210 = "1" * 64
        digest_200 = "2" * 64
        raw = [
            {
                "tag_name": "v2.0.0",
                "draft": False,
                "prerelease": False,
                "published_at": "2026-12-20T00:00:00Z",
                "body": "- Old note",
                "html_url": "https://github.com/macisi/hyper-bdfun/releases/tag/v2.0.0",
                "assets": [
                    {
                        "name": "hyper-bdfun-v2.0.0.apk",
                        "size": 12345678,
                        "browser_download_url": "https://github.com/macisi/hyper-bdfun/releases/download/v2.0.0/hyper-bdfun-v2.0.0.apk",
                    },
                    {
                        "name": "SHA256SUMS.txt",
                        "browser_download_url": "https://github.com/macisi/hyper-bdfun/releases/download/v2.0.0/SHA256SUMS.txt",
                    },
                ],
            },
            {
                "tag_name": "v2.1.0",
                "draft": False,
                "prerelease": False,
                "published_at": "2026-12-25T00:00:00Z",
                "body": "- New note",
                "html_url": "https://github.com/macisi/hyper-bdfun/releases/tag/v2.1.0",
                "assets": [
                    {
                        "name": "hyper-bdfun-v2.1.0.apk",
                        "size": 23456789,
                        "browser_download_url": "https://github.com/macisi/hyper-bdfun/releases/download/v2.1.0/hyper-bdfun-v2.1.0.apk",
                    },
                    {
                        "name": "hyper-bdfun-v2.1.0-debug.apk",
                        "size": 999,
                        "browser_download_url": "https://github.com/macisi/hyper-bdfun/releases/download/v2.1.0/hyper-bdfun-v2.1.0-debug.apk",
                    },
                ],
            },
            {
                "tag_name": "v9.9.9",
                "draft": True,
                "prerelease": False,
                "published_at": "2026-12-26T00:00:00Z",
                "body": "Draft",
                "html_url": "https://github.com/macisi/hyper-bdfun/releases/tag/v9.9.9",
                "assets": [],
            },
            {
                "tag_name": "v1.0.0",
                "draft": False,
                "prerelease": False,
                "published_at": "2026-12-01T00:00:00Z",
                "body": "Foreign",
                "html_url": "https://github.com/macisi/hyper-bdfun/releases/tag/v1.0.0",
                "assets": [
                    {
                        "name": "foreign.apk",
                        "size": 1000,
                        "browser_download_url": "https://github.com/QxTeak/bdFun/releases/download/v1.0.0/foreign.apk",
                    }
                ],
            },
        ]

        manifest = MOD.build_manifest(
            raw_releases=raw,
            local_sha256_map={"hyper-bdfun-v2.1.0.apk": digest_210},
            sha256_fetcher=lambda _url: f"{digest_200}  hyper-bdfun-v2.0.0.apk\n",
            generated_at="2026-12-25T14:00:00Z",
        )
        self.assertEqual(manifest["schemaVersion"], 1)
        self.assertEqual([r["version"] for r in manifest["releases"]], ["2.1.0", "2.0.0", "1.0.0"])
        self.assertEqual(manifest["releases"][0]["sha256"], digest_210)
        self.assertEqual(manifest["releases"][0]["apkSize"], 23456789)
        self.assertEqual(manifest["releases"][1]["sha256"], digest_200)
        self.assertIsNone(manifest["releases"][2]["apkUrl"])

    def test_build_manifest_ignores_non_apk_assets_and_formats_utc_timestamp(self) -> None:
        raw = [
            {
                "tag_name": "v2.3.1",
                "draft": False,
                "prerelease": False,
                "published_at": "2026-12-26T05:00:00Z",
                "body": "- Release",
                "html_url": "https://github.com/macisi/hyper-bdfun/releases/tag/v2.3.1",
                "assets": [
                    {
                        "name": "update-manifest.json",
                        "size": 4096,
                        "browser_download_url": "https://github.com/macisi/hyper-bdfun/releases/download/v2.3.1/update-manifest.json",
                    },
                    {
                        "name": "hyper-bdfun-v2.3.1.apk",
                        "size": 34567890,
                        "browser_download_url": "https://github.com/macisi/hyper-bdfun/releases/download/v2.3.1/hyper-bdfun-v2.3.1.apk",
                    },
                ],
            }
        ]
        manifest = MOD.build_manifest(raw_releases=raw)
        self.assertRegex(manifest["generatedAt"], r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$")
        self.assertEqual(manifest["releases"][0]["apkName"], "hyper-bdfun-v2.3.1.apk")
        self.assertEqual(manifest["releases"][0]["apkSize"], 34567890)

    def test_load_update_policy_and_embed_fields(self) -> None:
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            policy_path = Path(tmp) / "update-policy.json"
            policy_path.write_text('{"minSupportedVersion":"2.6.0","forceUpdateMessage":"请更新"}', encoding="utf-8")
            policy = MOD.load_update_policy(policy_file=str(policy_path))
            self.assertEqual(policy["minSupportedVersion"], "2.6.0")
            self.assertEqual(policy["minSupportedVersionCode"], 20600)
            self.assertEqual(policy["forceUpdateMessage"], "请更新")
            overridden = MOD.load_update_policy(policy_file=str(policy_path), min_supported_override="v2.6.2")
            self.assertEqual(overridden["minSupportedVersionCode"], 20602)
            with self.assertRaises(ValueError):
                MOD.load_update_policy(min_supported_override="not-a-version")
            manifest = MOD.build_manifest(raw_releases=[], policy=policy)
            self.assertEqual(manifest["minSupportedVersion"], "2.6.0")
            self.assertEqual(manifest["minSupportedVersionCode"], 20600)
            self.assertEqual(manifest["forceUpdateMessage"], "请更新")


if __name__ == "__main__":
    unittest.main()
