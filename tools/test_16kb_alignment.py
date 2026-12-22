#!/usr/bin/env python3
"""Unit tests for tools/check-16kb-alignment.py."""

from __future__ import annotations

import importlib.util
import pathlib
import struct
import tempfile
import unittest
import zipfile

CHECKER_PATH = pathlib.Path(__file__).resolve().with_name("check-16kb-alignment.py")
SPEC = importlib.util.spec_from_file_location("check_16kb_alignment", CHECKER_PATH)
assert SPEC and SPEC.loader
checker = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(checker)


def _build_elf64(p_align: int) -> bytes:
    ehdr_size = 64
    phdr_size = 56
    ehdr = bytearray(ehdr_size)
    ehdr[0:4] = b"\x7fELF"
    ehdr[4] = 2  # ELFCLASS64
    ehdr[5] = 1  # ELFDATA2LSB
    ehdr[6] = 1  # EV_CURRENT
    struct.pack_into("<HHIQQQIHHHHHH", ehdr, 16, 3, 183, 1, 0, ehdr_size, 0, 0, ehdr_size, phdr_size, 1, 0, 0, 0)
    phdr = struct.pack("<IIQQQQQQ", 1, 5, 0, 0, 0, 4096, 4096, p_align)
    return bytes(ehdr) + phdr + b"\x00" * 128


def _write_apk(
    path: pathlib.Path,
    elf_bytes: bytes,
    *,
    align_zip_data: bool = True,
    compress_type: int = zipfile.ZIP_STORED,
) -> None:
    entry_name = "lib/arm64-v8a/libsample.so"
    with zipfile.ZipFile(path, "w") as zf:
        info = zipfile.ZipInfo(entry_name)
        info.compress_type = compress_type
        if align_zip_data:
            base_header_end = 30 + len(entry_name.encode("utf-8"))
            pad = (-base_header_end) % checker.PAGE_SIZE_16KB
            info.extra = b"\x00" * pad
        zf.writestr(info, elf_bytes, compress_type=compress_type)


class Check16KbAlignmentTest(unittest.TestCase):
    def test_valid_16kb_aligned_apk_passes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            apk = pathlib.Path(tmp) / "valid.apk"
            _write_apk(apk, _build_elf64(0x4000), align_zip_data=True)
            self.assertEqual(checker.check_apk(apk), [])
            self.assertEqual(checker.main([str(apk)]), 0)

    def test_unaligned_zip_offset_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            apk = pathlib.Path(tmp) / "unaligned_zip.apk"
            _write_apk(apk, _build_elf64(0x4000), align_zip_data=False)
            errors = checker.check_apk(apk)
            self.assertTrue(any("ZIP data offset" in err for err in errors), errors)

    def test_4kb_elf_alignment_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            apk = pathlib.Path(tmp) / "small_p_align.apk"
            _write_apk(apk, _build_elf64(0x1000), align_zip_data=True)
            errors = checker.check_apk(apk)
            self.assertTrue(any("p_align=0x1000 < 16KB" in err for err in errors), errors)

    def test_compressed_so_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            apk = pathlib.Path(tmp) / "compressed.apk"
            _write_apk(
                apk,
                _build_elf64(0x4000),
                align_zip_data=False,
                compress_type=zipfile.ZIP_DEFLATED,
            )
            errors = checker.check_apk(apk)
            self.assertTrue(any("ZIP_STORED" in err for err in errors), errors)


if __name__ == "__main__":
    unittest.main()
