#!/usr/bin/env python3
"""Two-dimensional attribution scanner and audit tool for Stonecutter //? blocks.

Scans active Stonecutter shared Java inputs (minecraft/src/bridge/java and
api/minecraft/src), audits forbidden //? roots (minecraft/src/main/java,
minecraft/versions/*/src/main/java, core/src/main/java, and
api/common/src/main/java), verifies //? block closure, detects hard violations,
and classifies every conditional block along two orthogonal axes:

  - origin: MC_VERSION | LOADER | SELF_DEFECT | COMPAT
  - disposition: BASE_CLASS | REMOVE | FACADE | FOLLOW_BODY | FLOOR_KEEP

Plan A permanent floor items (Capability exposure/query & imports, pure
Loader 1:1 package swaps in top-level imports, third-party mod compat under
compat/, and Mixins under mixin/) are classified as FLOOR_KEEP and separated
from the Actionable Backlog.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

ORIGINS = ("MC_VERSION", "LOADER", "SELF_DEFECT", "COMPAT")
DISPOSITIONS = ("BASE_CLASS", "REMOVE", "FACADE", "FOLLOW_BODY", "FLOOR_KEEP")
WAVES = (
    "Wave 1a",
    "Wave 1b",
    "Wave 1c",
    "Wave 2a",
    "Wave 2b",
    "Wave 2c",
    "Wave 3",
    "Wave 4",
    "Floor",
)

SCAN_ROOTS = (
    "minecraft/src/bridge/java",
    "api/minecraft/src",
)
OPTIONAL_SCAN_ROOTS = frozenset({"minecraft/src/bridge/java"})
SOURCE_ROOT_LAYERS = (
    ("minecraft/src/bridge", "minecraft/src/bridge/java"),
    ("api/minecraft/src", "api/minecraft/src"),
)
SHARED_MAIN_ROOTS = (
    ("minecraft/src/main", "minecraft/src/main/java"),
)
NODE_ROOTS = (
    ("1.20.1-forge", "minecraft/versions/1.20.1-forge/src/main/java"),
    ("1.21.1-neoforge", "minecraft/versions/1.21.1-neoforge/src/main/java"),
)
PURE_CORE_ROOTS = (
    ("core/src/main", "core/src/main/java"),
    ("api/common/src/main", "api/common/src/main/java"),
)

IF_RE = re.compile(r"^//\?\s*if\s+(.*?)\s*\{\s*$")
ELSE_RE = re.compile(r"^(?:/\*\*|\*)?//\?\}\s*else\s*\{|^/\*//\?\}\s*else\s*\{")
CLOSE_RE = re.compile(r"^(?:/\*\*|\*)?//\?\}|^/\*//\?\}")
PLATFORM_REF_RE = re.compile(r"gregtech\.platform\.(?:forge|neoforge)\b")
CLASS_DECL_RE = re.compile(
    r"^[ \t]*(?:(?:/\*[ \t]*)?(?:public|protected|private)\s+(?:(?:abstract|final|sealed|non-sealed|static)\s+)*|"
    r"(?:abstract|final|sealed|non-sealed)\s+(?:(?:public|protected|private|static)\s+)*)"
    r"class\s+(\w+)(?:<[^>{]+>)?(?:\s+extends\s+([\w.]+)(?:<[^>{]+)?)?",
    re.MULTILINE,
)

CAP_RE = re.compile(
    r"\b(?:ForgeCapabilities|Capabilities|LazyOptional|getCapability|invalidateCaps|"
    r"reviveCaps|RegisterCapabilitiesEvent|ICapabilityProvider|BlockCapability|"
    r"ItemCapability|EntityCapability)\b|"
    r"net\.minecraftforge\.common\.capabilities|"
    r"net\.neoforged\.neoforge\.capabilities|"
    r"net\.minecraftforge\.common\.util\.LazyOptional"
)

BE_LIFECYCLE_RE = re.compile(
    r"\b(?:saveAdditional|loadAdditional|getUpdateTag|handleUpdateTag|"
    r"onDataPacket|getUpdatePacket|saveWithoutMetadata|loadStatic)\b"
)
BE_UTILITY_CLASSES = {
    "NbtCompat",
    "HandlerNbt",
    "StackData",
    "BlockEntityData",
    "SavedData",
}

BLOCK_INTERACTION_RE = re.compile(
    r"\b(?:useItemOn|useWithoutItem)\b|\bInteractionResult\s+use\s*\("
)
MAP_CODEC_RE = re.compile(r"\bMapCodec\b|\bcodec\s*\(\s*\)")

LOADER_API_RE = re.compile(
    r"net\.minecraftforge|net\.neoforged|ForgeRegistries|ForgeHooks|"
    r"ForgeEventFactory|EventHooks|MinecraftForge|NeoForge\.|ModConfigSpec|"
    r"ForgeConfigSpec|IEventBus|ModLoadingContext|FMLJavaModLoadingContext|"
    r"\bDist\b|\bOnlyIn\b|FluidType|FluidUtil|IFluidHandler|IItemHandler|"
    r"IEnergyStorage|IClientItemExtensions|RegisterColorHandlersEvent|"
    r"ModelEvent|ChunkRenderTypeSet|BakedModel|ModelBakery|NetworkHooks|"
    r"CustomPacketPayload|SimpleChannel|PayloadRegistrar|IPlantable|"
    r"PlantType|FakePlayer|ServerLifecycleHooks|initializeClient|"
    r"DeferredHolder|RegistryObject|ICustomIngredient|AbstractIngredient|"
    r"IIngredientSerializer|IngredientType|BaseFlowingFluid|ForgeFlowingFluid|"
    r"IShearable|IForgeShearable|gameRestart|worldRestart|MobSpawnEvent|"
    r"LevelTickEvent|ItemExpireEvent|addAlias|neoforge:conditions|"
    r"neoforge:composite|forge:composite|forge:false|"
    r"serializeNBT|deserializeNBT|invalidateCapabilities|"
    r"fluidAccessKnown|blockedFluidMask|contentsChanged"
)

MC_API_RE = re.compile(
    r"net\.minecraft\.|com\.mojang\.|HolderLookup|CustomData|DataComponent|DataComponents|ContainerHelper|"
    r"SavedData|fromNamespaceAndPath|BuiltInRegistries|RecipeHolder|CraftingInput|CraftingContainer|"
    r"asCraftInput|RecipeManager|PlaceRecipe|addItemToSlot|placeRecipe|"
    r"OriginalCraftingJson|RuntimeRecipeLifecycle|"
    r"StreamCodec|\bCodec\b|\bMapCodec\b|getCloneItemStack|getDrops|"
    r"playerWillDestroy|getExpDrop|isPathfindable|GuiGraphics|\bScreen\b|"
    r"AbstractContainerScreen|ModelResourceLocation|ParticleOptions|LootTable|"
    r"Enchantment|EnchantmentHelper|Registries\.ENCHANTMENT|ItemEnchantments|"
    r"WrittenBookContent|SignText|loadWithComponents|createSerializationContext|"
    r"parseOptional|isSameItemSame|isSameFluidSame|BlockEntityData|"
    r"BlockStateData|ItemStack|FluidStack|ResourceLocation|TagKey|CompoundTag|"
    r"applyComponents|setTag|getTag\(|getComponentsPatch\(\)(?!\.isEmpty\(\))|equals\([^)]*getComponentsPatch|"
    r"hurtAndBreak|onEquippedItemBroken|broadcastBreakEvent|"
    r"getAttributeModifiers|EquipmentSlotGroup|canBeDepleted|getUseDuration|"
    r"ImmutableMultimap|java\.util\.UUID|ATTACK_DAMAGE_MODIFIER|ATTACK_SPEED_MODIFIER|"
    r"state\.use\(|Blocks\.SHORT_GRASS|Blocks\.GRASS\b|Blocks\.CRAFTER|"
    r"ColoredFallingBlock|TreeGrower|StructurePlacementType|"
    r"MobEffects|MobEffectInstance|getEffect\(\)|isInstantenous|FoodProperties|"
    r"saturationModifier|saturationMod|alwaysEdible|alwaysEat|getNutrition|nutrition\(|getSaturationModifier|"
    r"igniteForSeconds|setSecondsOnFire|getPotted|getContent|AbstractArrow|"
    r"ArmorItem|BucketItem|bucket\.content\b|bucket\.getFluid\(|\bgetFluid\(\)|FluidTank|NativeMachineTankData|gt6ce:zpm_module|"
    r"tags/items|tags/item|\"recipe/\"|\"recipes/\"|c:glass_blocks|c:leathers|"
    r"AbstractPackResources|readMetaAndCreate|BlockEntityWithoutLevelRenderer|"
    r"FallingBlock|SandBlock|TransparentBlock|GlassBlock|MenuProvider|"
    r"FriendlyByteBuf|RegistryFriendlyByteBuf|ServerLevel|LevelReader|"
    r"TooltipFlag|TooltipContext|InteractionResult|ItemInteractionResult|"
    r"BlockState|BlockPos|FluidState|ItemLike|\bEntity\b|LivingEntity|Player|"
    r"DamageSource|MobEffect|SoundEvent|CreativeModeTab|"
    r"Structure|PlacementModifier|Biome|LootContext|LootParams|RecipeSerializer|"
    r"Ingredient|ShapedRecipePattern|Criterion|Advancement|StateDefinition|ClientboundBlockEntityDataPacket|"
    r"BlockBehaviour|AbstractTreeGrower|PoseStack|VertexConsumer|ps\.last\(|RenderType|"
    r"QuadBakingVertexConsumer|OverlayTexture|BakedQuad|TextureAtlasSprite|"
    r"SpriteContents|MultiBufferSource|Tesselator|BufferBuilder|VertexFormat|"
    r"LightTexture|ItemTransforms|IoSupplier|FastColor|Matrix4f|Matrix3f|"
    r"PackLocationInfo|PackSelectionConfig|PackSource|PackType|addVertex|endVertex|"
    r"overlayCoords|\buv2\b|\bFont\b|\bBlockEntity\b|MenuType|AbstractContainerMenu|"
    r"RenderSystem|GameRenderer|\.getU\(|\.getV\(|ModelPart|FaceBakery|bakeQuad|"
    r"renderBackground|mouseScrolled|getRenderBoundingBox"
)

CLIENT_API_RE = re.compile(
    r"ModelResourceLocation|BakedModel|GuiGraphics|AbstractContainerScreen|"
    r"ItemColor|BlockColor|IClientItemExtensions|initializeClient|ModelEvent|"
    r"RegisterColorHandlersEvent|ClientPackFacade|BakedModelMap|ClientModelEvents|"
    r"readMetaAndCreate|AbstractPackResources|BlockEntityWithoutLevelRenderer|"
    r"RenderType|ItemBlockRenderTypes|EntityRenderers|MenuScreens|RegisterMenuScreensEvent|"
    r"RenderSystem|GameRenderer|TextureAtlasSprite|\.getU\(|\.getV\(|"
    r"VertexConsumer|ps\.last\(|ModelPart|FaceBakery|bakeQuad|renderBackground|"
    r"mouseScrolled|getRenderBoundingBox"
)

VANILLA_PROVIDER_METHOD_RE = re.compile(
    r"\b(?:saveAdditional|loadAdditional|getUpdateTag|handleUpdateTag|"
    r"onDataPacket|getUpdatePacket|saveWithoutMetadata|loadStatic|"
    r"appendHoverText|ContainerHelper|SavedData|serializeNBT|deserializeNBT|"
    r"parseOptional|saveWithFullMetadata|save|createMenu|decode|encode|"
    r"assemble|getResultItem|getRemainingItems|getDrops|getUseDuration|"
    r"EnchantmentHelper|ItemEnchantments|WrittenBookContent|SignText|"
    r"loadWithComponents|createSerializationContext|NativeMachineTankData|"
    r"FluidTank|readFromNBT|loadFluidStackFromNBT|loadCustomOnly|WRITTEN_BOOK_CONTENT|"
    r"DataComponents)\b|"
    r"Registries\.ENCHANTMENT|\benchant\("
)

RECIPE_SERIALIZER_EXCEPTION_RE = re.compile(
    r"\b(?:RecipeSerializer|fromJson|fromNetwork|toNetwork|streamCodec|"
    r"MapCodec|StreamCodec|MapLike|DynamicOps)\b"
)

CUSTOM_INGREDIENT_RE = re.compile(
    r"\b(?:ICustomIngredient|AbstractIngredient|IIngredientSerializer|IngredientType)\b"
)

LEGACY_SAVE_MIGRATION_RE = re.compile(
    r"\bOreBlockEntity\b|\.addAlias\s*\(|registerLegacyWoodAliases"
)

LOADER_DATA_SCHEMA_RE = re.compile(
    r"neoforge:conditions|\"forge:false\"|neoforge:composite|forge:composite|"
    r"\bPACK_FORMAT\b"
)

UUID_FROM_STRING_RE = re.compile(r'\bUUID\.fromString\s*\(\s*"([^"]*)"\s*\)')
CANONICAL_UUID_RE = re.compile(
    r"^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
)
COMPAT_RAW_NBT_RE = re.compile(
    r"\b(?:ItemStack\.of|FluidStack\.loadFluidStackFromNBT)\s*\("
    r"|\.(?:save\s*\(\s*new\s+CompoundTag|writeToNBT\s*\()"
)
INVALIDATE_CAPS_DECL_RE = re.compile(r"\bvoid\s+invalidateCaps\s*\(")
REVIVE_CAPS_DECL_RE = re.compile(r"\bvoid\s+reviveCaps\s*\(")
FINAL_LAZY_OPT_FIELD_RE = re.compile(
    r"\bfinal\s+(?:net\.minecraftforge\.common\.util\.)?LazyOptional\s*<"
)
DIRECT_LAZY_OPT_FIELD_RE = re.compile(
    r"^\s*(?:(?:private|protected|public|static|final|transient|@\w+(?:\([^)]*\))?)\s+)*"
    r"(?:net\.minecraftforge\.common\.util\.)?LazyOptional\s*<",
    re.MULTILINE,
)
PACKAGE_DECL_RE = re.compile(r"^\s*package\s+[\w.]+\s*;")
IMPORT_DECL_RE = re.compile(r"^\s*import\s+(?:static\s+)?[\w.*]+\s*;")
JAVADOC_START_RE = re.compile(r"^\s*(?:/\*\s*)?(?:/\*\*|/\^\*)")


@dataclass
class RawBlock:
    file: str
    line: int
    end_line: int
    cond: str
    then_lines: list[str]
    else_lines: list[str]
    has_else: bool
    nested: bool = False


@dataclass
class ClassifiedBlock:
    file: str
    line: int
    end_line: int
    cond: str
    shape: str
    origin: str
    disposition: str
    wave: str
    reason: str
    violations: list[str] = field(default_factory=list)
    then_preview: str = ""
    else_preview: str = ""


@dataclass
class FileContext:
    rel_path: str
    text: str
    class_name: str
    superclass: str
    is_block_entity: bool
    is_block_class: bool
    is_item_class: bool
    blocks: list[RawBlock]
    outside_platform_refs: list[tuple[int, str]]
    unclosed_count: int
    stray_count: int


def strip_stonecutter_branch_wrapper(lines: list[str]) -> str:
    """Return branch text with only Stonecutter's outer /* ... */ inactive wrapper stripped."""
    raw = "".join(lines)
    # Stonecutter escapes nested block comments inside inactive branches as /^* ... ^/.
    raw = re.sub(r"/\^\*.*?\^/", " ", raw, flags=re.DOTALL)
    stripped_l = raw.lstrip()
    if stripped_l.startswith("/*") and not stripped_l.startswith("/**"):
        idx = raw.index("/*")
        raw = raw[:idx] + raw[idx + 2 :]
        if raw.rstrip().endswith("*/"):
            ridx = raw.rindex("*/")
            # Strip trailing */ only if no unmatched /* remains before it.
            if "/*" not in raw[:ridx]:
                raw = raw[:ridx] + raw[ridx + 2 :]
    return raw


