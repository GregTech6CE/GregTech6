#!/usr/bin/env python3
"""Unit tests for check_png_metadata.py and sanitize_png.py (stdlib only)."""

from __future__ import annotations

import json
import struct
import sys
import tempfile
import unittest
import zlib
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

import check_png_metadata as cpm  # noqa: E402
import sanitize_png as sp  # noqa: E402


def make_rgba_png(
    width: int,
    height: int,
    pixels: list[tuple[int, int, int, int]],
    *,
    extra_chunks: list[tuple[str, bytes]] | None = None,
    trailing: bytes = b"",
    interlace: int = 0,
) -> bytes:
    assert len(pixels) == width * height
    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, interlace)
    raw = bytearray()
    for y in range(height):
        raw.append(0)  # Filter 0
        for x in range(width):
            raw.extend(pixels[y * width + x])
    idat = zlib.compress(bytes(raw), level=6)
    parts = [cpm.SIGNATURE, sp.build_chunk("IHDR", ihdr)]
    if extra_chunks:
        for name, payload in extra_chunks:
            parts.append(sp.build_chunk(name, payload))
    parts.append(sp.build_chunk("IDAT", idat))
    parts.append(sp.build_chunk("IEND", b""))
    if trailing:
        parts.append(trailing)
    return b"".join(parts)


