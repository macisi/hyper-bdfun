#!/usr/bin/env python3
"""Verify 16KB page-size alignment for all native .so libraries inside APKs."""

from __future__ import annotations

import pathlib
import struct
import sys
import zipfile

PAGE_SIZE_16KB = 16384
ELF_MAGIC = b"\x7fELF"
ELFCLASS32 = 1
ELFCLASS64 = 2
ELFDATA2LSB = 1
PT_LOAD = 1
LOCAL_HEADER_STRUCT = struct.Struct("<4sHHHHHIIIHH")


def _zip_data_offset(apk_bytes: bytes, info: zipfile.ZipInfo) -> int:
    offset = info.header_offset
    header = apk_bytes[offset : offset + LOCAL_HEADER_STRUCT.size]
    if len(header) != LOCAL_HEADER_STRUCT.size:
        raise ValueError(f"{info.filename}: truncated local file header at {offset}")
    sig, *fields = LOCAL_HEADER_STRUCT.unpack(header)
    if sig != b"PK\x03\x04":
        raise ValueError(f"{info.filename}: invalid local file header signature {sig!r}")
    name_len = fields[-2]
    extra_len = fields[-1]
    return offset + LOCAL_HEADER_STRUCT.size + name_len + extra_len


def _elf_load_alignments(elf_bytes: bytes, filename: str) -> list[int]:
    if len(elf_bytes) < 52 or elf_bytes[:4] != ELF_MAGIC:
        raise ValueError(f"{filename}: not a valid ELF binary")
    ei_class = elf_bytes[4]
    ei_data = elf_bytes[5]
    if ei_data != ELFDATA2LSB:
        raise ValueError(f"{filename}: unsupported ELF endianness {ei_data}")
    if ei_class == ELFCLASS64:
        e_phoff, _, _, _, e_phentsize, e_phnum = struct.unpack_from("<QQIHHH", elf_bytes, 32)
        phdr_fmt = "<IIQQQQQQ"
        align_idx = 7
    elif ei_class == ELFCLASS32:
        e_phoff, _, _, _, e_phentsize, e_phnum = struct.unpack_from("<IIIHHH", elf_bytes, 28)
        phdr_fmt = "<IIIIIIII"
        align_idx = 7
    else:
        raise ValueError(f"{filename}: unsupported ELF class {ei_class}")

    alignments: list[int] = []
    ph_struct = struct.Struct(phdr_fmt)
    if e_phentsize < ph_struct.size:
        raise ValueError(f"{filename}: e_phentsize {e_phentsize} smaller than {ph_struct.size}")
    for idx in range(e_phnum):
        pos = e_phoff + idx * e_phentsize
        chunk = elf_bytes[pos : pos + ph_struct.size]
        if len(chunk) != ph_struct.size:
            raise ValueError(f"{filename}: truncated program header #{idx}")
        unpacked = ph_struct.unpack(chunk)
        p_type = unpacked[0]
        if p_type == PT_LOAD:
            alignments.append(unpacked[align_idx])
    if not alignments:
        raise ValueError(f"{filename}: no PT_LOAD segments found")
    return alignments


def check_apk(apk_path: pathlib.Path) -> list[str]:
    if not apk_path.is_file():
        return [f"{apk_path}: APK file not found"]
    apk_bytes = apk_path.read_bytes()
    errors: list[str] = []
    checked = 0
    with zipfile.ZipFile(apk_path, "r") as zf:
        for info in zf.infolist():
            if not (info.filename.startswith("lib/") and info.filename.endswith(".so")):
                continue
            checked += 1
            if info.compress_type != zipfile.ZIP_STORED:
                errors.append(
                    f"{apk_path}: {info.filename} must be ZIP_STORED (0), got {info.compress_type}"
                )
                continue
            try:
                data_offset = _zip_data_offset(apk_bytes, info)
            except ValueError as exc:
                errors.append(f"{apk_path}: {exc}")
                continue
            if data_offset % PAGE_SIZE_16KB != 0:
                errors.append(
                    f"{apk_path}: {info.filename} ZIP data offset {data_offset} is not 16KB-aligned"
                )
            try:
                elf_bytes = zf.read(info.filename)
                alignments = _elf_load_alignments(elf_bytes, info.filename)
            except ValueError as exc:
                errors.append(f"{apk_path}: {exc}")
                continue
            for idx, p_align in enumerate(alignments):
                if p_align < PAGE_SIZE_16KB or p_align % PAGE_SIZE_16KB != 0:
                    errors.append(
                        f"{apk_path}: {info.filename} PT_LOAD[{idx}] p_align={hex(p_align)} < 16KB"
                    )
    if not errors:
        print(f"OK {apk_path}: verified {checked} native .so entries for 16KB alignment")
    return errors


def main(argv: list[str]) -> int:
    if not argv:
        print("Usage: check-16kb-alignment.py <apk> [<apk> ...]", file=sys.stderr)
        return 2
    all_errors: list[str] = []
    for raw_path in argv:
        all_errors.extend(check_apk(pathlib.Path(raw_path)))
    if all_errors:
        for err in all_errors:
            print(f"ERROR: {err}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
