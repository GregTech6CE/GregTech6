#!/usr/bin/env python3
"""Unit tests for tools/stonecutter/audit_stonecutter_matrix.py."""

from __future__ import annotations

import contextlib
import io
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

import audit_stonecutter_matrix as audit


def _write_java(root: Path, rel_path: str, content: str) -> Path:
    path = root / rel_path
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
    return path


def _init_repo(root: Path) -> None:
    (root / "minecraft/src/main/java").mkdir(parents=True, exist_ok=True)
    (root / "api/minecraft/src").mkdir(parents=True, exist_ok=True)
    (root / "minecraft/versions/1.20.1-forge/src/main/java").mkdir(parents=True, exist_ok=True)
    (root / "minecraft/versions/1.21.1-neoforge/src/main/java").mkdir(parents=True, exist_ok=True)


class AuditStonecutterMatrixTests(unittest.TestCase):
    def _audit_single(self, rel_path: str, content: str) -> dict:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(root, rel_path, content)
            return audit.run_audit(root)

    # --- 1. Parser & Closure Tests ---

    def test_balanced_two_sided_and_one_sided_blocks(self) -> None:
        src = """package gregtech.example;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}
public class Sample {
//? if <1.21.1 {
    private static void forgeOnly() {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(Sample.class);
    }
//?}
//? if >=1.21.1 {
    /*private static void neoOnly() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(Sample.class);
    }
*///?}
}
"""
        report = self._audit_single("minecraft/src/main/java/gregtech/example/Sample.java", src)
        self.assertEqual(report["closure"]["total_blocks"], 3)
        self.assertEqual(report["closure"]["two_sided_blocks"], 1)
        self.assertEqual(report["closure"]["one_sided_blocks"], 2)
        self.assertEqual(report["closure"]["unclosed_stack"], 0)
        self.assertEqual(report["closure"]["stray_markers"], 0)
        self.assertEqual(report["violations"]["total"], 0)

    def test_unclosed_and_stray_markers(self) -> None:
        unclosed = """package gregtech.example;
public class Broken {
//? if >=1.21.1 {
    /*int x = 1;
}
"""
        r1 = self._audit_single("minecraft/src/main/java/gregtech/example/Broken.java", unclosed)
        self.assertEqual(r1["closure"]["unclosed_stack"], 1)
        self.assertIn("UNCLOSED_MARKER", r1["violations"]["by_kind"])

        stray = """package gregtech.example;
public class Stray {
//?}
}
"""
        r2 = self._audit_single("minecraft/src/main/java/gregtech/example/Stray.java", stray)
        self.assertEqual(r2["closure"]["stray_markers"], 1)
        self.assertIn("UNCLOSED_MARKER", r2["violations"]["by_kind"])

    def test_existing_hard_violations(self) -> None:
        src = """package gregtech.example;
import gregtech.platform.forge.ForgeOnly;
public class Bad {
//? if >=1.21.1 {
    /*// comment only
*///?} else {
    // also comment only
//?}
//? if >=1.21.1 {
    /*int same = 1;
*///?} else {
    int same = 1;
//?}
//? if >=1.21.1 {
    /*int ref = gregtech.platform.neoforge.NeoOnly.X;
*///?} else {
    int ref = 0;
//?}
//? if >=1.21.1 {
    /*int dup = 42;
*///?}
//? if >=1.21.1 {
//?} else {
    int dup = 42;
//?}
}
"""
        report = self._audit_single("minecraft/src/main/java/gregtech/example/Bad.java", src)
        kinds = report["violations"]["by_kind"]
        self.assertGreaterEqual(kinds.get("SHARED_PLATFORM_REF", 0), 2)
        self.assertEqual(kinds.get("EMPTY_BLOCK"), 1)
        self.assertEqual(kinds.get("IDENTICAL_BRANCH"), 1)
        self.assertEqual(kinds.get("SPLIT_DUPLICATE"), 2)

    # --- 2. False-Positive SELF_DEFECT Regression Tests (9 fixed cases) ---

    def test_nbt_compat_false_positives_reclassified(self) -> None:
        src = """package gregtech.engine.stack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
public final class NbtCompat {
    static boolean hasCount(CompoundTag tag) {
//? if >=1.21.1 {
        /*return tag.contains("count");
*///?} else {
        return tag.contains("Count", Tag.TAG_ANY_NUMERIC);
//?}
    }
    static void writeTank(Object tank, Object lookup, CompoundTag tag) {
//? if >=1.21.1 {
        /*tank.writeToNBT(java.util.Objects.requireNonNull(lookup, "lookup"), tag);
*///?} else {
        tank.writeToNBT(tag);
//?}
    }
    static CompoundTag saveNoMeta(Object blockEntity, Object lookup) {
//? if >=1.21.1 {
        /*return blockEntity.saveWithoutMetadata(lookup);
*///?} else {
        return blockEntity.saveWithoutMetadata();
//?}
    }
    static CompoundTag saveId(Object blockEntity, Object lookup) {
//? if >=1.21.1 {
        /*return blockEntity.saveWithId(lookup);
*///?} else {
        return blockEntity.saveWithoutMetadata();
//?}
    }
    static CompoundTag updateTag(Object blockEntity, Object lookup) {
//? if >=1.21.1 {
        /*return blockEntity.getUpdateTag(lookup);
*///?} else {
        return blockEntity.getUpdateTag();
//?}
    }
    static void loadCustom(Object blockEntity, CompoundTag tag, Object lookup) {
//? if >=1.21.1 {
        /*blockEntity.loadCustomOnly(tag, lookup);
*///?} else {
        blockEntity.load(tag);
//?}
    }
}
"""
        report = self._audit_single("minecraft/src/main/java/gregtech/engine/stack/NbtCompat.java", src)
        self.assertEqual(len(report["blocks"]), 6)
        origins = [b["origin"] for b in report["blocks"]]
        disps = [b["disposition"] for b in report["blocks"]]
        self.assertNotIn("SELF_DEFECT", origins)
        self.assertEqual(origins.count("MC_VERSION"), 5)
        self.assertEqual(origins.count("LOADER"), 1)
        self.assertTrue(all(d == "FACADE" for d in disps))
        self.assertEqual(report["violations"]["total"], 0)

    def test_loader_hooks_and_generated_recipe_json_reclassified(self) -> None:
        loader_hooks = """package gregtech.platform;
public final class LoaderHooks {
    public static String loaderId() {
//? if >=1.21.1 {
        /*return "neoforge";
*///?} else {
        return "forge";
//?}
    }
}
"""
        gen_json = """package gregtech.content.data;
public final class GeneratedRecipeJson {
    static String recipeRoot() {
//? if >=1.21.1 {
        /*return "recipe";
*///?} else {
        return "recipes";
//?}
    }
    static String resultKey() {
//? if >=1.21.1 {
        /*return "id";
*///?} else {
        return "item";
//?}
    }
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(root, "minecraft/src/main/java/gregtech/platform/LoaderHooks.java", loader_hooks)
            _write_java(root, "minecraft/src/main/java/gregtech/content/data/GeneratedRecipeJson.java", gen_json)
            report = audit.run_audit(root)

        by_file = {}
        for blk in report["blocks"]:
            by_file.setdefault(blk["file"], []).append(blk)

        lh_blk = by_file["minecraft/src/main/java/gregtech/platform/LoaderHooks.java"][0]
        self.assertEqual((lh_blk["origin"], lh_blk["disposition"], lh_blk["reason"]),
                         ("LOADER", "FACADE", "facade-implementation"))

        gj_blks = by_file["minecraft/src/main/java/gregtech/content/data/GeneratedRecipeJson.java"]
        self.assertEqual(len(gj_blks), 2)
        for blk in gj_blks:
            self.assertEqual((blk["origin"], blk["disposition"], blk["reason"]),
                             ("MC_VERSION", "FLOOR_KEEP", "loader-data-schema"))

    # --- 3. Six Objective Anti-Pattern Checks (Positive + Negative) ---

    def test_empty_else_branch(self) -> None:
        bad = """package gregtech.example;