def brace_delta(lines: list[str]) -> int:
    """Compute net '{' - '}' delta across a Stonecutter branch ignoring comments & literals."""
    text = strip_stonecutter_branch_wrapper(lines)
    n = len(text)
    i = 0
    delta = 0
    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if ch == "/" and nxt == "/":
            nl = text.find("\n", i + 2)
            i = n if nl == -1 else nl + 1
            continue
        if ch == "/" and nxt == "*":
            end = text.find("*/", i + 2)
            i = n if end == -1 else end + 2
            continue
        if ch == '"':
            if text[i : i + 3] == '"""':
                end = text.find('"""', i + 3)
                i = n if end == -1 else end + 3
                continue
            i += 1
            while i < n and text[i] != '"':
                if text[i] == "\\":
                    i += 2
                else:
                    i += 1
            i += 1
            continue
        if ch == "'":
            i += 1
            while i < n and text[i] != "'":
                if text[i] == "\\":
                    i += 2
                else:
                    i += 1
            i += 1
            continue
        if ch == "{":
            delta += 1
        elif ch == "}":
            delta -= 1
        i += 1
    return delta


def _strip_line_comment_outside_strings(line: str) -> str:
    in_str = False
    in_chr = False
    i = 0
    n = len(line)
    while i < n:
        ch = line[i]
        if in_str:
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                in_str = False
        elif in_chr:
            if ch == "\\":
                i += 2
                continue
            if ch == "'":
                in_chr = False
        else:
            if ch == '"':
                in_str = True
            elif ch == "'":
                in_chr = True
            elif ch == "/" and i + 1 < n and line[i + 1] == "/":
                return line[:i]
        i += 1
    return line


FORBIDDEN_WRAPPED_SC_RE = re.compile(r"^(?:/\*\*/|\*/|/\*)//\?")


def source_root_label(rel_path: str) -> str:
    """Map a repository-relative shared Java path to its canonical source root label."""
    for label, rel_root in SOURCE_ROOT_LAYERS:
        prefix = rel_root.rstrip("/") + "/"
        if rel_path.startswith(prefix):
            return label
    return "other"


def _discover_node_roots(repo_root: Path) -> list[tuple[str, str]]:
    """Return canonical NODE_ROOTS plus any additional minecraft/versions/*/src/main/java dirs."""
    discovered: list[tuple[str, str]] = list(NODE_ROOTS)
    seen = {rel_root for _, rel_root in discovered}
    versions_dir = repo_root / "minecraft" / "versions"
    if versions_dir.is_dir():
        for child in sorted(versions_dir.iterdir(), key=lambda p: p.name):
            if not child.is_dir():
                continue
            rel_root = f"minecraft/versions/{child.name}/src/main/java"
            if rel_root not in seen and (repo_root / rel_root).is_dir():
                discovered.append((child.name, rel_root))
                seen.add(rel_root)
    return discovered


