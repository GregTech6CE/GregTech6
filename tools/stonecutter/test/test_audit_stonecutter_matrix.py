#!/usr/bin/env python3
"""Unit tests for tools/stonecutter/audit_stonecutter_matrix.py."""

from __future__ import annotations

import contextlib
import io
import json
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


def _init_repo(root: Path, *, with_bridge: bool = True) -> None:
    (root / "minecraft/src/main/java").mkdir(parents=True, exist_ok=True)
    if with_bridge:
        (root / "minecraft/src/bridge/java").mkdir(parents=True, exist_ok=True)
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
        report = self._audit_single("minecraft/src/bridge/java/gregtech/example/Sample.java", src)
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
        r1 = self._audit_single("minecraft/src/bridge/java/gregtech/example/Broken.java", unclosed)
        self.assertEqual(r1["closure"]["unclosed_stack"], 1)
        self.assertIn("UNCLOSED_MARKER", r1["violations"]["by_kind"])

        stray = """package gregtech.example;
public class Stray {
//?}
}
"""
        r2 = self._audit_single("minecraft/src/bridge/java/gregtech/example/Stray.java", stray)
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
        report = self._audit_single("minecraft/src/bridge/java/gregtech/example/Bad.java", src)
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
        report = self._audit_single("minecraft/src/bridge/java/gregtech/engine/stack/NbtCompat.java", src)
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
            _write_java(root, "minecraft/src/bridge/java/gregtech/platform/LoaderHooks.java", loader_hooks)
            _write_java(root, "minecraft/src/bridge/java/gregtech/content/data/GeneratedRecipeJson.java", gen_json)
            report = audit.run_audit(root)

        by_file = {}
        for blk in report["blocks"]:
            by_file.setdefault(blk["file"], []).append(blk)

        lh_blk = by_file["minecraft/src/bridge/java/gregtech/platform/LoaderHooks.java"][0]
        self.assertEqual((lh_blk["origin"], lh_blk["disposition"], lh_blk["reason"]),
                         ("LOADER", "FACADE", "facade-implementation"))

        gj_blks = by_file["minecraft/src/bridge/java/gregtech/content/data/GeneratedRecipeJson.java"]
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
        r_bad = self._audit_single("minecraft/src/bridge/java/gregtech/example/EmptyElse.java", bad)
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
        r_good = self._audit_single("minecraft/src/bridge/java/gregtech/example/OneSidedOk.java", good)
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
        r_bad = self._audit_single("minecraft/src/bridge/java/gregtech/example/Unbalanced.java", bad)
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
        r_sym = self._audit_single("minecraft/src/bridge/java/gregtech/example/SymmetricHeader.java", sym)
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
        r2 = self._audit_single("minecraft/src/bridge/java/gregtech/example/BadScDoc.java", bad_sc)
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
        r5 = self._audit_single("minecraft/src/bridge/java/gregtech/example/DualHeader.java", good_dual_branch)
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

    # --- 5. Stage 0 Source Root Layer & Forbidden //? Tests ---

    def test_bridge_layer_scanning_and_breakdown(self) -> None:
        main_src = """package gregtech.example;
import net.minecraft.world.item.ItemStack;
public final class MainSample {
    static int count(ItemStack stack) {
        return stack.getCount();
    }
}
"""
        bridge_hooks = """package gregtech.platform;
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
        bridge_plain = """package gregtech.platform;
public final class PlainBridge {
    private PlainBridge() {}
}
"""
        api_src = """package gregtech.api;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}
