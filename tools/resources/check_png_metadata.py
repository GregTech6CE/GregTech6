#!/usr/bin/env python3
"""Audit PNG chunks, source-tree asset hygiene, and duplicate textures (stdlib only, read-only).

The build keeps only ``IHDR``, ``PLTE``, ``tRNS``, ``IDAT`` and ``IEND`` in the delivered
textures, and the committed source tree follows the same chunk contract so CI can verify
everything statelessly with ``--source-tree --strict``.

Usage:
  # Stateless full-tree source audit (CI & local asset hygiene gate)
  python tools/resources/check_png_metadata.py --source-tree --strict core/src/main/resources minecraft/src/main/resources

  # Packaged outputs and jars
  python tools/resources/check_png_metadata.py path/to/mod.jar --strict
  python tools/resources/check_png_metadata.py core/build/resources/main minecraft/versions/<node>/build/resources/main --strict

  # On-demand visual duplicate scan (advisory, exits 0)
  python tools/resources/check_png_metadata.py --duplicates core/src/main/resources

  # Legacy baseline allowlist mode
  python tools/resources/check_png_metadata.py core/src/main/resources --baseline work/png-baseline.txt

Without ``--strict`` or ``--baseline`` the tool only reports metadata chunks, while structural
damage and retained-chunk CRC errors still fail. ``--source-tree`` additionally checks path
naming, ``textures/`` extension allowlist, non-interlaced PNG encoding, ``.mcmeta`` JSON and
animation frame dimensions, and accidental fully-transparent textures outside the explicit
allowlist. Exit code is 0 when nothing failed, 1 otherwise.
"""

from __future__ import annotations

import argparse
import fnmatch
import hashlib
import json
import re
import struct
import sys
import zlib
from collections import defaultdict
from pathlib import Path
from zipfile import BadZipFile, ZipFile

SIGNATURE = b"\x89PNG\r\n\x1a\n"
RETAINED = ("IHDR", "PLTE", "tRNS", "IDAT", "IEND")
RETAINED_BYTES = frozenset(name.encode("ascii") for name in RETAINED)
CHUNK_OVERHEAD = 12
ADAM7 = ((0, 0, 8, 8), (4, 0, 8, 8), (0, 4, 4, 8), (2, 0, 4, 4), (0, 2, 2, 4), (1, 0, 2, 2), (0, 1, 1, 2))
CHANNELS = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}
ASSET_PATH_RE = re.compile(r"^[a-z0-9/._-]+$")

# Explicit allowlist of intentionally fully-transparent source textures (relative to resource root).
# Keeping exact paths prevents accidental blank sprites from slipping into the repository while
# remaining resilient if v1.1 content extractions later remove listed entries.
SOURCE_TRANSPARENT_ALLOWLIST = frozenset({
    # Explicit void placeholder sprites
    "assets/gt6ce/textures/block/iconsets/void.png",
    "assets/gt6ce/textures/item/iconsets/void.png",
    "assets/gt6ce/textures/gui/void.png",
    "assets/gt6ce/textures/gui/components/icon/void.png",
    # MaterialTextureSet.NONE blank suppression masks
    "assets/gt6ce/textures/item/material_icons/none/arrowgtplastic.png",
    "assets/gt6ce/textures/item/material_icons/none/arrowgtwood.png",
    "assets/gt6ce/textures/item/material_icons/none/bulletgtlarge.png",
    "assets/gt6ce/textures/item/material_icons/none/bulletgtmedium.png",
    "assets/gt6ce/textures/item/material_icons/none/bulletgtsmall.png",
    "assets/gt6ce/textures/item/material_icons/none/toolheadpickaxegem.png",
    # Tint-free resource-pack overlay hooks
    "assets/gt6ce/textures/block/plants/bush/overlay/berries.png",
    "assets/gt6ce/textures/block/plants/bush/overlay/berries_immature.png",
    "assets/gt6ce/textures/block/plants/bush/overlay/bush.png",
    "assets/gt6ce/textures/block/nature/bumblehive/overlay/bottom.png",
    "assets/gt6ce/textures/block/nature/bumblehive/overlay/side.png",
    "assets/gt6ce/textures/block/nature/bumblehive/overlay/top.png",
    "assets/gt6ce/textures/item/iconsets/carbine_overlay.png",
    "assets/gt6ce/textures/item/iconsets/handle_carbine_overlay.png",
    "assets/gt6ce/textures/item/iconsets/handle_pistol_overlay.png",
    "assets/gt6ce/textures/item/iconsets/handle_rifle_overlay.png",
    "assets/gt6ce/textures/item/iconsets/pistol_overlay.png",
    "assets/gt6ce/textures/item/iconsets/rifle_overlay.png",
})