public class EmptyElse {
    void f() {
//? if >=1.21.1 {
//?} else {
        int a = 1;
//?}
//? if >=1.21.1 {
        /*int b = 2;
*///?} else {
//?}
    }
}
"""
        r_bad = self._audit_single("minecraft/src/main/java/gregtech/example/EmptyElse.java", bad)
        self.assertEqual(r_bad["violations"]["by_kind"].get("EMPTY_ELSE_BRANCH"), 2)

        good = """package gregtech.example;
public class OneSidedOk {
    void f() {
//? if <1.21.1 {
        int a = 1;
//?}
//? if >=1.21.1 {
        /*int b = 2;
*///?} else {
        int b = 3;
//?}
    }
}
"""
        r_good = self._audit_single("minecraft/src/main/java/gregtech/example/OneSidedOk.java", good)
        self.assertEqual(r_good["violations"]["by_kind"].get("EMPTY_ELSE_BRANCH", 0), 0)

    def test_unbalanced_brace_branch_and_symmetric_info(self) -> None:
        bad = """package gregtech.example;
public class Unbalanced {
    void f(boolean flag) {
//? if >=1.21.1 {
        /*if (flag) {
            String ignored = "}";
*///?} else {
        // comment with { brace
        String s = "{";
        char c = '{';
        int x = 1;
//?}
    }
}
"""
        r_bad = self._audit_single("minecraft/src/main/java/gregtech/example/Unbalanced.java", bad)
        self.assertEqual(r_bad["violations"]["by_kind"].get("UNBALANCED_BRACE_BRANCH"), 1)

        sym = """package gregtech.example;