def _first_line_comment_outside_strings(line: str) -> str:
    """Return the substring from the first '//' outside string/char literals, or ''."""
    in_str = False
    in_chr = False
    i = 0
    n = len(line)
    while i < n:
        ch = line[i]
        if in_str:
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                in_str = False
        elif in_chr:
            if ch == "\\":
                i += 2
                continue
            if ch == "'":
                in_chr = False
        else:
            if ch == '"':
                in_str = True
            elif ch == "'":
                in_chr = True
            elif ch == "/" and i + 1 < n and line[i + 1] == "*":
                end = line.find("*/", i + 2)
                if end == -1:
                    return ""
                i = end + 2
                continue
            elif ch == "/" and i + 1 < n and line[i + 1] == "/":
                return line[i:]
        i += 1
    return ""


def check_forbidden_stonecutter_markers(
    rel_path: str, text: str, kind: str
) -> list[dict[str, Any]]:
    """Flag any Stonecutter //? directive in source roots where Stonecutter is forbidden."""
    violations: list[dict[str, Any]] = []
    in_text_block = False
    for lineno, raw in enumerate(text.splitlines(), 1):
        stripped = raw.strip()
        if stripped.count('"""') % 2 == 1:
            in_text_block = not in_text_block
            continue
        if in_text_block:
            continue
        if FORBIDDEN_WRAPPED_SC_RE.match(stripped) or _first_line_comment_outside_strings(
            raw
        ).startswith("//?"):
            violations.append(
                {
                    "kind": kind,
                    "file": rel_path,
                    "line": lineno,
                    "detail": stripped[:160],
                }
            )
    return violations


def _extract_method_body(text: str, start_pos: int) -> str:
    """Extract the brace-delimited method body starting at or after start_pos."""
    brace = text.find("{", start_pos)
    if brace == -1:
        return ""
    depth = 0
    i = brace
    n = len(text)
    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if ch == "/" and nxt == "/":
            nl = text.find("\n", i + 2)
            i = n if nl == -1 else nl + 1
            continue
        if ch == "/" and nxt == "*":
            end = text.find("*/", i + 2)
            i = n if end == -1 else end + 2
            continue
        if ch == '"':
            i += 1
            while i < n and text[i] != '"':
                i += 2 if text[i] == "\\" else 1
            i += 1
            continue
        if ch == "'":
            i += 1
            while i < n and text[i] != "'":
                i += 2 if text[i] == "\\" else 1
            i += 1
            continue
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                return text[brace : i + 1]
        i += 1
    return text[brace:]


def is_provably_lazy_cap_be(text: str) -> bool:
    """True when a BlockEntity without reviveCaps() provably clears & lazily recreates caps."""
    if FINAL_LAZY_OPT_FIELD_RE.search(text):
        return False
    m = INVALIDATE_CAPS_DECL_RE.search(text)
    if not m:
        return False
    inv_body = _extract_method_body(text, m.start())
    if not inv_body:
        return False

    single_invs = re.findall(r"\b(\w+)\.invalidate\s*\(\s*\)", inv_body)
    map_invs = re.findall(
        r"\b(\w+)\.values\s*\(\s*\)\s*\.forEach\s*\([^)]*invalidate", inv_body
    )

    if not single_invs and not map_invs:
        # Pure delegating BE (e.g. delegates to helper objects holding LazyOptionals)
        return not bool(DIRECT_LAZY_OPT_FIELD_RE.search(text))

    for field_name in single_invs:
        if not re.search(rf"\b{re.escape(field_name)}\s*=\s*null\s*;", inv_body):
            return False
    for map_name in map_invs:
        if not re.search(rf"\b{re.escape(map_name)}\.clear\s*\(\s*\)\s*;", inv_body):
            return False

    get_cap_match = re.search(r"\bgetCapability\s*\(", text)
    if not get_cap_match:
        return False
    get_cap_body = _extract_method_body(text, get_cap_match.start())
    return bool(re.search(r"LazyOptional\.of\s*\(", get_cap_body))


def check_import_after_class_javadoc(rel_path: str, text: str) -> list[dict[str, Any]]:
    """Flag any import appearing after a post-package Javadoc in either Stonecutter branch view."""
    if Path(rel_path).name == "package-info.java":
        return []
    raw_lines = text.splitlines()

    def _scan_branch_view(target_is_1211: bool) -> list[tuple[int, str]]:
        hits: list[tuple[int, str]] = []
        seen_package = False
        seen_post_pkg_javadoc = False
        in_text_block = False
        stack: list[tuple[bool, bool]] = []  # (cond_matches_target, in_else)

        for lineno, raw in enumerate(raw_lines, 1):
            stripped = raw.strip()
            if_m = IF_RE.match(stripped)
            if if_m:
                cond = if_m.group(1).strip()
                cond_is_ge_1211 = ">=1.21.1" in cond or ">= 1.21.1" in cond
                cond_is_lt_1211 = "<1.21.1" in cond or "< 1.21.1" in cond
                if cond_is_ge_1211:
                    matches = target_is_1211
                elif cond_is_lt_1211:
                    matches = not target_is_1211
                else:
                    matches = True
                stack.append((matches, False))
                continue
            if ELSE_RE.match(stripped) or "//?} else" in stripped:
                if stack:
                    matches, _ = stack[-1]
                    stack[-1] = (matches, True)
                continue
            if CLOSE_RE.match(stripped) or "//?}" in stripped:
                if stack:
                    stack.pop()
                continue

            active_in_view = all((not in_else and m) or (in_else and not m) for m, in_else in stack)
            if not active_in_view:
                continue

            candidate = stripped
            if stack:
                if candidate.startswith("/*") and not candidate.startswith("/**"):
                    candidate = candidate[2:].lstrip()
                if candidate.endswith("*/") and not candidate.startswith("/*"):
                    candidate = candidate[:-2].rstrip()

            if candidate.count('"""') % 2 == 1:
                in_text_block = not in_text_block
                continue
            if in_text_block:
                continue
            if not seen_package:
                if PACKAGE_DECL_RE.match(candidate):
                    seen_package = True
                continue
            if not seen_post_pkg_javadoc:
                if JAVADOC_START_RE.match(candidate):
                    seen_post_pkg_javadoc = True
                continue
            if IMPORT_DECL_RE.match(candidate):
                hits.append((lineno, candidate[:160]))
        return hits

    seen_lines: set[int] = set()
    violations: list[dict[str, Any]] = []
    for target_is_1211 in (False, True):
        for lineno, detail in _scan_branch_view(target_is_1211):
            if lineno not in seen_lines:
                seen_lines.add(lineno)
                violations.append(
                    {
                        "kind": "IMPORT_AFTER_CLASS_JAVADOC",
                        "file": rel_path,
                        "line": lineno,
                        "detail": detail,
                    }
                )
    return violations


def check_malformed_uuids(rel_path: str, text: str) -> list[dict[str, Any]]:
    violations: list[dict[str, Any]] = []
    in_block_comment = False
    in_sc_block = False
    for lineno, raw in enumerate(text.splitlines(), 1):
        stripped = raw.strip()
        if IF_RE.match(stripped):
            in_sc_block = True
            continue
        if ELSE_RE.match(stripped) or "//?} else" in stripped:
            continue
        if CLOSE_RE.match(stripped) or "//?}" in stripped:
            in_sc_block = False
            continue
        code = raw
        if in_sc_block:
            code = strip_comment_wrappers([raw])[0] if strip_comment_wrappers([raw]) else ""
        else:
            if in_block_comment:
                end = code.find("*/")
                if end == -1:
                    continue
                code = code[end + 2 :]
                in_block_comment = False
            while "/*" in code:
                start = code.index("/*")
                end = code.find("*/", start + 2)
                if end == -1:
                    code = code[:start]
                    in_block_comment = True
                    break
                code = code[:start] + " " + code[end + 2 :]
        code = _strip_line_comment_outside_strings(code)
        for m in UUID_FROM_STRING_RE.finditer(code):
            val = m.group(1)
            if len(val) != 36 or not CANONICAL_UUID_RE.fullmatch(val):
                violations.append(
                    {
                        "kind": "MALFORMED_UUID",
                        "file": rel_path,
                        "line": lineno,
                        "detail": f'UUID.fromString("{val}") (len={len(val)})',
                    }
                )
    return violations


def check_compat_raw_stack_nbt(rel_path: str, text: str) -> list[dict[str, Any]]:
    if not (
        rel_path.startswith("minecraft/src/main/java/gregtech/compat/")
        or rel_path.startswith("minecraft/src/bridge/java/gregtech/compat/")
    ):
        return []
    violations: list[dict[str, Any]] = []
    in_sc_block = False
    in_block_comment = False
    for lineno, raw in enumerate(text.splitlines(), 1):
        stripped = raw.strip()
        if IF_RE.match(stripped):
            in_sc_block = True
            continue
        if ELSE_RE.match(stripped) or "//?} else" in stripped:
            continue
        if CLOSE_RE.match(stripped) or "//?}" in stripped:
            in_sc_block = False
            continue
        if in_sc_block:
            extracted = extract_code_lines([raw])
            code = extracted[0] if extracted else ""
        else:
            code = raw
            if in_block_comment:
                end = code.find("*/")
                if end == -1:
                    continue
                code = code[end + 2 :]
                in_block_comment = False
            while "/*" in code:
                start = code.index("/*")
                end = code.find("*/", start + 2)
                if end == -1:
                    code = code[:start]
                    in_block_comment = True
                    break
                code = code[:start] + " " + code[end + 2 :]
        code = _strip_line_comment_outside_strings(code)
        if COMPAT_RAW_NBT_RE.search(code):
            violations.append(
                {
                    "kind": "COMPAT_RAW_STACK_NBT",
                    "file": rel_path,
                    "line": lineno,
                    "detail": code.strip()[:160],
                }
            )
    return violations


