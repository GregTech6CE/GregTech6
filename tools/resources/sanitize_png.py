#!/usr/bin/env python3
"""Losslessly sanitize PNG assets for GT6CE (Python 3 stdlib only).

Default mode copies retained chunks (``IHDR``, ``PLTE``, ``tRNS``, ``IDAT``, ``IEND``)
byte-for-byte verbatim while dropping editor metadata chunks (``pHYs``, ``tIME``, ``iCCP``,
``tEXt``, ``gAMA``, ``sRGB``, ``cHRM``, etc.) and any trailing bytes after ``IEND``.
``IDAT`` is never decoded or re-encoded unless ``--optimize`` is explicitly requested.

Optional ``--optimize`` mode attempts lossless 1/2/4/8-bit indexed-palette (``PLTE``+``tRNS``)
re-encoding for non-interlaced PNGs with at most 256 unique RGBA colors, verifies bit-exact
RGBA round-trip equality before accepting, and writes the optimized stream only when strictly
smaller than the chunk-stripped stream.

Usage:
  python tools/resources/sanitize_png.py --changed
  python tools/resources/sanitize_png.py core/src/main/resources minecraft/src/main/resources
  python tools/resources/sanitize_png.py path/to/sprite.png --optimize
  python tools/resources/sanitize_png.py --changed --dry-run
"""

from __future__ import annotations

import argparse
import os
import struct
import subprocess
import sys
import zlib
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

import check_png_metadata as cpm  # noqa: E402

REPO_ROOT = SCRIPT_DIR.parents[1]


def build_chunk(chunk_type: str, payload: bytes) -> bytes:
    raw_type = chunk_type.encode("ascii")
    crc = zlib.crc32(raw_type + payload) & 0xFFFFFFFF
    return struct.pack(">I", len(payload)) + raw_type + payload + struct.pack(">I", crc)


def strip_chunks(data: bytes) -> bytes:
    """Drop non-retained chunks and trailing bytes while keeping retained chunks verbatim.

    Raises :class:`cpm.PngError` on structural corruption or bad CRC in any retained chunk.
    """
    chunks, trailing = cpm.walk_chunks(data)
    kept: list[tuple[str, bytes]] = []
    dropped = 0
    for name, payload, valid in chunks:
        if name in cpm.RETAINED:
            if not valid:
                raise cpm.PngError(f"bad CRC in retained chunk {name}")
            kept.append((name, payload))
        else:
            dropped += 1
    if dropped == 0 and trailing == 0:
        return data
    parts = [cpm.SIGNATURE]
    for name, payload in kept:
        parts.append(build_chunk(name, payload))
    return b"".join(parts)


def _pack_indexed_scanlines(indices: list[int], width: int, height: int, bit_depth: int) -> bytes:
    """Pack palette indices into filter-0 PNG scanlines at ``bit_depth`` (1, 2, 4, or 8)."""
    per_byte = 8 // bit_depth
    stride = (width * bit_depth + 7) // 8
    out = bytearray((stride + 1) * height)
    pos = 0
    for row in range(height):
        out[pos] = 0  # Filter type 0 (None)
        pos += 1
        row_start = row * width
        if bit_depth == 8:
            out[pos : pos + width] = bytes(indices[row_start : row_start + width])
            pos += width
        else:
            for byte_idx in range(stride):
                acc = 0
                for sub in range(per_byte):
                    col = byte_idx * per_byte + sub
                    val = indices[row_start + col] if col < width else 0
                    acc = (acc << bit_depth) | val
                out[pos] = acc
                pos += 1
    return bytes(out)


def optimize_indexed(stripped: bytes) -> bytes:
    """Try lossless 1/2/4/8-bit indexed-palette encoding with mandatory RGBA round-trip check.

    Returns ``stripped`` unchanged if the image cannot be losslessly indexed or does not shrink.
    """
    report = cpm.analyze(stripped)
    if report["error"] or report["interlace"] != 0 or report["depth"] == 16:
        return stripped
    decoded = cpm.decode_rgba(report)
    if decoded is None:
        return stripped
    width, height, rgba = decoded
    pixel_count = width * height
    unique_colors: dict[tuple[int, int, int, int], int] = {}
    for i in range(0, len(rgba), 4):
        color = (rgba[i], rgba[i + 1], rgba[i + 2], rgba[i + 3])
        if color not in unique_colors:
            if len(unique_colors) >= 256:
                return stripped
            unique_colors[color] = 0

    # Place translucent colors first so trailing opaque (alpha == 255) entries can be omitted from tRNS.
    palette_entries = sorted(unique_colors.keys(), key=lambda c: (c[3] == 255, c[3], c[0], c[1], c[2]))
    color_to_idx = {c: idx for idx, c in enumerate(palette_entries)}
    indices = [
        color_to_idx[(rgba[i], rgba[i + 1], rgba[i + 2], rgba[i + 3])]
        for i in range(0, len(rgba), 4)
    ]

    n_colors = len(palette_entries)
    if n_colors <= 2:
        bit_depth = 1
    elif n_colors <= 4:
        bit_depth = 2
    elif n_colors <= 16:
        bit_depth = 4
    else:
        bit_depth = 8

    plte = bytearray()
    alphas = bytearray()
    for r, g, b, a in palette_entries:
        plte.extend((r, g, b))
        alphas.append(a)
    # Trim trailing 255 entries from tRNS; omit tRNS completely when fully opaque.
    while alphas and alphas[-1] == 255:
        alphas.pop()

    ihdr = struct.pack(">IIBBBBB", width, height, bit_depth, 3, 0, 0, 0)
    raw_scanlines = _pack_indexed_scanlines(indices, width, height, bit_depth)
    idat_payload = zlib.compress(raw_scanlines, level=9)

    parts = [cpm.SIGNATURE, build_chunk("IHDR", ihdr), build_chunk("PLTE", bytes(plte))]
    if alphas:
        parts.append(build_chunk("tRNS", bytes(alphas)))
    parts.append(build_chunk("IDAT", idat_payload))
    parts.append(build_chunk("IEND", b""))
    candidate = b"".join(parts)

    if len(candidate) >= len(stripped):
        return stripped

    # Mandatory bit-exact RGBA round-trip verification before accepting.
    verify_report = cpm.analyze(candidate)
    verify_decoded = cpm.decode_rgba(verify_report)
    if verify_decoded is None or verify_decoded != (width, height, rgba):
        raise cpm.PngError("indexed optimization failed RGBA round-trip verification")
    return candidate


