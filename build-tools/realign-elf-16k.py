#!/usr/bin/env python3
"""Relayout ELF64 PT_LOAD file offsets for Android 16 KB page-size devices.

This is a last-resort helper for third-party binaries whose source is not available here
(currently the prebuilt clvk/LLVM libOpenCL.so). Prefer rebuilding from source with
`-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384`.

For every PT_LOAD it:
  * keeps p_vaddr, p_paddr, p_filesz, p_memsz and all loaded bytes unchanged;
  * pads the file before each segment so p_offset % 0x4000 == p_vaddr % 0x4000;
  * sets p_align to 0x4000;
  * moves dependent program/section headers (PT_DYNAMIC, PT_TLS, PT_GNU_RELRO,
    section headers and .shstrtab) to the same bytes at their new file offsets.

No virtual address, relocation, symbol or instruction is rewritten.
"""

from __future__ import annotations

import argparse
import os
import shutil
import struct
import sys
import tempfile
from pathlib import Path

PAGE = 0x4000
PT_LOAD = 1
SHT_NOBITS = 8
ELF_HEADER_SIZE = 64
PHDR_SIZE = 56
SHDR_SIZE = 64
PACK_PHDR = struct.Struct("<IIQQQQQQ")
PACK_SHDR = struct.Struct("<IIQQQQIIQQ")


def u16(data: bytes, offset: int) -> int:
    return struct.unpack_from("<H", data, offset)[0]


def u32(data: bytes, offset: int) -> int:
    return struct.unpack_from("<I", data, offset)[0]


def u64(data: bytes, offset: int) -> int:
    return struct.unpack_from("<Q", data, offset)[0]


def fail(message: str) -> "NoReturn":
    raise SystemExit(f"error: {message}")


def load_segment_is_aligned(offset: int, vaddr: int, align: int) -> bool:
    return align >= PAGE and (align & (align - 1)) == 0 and offset % PAGE == vaddr % PAGE


def realign(data: bytes) -> bytes:
    if len(data) < ELF_HEADER_SIZE or data[:4] != b"\x7fELF":
        fail("not an ELF file")
    if data[4] != 2:
        fail("only ELF64 is supported")
    if data[5] != 1:
        fail("only little-endian ELF is supported")
    e_type = u16(data, 16)
    e_machine = u16(data, 18)
    if e_type not in (2, 3) or e_machine != 183:
        fail("expected an AArch64 executable or shared object")

    e_phoff = u64(data, 32)
    e_shoff = u64(data, 40)
    e_phentsize = u16(data, 54)
    e_phnum = u16(data, 56)
    e_shentsize = u16(data, 58)
    e_shnum = u16(data, 60)
    if e_phentsize < PHDR_SIZE or e_shentsize < SHDR_SIZE:
        fail("unexpected ELF header sizes")

    phdrs = []
    for index in range(e_phnum):
        pos = e_phoff + index * e_phentsize
        fields = list(PACK_PHDR.unpack_from(data, pos))
        phdrs.append({"index": index, "pos": pos, "orig": fields[:], "fields": fields})

    loads = [ph for ph in phdrs if ph["fields"][0] == PT_LOAD]
    loads.sort(key=lambda ph: ph["fields"][2])
    if not loads or loads[0]["fields"][2] != 0:
        fail("the first PT_LOAD must start at file offset zero")

    already_aligned = all(
        load_segment_is_aligned(ph["fields"][2], ph["fields"][3], ph["fields"][7])
        for ph in loads
    )
    if already_aligned:
        return data

    # Build the new file, placing loaded segments in original order and preserving gaps/tail.
    out = bytearray()
    regions: list[tuple[int, int, int]] = []
    previous_orig_end = 0
    new_load_offsets: dict[int, int] = {}

    for order, ph in enumerate(loads):
        p_type, p_flags, orig_off, vaddr, paddr, filesz, memsz, align = ph["fields"]
        if not filesz or memsz < filesz or orig_off + filesz > len(data):
            fail(f"unsupported PT_LOAD #{order}")
        if orig_off < previous_orig_end:
            fail("overlapping PT_LOAD segments are not supported")
        if orig_off > previous_orig_end:
            gap = data[previous_orig_end:orig_off]
            gap_start = len(out)
            out.extend(gap)
            regions.append((previous_orig_end, orig_off, gap_start - previous_orig_end))
        if order == 0:
            new_off = 0
        else:
            minimum = len(out)
            desired_remainder = vaddr % PAGE
            new_off = minimum + ((desired_remainder - minimum) % PAGE)
        if new_off < len(out):
            fail("internal relocation error")
        out.extend(b"\x00" * (new_off - len(out)))
        out.extend(data[orig_off:orig_off + filesz])
        shift = new_off - orig_off
        regions.append((orig_off, orig_off + filesz, shift))
        new_load_offsets[ph["index"]] = new_off
        previous_orig_end = orig_off + filesz

    tail_new_start = len(out)
    out.extend(data[previous_orig_end:])
    regions.append((previous_orig_end, len(data), tail_new_start - previous_orig_end))

    def mapped(orig_offset: int) -> int:
        for start, end, shift in regions:
            if start <= orig_offset < end:
                return orig_offset + shift
        if orig_offset == len(data):
            return len(out)
        fail(f"file offset 0x{orig_offset:x} is not covered by any segment or the tail")

    if e_shoff < ELF_HEADER_SIZE or e_shoff + e_shnum * e_shentsize > len(data):
        fail("invalid section header table")
    new_e_shoff = mapped(e_shoff)

    # Update program headers (the table lives in the first, unshifted PT_LOAD).
    for ph in phdrs:
        fields = ph["fields"]
        p_type, p_flags, p_offset, vaddr, paddr, filesz, memsz, align = fields
        if p_type == PT_LOAD:
            fields[2] = new_load_offsets[ph["index"]]
            fields[7] = PAGE
        elif p_offset > 0:
            fields[2] = mapped(p_offset)
        PACK_PHDR.pack_into(out, ph["pos"], *fields)

    # Update section file offsets so tools still map every section to its original bytes.
    for index in range(e_shnum):
        pos = new_e_shoff + index * e_shentsize
        fields = list(PACK_SHDR.unpack_from(out, pos))
        sh_type = fields[1]
        orig_offset = u64(data, e_shoff + index * e_shentsize + 24)
        sh_size = fields[5]
        if orig_offset > 0 and (sh_size > 0 or sh_type == SHT_NOBITS):
            fields[4] = mapped(orig_offset)
        PACK_SHDR.pack_into(out, pos, *fields)

    struct.pack_into("<Q", out, 40, new_e_shoff)
    return bytes(out)