def check_invalidate_caps_without_revive(
    rel_path: str, text: str, is_block_entity: bool
) -> list[dict[str, Any]]:
    if not (is_block_entity or "super.invalidateCaps()" in text):
        return []
    m = INVALIDATE_CAPS_DECL_RE.search(text)
    if not m:
        return []
    if REVIVE_CAPS_DECL_RE.search(text):
        return []
    if is_provably_lazy_cap_be(text):
        return []
    lineno = text.count("\n", 0, m.start()) + 1
    return [
        {
            "kind": "INVALIDATE_CAPS_WITHOUT_REVIVE",
            "file": rel_path,
            "line": lineno,
            "detail": "BlockEntity overrides invalidateCaps() without reviveCaps() or provable lazy recreation",
        }
    ]


def strip_comment_wrappers(lines: list[str]) -> list[str]:
    """Strip Stonecutter's /* ... */ comment wrappers from inactive branch lines."""
    out: list[str] = []
    for raw in lines:
        s = raw.strip()
        if s.startswith("/**/"):
            s = s[4:].strip()
        if s.startswith("/*"):
            s = s[2:].strip()
        if s.endswith("*/"):
            s = s[:-2].strip()
        if s:
            out.append(s)
    return out


def extract_code_lines(lines: list[str]) -> list[str]:
    """Return non-empty lines excluding pure comments."""
    out: list[str] = []
    for s in strip_comment_wrappers(lines):
        if s.startswith("//"):
            continue
        if s.startswith("/*") and s.endswith("*/"):
            continue
        if s in ("/*", "/**", "*/", "*"):
            continue
        if s.startswith("* ") or s.startswith("*/"):
            continue
        out.append(s)
    return out


def norm_ws(lines: list[str]) -> str:
    return re.sub(r"\s+", " ", " ".join(lines)).strip()


def norm_compact(lines: list[str]) -> str:
    return re.sub(r"\s+", "", "".join(lines))


def norm_loader_pkg(text: str) -> str:
    """Normalize 1:1 Forge <-> NeoForge package prefixes for Plan A comparison."""
    text = text.replace("net.neoforged.neoforge.", "net.minecraftforge.")
    text = text.replace("net.neoforged.fml.", "net.minecraftforge.fml.")
    text = text.replace("net.neoforged.bus.api.", "net.minecraftforge.eventbus.api.")
    text = text.replace("net.neoforged.api.distmarker.", "net.minecraftforge.api.distmarker.")
    return text


FLOOR_LOADER_TYPE_RE = re.compile(
    r"(?:net\.neoforged\.neoforge|net\.minecraftforge)\.(?:"
    r"fluids\.(?:FluidStack|FluidType|FluidUtil|capability\.(?:IFluidHandler|IFluidHandlerItem|templates\.FluidTank|\*)|FluidTank|\*)"
    r"|items\.(?:IItemHandler|IItemHandlerModifiable|ItemStackHandler|ItemHandlerHelper|SlotItemHandler|wrapper\.(?:InvWrapper|RangedWrapper)|\*)"
    r"|energy\.(?:IEnergyStorage|EnergyStorage|\*)"
    r"|capabilities\.\w+|common\.capabilities\.\w+|common\.util\.LazyOptional"
    r")"
)
ANY_LOADER_PKG_RE = re.compile(
    r"(?:net\.neoforged\.(?:neoforge|fml|bus\.api|api\.distmarker)|net\.minecraftforge(?:\.fml|\.eventbus\.api|\.api\.distmarker)?)\.[A-Za-z0-9_.*]+"
)


def is_pure_loader_package_rename(th_str: str, el_str: str) -> bool:
    """True only when branches differ solely by allowed Plan A Loader 1:1 data/capability types."""
    if not th_str or not el_str or th_str == el_str:
        return False
    if norm_loader_pkg(th_str) != norm_loader_pkg(el_str):
        return False
    refs = ANY_LOADER_PKG_RE.findall(th_str) + ANY_LOADER_PKG_RE.findall(el_str)
    return bool(refs) and all(FLOOR_LOADER_TYPE_RE.fullmatch(ref) for ref in refs)


def is_import_only(code_lines: list[str]) -> bool:
    return bool(code_lines) and all(line.startswith("import ") for line in code_lines)


def is_pure_annotation(code_lines: list[str]) -> bool:
    if not code_lines:
        return False
    joined = " ".join(code_lines)
    if any(tok in joined for tok in ("{", "}", ";")):
        return False
    return all(line.startswith("@") for line in code_lines)


def parse_java_file(path: Path, repo_root: Path) -> FileContext:
    rel_path = path.relative_to(repo_root).as_posix()
    text = path.read_text(encoding="utf-8", errors="replace")
    lines = text.splitlines(True)

    stack: list[dict[str, Any]] = []
    blocks: list[RawBlock] = []
    outside_platform_refs: list[tuple[int, str]] = []
    stray_count = 0

    for lineno, raw in enumerate(lines, 1):
        stripped = raw.strip()
        if_match = IF_RE.match(stripped)
        if if_match:
            if stack:
                stack[-1]["nested"] = True
            stack.append(
                {
                    "line": lineno,
                    "cond": if_match.group(1).strip(),
                    "then": [],
                    "else": [],
                    "has_else": False,
                    "state": "then",
                    "nested": False,
                }
            )
            continue
        if ELSE_RE.match(stripped) or "//?} else" in stripped:
            if stack:
                stack[-1]["has_else"] = True
                stack[-1]["state"] = "else"
            else:
                stray_count += 1
            continue
        if CLOSE_RE.match(stripped) or "//?}" in stripped:
            if stack:
                top = stack.pop()
                blocks.append(
                    RawBlock(
                        file=rel_path,
                        line=top["line"],
                        end_line=lineno,
                        cond=top["cond"],
                        then_lines=top["then"],
                        else_lines=top["else"],
                        has_else=top["has_else"],
                        nested=top["nested"],
                    )
                )
            else:
                stray_count += 1
            continue
        if stack:
            stack[-1][stack[-1]["state"]].append(raw)
        elif PLATFORM_REF_RE.search(raw):
            outside_platform_refs.append((lineno, stripped))

    class_name = path.stem
    superclass = ""
    match = CLASS_DECL_RE.search(text)
    if match:
        class_name = match.group(1)
        superclass = (match.group(2) or "").split(".")[-1]

    is_be = (
        class_name.endswith("BlockEntity")
        or superclass.endswith("BlockEntity")
        or superclass == "BlockEntity"
    )
    is_block = (
        (not is_be)
        and (
            "/block/" in rel_path
            or superclass.endswith("Block")
            or superclass == "Block"
        )
    )
    is_item = (
        "/item/" in rel_path
        or superclass.endswith("Item")
        or class_name.endswith("Item")
        or class_name.endswith("BlockItem")
    )

    return FileContext(
        rel_path=rel_path,
        text=text,
        class_name=class_name,
        superclass=superclass,
        is_block_entity=is_be,
        is_block_class=is_block,
        is_item_class=is_item,
        blocks=blocks,
        outside_platform_refs=outside_platform_refs,
        unclosed_count=len(stack),
        stray_count=stray_count,
    )


def find_split_duplicate_lines(blocks: list[RawBlock]) -> set[int]:
    """Return starting lines of one-sided blocks forming split-duplicate pairs."""
    one_sided: list[tuple[RawBlock, bool, str]] = []
    for blk in blocks:
        th = extract_code_lines(blk.then_lines)
        el = extract_code_lines(blk.else_lines)
        if bool(th) != bool(el):
            then_empty = not th
            body = norm_compact(el if then_empty else th)
            if body:
                one_sided.append((blk, then_empty, body))

    dup_lines: set[int] = set()
    for i in range(len(one_sided)):
        b1, empty1, body1 = one_sided[i]
        for j in range(i + 1, len(one_sided)):
            b2, empty2, body2 = one_sided[j]
            if b1.cond == b2.cond and empty1 != empty2 and body1 == body2:
                dup_lines.add(b1.line)
                dup_lines.add(b2.line)
    return dup_lines