def sanitize_bytes(data: bytes, optimize: bool = False) -> bytes:
    """Return sanitized PNG bytes (chunk-stripped, plus optional verified indexed optimization)."""
    stripped = strip_chunks(data)
    if optimize:
        return optimize_indexed(stripped)
    return stripped


def changed_pngs(repo_root: Path) -> list[Path]:
    """Return added, modified, renamed, or untracked PNG files from ``git status``."""
    result = subprocess.run(
        ["git", "-C", str(repo_root), "status", "--porcelain", "-z"],
        capture_output=True,
        check=False,
    )
    if result.returncode != 0:
        stderr = result.stderr.decode("utf-8", errors="replace").strip()
        raise SystemExit(f"git status 失败: {stderr}")
    raw_entries = result.stdout.split(b"\0")
    files: list[Path] = []
    idx = 0
    while idx < len(raw_entries):
        entry = raw_entries[idx]
        idx += 1
        if not entry:
            continue
        status = entry[:2].decode("ascii", errors="replace")
        rel_path = entry[3:].decode("utf-8", errors="surrogateescape")
        # In -z porcelain output, rename/copy entries are followed by the original path.
        if status[0] in ("R", "C") or status[1] in ("R", "C"):
            idx += 1
        if "D" in status:
            continue
        candidate = repo_root / rel_path
        if candidate.is_file() and candidate.suffix.lower() == ".png":
            files.append(candidate)
    return sorted(set(files))


def collect_targets(paths: list[Path], use_changed: bool, repo_root: Path) -> list[Path]:
    found: list[Path] = []
    if use_changed:
        found.extend(changed_pngs(repo_root))
    for path in paths:
        if not path.exists():
            raise SystemExit(f"路径不存在: {path}")
        if path.is_dir():
            for file in sorted(path.rglob("*")):
                if file.is_file() and file.suffix.lower() == ".png":
                    found.append(file)
        elif path.is_file():
            found.append(path)
    return sorted(set(found))


def atomic_write(target: Path, content: bytes) -> None:
    tmp = target.with_name(target.name + ".sanitizing")
    try:
        tmp.write_bytes(content)
        os.replace(tmp, target)
    except Exception:
        if tmp.exists():
            tmp.unlink(missing_ok=True)
        raise


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("targets", nargs="*", type=Path, help="PNG files or directories to sanitize")
    parser.add_argument("--changed", action="store_true", help="sanitize PNG files reported by git status")
    parser.add_argument("--repo-root", type=Path, default=REPO_ROOT, help="repository root for --changed")
    parser.add_argument("--optimize", action="store_true", help="also try lossless indexed-palette re-encoding")
    parser.add_argument("--dry-run", action="store_true", help="report changes without modifying files")
    args = parser.parse_args()

    if not args.targets and not args.changed:
        parser.error("请提供目标路径或指定 --changed")

    files = collect_targets(args.targets, args.changed, args.repo_root)
    if not files:
        print("没有需要处理的 PNG 文件")
        return 0

    changed_count = 0
    bytes_before = 0
    bytes_after = 0
    errors: list[str] = []

    for file in files:
        original = file.read_bytes()
        bytes_before += len(original)
        try:
            updated = sanitize_bytes(original, optimize=args.optimize)
        except cpm.PngError as error:
            bytes_after += len(original)
            errors.append(f"{file}: {error}")
            continue
        bytes_after += len(updated)
        if updated != original:
            changed_count += 1
            if not args.dry_run:
                atomic_write(file, updated)

    saved = bytes_before - bytes_after
    mode = "dry-run" if args.dry_run else "updated"
    print(
        f"PNG sanitize ({mode}): {len(files)} scanned, {changed_count} modified, "
        f"{bytes_before:,} B -> {bytes_after:,} B (saved {saved:,} B)"
    )
    if errors:
        for err in errors:
            print(f"错误: {err}", file=sys.stderr)
        print(f"共 {len(errors)} 个文件处理失败", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