class PngToolsTest(unittest.TestCase):
    def test_strip_chunks_removes_metadata_and_trailing_verbatim(self):
        pixels = [(255, 0, 0, 255), (0, 255, 0, 128), (0, 0, 255, 0), (10, 20, 30, 255)]
        clean = make_rgba_png(2, 2, pixels)
        dirty = make_rgba_png(
            2,
            2,
            pixels,
            extra_chunks=[("pHYs", b"\x00" * 9), ("tEXt", b"Software\x00Editor")],
            trailing=b"junk",
        )
        stripped = sp.strip_chunks(dirty)
        self.assertEqual(stripped, clean)
        self.assertEqual(sp.strip_chunks(stripped), stripped)

    def test_strip_chunks_rejects_corrupt_retained_crc(self):
        clean = bytearray(make_rgba_png(1, 1, [(255, 255, 255, 255)]))
        # Flip last byte of IHDR CRC (offset: 8 sig + 4 len + 4 type + 13 payload + 3 = 32)
        clean[32] ^= 0xFF
        with self.assertRaises(cpm.PngError):
            sp.strip_chunks(bytes(clean))

    def test_optimize_indexed_roundtrip_and_shrinks(self):
        # 16x16 varied 2-color pixel art shrinks substantially when indexed at 1-bit depth.
        palette = [(200, 100, 50, 255), (0, 0, 0, 0)]
        state = 0x12345
        pixels = []
        for _ in range(16 * 16):
            state = (state * 1103515245 + 12345) & 0x7FFFFFFF
            pixels.append(palette[(state >> 16) & 1])
        rgba_png = make_rgba_png(16, 16, pixels)
        optimized = sp.sanitize_bytes(rgba_png, optimize=True)
        self.assertLess(len(optimized), len(rgba_png))
        rep_orig = cpm.analyze(rgba_png)
        rep_opt = cpm.analyze(optimized)
        self.assertEqual(rep_opt["color"], 3)
        self.assertEqual(rep_opt["depth"], 1)
        self.assertEqual(rep_opt["metadata"], [])
        self.assertEqual(cpm.decode_rgba(rep_opt), cpm.decode_rgba(rep_orig))

    def test_optimize_skips_images_over_256_colors(self):
        pixels = [(i % 256, (i // 256) % 256, 128, 255) for i in range(300)]
        rgba_png = make_rgba_png(30, 10, pixels)
        optimized = sp.sanitize_bytes(rgba_png, optimize=True)
        self.assertEqual(optimized, rgba_png)

    def test_source_tree_passes_clean_assets_and_mcmeta(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            tex_dir = root / "assets/gt6ce/textures/block"
            tex_dir.mkdir(parents=True)
            # Clean static texture
            (tex_dir / "clean.png").write_bytes(make_rgba_png(16, 16, [(255, 0, 0, 255)] * 256))
            # Clean animated vertical strip (16x32) with valid animation mcmeta
            (tex_dir / "anim.png").write_bytes(make_rgba_png(16, 32, [(0, 255, 0, 255)] * 512))
            (tex_dir / "anim.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 2}}), encoding="utf-8")
            # Non-animation gui mcmeta (valid JSON without animation key)
            (tex_dir / "panel.png").write_bytes(make_rgba_png(12, 20, [(0, 0, 255, 255)] * 240))
            (tex_dir / "panel.png.mcmeta").write_text(json.dumps({"gui": {"scaling": {"type": "tile"}}}), encoding="utf-8")
            # Allowlisted transparent void sprite
            void_path = root / "assets/gt6ce/textures/block/iconsets/void.png"
            void_path.parent.mkdir(parents=True)
            void_path.write_bytes(make_rgba_png(16, 16, [(0, 0, 0, 0)] * 256))

            failures, blank, tolerated, meta_fail = cpm.audit(root, None, strict=True, transparent=False, source_tree=True)
            self.assertEqual(failures, [])
            self.assertEqual(blank, [])
            self.assertEqual(tolerated, 0)
            self.assertFalse(meta_fail)

    def test_source_tree_catches_all_five_rule_violations(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            tex_dir = root / "assets/gt6ce/textures/item"
            tex_dir.mkdir(parents=True)

            # 1. Interlaced PNG
            (tex_dir / "interlaced.png").write_bytes(make_rgba_png(1, 1, [(1, 2, 3, 255)], interlace=1))
            # 2. Metadata chunk + trailing bytes
            (tex_dir / "dirty.png").write_bytes(
                make_rgba_png(1, 1, [(1, 2, 3, 255)], extra_chunks=[("tIME", b"\x00" * 7)], trailing=b"x")
            )
            # 3. Unlisted fully transparent PNG
            (tex_dir / "blank.png").write_bytes(make_rgba_png(2, 2, [(12, 34, 56, 0)] * 4))
            # 4a. Uppercase asset path
            (tex_dir / "BadName.png").write_bytes(make_rgba_png(1, 1, [(1, 2, 3, 255)]))
            # 4b. Disallowed file extension under textures/
            (tex_dir / "draft.psd").write_bytes(b"8BPS")
            # 5a. Orphan mcmeta
            (tex_dir / "ghost.png.mcmeta").write_text("{}", encoding="utf-8")
            # 5b. Bad animation frame divisibility (16x24 not divisible by 16x16)
            (tex_dir / "bad_anim.png").write_bytes(make_rgba_png(16, 24, [(9, 9, 9, 255)] * (16 * 24)))
            (tex_dir / "bad_anim.png.mcmeta").write_text(json.dumps({"animation": {}}), encoding="utf-8")
            # 5c. Out-of-range animation frame index
            (tex_dir / "bad_idx.png").write_bytes(make_rgba_png(16, 32, [(9, 9, 9, 255)] * (16 * 32)))
            (tex_dir / "bad_idx.png.mcmeta").write_text(json.dumps({"animation": {"frames": [0, 2]}}), encoding="utf-8")

            failures, _, _, meta_fail = cpm.audit(root, None, strict=True, transparent=False, source_tree=True)
            joined = "\n".join(failures)
            self.assertTrue(meta_fail)
            self.assertIn("interlaced.png", joined)
            self.assertIn("dirty.png", joined)
            self.assertIn("blank.png", joined)
            self.assertIn("BadName.png", joined)
            self.assertIn("draft.psd", joined)
            self.assertIn("ghost.png.mcmeta", joined)
            self.assertIn("bad_anim.png.mcmeta", joined)
            self.assertIn("bad_idx.png.mcmeta", joined)

    def test_duplicate_scan_normalizes_transparent_rgb(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            a = root / "a.png"
            b = root / "b.png"
            a.write_bytes(make_rgba_png(2, 1, [(10, 20, 30, 255), (255, 0, 0, 0)]))
            b.write_bytes(make_rgba_png(2, 1, [(10, 20, 30, 255), (0, 255, 0, 0)]))
            # Should exit 0 and consider a and b visually identical
            self.assertEqual(cpm.scan_duplicates([root]), 0)
            rep_a = cpm.decode_rgba(cpm.analyze(a.read_bytes()))
            rep_b = cpm.decode_rgba(cpm.analyze(b.read_bytes()))
            self.assertIsNotNone(rep_a)
            self.assertIsNotNone(rep_b)
            self.assertEqual(cpm._normalized_rgba_digest(rep_a[2]), cpm._normalized_rgba_digest(rep_b[2]))


if __name__ == "__main__":
    unittest.main()