def classify_file(ctx: FileContext) -> tuple[list[ClassifiedBlock], list[dict[str, Any]], int]:
    split_dup_lines = find_split_duplicate_lines(ctx.blocks)
    file_violations: list[dict[str, Any]] = []
    symmetric_brace_splits = 0

    if ctx.unclosed_count or ctx.stray_count:
        file_violations.append(
            {
                "kind": "UNCLOSED_MARKER",
                "file": ctx.rel_path,
                "line": 0,
                "detail": f"unclosed={ctx.unclosed_count}, stray={ctx.stray_count}",
            }
        )
    for lineno, snippet in ctx.outside_platform_refs:
        file_violations.append(
            {
                "kind": "SHARED_PLATFORM_REF",
                "file": ctx.rel_path,
                "line": lineno,
                "detail": snippet[:160],
            }
        )
    file_violations.extend(check_import_after_class_javadoc(ctx.rel_path, ctx.text))
    file_violations.extend(check_malformed_uuids(ctx.rel_path, ctx.text))
    file_violations.extend(check_compat_raw_stack_nbt(ctx.rel_path, ctx.text))
    file_violations.extend(
        check_invalidate_caps_without_revive(ctx.rel_path, ctx.text, ctx.is_block_entity)
    )

    # Pre-scan file body signatures for FOLLOW_BODY import attribution.
    has_be_sig = False
    has_non_be_holder_use = False
    has_wave1b_body = False
    has_hover_body = False
    for blk in ctx.blocks:
        both_code = "\n".join(
            extract_code_lines(blk.then_lines) + extract_code_lines(blk.else_lines)
        )
        is_imp = is_import_only(extract_code_lines(blk.then_lines)) or is_import_only(
            extract_code_lines(blk.else_lines)
        )
        if BE_LIFECYCLE_RE.search(both_code) or (
            re.search(r"\bload\s*\(\s*CompoundTag\b", both_code) and ctx.is_block_entity
        ):
            if ctx.class_name not in BE_UTILITY_CLASSES and (ctx.is_block_entity or ctx.is_block_class):
                has_be_sig = True
        elif not is_imp and "HolderLookup" in both_code:
            has_non_be_holder_use = True
        if BLOCK_INTERACTION_RE.search(both_code) or (
            MAP_CODEC_RE.search(both_code)
            and not is_imp
            and "/recipe/" not in ctx.rel_path
            and "/worldgen/" not in ctx.rel_path
        ):
            has_wave1b_body = True
        if "appendHoverText" in both_code:
            has_hover_body = True

    classified: list[ClassifiedBlock] = []
    for blk in ctx.blocks:
        th_code = extract_code_lines(blk.then_lines)
        el_code = extract_code_lines(blk.else_lines)
        th_str = "\n".join(th_code)
        el_str = "\n".join(el_code)
        both_str = f"{th_str}\n{el_str}".strip()
        raw_both = "".join(blk.then_lines) + "".join(blk.else_lines)

        if not th_code and not el_code:
            shape = "empty-both"
        elif th_code and el_code:
            shape = "two-sided"
        else:
            shape = "one-sided"

        blk_violations: list[str] = []
        if PLATFORM_REF_RE.search(raw_both):
            blk_violations.append("SHARED_PLATFORM_REF")
            file_violations.append(
                {
                    "kind": "SHARED_PLATFORM_REF",
                    "file": ctx.rel_path,
                    "line": blk.line,
                    "detail": norm_ws(th_code or el_code)[:160],
                }
            )
        if not th_code and not el_code:
            blk_violations.append("EMPTY_BLOCK")
            file_violations.append(
                {
                    "kind": "EMPTY_BLOCK",
                    "file": ctx.rel_path,
                    "line": blk.line,
                    "detail": "empty or comment-only //? block",
                }
            )
        elif blk.has_else and th_code and el_code and norm_ws(th_code) == norm_ws(el_code):
            blk_violations.append("IDENTICAL_BRANCH")
            file_violations.append(
                {
                    "kind": "IDENTICAL_BRANCH",
                    "file": ctx.rel_path,
                    "line": blk.line,
                    "detail": norm_ws(th_code)[:160],
                }
            )
        if blk.line in split_dup_lines:
            blk_violations.append("SPLIT_DUPLICATE")
            file_violations.append(
                {
                    "kind": "SPLIT_DUPLICATE",
                    "file": ctx.rel_path,
                    "line": blk.line,
                    "detail": norm_ws(th_code or el_code)[:160],
                }
            )
        if blk.has_else and bool(th_code) != bool(el_code):
            blk_violations.append("EMPTY_ELSE_BRANCH")
            empty_side = "then" if not th_code else "else"
            file_violations.append(
                {
                    "kind": "EMPTY_ELSE_BRANCH",
                    "file": ctx.rel_path,
                    "line": blk.line,
                    "detail": f"empty '{empty_side}' branch in //? ... else block",
                }
            )
        td = brace_delta(blk.then_lines)
        ed = brace_delta(blk.else_lines) if blk.has_else else 0
        if td != ed:
            blk_violations.append("UNBALANCED_BRACE_BRANCH")
            file_violations.append(
                {
                    "kind": "UNBALANCED_BRACE_BRANCH",
                    "file": ctx.rel_path,
                    "line": blk.line,
                    "detail": f"asymmetric brace delta then={td:+d}, else={ed:+d}",
                }
            )
        elif td != 0:
            symmetric_brace_splits += 1

        imp_only = (bool(th_code) and is_import_only(th_code)) and (
            not el_code or is_import_only(el_code)
        ) or (
            not th_code and bool(el_code) and is_import_only(el_code)
        )

        origin, disposition, wave, reason = _classify_block(
            ctx=ctx,
            blk_violations=blk_violations,
            th_code=th_code,
            el_code=el_code,
            th_str=th_str,
            el_str=el_str,
            both_str=both_str,
            imp_only=imp_only,
            has_be_sig=has_be_sig,
            has_non_be_holder_use=has_non_be_holder_use,
            has_wave1b_body=has_wave1b_body,
            has_hover_body=has_hover_body,
        )

        classified.append(
            ClassifiedBlock(
                file=ctx.rel_path,
                line=blk.line,
                end_line=blk.end_line,
                cond=blk.cond,
                shape=shape,
                origin=origin,
                disposition=disposition,
                wave=wave,
                reason=reason,
                violations=blk_violations,
                then_preview=norm_ws(th_code)[:120],
                else_preview=norm_ws(el_code)[:120],
            )
        )

    return classified, file_violations, symmetric_brace_splits