class PngError(ValueError):
    """Raised when bytes cannot be walked as a PNG chunk stream."""


def walk_chunks(data: bytes):
    """Return ``(chunks, trailing)`` for a PNG stream.

    Each chunk is ``(name, payload, checksum_valid)``. Walking stops at ``IEND``; bytes after
    it are trailing garbage. Structural damage raises :class:`PngError`.
    """
    if not data.startswith(SIGNATURE):
        raise PngError("missing PNG signature")
    position = len(SIGNATURE)
    chunks = []
    while position < len(data):
        if len(data) - position < CHUNK_OVERHEAD:
            raise PngError(f"truncated chunk header at byte {position}")
        length = struct.unpack_from(">I", data, position)[0]
        if length > len(data) - position - CHUNK_OVERHEAD:
            raise PngError(f"chunk at byte {position} exceeds the remaining bytes")
        raw_type = data[position + 4 : position + 8]
        if not all(65 <= value <= 90 or 97 <= value <= 122 for value in raw_type):
            raise PngError(f"invalid chunk type at byte {position}")
        name = raw_type.decode("ascii")
        if not chunks and name != "IHDR":
            raise PngError(f"first chunk is {name}, expected IHDR")
        payload = data[position + 8 : position + 8 + length]
        checksum = struct.unpack_from(">I", data, position + 8 + length)[0]
        position += length + CHUNK_OVERHEAD
        chunks.append((name, payload, zlib.crc32(raw_type + payload) & 0xFFFFFFFF == checksum))
        if name == "IEND":
            return chunks, len(data) - position
    raise PngError("missing IEND chunk")


def analyze(data: bytes) -> dict:
    """Collect chunk findings and the header fields needed for pixel decoding."""
    report = {
        "error": None,
        "metadata": [],
        "crc": [],
        "trailing": 0,
        "chunks": [],
        "width": 0,
        "height": 0,
        "depth": 0,
        "color": 0,
        "interlace": 0,
        "palette": b"",
        "transparency": b"",
        "pixels": b"",
    }
    try:
        chunks, trailing = walk_chunks(data)
    except PngError as error:
        report["error"] = str(error)
        return report
    report["trailing"] = trailing
    for name, payload, valid in chunks:
        report["chunks"].append(name)
        if not valid:
            report["crc"].append(name)
        if name not in RETAINED:
            report["metadata"].append(name)
        elif name == "IHDR" and len(payload) == 13:
            (report["width"], report["height"], report["depth"], report["color"],
             compression, filtering, report["interlace"]) = struct.unpack(">IIBBBBB", payload)
            if compression != 0 or filtering != 0:
                report["error"] = "unsupported compression or filter method"
            elif report["interlace"] not in (0, 1):
                report["error"] = f"unsupported interlace method {report['interlace']}"
        elif name == "PLTE":
            report["palette"] = payload
        elif name == "tRNS":
            report["transparency"] = payload
        elif name == "IDAT":
            report["pixels"] += payload
    if not report["width"] or not report["height"]:
        report["error"] = report["error"] or "invalid image header"
    return report