public final class ApiSample {}
"""
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            (root / "core/src/main/java").mkdir(parents=True, exist_ok=True)
            (root / "api/common/src/main/java").mkdir(parents=True, exist_ok=True)
            _write_java(root, "minecraft/src/main/java/gregtech/example/MainSample.java", main_src)
            _write_java(root, "minecraft/src/bridge/java/gregtech/platform/LoaderHooks.java", bridge_hooks)
            _write_java(root, "minecraft/src/bridge/java/gregtech/platform/PlainBridge.java", bridge_plain)
            _write_java(root, "api/minecraft/src/main/java/gregtech/api/ApiSample.java", api_src)
            report = audit.run_audit(root)

        self.assertEqual(report["closure"]["total_java_files"], 3)
        self.assertEqual(report["closure"]["files_with_markers"], 2)
        self.assertEqual(report["closure"]["total_blocks"], 2)
        self.assertEqual(report["closure"]["unclosed_stack"], 0)
        self.assertEqual(report["closure"]["stray_markers"], 0)

        self.assertNotIn("minecraft/src/main", report["layers"])
        bridge_layer = report["layers"]["minecraft/src/bridge"]
        self.assertEqual(
            (
                bridge_layer["present"],
                bridge_layer["java_files"],
                bridge_layer["files_with_markers"],
                bridge_layer["total_blocks"],
                bridge_layer["actionable_backlog"],
                bridge_layer["floor_keep"],
            ),
            (True, 2, 1, 1, 1, 0),
        )
        api_layer = report["layers"]["api/minecraft/src"]
        self.assertEqual(
            (
                api_layer["present"],
                api_layer["java_files"],
                api_layer["files_with_markers"],
                api_layer["total_blocks"],
                api_layer["actionable_backlog"],
                api_layer["floor_keep"],
            ),
            (True, 1, 1, 1, 0, 1),
        )
        main_forbidden = report["forbidden_roots"]["minecraft/src/main/java"]
        self.assertEqual(
            (
                main_forbidden["kind"],
                main_forbidden["present"],
                main_forbidden["java_files"],
                main_forbidden["sc_violations"],
            ),
            ("SHARED_MAIN_SC", True, 1, 0),
        )

        block_layers = {b["file"]: b["layer"] for b in report["blocks"]}
        self.assertEqual(
            block_layers,
            {
                "minecraft/src/bridge/java/gregtech/platform/LoaderHooks.java": "minecraft/src/bridge",
                "api/minecraft/src/main/java/gregtech/api/ApiSample.java": "api/minecraft/src",
            },
        )

        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            audit.print_summary(report)
        summary = buf.getvalue()
        self.assertIn("=== Source Root Breakdown ===", summary)
        self.assertIn("minecraft/src/bridge", summary)
        self.assertIn("SHARED_MAIN_SC", summary)
        self.assertIn("VERSION_NODE_SC", summary)
        self.assertIn("PURE_CORE_SC", summary)
        self.assertEqual(report["violations"]["total"], 0)

    def test_missing_and_empty_bridge_dir_graceful(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root, with_bridge=False)
            _write_java(
                root,
                "minecraft/src/main/java/gregtech/example/Clean.java",
                "package gregtech.example;\npublic class Clean {}\n",
            )
            r_missing = audit.run_audit(root)
            bridge_missing = r_missing["layers"]["minecraft/src/bridge"]
            self.assertEqual(
                (
                    bridge_missing["present"],
                    bridge_missing["java_files"],
                    bridge_missing["files_with_markers"],
                    bridge_missing["total_blocks"],
                    bridge_missing["actionable_backlog"],
                    bridge_missing["floor_keep"],
                ),
                (False, 0, 0, 0, 0, 0),
            )
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(audit.main([str(root), "--check-hard-violations"]), 0)

            gitkeep = root / "minecraft/src/bridge/java/.gitkeep"
            gitkeep.parent.mkdir(parents=True, exist_ok=True)
            gitkeep.write_text("", encoding="utf-8")
            r_empty = audit.run_audit(root)
            bridge_empty = r_empty["layers"]["minecraft/src/bridge"]
            self.assertTrue(bridge_empty["present"])
            self.assertEqual(bridge_empty["java_files"], 0)
            self.assertEqual(bridge_empty["total_blocks"], 0)
            self.assertEqual(r_empty["violations"]["total"], 0)
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(audit.main([str(root), "--check-hard-violations"]), 0)

    def test_bridge_compat_raw_stack_nbt_and_hard_violations(self) -> None:
        bad_jade = """package gregtech.compat.jade;
public class BadBridgeJade {
    Object read(Object tag) {
        return ItemStack.of(tag);
    }
}
"""
        ok_nbt = """package gregtech.engine.stack;
public class NbtCompat {
    Object load(Object tag) {
        return ItemStack.of(tag);
    }
}
"""
        empty_bridge = """package gregtech.platform;
public class EmptyBridge {
//? if >=1.21.1 {
    /*// comment only
*///?} else {
    // also comment only
//?}
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(root, "minecraft/src/bridge/java/gregtech/compat/jade/BadBridgeJade.java", bad_jade)
            _write_java(root, "minecraft/src/bridge/java/gregtech/engine/stack/NbtCompat.java", ok_nbt)
            _write_java(root, "minecraft/src/bridge/java/gregtech/platform/EmptyBridge.java", empty_bridge)
            report = audit.run_audit(root)

        kinds = report["violations"]["by_kind"]
        self.assertEqual(kinds.get("COMPAT_RAW_STACK_NBT"), 1)
        self.assertEqual(kinds.get("EMPTY_BLOCK"), 1)