def _classify_block(
    ctx: FileContext,
    blk_violations: list[str],
    th_code: list[str],
    el_code: list[str],
    th_str: str,
    el_str: str,
    both_str: str,
    imp_only: bool,
    has_be_sig: bool,
    has_non_be_holder_use: bool,
    has_wave1b_body: bool,
    has_hover_body: bool,
) -> tuple[str, str, str, str]:
    # 1. Hard violations & zero-tolerance noise -> Wave 2a
    if "SHARED_PLATFORM_REF" in blk_violations:
        return "SELF_DEFECT", "REMOVE", "Wave 2a", "shared-platform-ref"
    if blk_violations:
        return "SELF_DEFECT", "REMOVE", "Wave 2a", "dead-or-identical-branch"
    if (not th_code or not el_code) and is_pure_annotation(th_code or el_code):
        return "SELF_DEFECT", "REMOVE", "Wave 2a", "one-sided-annotation"

    # 2. Plan A Permanent Floor -> FLOOR_KEEP / Floor
    if "/mixin/" in ctx.rel_path:
        origin = "LOADER" if (CAP_RE.search(both_str) or LOADER_API_RE.search(both_str)) else "MC_VERSION"
        return origin, "FLOOR_KEEP", "Floor", "mixin-target-or-cap"
    if "/compat/" in ctx.rel_path:
        return "COMPAT", "FLOOR_KEEP", "Floor", "third-party-compat"
    if CAP_RE.search(both_str):
        return "LOADER", "FLOOR_KEEP", "Floor", "capability-api"
    if is_pure_loader_package_rename(th_str, el_str):
        if imp_only:
            return "LOADER", "FLOOR_KEEP", "Floor", "pure-loader-1to1-import"
        return "SELF_DEFECT", "REMOVE", "Wave 2c", "pure-loader-1to1-fqcn"
    if CUSTOM_INGREDIENT_RE.search(both_str):
        return "LOADER", "FLOOR_KEEP", "Floor", "custom-ingredient-api"
    if LEGACY_SAVE_MIGRATION_RE.search(both_str):
        origin = "LOADER" if ".addAlias" in both_str else "MC_VERSION"
        return origin, "FLOOR_KEEP", "Floor", "legacy-save-migration"
    if LOADER_DATA_SCHEMA_RE.search(both_str):
        origin = "LOADER" if ("neoforge:" in both_str or "forge:" in both_str) else "MC_VERSION"
        return origin, "FLOOR_KEEP", "Floor", "loader-data-schema"
    if ctx.class_name == "GeneratedRecipeJson" and (
        ('"recipe"' in both_str and '"recipes"' in both_str)
        or ('"id"' in both_str and '"item"' in both_str)
    ):
        return "MC_VERSION", "FLOOR_KEEP", "Floor", "loader-data-schema"
    if "/recipe/" in ctx.rel_path and (
        RECIPE_SERIALIZER_EXCEPTION_RE.search(both_str)
        or (
            imp_only
            and ("JsonObject" in both_str or "JsonElement" in both_str or "JsonSyntaxException" in both_str or "java.util.stream.Stream" in both_str)
            and "RecipeSerializer" in ctx.text
        )
        or (
            ("super(" in both_str or "new BlastingRecipe(" in both_str or "new SmeltingRecipe(" in both_str)
            and not re.search(r"\bclass\s+(?:ToolShapedRecipe|CreosoteAxleRecipe)\b", both_str)
        )
    ):
        return "MC_VERSION", "FLOOR_KEEP", "Floor", "recipe-serialization-exception"

    # 3. Wave 1 Thin Base Classes -> BASE_CLASS / FACADE (non-BE caller) / FOLLOW_BODY
    if ctx.class_name not in BE_UTILITY_CLASSES and (
        BE_LIFECYCLE_RE.search(both_str)
        or (re.search(r"\bload\s*\(\s*CompoundTag\b", both_str) and ctx.is_block_entity)
    ):
        if ctx.is_block_entity:
            return "MC_VERSION", "BASE_CLASS", "Wave 1a", "be-lifecycle-signature"
        if ctx.is_block_class:
            return "MC_VERSION", "FACADE", "Wave 1a", "be-caller-facade"
        return "MC_VERSION", "FACADE", "Wave 3", "vanilla-be-caller-facade"
    if imp_only and has_be_sig and not has_non_be_holder_use and (
        "HolderLookup" in both_str or "ClientboundBlockEntityDataPacket" in both_str
    ):
        return "MC_VERSION", "FOLLOW_BODY", "Wave 1a", "be-follow-body-import"

    if BLOCK_INTERACTION_RE.search(both_str):
        return "MC_VERSION", "BASE_CLASS", "Wave 1b", "block-interaction-adapter"
    if (
        MAP_CODEC_RE.search(both_str)
        and not imp_only
        and "/recipe/" not in ctx.rel_path
        and "/worldgen/" not in ctx.rel_path
    ):
        return "MC_VERSION", "BASE_CLASS", "Wave 1b", "block-mapcodec-stub"
    if imp_only and has_wave1b_body and (
        "ItemInteractionResult" in both_str or "MapCodec" in both_str
    ):
        return "MC_VERSION", "FOLLOW_BODY", "Wave 1b", "block-follow-body-import"

    if "appendHoverText" in both_str:
        if ctx.is_block_class and not ctx.is_item_class:
            return "MC_VERSION", "BASE_CLASS", "Wave 1b", "block-append-hover-text"
        return "MC_VERSION", "BASE_CLASS", "Wave 1c", "item-append-hover-text"
    if imp_only and has_hover_body and (
        "TooltipFlag" in both_str
        or "TooltipContext" in both_str
        or "net.minecraft.world.level.Level;" in both_str
        or "net.minecraft.world.item.Item;" in both_str
    ):
        wave = "Wave 1b" if (ctx.is_block_class and not ctx.is_item_class) else "Wave 1c"
        return "MC_VERSION", "FOLLOW_BODY", wave, "hover-follow-body-import"

    # 3b. Known shared facade implementations before internal-provider-signature heuristic
    if ctx.class_name in BE_UTILITY_CLASSES and (
        "getComponentsPatch" in both_str
        or "hasTag" in both_str
        or "TAG_ANY_NUMERIC" in both_str
        or "saveWithoutMetadata" in both_str
        or "saveWithId" in both_str
        or "getUpdateTag" in both_str
        or "loadCustomOnly" in both_str
        or "writeToNBT" in both_str
    ):
        origin = "LOADER" if "writeToNBT" in both_str else "MC_VERSION"
        return origin, "FACADE", "Wave 3", "facade-implementation"
    if ctx.class_name == "LoaderHooks" and '"neoforge"' in both_str and '"forge"' in both_str:
        return "LOADER", "FACADE", "Wave 3", "facade-implementation"

    # 4. Remaining SELF_DEFECT -> Wave 2b / Wave 2c
    has_provider_arg_diff = (
        ("HolderLookup.Provider" in th_str) != ("HolderLookup.Provider" in el_str)
    ) or (
        ("registryAccess()" in th_str) != ("registryAccess()" in el_str)
    ) or (
        bool(re.search(r",\s*lookup\s*\)", th_str)) != bool(re.search(r",\s*lookup\s*\)", el_str))
    )
    if (
        has_provider_arg_diff
        and (
            "function.save(" in both_str
            or "function.load(" in both_str
            or not VANILLA_PROVIDER_METHOD_RE.search(both_str)
        )
        and not imp_only
    ):
        return "SELF_DEFECT", "REMOVE", "Wave 2b", "internal-provider-signature"

    # Check facade-body & MC/Loader API before gt-internal-import-split and class-declaration-split.
    if ctx.class_name == "ClientPackFacade":
        return "LOADER", "FACADE", "Wave 3", "facade-implementation"
    if CAP_RE.search(ctx.text) and (
        re.search(r"\}\);\s*\}?$", both_str.strip())
        or "javax.annotation.Nonnull" in both_str
        or "taken.isEmpty()" in both_str
        or "available.isEmpty()" in both_str
    ):
        return "LOADER", "FLOOR_KEEP", "Floor", "capability-api"
    if "ItemExpireEvent" in ctx.text and "setCanceled" in both_str:
        return "LOADER", "FACADE", "Wave 3", "api-facade-or-follow"
    if "FluidType" in ctx.text and "initializeClient" in ctx.text and "java.util.function.Consumer" in both_str:
        return "LOADER", "FOLLOW_BODY", "Wave 3", "api-facade-or-follow"
    if "GTRadiationProtection.MATERIAL" in both_str or ("SandBlock" in ctx.text and "super(" in both_str):
        return "MC_VERSION", "FACADE", "Wave 3", "api-facade-or-follow"
    if "StructurePlacementType" in ctx.text and "validate(" in both_str:
        return "MC_VERSION", "FACADE", "Wave 3", "api-facade-or-follow"
    if "RecipeHolder" in ctx.text and (
        re.search(r"\b(?:holder|entry|recipe|row|cache\.anchor)\.(?:id|value|getId)\(\)", both_str)
        or "rewritten.add(holder)" in both_str
        or "200)));" in both_str
    ):
        return "MC_VERSION", "FACADE", "Wave 3", "api-facade-or-follow"
    if "CraftingInput" in ctx.text and (
        "grid.size()" in both_str or "grid.width()" in both_str or "CraftingFormPosition" in both_str
    ):
        return "MC_VERSION", "FACADE", "Wave 3", "api-facade-or-follow"
    if "OriginalCraftingJson" in ctx.text and "ToolShapelessRecipe" in both_str and "/recipe/" in ctx.rel_path:
        return "MC_VERSION", "FACADE", "Wave 3", "api-facade-or-follow"

    if (LOADER_API_RE.search(both_str) and "RegisteredBlock.wrap" not in both_str) or (
        MC_API_RE.search(both_str) and 'folder="recipe/"' not in both_str
    ):
        origin = "LOADER" if LOADER_API_RE.search(both_str) else "MC_VERSION"
        disposition = "FOLLOW_BODY" if imp_only else "FACADE"
        is_client = "/client/" in ctx.rel_path or bool(CLIENT_API_RE.search(both_str))
        wave = "Wave 4" if is_client else "Wave 3"
        reason = "client-unification" if is_client else "api-facade-or-follow"
        return origin, disposition, wave, reason

    if imp_only and "import gregtech." in both_str:
        return "SELF_DEFECT", "REMOVE", "Wave 2c", "gt-internal-import-split"

    if (
        re.search(r"\bclass\s+\w+.*?\b(?:extends|implements)\b", both_str)
        and not re.search(r"\b(?:FallingBlock|SandBlock|TransparentBlock|GlassBlock)\b", both_str)
    ):
        return "SELF_DEFECT", "REMOVE", "Wave 2c", "class-declaration-split"

    return "SELF_DEFECT", "REMOVE", "Wave 2c", "internal-logic-or-structure-split"


def scan_node_subclasses(repo_root: Path, wave1a_classes: set[str]) -> dict[str, Any]:
    """Inspect node-specific Java sources for BlockEntity hierarchy and Wave 1a subclasses."""
    node_be_classes: list[dict[str, str]] = []
    wave1a_node_subclasses: list[dict[str, str]] = []

    for node_name, rel_root in _discover_node_roots(repo_root):
        root_dir = repo_root / rel_root
        if not root_dir.exists():
            continue
        for dirpath, _, filenames in os.walk(root_dir):
            for fname in sorted(filenames):
                if not fname.endswith(".java"):
                    continue
                fpath = Path(dirpath) / fname
                text = fpath.read_text(encoding="utf-8", errors="replace")
                match = CLASS_DECL_RE.search(text)
                if not match:
                    continue
                cls_name = match.group(1)
                super_name = (match.group(2) or "").split(".")[-1]
                rel_file = fpath.relative_to(repo_root).as_posix()
                if super_name in wave1a_classes:
                    wave1a_node_subclasses.append(
                        {
                            "node": node_name,
                            "file": rel_file,
                            "class": cls_name,
                            "extends": super_name,
                        }
                    )
                if "BlockEntity" in cls_name or "BlockEntity" in super_name:
                    node_be_classes.append(
                        {
                            "node": node_name,
                            "file": rel_file,
                            "class": cls_name,
                            "extends": super_name,
                        }
                    )

    return {
        "wave1a_node_subclass_count": len(wave1a_node_subclasses),
        "wave1a_node_subclasses": wave1a_node_subclasses,
        "node_block_entity_classes": node_be_classes,
    }