public class SymmetricHeader {
//? if >=1.21.1 {
    /*public void run(int a) {
*///?} else {
    public void run(long a) {
//?}
        int body = 0;
    }
}
"""
        r_sym = self._audit_single("minecraft/src/main/java/gregtech/example/SymmetricHeader.java", sym)
        self.assertEqual(r_sym["violations"]["by_kind"].get("UNBALANCED_BRACE_BRANCH", 0), 0)
        self.assertEqual(r_sym["closure"]["symmetric_brace_split_blocks"], 1)

    def test_import_after_class_javadoc(self) -> None:
        bad_plain = """package gregtech.example;
/** Class javadoc placed too early. */
import java.util.List;
public class BadDoc {}
"""
        r1 = self._audit_single("minecraft/src/main/java/gregtech/example/BadDoc.java", bad_plain)
        self.assertEqual(r1["violations"]["by_kind"].get("IMPORT_AFTER_CLASS_JAVADOC"), 1)

        bad_sc = """package gregtech.example;
import java.util.List;
/** Class javadoc placed before conditional import. */
//? if >=1.21.1 {
/*import java.util.Map;
*///?}
public class BadScDoc {}
"""
        r2 = self._audit_single("minecraft/src/main/java/gregtech/example/BadScDoc.java", bad_sc)
        self.assertEqual(r2["violations"]["by_kind"].get("IMPORT_AFTER_CLASS_JAVADOC"), 1)

        good_license = """/**
 * License header before package declaration.
 */
package gregtech.example;
import java.util.List;
/** Actual class javadoc. */
public class GoodLicense {}
"""
        r3 = self._audit_single("minecraft/src/main/java/gregtech/example/GoodLicense.java", good_license)
        self.assertEqual(r3["violations"]["by_kind"].get("IMPORT_AFTER_CLASS_JAVADOC", 0), 0)

        good_pkg_info = """/** Package Javadoc. */
package gregtech.example;
"""
        r4 = self._audit_single("minecraft/src/main/java/gregtech/example/package-info.java", good_pkg_info)
        self.assertEqual(r4["violations"]["by_kind"].get("IMPORT_AFTER_CLASS_JAVADOC", 0), 0)

        good_dual_branch = """package gregtech.example;
//? if >=1.21.1 {
/*import java.util.Map;
/^* 1.21.1 class javadoc. ^/
public class DualHeader {
*///?} else {
import java.util.List;
/** 1.20.1 class javadoc. */
public class DualHeader {
//?}
}
"""
        r5 = self._audit_single("minecraft/src/main/java/gregtech/example/DualHeader.java", good_dual_branch)
        self.assertEqual(r5["violations"]["by_kind"].get("IMPORT_AFTER_CLASS_JAVADOC", 0), 0)

    def test_malformed_uuid(self) -> None:
        bad = """package gregtech.example;
import java.util.UUID;
public class BadUuid {
    static final UUID SHORT = UUID.fromString("CB3F55D3-645C-4FBC-A695-84CC934974");
    static final UUID NON_HEX = UUID.fromString("ZZZZZZZZ-645C-4FBC-A695-84CC93497412");
}
"""
        r_bad = self._audit_single("minecraft/src/main/java/gregtech/example/BadUuid.java", bad)
        self.assertEqual(r_bad["violations"]["by_kind"].get("MALFORMED_UUID"), 2)

        good = """package gregtech.example;
import java.util.UUID;
public class GoodUuid {
    static final UUID LOWER = UUID.fromString("f838047e-69fa-4c9a-b365-895a0ce05d48");
    static final UUID UPPER = UUID.fromString("CB3F55D3-645C-4FBC-A695-84CC93497412");
    static UUID dynamic(String s) { return UUID.fromString(s); }
}
"""
        r_good = self._audit_single("minecraft/src/main/java/gregtech/example/GoodUuid.java", good)
        self.assertEqual(r_good["violations"]["by_kind"].get("MALFORMED_UUID", 0), 0)

    def test_compat_raw_stack_nbt(self) -> None:
        bad_compat = """package gregtech.compat.jade;
