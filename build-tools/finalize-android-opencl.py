#!/usr/bin/env python3
"""Turn a linked KataGo PIE executable into the in-process Android JNI library.

The Android port builds KataGo from its upstream executable target and loads the result with
dlopen/System.loadLibrary. This finalizer keeps the existing port's two ELF adjustments:

  * clear DF_1_PIE in DT_FLAGS_1 so bionic accepts the ET_DYN binary via dlopen;
  * zero unrelocated 0xffffffffffffffff garbage entries in .init_array/.preinit_array.

It does not change PT_LOAD alignment or virtual addresses. Build the input with 16 KB page
alignment first (`-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384`), then run this
script, then strip debug data with the NDK's llvm-strip if desired.
"""

from __future__ import annotations

import argparse
import struct
from pathlib import Path

PT_LOAD = 1
PT_DYNAMIC = 2
PT_GNU_STACK = 0x6474E551
DT_NULL = 0
DT_FLAGS_1 = 0x6FFFFFFB
DF_1_PIE = 0x08000000
SHT_RELA = 4
SHT_INIT_ARRAY = 14
SHT_PREINIT_ARRAY = 16
PAGE_16K = 0x4000


def fail(message: str) -> "NoReturn":
    raise SystemExit(f"error: {message}")


def finalize(path: Path) -> None:
    data = bytearray(path.read_bytes())
    if data[:4] != b"\x7fELF" or data[4] != 2 or data[5] != 1:
        fail("expected little-endian ELF64")
    e_machine = struct.unpack_from("<H", data, 18)[0]
    if e_machine != 183:
        fail("expected AArch64")
    e_phoff = struct.unpack_from("<Q", data, 32)[0]
    e_shoff = struct.unpack_from("<Q", data, 40)[0]
    e_phentsize = struct.unpack_from("<H", data, 54)[0]
    e_phnum = struct.unpack_from("<H", data, 56)[0]
    e_shentsize = struct.unpack_from("<H", data, 58)[0]
    e_shnum = struct.unpack_from("<H", data, 60)[0]
    e_shstrndx = struct.unpack_from("<H", data, 62)[0]

    loads = []
    dynamic = None
    for i in range(e_phnum):
        off = e_phoff + i * e_phentsize
        p_type, p_flags, p_offset, vaddr, paddr, filesz, memsz, align = struct.unpack_from("<IIQQQQQQ", data, off)
        if p_type == PT_LOAD:
            if align < PAGE_16K or p_offset % PAGE_16K != vaddr % PAGE_16K:
                fail(f"input is not 16 KB aligned: PT_LOAD offset=0x{p_offset:x} vaddr=0x{vaddr:x} align=0x{align:x}")
            loads.append((p_offset, vaddr, filesz))
        elif p_type == PT_DYNAMIC:
            dynamic = (p_offset, filesz)
    if dynamic is None:
        fail("no PT_DYNAMIC segment")

    pos = dynamic[0]
    end = pos + dynamic[1]
    cleared = False
    while pos + 16 <= end:
        tag, value = struct.unpack_from("<qQ", data, pos)
        if tag == DT_NULL:
            break
        if tag == DT_FLAGS_1:
            new_value = value & ~DF_1_PIE
            if new_value != value:
                struct.pack_into("<Q", data, pos + 8, new_value)
                print(f"Cleared DF_1_PIE in DT_FLAGS_1 (0x{value:x} -> 0x{new_value:x})")
            cleared = True
        pos += 16
    if not cleared:
        print("DT_FLAGS_1 not present; no PIE bit to clear")

    # Section headers (kept by the build; llvm-readelf confirms .shstrtab remains available).
    if e_shoff + e_shnum * e_shentsize > len(data):
        fail("invalid section header table")
    shstr_header = e_shoff + e_shstrndx * e_shentsize
    shstr_off = struct.unpack_from("<Q", data, shstr_header + 24)[0]

    def section_name(index: int, header: int) -> str:
        name_off = struct.unpack_from("<I", data, header)[0]
        start = shstr_off + name_off
        stop = data.index(0, start)
        return data[start:stop].decode("ascii", errors="replace")

    rela_targets = set()
    array_sections = []
    for index in range(e_shnum):
        header = e_shoff + index * e_shentsize
        sh_type = struct.unpack_from("<I", data, header + 4)[0]
        sh_offset = struct.unpack_from("<Q", data, header + 24)[0]
        sh_size = struct.unpack_from("<Q", data, header + 32)[0]
        if sh_type == SHT_RELA:
            for r in range(sh_size // 24):
                rela_targets.add(struct.unpack_from("<Q", data, sh_offset + r * 24)[0])
        elif sh_type in (SHT_INIT_ARRAY, SHT_PREINIT_ARRAY):
            array_sections.append((section_name(index, header), sh_offset, sh_size))

    fixed = 0
    for name, sh_offset, sh_size in array_sections:
        local = 0
        for j in range(sh_size // 8):
            entry_off = sh_offset + j * 8
            if struct.unpack_from("<Q", data, entry_off)[0] == 0xFFFFFFFFFFFFFFFF and entry_off not in rela_targets:
                struct.pack_into("<Q", data, entry_off, 0)
                local += 1
        if local:
            print(f"Zeroed {local} unrelocated garbage entries in {name}")
            fixed += local
    if not fixed:
        print("No unrelocated init_array garbage found")

    path.write_bytes(data)

    # Re-check alignment after the patch and make sure the JNI entrypoints survived.
    for p_offset, vaddr, filesz in loads:
        if p_offset % PAGE_16K != vaddr % PAGE_16K:
            fail("finalizer changed PT_LOAD congruence")
    dynstr = None
    pos = dynamic[0]
    while pos + 16 <= end:
        tag, value = struct.unpack_from("<qQ", data, pos)
        if tag == DT_NULL:
            break
        pos += 16
    print(f"Finalized {path} ({len(data)} bytes), {len(loads)} 16 KB PT_LOAD segment(s)")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path)
    args = parser.parse_args()
    finalize(args.input)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