def verify(data: bytes, label: str) -> None:
    e_phoff = u64(data, 32)
    e_phentsize = u16(data, 54)
    e_phnum = u16(data, 56)
    loads = []
    for index in range(e_phnum):
        fields = PACK_PHDR.unpack_from(data, e_phoff + index * e_phentsize)
        if fields[0] != PT_LOAD:
            continue
        p_offset, vaddr, paddr, filesz, memsz, align = fields[2], fields[3], fields[4], fields[5], fields[6], fields[7]
        if not load_segment_is_aligned(p_offset, vaddr, align):
            fail(f"{label}: PT_LOAD offset=0x{p_offset:x} vaddr=0x{vaddr:x} align=0x{align:x} is not 16 KB compatible")
        if p_offset + filesz > len(data) or filesz > memsz:
            fail(f"{label}: invalid PT_LOAD bounds")
        loads.append((p_offset, p_offset + filesz))
    if not loads:
        fail(f"{label}: no PT_LOAD segments")
    for (_, prev_end), (next_start, _) in zip(loads, loads[1:]):
        if next_start < prev_end:
            fail(f"{label}: relocated PT_LOAD segments overlap")
    print(f"OK {label}: {len(loads)} PT_LOAD segment(s), all p_align={PAGE:#x} and offset/vaddr congruent modulo {PAGE:#x}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path)
    parser.add_argument("-o", "--output", type=Path)
    parser.add_argument("--check-only", action="store_true")
    args = parser.parse_args()
    data = args.input.read_bytes()
    if args.check_only:
        verify(data, str(args.input))
        return 0
    patched = realign(data)
    verify(patched, str(args.output or args.input))
    destination = args.output or args.input
    if destination.resolve() == args.input.resolve() and patched == data:
        return 0
    destination.parent.mkdir(parents=True, exist_ok=True)
    fd, temporary = tempfile.mkstemp(prefix="elf16k-", dir=str(destination.parent))
    try:
        with os.fdopen(fd, "wb") as stream:
            stream.write(patched)
        if destination.exists():
            shutil.copymode(destination, temporary)
        os.replace(temporary, destination)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except BrokenPipeError:
        sys.exit(1)