def run_audit(repo_root: Path) -> dict[str, Any]:
    java_files: list[Path] = []
    layer_present: dict[str, bool] = {}
    layer_java_counts: dict[str, int] = {label: 0 for label, _ in SOURCE_ROOT_LAYERS}
    for label, rel_root in SOURCE_ROOT_LAYERS:
        root_dir = repo_root / rel_root
        present = root_dir.exists()
        layer_present[label] = present
        if not present:
            if rel_root in OPTIONAL_SCAN_ROOTS:
                continue
            raise SystemExit(f"Scan root does not exist: {root_dir}")
        for dirpath, _, filenames in os.walk(root_dir):
            for fname in sorted(filenames):
                if fname.endswith(".java"):
                    java_files.append(Path(dirpath) / fname)
                    layer_java_counts[label] += 1
    java_files.sort()

    file_contexts: list[FileContext] = []
    all_blocks: list[ClassifiedBlock] = []
    all_violations: list[dict[str, Any]] = []
    unclosed_stack_total = 0
    stray_marker_total = 0
    symmetric_brace_split_total = 0

    for fpath in java_files:
        ctx = parse_java_file(fpath, repo_root)
        file_contexts.append(ctx)
        unclosed_stack_total += ctx.unclosed_count
        stray_marker_total += ctx.stray_count
        cblocks, fviolations, sym_splits = classify_file(ctx)
        all_blocks.extend(cblocks)
        all_violations.extend(fviolations)
        symmetric_brace_split_total += sym_splits

    forbidden_roots: dict[str, dict[str, Any]] = {}
    node_roots = _discover_node_roots(repo_root)

    # Scan shared business main Java sources: forbidden //? root (0 //? hard violation),
    # while retaining all non-//? architectural and anti-pattern invariants.
    for _, rel_root in SHARED_MAIN_ROOTS:
        root_dir = repo_root / rel_root
        present = root_dir.exists()
        file_count = 0
        sc_count = 0
        if present:
            for dirpath, _, filenames in os.walk(root_dir):
                for fname in sorted(filenames):
                    if not fname.endswith(".java"):
                        continue
                    file_count += 1
                    fpath = Path(dirpath) / fname
                    rel_file = fpath.relative_to(repo_root).as_posix()
                    text = fpath.read_text(encoding="utf-8", errors="replace")
                    sc_hits = check_forbidden_stonecutter_markers(
                        rel_file, text, "SHARED_MAIN_SC"
                    )
                    sc_count += len(sc_hits)
                    all_violations.extend(sc_hits)
                    for lineno, raw in enumerate(text.splitlines(), 1):
                        if PLATFORM_REF_RE.search(raw):
                            all_violations.append(
                                {
                                    "kind": "SHARED_PLATFORM_REF",
                                    "file": rel_file,
                                    "line": lineno,
                                    "detail": raw.strip()[:160],
                                }
                            )
                    all_violations.extend(check_import_after_class_javadoc(rel_file, text))
                    all_violations.extend(check_malformed_uuids(rel_file, text))
                    all_violations.extend(check_compat_raw_stack_nbt(rel_file, text))
                    match = CLASS_DECL_RE.search(text)
                    cls_name = match.group(1) if match else fpath.stem
                    super_name = (match.group(2) or "").split(".")[-1] if match else ""
                    is_be = (
                        cls_name.endswith("BlockEntity")
                        or super_name.endswith("BlockEntity")
                        or super_name == "BlockEntity"
                    )
                    all_violations.extend(
                        check_invalidate_caps_without_revive(rel_file, text, is_be)
                    )
        forbidden_roots[rel_root] = {
            "kind": "SHARED_MAIN_SC",
            "present": present,
            "java_files": file_count,
            "sc_violations": sc_count,
        }

    # Scan node-specific Java sources for forbidden //? markers and node anti-patterns.
    for node_name, rel_root in node_roots:
        root_dir = repo_root / rel_root
        present = root_dir.exists()
        file_count = 0
        sc_count = 0
        if present:
            for dirpath, _, filenames in os.walk(root_dir):
                for fname in sorted(filenames):
                    if not fname.endswith(".java"):
                        continue
                    file_count += 1
                    fpath = Path(dirpath) / fname
                    rel_file = fpath.relative_to(repo_root).as_posix()
                    text = fpath.read_text(encoding="utf-8", errors="replace")
                    sc_hits = check_forbidden_stonecutter_markers(
                        rel_file, text, "VERSION_NODE_SC"
                    )
                    sc_count += len(sc_hits)
                    all_violations.extend(sc_hits)
                    all_violations.extend(check_malformed_uuids(rel_file, text))
                    if node_name == "1.20.1-forge":
                        match = CLASS_DECL_RE.search(text)
                        cls_name = match.group(1) if match else fpath.stem
                        super_name = (match.group(2) or "").split(".")[-1] if match else ""
                        is_be = (
                            cls_name.endswith("BlockEntity")
                            or super_name.endswith("BlockEntity")
                            or super_name == "BlockEntity"
                        )
                        all_violations.extend(
                            check_invalidate_caps_without_revive(rel_file, text, is_be)
                        )
        forbidden_roots[rel_root] = {
            "kind": "VERSION_NODE_SC",
            "present": present,
            "java_files": file_count,
            "sc_violations": sc_count,
        }

    # Scan pure Java core/API roots for forbidden //? markers.
    for _, rel_root in PURE_CORE_ROOTS:
        root_dir = repo_root / rel_root
        present = root_dir.exists()
        file_count = 0
        sc_count = 0
        if present:
            for dirpath, _, filenames in os.walk(root_dir):
                for fname in sorted(filenames):
                    if not fname.endswith(".java"):
                        continue
                    file_count += 1
                    fpath = Path(dirpath) / fname
                    rel_file = fpath.relative_to(repo_root).as_posix()
                    text = fpath.read_text(encoding="utf-8", errors="replace")
                    sc_hits = check_forbidden_stonecutter_markers(
                        rel_file, text, "PURE_CORE_SC"
                    )
                    sc_count += len(sc_hits)
                    all_violations.extend(sc_hits)
        forbidden_roots[rel_root] = {
            "kind": "PURE_CORE_SC",
            "present": present,
            "java_files": file_count,
            "sc_violations": sc_count,
        }

    # Closure metrics
    files_with_markers = sum(1 for c in file_contexts if c.blocks)
    two_sided_blocks = sum(1 for b in all_blocks if b.shape == "two-sided")
    one_sided_blocks = sum(1 for b in all_blocks if b.shape == "one-sided")
    empty_both_blocks = sum(1 for b in all_blocks if b.shape == "empty-both")
    nested_blocks = sum(1 for c in file_contexts for b in c.blocks if b.nested)

    # Per-source-root layer breakdown
    layer_files_with_markers: dict[str, int] = {label: 0 for label, _ in SOURCE_ROOT_LAYERS}
    for c in file_contexts:
        if c.blocks:
            lbl = source_root_label(c.rel_path)
            if lbl in layer_files_with_markers:
                layer_files_with_markers[lbl] += 1

    layer_dispositions: dict[str, dict[str, int]] = {
        label: {d: 0 for d in DISPOSITIONS} for label, _ in SOURCE_ROOT_LAYERS
    }
    for b in all_blocks:
        lbl = source_root_label(b.file)
        if lbl in layer_dispositions:
            layer_dispositions[lbl][b.disposition] += 1

    layers_report: dict[str, dict[str, Any]] = {}
    for label, rel_root in SOURCE_ROOT_LAYERS:
        by_d = layer_dispositions[label]
        total_b = sum(by_d.values())
        floor_b = by_d["FLOOR_KEEP"]
        layers_report[label] = {
            "path": rel_root,
            "present": layer_present[label],
            "java_files": layer_java_counts[label],
            "files_with_markers": layer_files_with_markers[label],
            "total_blocks": total_b,
            "actionable_backlog": total_b - floor_b,
            "floor_keep": floor_b,
            "by_disposition": by_d,
        }

    # 2D Matrix
    matrix: dict[str, dict[str, int]] = {
        o: {d: 0 for d in DISPOSITIONS} for o in ORIGINS
    }
    for b in all_blocks:
        matrix[b.origin][b.disposition] += 1

    actionable_total = sum(
        matrix[o][d] for o in ORIGINS for d in DISPOSITIONS if d != "FLOOR_KEEP"
    )
    floor_total = sum(matrix[o]["FLOOR_KEEP"] for o in ORIGINS)

    # Wave breakdown
    wave_files: dict[str, Counter[str]] = {w: Counter() for w in WAVES}
    wave_blocks: dict[str, list[ClassifiedBlock]] = {w: [] for w in WAVES}
    wave_dispositions: dict[str, dict[str, int]] = {
        w: {d: 0 for d in DISPOSITIONS} for w in WAVES
    }
    for b in all_blocks:
        wave_files[b.wave][b.file] += 1
        wave_blocks[b.wave].append(b)
        wave_dispositions[b.wave][b.disposition] += 1

    # Wave 1a BlockEntity superclass distribution & node subclass check
    ctx_by_file = {c.rel_path: c for c in file_contexts}
    wave1a_be_superclasses: Counter[str] = Counter()
    wave1a_non_be_callers: list[str] = []
    wave1a_be_classes: set[str] = set()
    for fname in sorted(wave_files["Wave 1a"]):
        ctx = ctx_by_file[fname]
        if ctx.is_block_entity:
            wave1a_be_classes.add(ctx.class_name)
            wave1a_be_superclasses[ctx.superclass or "<none>"] += 1
        else:
            wave1a_non_be_callers.append(fname)

    node_check = scan_node_subclasses(repo_root, wave1a_be_classes)

    return {
        "meta": {
            "scan_roots": list(SCAN_ROOTS),
            "optional_scan_roots": sorted(OPTIONAL_SCAN_ROOTS),
            "shared_main_roots": [r for _, r in SHARED_MAIN_ROOTS],
            "vcs_active_node": "1.20.1-forge",
            "nodes": [n for n, _ in node_roots],
            "node_roots": [r for _, r in node_roots],
            "pure_core_roots": [r for _, r in PURE_CORE_ROOTS],
        },
        "closure": {
            "total_java_files": len(java_files),
            "files_with_markers": files_with_markers,
            "total_blocks": len(all_blocks),
            "two_sided_blocks": two_sided_blocks,
            "one_sided_blocks": one_sided_blocks,
            "empty_both_blocks": empty_both_blocks,
            "nested_blocks": nested_blocks,
            "symmetric_brace_split_blocks": symmetric_brace_split_total,
            "unclosed_stack": unclosed_stack_total,
            "stray_markers": stray_marker_total,
        },
        "layers": layers_report,
        "forbidden_roots": forbidden_roots,
        "matrix": {
            "cells": matrix,
            "actionable_backlog": actionable_total,
            "floor_keep": floor_total,
            "grand_total": len(all_blocks),
        },
        "waves": {
            w: {
                "files": len(wave_files[w]),
                "blocks": len(wave_blocks[w]),
                "by_disposition": wave_dispositions[w],
                "file_counts": dict(sorted(wave_files[w].items())),
            }
            for w in WAVES
        },
        "wave_1a_block_entity_hierarchy": {
            "block_entity_file_count": len(wave1a_be_classes),
            "non_be_caller_count": len(wave1a_non_be_callers),
            "non_be_callers": wave1a_non_be_callers,
            "superclass_distribution": dict(wave1a_be_superclasses.most_common()),
            "node_subclass_check": node_check,
        },
        "violations": {
            "total": len(all_violations),
            "by_kind": dict(Counter(v["kind"] for v in all_violations)),
            "items": all_violations,
        },
        "blocks": [
            {
                "file": b.file,
                "layer": source_root_label(b.file),
                "line": b.line,
                "end_line": b.end_line,
                "cond": b.cond,
                "shape": b.shape,
                "origin": b.origin,
                "disposition": b.disposition,
                "wave": b.wave,
                "reason": b.reason,
                "violations": b.violations,
            }
            for b in all_blocks
        ],
    }