    def test_version_node_sc_violation(self) -> None:
        forge_bad = """package gregtech.platform.forge;
public final class ForgeBad {
    static int x() {
//? if >=1.21.1 {
        /*return 2;
*///?} else {
        return 1;
//?}
    }
}
"""
        neo_bad = """package gregtech.platform.neoforge;
public final class NeoBad {
//? if <1.21.1 {
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(
                root,
                "minecraft/versions/1.20.1-forge/src/main/java/gregtech/platform/forge/ForgeBad.java",
                forge_bad,
            )
            _write_java(
                root,
                "minecraft/versions/1.21.1-neoforge/src/main/java/gregtech/platform/neoforge/NeoBad.java",
                neo_bad,
            )
            report = audit.run_audit(root)
            self.assertEqual(report["violations"]["by_kind"].get("VERSION_NODE_SC"), 4)
            self.assertEqual(
                report["forbidden_roots"]["minecraft/versions/1.20.1-forge/src/main/java"][
                    "sc_violations"
                ],
                3,
            )
            self.assertEqual(
                report["forbidden_roots"]["minecraft/versions/1.21.1-neoforge/src/main/java"][
                    "sc_violations"
                ],
                1,
            )
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(audit.main([str(root), "--check-hard-violations"]), 1)

        clean_node = '''package gregtech.platform.forge;
public final class ForgeClean {
    // https://example.com/?q=1 discussing //? syntax
    static final String LITERAL = "//? if >=1.21.1 {";
    static final String BLOCK = """
            //? if >=1.21.1 {
            """;
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(
                root,
                "minecraft/versions/1.20.1-forge/src/main/java/gregtech/platform/forge/ForgeClean.java",
                clean_node,
            )
            report = audit.run_audit(root)
            self.assertEqual(report["violations"]["by_kind"].get("VERSION_NODE_SC", 0), 0)
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(audit.main([str(root), "--check-hard-violations"]), 0)

    def test_pure_core_sc_violation(self) -> None:
        core_bad = """package gregtech.core;
public final class CoreBad {
//? if >=1.21.1 {
    int a = 1;
//?}
}
"""
        api_bad = """package gregtech.api;
public final class ApiBad {
/*//?}
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(root, "core/src/main/java/gregtech/core/CoreBad.java", core_bad)
            _write_java(root, "api/common/src/main/java/gregtech/api/ApiBad.java", api_bad)
            report = audit.run_audit(root)
            self.assertEqual(report["violations"]["by_kind"].get("PURE_CORE_SC"), 3)
            self.assertEqual(report["forbidden_roots"]["core/src/main/java"]["sc_violations"], 2)
            self.assertEqual(
                report["forbidden_roots"]["api/common/src/main/java"]["sc_violations"], 1
            )
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(audit.main([str(root), "--check-hard-violations"]), 1)

        clean_core = """package gregtech.core;
public final class CoreClean {
    // prose comment about //?
    static final String S = "//? if >=1.21.1 {";
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(root, "core/src/main/java/gregtech/core/CoreClean.java", clean_core)
            _write_java(root, "api/common/src/main/java/gregtech/api/ApiClean.java", clean_core)
            report = audit.run_audit(root)
            self.assertEqual(report["violations"]["by_kind"].get("PURE_CORE_SC", 0), 0)
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(audit.main([str(root), "--check-hard-violations"]), 0)

    def test_shared_main_sc_violation(self) -> None:
        main_bad = """package gregtech.example;
import gregtech.platform.forge.ForgeOnly;
public final class MainBad {
    static int x() {
//? if >=1.21.1 {
        /*return 2;
*///?} else {
        return 1;
//?}
    }
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(
                root,
                "minecraft/src/main/java/gregtech/example/MainBad.java",
                main_bad,
            )
            report = audit.run_audit(root)
            self.assertEqual(report["violations"]["by_kind"].get("SHARED_MAIN_SC"), 3)
            self.assertEqual(report["violations"]["by_kind"].get("SHARED_PLATFORM_REF"), 1)
            self.assertEqual(
                report["forbidden_roots"]["minecraft/src/main/java"]["sc_violations"], 3
            )
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(audit.main([str(root), "--check-hard-violations"]), 1)