def _paeth(left: int, above: int, upper_left: int) -> int:
    estimate = left + above - upper_left
    to_left = abs(estimate - left)
    to_above = abs(estimate - above)
    to_upper_left = abs(estimate - upper_left)
    if to_left <= to_above and to_left <= to_upper_left:
        return left
    if to_above <= to_upper_left:
        return above
    return upper_left


def _unfilter(raw: bytes, height: int, stride: int, bpp: int) -> bytes:
    """Reverse the per-scanline PNG filters for one (sub)image."""
    output = bytearray(stride * height)
    previous = bytearray(stride)
    position = 0
    for row in range(height):
        kind = raw[position]
        position += 1
        line = bytearray(raw[position : position + stride])
        position += stride
        if kind == 1:
            for index in range(bpp, stride):
                line[index] = (line[index] + line[index - bpp]) & 0xFF
        elif kind == 2:
            for index in range(stride):
                line[index] = (line[index] + previous[index]) & 0xFF
        elif kind == 3:
            for index in range(stride):
                left = line[index - bpp] if index >= bpp else 0
                line[index] = (line[index] + ((left + previous[index]) >> 1)) & 0xFF
        elif kind == 4:
            for index in range(stride):
                left = line[index - bpp] if index >= bpp else 0
                upper_left = previous[index - bpp] if index >= bpp else 0
                line[index] = (line[index] + _paeth(left, previous[index], upper_left)) & 0xFF
        elif kind != 0:
            raise PngError(f"unknown scanline filter {kind}")
        output[row * stride : (row + 1) * stride] = line
        previous = line
    return bytes(output)