def print_summary(report: dict[str, Any]) -> None:
    cl = report["closure"]
    print("=== Closure Check ===")
    print(f"Java files scanned : {cl['total_java_files']}")
    print(f"Files with //?     : {cl['files_with_markers']}")
    print(f"Total //? blocks   : {cl['total_blocks']}")
    print(f"  Two-sided        : {cl['two_sided_blocks']}")
    print(f"  One-sided        : {cl['one_sided_blocks']}")
    print(f"  Empty-both       : {cl['empty_both_blocks']}")
    print(f"Nested blocks      : {cl['nested_blocks']}")
    print(f"Symmetric brace    : {cl['symmetric_brace_split_blocks']} (info)")
    print(f"Unclosed stack     : {cl['unclosed_stack']}")
    print(f"Stray markers      : {cl['stray_markers']}")
    print()

    print("=== Source Root Breakdown ===")
    l_header = (
        f"{'Layer':<24}{'Files':>7}{'w/ //?':>8}{'Blocks':>8}"
        f"{'Actionable':>12}{'Floor':>8}  {'Status'}"
    )
    print(l_header)
    print("-" * len(l_header))
    layers = report["layers"]
    for label, _ in SOURCE_ROOT_LAYERS:
        info = layers[label]
        status = "present" if info["present"] else "absent"
        print(
            f"{label:<24}{info['java_files']:>7}{info['files_with_markers']:>8}"
            f"{info['total_blocks']:>8}{info['actionable_backlog']:>12}"
            f"{info['floor_keep']:>8}  {status}"
        )
    print("-" * len(l_header))
    print(
        f"{'TOTAL':<24}{cl['total_java_files']:>7}{cl['files_with_markers']:>8}"
        f"{cl['total_blocks']:>8}{report['matrix']['actionable_backlog']:>12}"
        f"{report['matrix']['floor_keep']:>8}"
    )
    print("Forbidden //? Roots (must stay 0):")
    for rel_root, info in report["forbidden_roots"].items():
        status_note = "" if info["present"] else ", absent"
        print(
            f"  {rel_root:<48} ({info['java_files']} files, "
            f"{info['sc_violations']} {info['kind']}{status_note})"
        )
    print()

    print("=== 2D Matrix (Origin x Disposition) ===")
    header = (
        f"{'Origin':<14}"
        + "".join(f"{d:>12}" for d in DISPOSITIONS)
        + f"{'Total':>10}{'Actionable':>12}"
    )
    print(header)
    print("-" * len(header))
    cells = report["matrix"]["cells"]
    for o in ORIGINS:
        row_total = sum(cells[o].values())
        row_actionable = row_total - cells[o]["FLOOR_KEEP"]
        print(
            f"{o:<14}"
            + "".join(f"{cells[o][d]:>12}" for d in DISPOSITIONS)
            + f"{row_total:>10}{row_actionable:>12}"
        )
    print("-" * len(header))
    col_totals = {d: sum(cells[o][d] for o in ORIGINS) for d in DISPOSITIONS}
    print(
        f"{'TOTAL':<14}"
        + "".join(f"{col_totals[d]:>12}" for d in DISPOSITIONS)
        + f"{report['matrix']['grand_total']:>10}"
        + f"{report['matrix']['actionable_backlog']:>12}"
    )
    print()

    print("=== Wave Summary ===")
    w_header = (
        f"{'Wave':<12}{'Files':>7}"
        + "".join(f"{d:>12}" for d in DISPOSITIONS)
        + f"{'Total':>9}"
    )
    print(w_header)
    print("-" * len(w_header))
    for w in WAVES:
        info = report["waves"][w]
        by_d = info["by_disposition"]
        print(
            f"{w:<12}{info['files']:>7}"
            + "".join(f"{by_d[d]:>12}" for d in DISPOSITIONS)
            + f"{info['blocks']:>9}"
        )
    print("-" * len(w_header))
    print(
        f"{'Actionable':<12}{'-':>7}"
        + "".join(
            f"{(col_totals[d] if d != 'FLOOR_KEEP' else 0):>12}"
            for d in DISPOSITIONS
        )
        + f"{report['matrix']['actionable_backlog']:>9}"
    )
    print(
        f"{'Floor':<12}{'-':>7}"
        + "".join(
            f"{(col_totals[d] if d == 'FLOOR_KEEP' else 0):>12}"
            for d in DISPOSITIONS
        )
        + f"{report['matrix']['floor_keep']:>9}"
    )
    print(
        f"{'Total':<12}{'-':>7}"
        + "".join(f"{col_totals[d]:>12}" for d in DISPOSITIONS)
        + f"{report['matrix']['grand_total']:>9}"
    )
    print()


def print_violations(report: dict[str, Any]) -> None:
    viol = report["violations"]
    print(f"=== Hard Violations (total={viol['total']}) ===")
    for kind, count in sorted(viol["by_kind"].items()):
        print(f"  {kind}: {count}")
    for item in viol["items"]:
        loc = f"{item['file']}:{item['line']}" if item["line"] else item["file"]
        print(f"  [{item['kind']}] {loc}  {item['detail']}")


def print_wave(report: dict[str, Any], wave: str) -> None:
    info = report["waves"][wave]
    print(f"=== {wave} (files={info['files']}, blocks={info['blocks']}) ===")
    for fname, count in sorted(
        info["file_counts"].items(), key=lambda kv: (-kv[1], kv[0])
    ):
        print(f"  {count:>4}  {fname}")

    if wave == "Wave 1a":
        hier = report["wave_1a_block_entity_hierarchy"]
        by_d = info["by_disposition"]
        print()
        print("--- Wave 1a BlockEntity Superclass Distribution ---")
        print(
            f"  Disposition breakdown: BASE_CLASS={by_d['BASE_CLASS']}, "
            f"FACADE(non-BE callers)={by_d['FACADE']}, "
            f"FOLLOW_BODY={by_d['FOLLOW_BODY']}"
        )
        print(f"  BlockEntity classes : {hier['block_entity_file_count']}")
        print(f"  Non-BE Block callers: {hier['non_be_caller_count']}")
        for sc, cnt in hier["superclass_distribution"].items():
            print(f"    extends {sc:<32} {cnt}")
        nchk = hier["node_subclass_check"]
        print(
            f"  Node subclasses extending Wave 1a BEs: {nchk['wave1a_node_subclass_count']}"
        )


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Two-dimensional attribution audit for Stonecutter //? blocks."
    )
    parser.add_argument(
        "repo_root",
        nargs="?",
        default=".",
        help="Repository root directory (default: current directory)",
    )
    parser.add_argument(
        "--wave",
        choices=WAVES,
        help="Export file list and block count for the specified wave.",
    )
    parser.add_argument(
        "--violations",
        action="store_true",
        help="List hard violations (shared platform refs, empty blocks, identical/split branches).",
    )
    parser.add_argument(
        "--json",
        metavar="PATH",
        help="Write full structured JSON audit report to PATH.",
    )
    parser.add_argument(
        "--check-hard-violations",
        action="store_true",
        help="Exit non-zero if any hard violations or unclosed markers exist.",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    repo_root = Path(args.repo_root).resolve()
    report = run_audit(repo_root)

    if args.json:
        out_path = Path(args.json)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(
            json.dumps(report, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )

    if args.wave:
        print_wave(report, args.wave)
    elif args.violations:
        print_violations(report)
    else:
        print_summary(report)
        print_violations(report)

    if args.check_hard_violations:
        has_violations = (
            report["violations"]["total"] > 0
            or report["closure"]["unclosed_stack"] > 0
            or report["closure"]["stray_markers"] > 0
        )
        return 1 if has_violations else 0
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