        main_clean = '''package gregtech.example;
public final class MainClean {
    // discussing //? syntax
    static final String LITERAL = "//? if >=1.21.1 {";
    static final String BLOCK = """
            //? if >=1.21.1 {
            """;
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(
                root,
                "minecraft/src/main/java/gregtech/example/MainClean.java",
                main_clean,
            )
            report = audit.run_audit(root)
            self.assertEqual(report["violations"]["by_kind"].get("SHARED_MAIN_SC", 0), 0)
            self.assertEqual(report["violations"]["total"], 0)
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(audit.main([str(root), "--check-hard-violations"]), 0)

    def test_cli_json_and_wave_backward_compatibility(self) -> None:
        main_clean = """package gregtech.example;
public final class MainClean {}
"""
        api_src = """package gregtech.example;
import net.minecraft.world.item.ItemStack;
public final class ApiWave {
    static int count(ItemStack stack) {
//? if >=1.21.1 {
        /*return stack.getCount() + 1;
*///?} else {
        return stack.getCount();
//?}
    }
}
"""
        bridge_src = """package gregtech.platform;
public final class BridgeWave {
    public static String loaderId() {
//? if >=1.21.1 {
        /*return "neoforge";
*///?} else {
        return "forge";
//?}
    }
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _init_repo(root)
            _write_java(root, "minecraft/src/main/java/gregtech/example/MainClean.java", main_clean)
            _write_java(root, "api/minecraft/src/main/java/gregtech/example/ApiWave.java", api_src)
            _write_java(root, "minecraft/src/bridge/java/gregtech/platform/BridgeWave.java", bridge_src)
            json_path = root / "out" / "matrix.json"
            with contextlib.redirect_stdout(io.StringIO()):
                rc_wave = audit.main([str(root), "--json", str(json_path), "--wave", "Wave 3"])
                rc_viol = audit.main([str(root), "--violations"])
            self.assertEqual(rc_wave, 0)
            self.assertEqual(rc_viol, 0)
            data = json.loads(json_path.read_text(encoding="utf-8"))
            for key in (
                "meta",
                "closure",
                "matrix",
                "waves",
                "wave_1a_block_entity_hierarchy",
                "violations",
                "blocks",
                "layers",
                "forbidden_roots",
            ):
                self.assertIn(key, data)
            self.assertEqual(data["meta"]["shared_main_roots"], ["minecraft/src/main/java"])
            self.assertEqual(len(data["blocks"]), 2)
            self.assertTrue(all("layer" in blk for blk in data["blocks"]))

    def test_energy_storage_standalone_import_is_floor_keep(self) -> None:
        src = """package gregtech.content.blockentity.energy;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.energy.IEnergyStorage;
*///?} else {
import net.minecraftforge.energy.IEnergyStorage;
//?}
public class EnergySample {}
"""
        report = self._audit_single(
            "minecraft/src/bridge/java/gregtech/content/blockentity/energy/EnergySample.java",
            src,
        )
        self.assertEqual(len(report["blocks"]), 1)
        blk = report["blocks"][0]
        self.assertEqual(
            (blk["origin"], blk["disposition"], blk["wave"], blk["reason"]),
            ("LOADER", "FLOOR_KEEP", "Floor", "pure-loader-1to1-import"),
        )
        self.assertEqual(report["violations"]["total"], 0)

    def test_floor_loader_import_templates_wrappers_and_non_floor_exclusions(self) -> None:
        floor_cases = [
            (
                "FluidTankTemplateSample.java",
                """package gregtech.content.blockentity.machine;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
*///?} else {
import net.minecraftforge.fluids.capability.templates.FluidTank;
//?}
public class FluidTankTemplateSample {}
""",
            ),
            (
                "RangedWrapperSample.java",
                """package gregtech.content.blockentity.tool;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.items.wrapper.RangedWrapper;
*///?} else {
import net.minecraftforge.items.wrapper.RangedWrapper;
//?}
public class RangedWrapperSample {}
""",
            ),
            (
                "FluidCapabilityWildcardSample.java",
                """package gregtech.content.blockentity.tool;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.capability.*;
*///?} else {
import net.minecraftforge.fluids.capability.*;
//?}
public class FluidCapabilityWildcardSample {}
""",
            ),
        ]
        for filename, src in floor_cases:
            with self.subTest(case=filename):
                report = self._audit_single(
                    f"minecraft/src/bridge/java/gregtech/example/{filename}",
                    src,
                )
                self.assertEqual(len(report["blocks"]), 1)
                blk = report["blocks"][0]
                self.assertEqual(
                    (blk["origin"], blk["disposition"], blk["wave"], blk["reason"]),
                    ("LOADER", "FLOOR_KEEP", "Floor", "pure-loader-1to1-import"),
                )
                self.assertEqual(report["violations"]["total"], 0)

        actionable_cases = [
            (
                "FluidInteractionRegistrySample.java",
                """package gregtech.content.block;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidInteractionRegistry;
*///?} else {
import net.minecraftforge.fluids.FluidInteractionRegistry;
//?}
public class FluidInteractionRegistrySample {}
""",
            ),
            (
                "PlantableSample.java",
                """package gregtech.content.block;
//? if <1.21.1 {
import net.minecraftforge.common.IPlantable;
//?}
public class PlantableSample {}
""",
            ),
        ]
        for filename, src in actionable_cases:
            with self.subTest(case=filename):
                report = self._audit_single(
                    f"minecraft/src/bridge/java/gregtech/example/{filename}",
                    src,
                )
                self.assertEqual(len(report["blocks"]), 1)
                blk = report["blocks"][0]
                self.assertNotEqual(blk["disposition"], "FLOOR_KEEP")
                self.assertNotEqual(blk["wave"], "Floor")
                self.assertEqual(report["violations"]["total"], 0)


if __name__ == "__main__":
    unittest.main()