def _samples(scanline: bytes, count: int, depth: int):
    """Yield ``count`` sample values from a scanline of the given bit depth."""
    if depth == 8:
        yield from scanline[:count]
    elif depth == 16:
        for index in range(count):
            yield (scanline[index * 2] << 8) | scanline[index * 2 + 1]
    else:
        per_byte = 8 // depth
        mask = (1 << depth) - 1
        for index in range(count):
            shift = 8 - depth * (index % per_byte + 1)
            yield (scanline[index // per_byte] >> shift) & mask


def _scale_to_8bit(sample: int, depth: int) -> int:
    if depth == 8:
        return sample
    if depth == 16:
        return sample >> 8
    max_val = (1 << depth) - 1
    return (sample * 255 + max_val // 2) // max_val


def _decode_scanline_rgba(scanline: bytes, width: int, report: dict) -> bytes:
    """Decode one unfiltered scanline into packed 8-bit RGBA bytes."""
    color, depth = report["color"], report["depth"]
    transparency, palette = report["transparency"], report["palette"]
    out = bytearray(width * 4)
    if color == 6:
        if depth == 8:
            return scanline[: width * 4]
        for x in range(width):
            base = x * 8
            out[x * 4] = scanline[base]
            out[x * 4 + 1] = scanline[base + 2]
            out[x * 4 + 2] = scanline[base + 4]
            out[x * 4 + 3] = scanline[base + 6]
        return bytes(out)
    if color == 2:
        key = struct.unpack(">HHH", transparency[:6]) if len(transparency) >= 6 else None
        if depth == 8:
            for x in range(width):
                r, g, b = scanline[x * 3], scanline[x * 3 + 1], scanline[x * 3 + 2]
                a = 0 if key is not None and (r, g, b) == key else 255
                out[x * 4 : x * 4 + 4] = bytes((r, g, b, a))
        else:
            vals = list(_samples(scanline, width * 3, depth))
            for x in range(width):
                raw_rgb = (vals[x * 3], vals[x * 3 + 1], vals[x * 3 + 2])
                a = 0 if key is not None and raw_rgb == key else 255
                out[x * 4 : x * 4 + 4] = bytes((raw_rgb[0] >> 8, raw_rgb[1] >> 8, raw_rgb[2] >> 8, a))
        return bytes(out)
    if color == 3:
        palette_len = len(palette) // 3
        for x, idx in enumerate(_samples(scanline, width, depth)):
            if idx < palette_len:
                r = palette[idx * 3]
                g = palette[idx * 3 + 1]
                b = palette[idx * 3 + 2]
                a = transparency[idx] if idx < len(transparency) else 255
            else:
                r = g = b = a = 0
            out[x * 4 : x * 4 + 4] = bytes((r, g, b, a))
        return bytes(out)
    if color == 4:
        if depth == 8:
            for x in range(width):
                g, a = scanline[x * 2], scanline[x * 2 + 1]
                out[x * 4 : x * 4 + 4] = bytes((g, g, g, a))
        else:
            for x in range(width):
                g, a = scanline[x * 4], scanline[x * 4 + 2]
                out[x * 4 : x * 4 + 4] = bytes((g, g, g, a))
        return bytes(out)
    if color == 0:
        key = struct.unpack(">H", transparency[:2])[0] if len(transparency) >= 2 else None
        for x, sample in enumerate(_samples(scanline, width, depth)):
            g = _scale_to_8bit(sample, depth)
            a = 0 if key is not None and sample == key else 255
            out[x * 4 : x * 4 + 4] = bytes((g, g, g, a))
        return bytes(out)
    raise PngError(f"unsupported color type {color}")


def decode_rgba(report: dict) -> tuple[int, int, bytes] | None:
    """Decode a PNG report into ``(width, height, rgba_8bit_bytes)`` or ``None`` on error."""
    color, depth = report["color"], report["depth"]
    if report["error"] or color not in CHANNELS or not report["pixels"]:
        return None
    if depth not in (1, 2, 4, 8, 16) or (depth < 8 and color not in (0, 3)):
        return None
    if color == 3 and (depth == 16 or not report["palette"] or len(report["palette"]) % 3 != 0):
        return None
    try:
        raw = zlib.decompress(report["pixels"])
    except zlib.error:
        return None
    full_w, full_h = report["width"], report["height"]
    bits = CHANNELS[color] * depth
    bpp = max(1, bits // 8)
    passes = ADAM7 if report["interlace"] else ((0, 0, 1, 1),)
    position = 0
    if not report["interlace"]:
        stride = (full_w * bits + 7) // 8
        span = (stride + 1) * full_h
        if position + span > len(raw):
            return None
        try:
            pixels = _unfilter(raw[position : position + span], full_h, stride, bpp)
        except PngError:
            return None
        out = bytearray(full_w * full_h * 4)
        for row in range(full_h):
            out[row * full_w * 4 : (row + 1) * full_w * 4] = _decode_scanline_rgba(
                pixels[row * stride : (row + 1) * stride], full_w, report
            )
        return full_w, full_h, bytes(out)

    canvas = bytearray(full_w * full_h * 4)
    for x_offset, y_offset, x_step, y_step in passes:
        width = (full_w - x_offset + x_step - 1) // x_step
        height = (full_h - y_offset + y_step - 1) // y_step
        if width <= 0 or height <= 0:
            continue
        stride = (width * bits + 7) // 8
        span = (stride + 1) * height
        if position + span > len(raw):
            return None
        try:
            pixels = _unfilter(raw[position : position + span], height, stride, bpp)
        except PngError:
            return None
        position += span
        for row in range(height):
            decoded_row = _decode_scanline_rgba(
                pixels[row * stride : (row + 1) * stride], width, report
            )
            dst_y = y_offset + row * y_step
            for col in range(width):
                dst_x = x_offset + col * x_step
                dst_idx = (dst_y * full_w + dst_x) * 4
                canvas[dst_idx : dst_idx + 4] = decoded_row[col * 4 : col * 4 + 4]
    return full_w, full_h, bytes(canvas)


def _alphas(scanline: bytes, width: int, report: dict):
    """Yield one alpha value per pixel of a scanline."""
    color, depth = report["color"], report["depth"]
    transparency, palette = report["transparency"], report["palette"]
    unit = depth // 8
    if color == 6:
        for index in range(width):
            yield scanline[index * 4 * unit + 3 * unit]
    elif color == 4:
        for index in range(width):
            yield scanline[index * 2 * unit + unit]
    elif color == 3:
        for index in _samples(scanline, width, depth):
            if index < len(transparency):
                yield transparency[index]
            elif index < len(palette) // 3:
                yield 255
            else:
                yield 0
    elif color == 0:
        key = struct.unpack(">H", transparency[:2])[0] if len(transparency) >= 2 else None
        for sample in _samples(scanline, width, depth):
            yield 0 if key is not None and sample == key else 255
    elif color == 2:
        key = struct.unpack(">HHH", transparency[:6]) if len(transparency) >= 6 else None
        values = list(_samples(scanline, width * 3, depth))
        for index in range(width):
            yield 0 if key is not None and tuple(values[index * 3 : index * 3 + 3]) == key else 255


def is_fully_transparent(report: dict) -> bool | None:
    """True when every pixel has zero alpha, False when any pixel is visible, None if unknown."""
    color, depth = report["color"], report["depth"]
    if report["error"] or color not in CHANNELS or not report["pixels"]:
        return None
    if depth not in (1, 2, 4, 8, 16) or (depth < 8 and color not in (0, 3)):
        return None
    try:
        raw = zlib.decompress(report["pixels"])
    except zlib.error:
        return None
    bits = CHANNELS[color] * depth
    bpp = max(1, bits // 8)
    passes = ADAM7 if report["interlace"] else ((0, 0, 1, 1),)
    position = 0
    for x_offset, y_offset, x_step, y_step in passes:
        width = (report["width"] - x_offset + x_step - 1) // x_step
        height = (report["height"] - y_offset + y_step - 1) // y_step
        if width <= 0 or height <= 0:
            continue
        stride = (width * bits + 7) // 8
        span = (stride + 1) * height
        if position + span > len(raw):
            return None
        try:
            pixels = _unfilter(raw[position : position + span], height, stride, bpp)
        except PngError:
            return None
        position += span
        for row in range(height):
            for alpha in _alphas(pixels[row * stride : (row + 1) * stride], width, report):
                if alpha:
                    return False
    return True


def iter_pngs(target: Path):
    """Yield ``(label, bytes)`` for every PNG a directory, file or jar contains."""
    if target.is_dir():
        for file in sorted(target.rglob("*")):
            if file.is_file() and file.suffix.lower() == ".png":
                yield file.relative_to(target).as_posix(), file.read_bytes()
        return
    if target.suffix.lower() == ".jar" or target.suffix.lower() == ".zip":
        try:
            with ZipFile(target) as archive:
                for name in sorted(archive.namelist()):
                    if name.lower().endswith(".png"):
                        yield name, archive.read(name)
        except BadZipFile as error:
            raise SystemExit(f"{target}: {error}") from None
        return
    yield target.name, target.read_bytes()


def load_baseline(path: Path) -> list[str]:
    """Read allowlist patterns, one per line; blank lines and ``#`` comments are ignored."""
    if not path.is_file():
        raise SystemExit(f"缺少基线文件: {path}")
    patterns = []
    for line in path.read_text(encoding="utf-8").splitlines():
        entry = line.split("#", 1)[0].strip()
        if entry:
            patterns.append(entry)
    return patterns


def allowed(label: str, patterns: list[str]) -> bool:
    """Match a path against shell-style patterns; a bare name also matches its last segment."""
    name = label.rsplit("/", 1)[-1]
    return any(fnmatch.fnmatchcase(label, pattern) or fnmatch.fnmatchcase(name, pattern)
               for pattern in patterns)


def validate_mcmeta(mcmeta_path: Path, label: str, png_dimensions: dict[str, tuple[int, int]]) -> list[str]:
    """Validate one ``.png.mcmeta`` file for pairing, JSON syntax, and animation frame geometry."""
    errors: list[str] = []
    if not label.endswith(".png.mcmeta"):
        return [f"{label}: unexpected .mcmeta filename (must end with .png.mcmeta)"]
    png_label = label[: -len(".mcmeta")]
    if png_label not in png_dimensions:
        return [f"{label}: orphan .mcmeta (missing paired {png_label})"]
    try:
        raw = mcmeta_path.read_text(encoding="utf-8")
        data = json.loads(raw)
    except (OSError, UnicodeDecodeError, json.JSONDecodeError) as error:
        return [f"{label}: invalid JSON ({error})"]
    if not isinstance(data, dict):
        return [f"{label}: top-level JSON value must be an object"]
    animation = data.get("animation")
    if animation is None:
        return errors
    if not isinstance(animation, dict):
        return [f"{label}: 'animation' field must be an object"]
    width, height = png_dimensions[png_label]
    if width <= 0 or height <= 0:
        return [f"{label}: cannot validate animation frames against unreadable PNG"]
    raw_fw = animation.get("width")
    raw_fh = animation.get("height")
    if raw_fw is not None and (not isinstance(raw_fw, int) or isinstance(raw_fw, bool) or raw_fw <= 0):
        return [f"{label}: invalid animation width {raw_fw!r}"]
    if raw_fh is not None and (not isinstance(raw_fh, int) or isinstance(raw_fh, bool) or raw_fh <= 0):
        return [f"{label}: invalid animation height {raw_fh!r}"]
    if raw_fw is not None and raw_fh is not None:
        fw, fh = raw_fw, raw_fh
    elif raw_fw is not None:
        fw, fh = raw_fw, height
    elif raw_fh is not None:
        fw, fh = width, raw_fh
    else:
        side = min(width, height)
        fw, fh = side, side
    if width % fw != 0 or height % fh != 0:
        errors.append(
            f"{label}: PNG dimensions {width}x{height} are not evenly divisible by animation frame {fw}x{fh}"
        )
        return errors
    frame_count = (width // fw) * (height // fh)
    frames = animation.get("frames")
    if frames is not None:
        if not isinstance(frames, list):
            errors.append(f"{label}: 'animation.frames' must be a list")
        else:
            for pos, entry in enumerate(frames):
                if isinstance(entry, int) and not isinstance(entry, bool):
                    idx = entry
                elif isinstance(entry, dict) and isinstance(entry.get("index"), int) and not isinstance(entry.get("index"), bool):
                    idx = entry["index"]
                else:
                    errors.append(f"{label}: invalid animation frame entry at index {pos}: {entry!r}")
                    continue
                if idx < 0 or idx >= frame_count:
                    errors.append(
                        f"{label}: animation frame index {idx} out of range [0, {frame_count - 1}]"
                    )
    return errors


def audit(
    target: Path,
    patterns: list[str] | None,
    strict: bool,
    transparent: bool,
    source_tree: bool = False,
    transparent_allowlist: frozenset[str] = SOURCE_TRANSPARENT_ALLOWLIST,
) -> tuple[list[str], list[str], int, bool]:
    """Audit one root; returns ``(failures, blank, tolerated, has_metadata_failure)``."""
    failures: list[str] = []
    blank: list[str] = []
    tolerated = 0
    checked = 0
    has_metadata_failure = False
    png_dimensions: dict[str, tuple[int, int]] = {}

    if source_tree and not target.is_dir():
        raise SystemExit(f"--source-tree 仅支持资源目录: {target}")

    for label, data in iter_pngs(target):
        checked += 1
        report = analyze(data)
        png_dimensions[label] = (report["width"], report["height"])

        broken: list[str] = []
        if report["error"]:
            broken.append(report["error"])
        retained_crc = [name for name in report["crc"] if name in RETAINED]
        if retained_crc:
            broken.append("bad CRC: " + ", ".join(retained_crc))
        if source_tree and report["interlace"] != 0:
            broken.append(f"interlaced PNG (interlace={report['interlace']}) is disallowed in source trees")

        # Validate IDAT decoding in source-tree mode or when checking transparency.
        transparent_state = None
        if not broken and (transparent or source_tree):
            transparent_state = is_fully_transparent(report)
            if transparent_state is None:
                broken.append("unreadable or truncated IDAT pixel stream")

        content: list[str] = []
        meta_issue = False
        if report["metadata"]:
            dropped = [name for name in report["crc"] if name not in RETAINED]
            detail = "metadata chunks: " + ", ".join(report["metadata"])
            if dropped:
                detail += " (bad CRC: " + ", ".join(dropped) + ")"
            content.append(detail)
            meta_issue = True
        if report["trailing"]:
            content.append(f"{report['trailing']} trailing bytes after IEND")
            meta_issue = True

        if transparent_state is True:
            if source_tree:
                if label not in transparent_allowlist:
                    blank.append(label)
                    broken.append("fully transparent PNG outside transparent allowlist")
            elif transparent:
                blank.append(label)
                content.append("fully transparent (no visible pixel)")

        if broken:
            failures.append(f"{label}: {'; '.join(broken)}")
        if content:
            if strict or (patterns is not None and not allowed(label, patterns)):
                failures.append(f"{label}: {'; '.join(content)}")
                if meta_issue:
                    has_metadata_failure = True
            else:
                tolerated += 1

    if source_tree:
        assets_dir = target / "assets"
        if assets_dir.is_dir():
            for file in sorted(assets_dir.rglob("*")):
                if not file.is_file():
                    continue
                rel_root = file.relative_to(target).as_posix()
                rel_assets = file.relative_to(assets_dir).as_posix()
                if not ASSET_PATH_RE.match(rel_assets):
                    failures.append(f"{rel_root}: asset path must match [a-z0-9/._-]+")
                parts = rel_assets.split("/")
                if len(parts) >= 2 and parts[1] == "textures":
                    name = file.name
                    if name.endswith(".png"):
                        continue
                    if name.endswith(".mcmeta"):
                        failures.extend(validate_mcmeta(file, rel_root, png_dimensions))
                    else:
                        failures.append(
                            f"{rel_root}: disallowed file under textures/ (only .png and .png.mcmeta allowed)"
                        )

    print(f"{target}: {checked} PNG checked, {len(failures)} finding(s), {tolerated} reported")
    return failures, blank, tolerated, has_metadata_failure


def _normalized_rgba_digest(rgba: bytes) -> bytes:
    """Zero RGB where alpha == 0 so invisible RGB noise does not mask identical sprites."""
    buf = bytearray(rgba)
    for idx in range(0, len(buf), 4):
        if buf[idx + 3] == 0:
            buf[idx] = 0
            buf[idx + 1] = 0
            buf[idx + 2] = 0
    return hashlib.sha256(buf).digest()


def scan_duplicates(roots: list[Path]) -> int:
    """Advisory scan for visually identical PNGs across the given roots (stdlib only)."""
    entries: list[tuple[str, Path, int, int, bytes]] = []
    buckets: dict[tuple[int, int, bool], list[int]] = defaultdict(list)

    for root in roots:
        if not root.is_dir():
            raise SystemExit(f"--duplicates 仅支持目录输入: {root}")
        for file in sorted(root.rglob("*.png")):
            if not file.is_file():
                continue
            data = file.read_bytes()
            report = analyze(data)
            if report["error"]:
                continue
            mcmeta = file.with_name(file.name + ".mcmeta")
            mcmeta_bytes = mcmeta.read_bytes() if mcmeta.is_file() else b""
            label = file.relative_to(root).as_posix()
            if len(roots) > 1:
                label = f"{root.as_posix()}/{label}"
            idx = len(entries)
            entries.append((label, file, report["width"], report["height"], mcmeta_bytes))
            buckets[(report["width"], report["height"], bool(mcmeta_bytes))].append(idx)

    groups: dict[bytes, list[tuple[str, int]]] = defaultdict(list)
    decoded_count = 0
    for key, idxs in buckets.items():
        if len(idxs) < 2:
            continue
        for idx in idxs:
            label, file, width, height, mcmeta_bytes = entries[idx]
            report = analyze(file.read_bytes())
            decoded = decode_rgba(report)
            if decoded is None:
                continue
            decoded_count += 1
            h = hashlib.sha256()
            h.update(struct.pack(">II", width, height))
            h.update(_normalized_rgba_digest(decoded[2]))
            h.update(mcmeta_bytes)
            groups[h.digest()].append((label, file.stat().st_size))

    dup_groups = sorted(
        (members for members in groups.values() if len(members) > 1),
        key=lambda m: (-len(m), m[0][0]),
    )
    redundant_files = sum(len(m) - 1 for m in dup_groups)
    redundant_bytes = sum(sum(sz for _, sz in m[1:]) for m in dup_groups)
    print(
        f"Visual duplicate scan: {len(entries)} PNGs scanned ({decoded_count} pixel-compared), "
        f"{len(dup_groups)} group(s), {redundant_files} redundant file(s) ({redundant_bytes:,} B)"
    )
    for members in dup_groups:
        names = ", ".join(label for label, _ in members)
        print(f"  [{len(members)}] {names}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("roots", nargs="+", type=Path, help="jar, processed resource directory or source directory")
    parser.add_argument("--baseline", type=Path, help="allowlist of path patterns, needed when auditing sources")
    parser.add_argument("--transparent", action="store_true", help="also report images with no visible pixel")
    parser.add_argument(
        "--source-tree",
        action="store_true",
        help="run full source-tree asset hygiene checks (naming, extensions, interlace, .mcmeta, transparent allowlist)",
    )
    parser.add_argument(
        "--duplicates",
        action="store_true",
        help="run advisory pixel-level visual duplicate scan (exits 0)",
    )
    parser.add_argument(
        "--strict",
        action="store_true",
        help="require zero metadata, zero trailing bytes and zero CRC errors; ignores the allowlist",
    )
    args = parser.parse_args()

    if args.strict and args.baseline:
        raise SystemExit("--strict 与 --baseline 互斥：严格模式不允许基线豁免")
    for root in args.roots:
        if not root.exists():
            raise SystemExit(f"路径不存在: {root}")
    if args.duplicates:
        return scan_duplicates(args.roots)

    patterns = load_baseline(args.baseline) if args.baseline else None
    failures: list[str] = []
    blank: list[str] = []
    any_metadata_failure = False
    for root in args.roots:
        root_failures, root_blank, _, meta_fail = audit(
            root,
            patterns,
            args.strict,
            args.transparent,
            source_tree=args.source_tree,
        )
        failures.extend(root_failures)
        blank.extend(root_blank)
        any_metadata_failure = any_metadata_failure or meta_fail

    if blank and not args.source_tree:
        print(f"全透明贴图: {len(blank)}")
        for label in blank[:20]:
            print(f"  {label}")
        if len(blank) > 20:
            print(f"  ... 另有 {len(blank) - 20} 个")
    if failures:
        for failure in failures:
            print(f"错误: {failure}", file=sys.stderr)
        print(f"共 {len(failures)} 项问题", file=sys.stderr)
        if args.source_tree and any_metadata_failure:
            print(
                "提示: 运行 python tools/resources/sanitize_png.py --changed 清理元数据或尾随字节",
                file=sys.stderr,
            )
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