public class BadJade {
    void read(Object tag, Object stack, Object fluid) {
        var a = ItemStack.of(tag);
        var b = stack.save(new CompoundTag());
        var c = FluidStack.loadFluidStackFromNBT(tag);
        fluid.writeToNBT(tag);
    }
}
"""
        r_bad = self._audit_single("minecraft/src/main/java/gregtech/compat/jade/BadJade.java", bad_compat)
        self.assertEqual(r_bad["violations"]["by_kind"].get("COMPAT_RAW_STACK_NBT"), 4)

        good_compat = """package gregtech.compat.jade;
public class GoodJade {
    void read(Object tag, Object stack) {
        // ItemStack.of(tag) in comment must be ignored
        NbtCompat.saveStack(stack, null);
    }
}
"""
        r_good_compat = self._audit_single(
            "minecraft/src/main/java/gregtech/compat/jade/GoodJade.java", good_compat
        )
        self.assertEqual(r_good_compat["violations"]["by_kind"].get("COMPAT_RAW_STACK_NBT", 0), 0)

        good_nbt_compat = """package gregtech.engine.stack;
public class NbtCompat {
    Object load(Object tag) {
        return ItemStack.of(tag);
    }
}
"""
        r_nbt = self._audit_single(
            "minecraft/src/main/java/gregtech/engine/stack/NbtCompat.java", good_nbt_compat
        )
        self.assertEqual(r_nbt["violations"]["by_kind"].get("COMPAT_RAW_STACK_NBT", 0), 0)

    def test_invalidate_caps_without_revive(self) -> None:
        bad_be = """package gregtech.content.blockentity;
public class BrokenCapBlockEntity extends GTBlockEntity {
    private final LazyOptional<IItemHandler> cap = LazyOptional.of(() -> handler);
    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        cap.invalidate();
    }
}
"""
        r_bad = self._audit_single(
            "minecraft/src/main/java/gregtech/content/blockentity/BrokenCapBlockEntity.java", bad_be
        )
        self.assertEqual(r_bad["violations"]["by_kind"].get("INVALIDATE_CAPS_WITHOUT_REVIVE"), 1)

        good_revive_be = """package gregtech.content.blockentity;
public class GoodCapBlockEntity extends GTBlockEntity {
    private LazyOptional<IItemHandler> cap = LazyOptional.of(() -> handler);
    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        cap.invalidate();
    }
    @Override
    public void reviveCaps() {
        super.reviveCaps();
        cap = LazyOptional.of(() -> handler);
    }
}
"""
        r_revive = self._audit_single(
            "minecraft/src/main/java/gregtech/content/blockentity/GoodCapBlockEntity.java", good_revive_be
        )
        self.assertEqual(
            r_revive["violations"]["by_kind"].get("INVALIDATE_CAPS_WITHOUT_REVIVE", 0), 0
        )

        good_lazy_be = """package gregtech.content.blockentity;
public class LazyCapBlockEntity extends GTBlockEntity {
    private LazyOptional<IFluidHandler> fluidCap;
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (fluidCap == null || !fluidCap.isPresent()) fluidCap = LazyOptional.of(() -> tank);
        return fluidCap.cast();
    }
    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        if (fluidCap != null) {
            fluidCap.invalidate();
            fluidCap = null;
        }
    }
}
"""
        r_lazy = self._audit_single(
            "minecraft/src/main/java/gregtech/content/blockentity/LazyCapBlockEntity.java", good_lazy_be
        )
        self.assertEqual(r_lazy["violations"]["by_kind"].get("INVALIDATE_CAPS_WITHOUT_REVIVE", 0), 0)

        non_be_helper = """package gregtech.content.blockentity.energy;
final class CapHelper {
    void invalidateCaps() {
        cap.invalidate();
    }
}
"""
        r_helper = self._audit_single(
            "minecraft/src/main/java/gregtech/content/blockentity/energy/CapHelper.java", non_be_helper
        )
        self.assertEqual(
            r_helper["violations"]["by_kind"].get("INVALIDATE_CAPS_WITHOUT_REVIVE", 0), 0
        )

    # --- 4. CLI Exit Code Tests ---

    def test_cli_exit_codes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(
                root,
                "minecraft/src/main/java/gregtech/example/Clean.java",
                "package gregtech.example;\npublic class Clean {}\n",
            )
            with contextlib.redirect_stdout(io.StringIO()):
                rc_clean = audit.main([str(root), "--check-hard-violations"])
            self.assertEqual(rc_clean, 0)

            _write_java(
                root,
                "minecraft/src/main/java/gregtech/example/Dirty.java",
                'package gregtech.example;\nimport java.util.UUID;\n'
                'public class Dirty { static final UUID U = UUID.fromString("short"); }\n',
            )
            with contextlib.redirect_stdout(io.StringIO()):
                rc_dirty = audit.main([str(root), "--check-hard-violations"])
            self.assertEqual(rc_dirty, 1)


if __name__ == "__main__":
    unittest.main()
