package gregtech.content.recipe;

import gregtech.api.material.*;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.stone.*;
import gregtech.content.data.*;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.*;
import gregtech.engine.recipe.*;
import java.util.*;
import net.minecraft.world.item.*;

/** Survival entries from GT6 BlockStones and Loader_Recipes_Handlers. */
public final class StoneAndToolSurvivalRecipes {
    private static final List<Recipe> ADDED = new ArrayList<>();
    private static final List<Recipe> STONE_EXTRUSIONS = new ArrayList<>();

    public static List<Recipe> recipes() {
        return List.copyOf(ADDED);
    }
    /** The BlockStones rows of {@link #registerStoneExtrusions()}, for reporting and tests. */
    public static List<Recipe> stoneExtrusions() {
        return List.copyOf(STONE_EXTRUSIONS);
    }

    public static int stoneExtrusionCount() {
        return STONE_EXTRUSIONS.size();
    }

    public static int register() {
        // Dense BlockRockOres / BlockCrystalOres are handled by Loader_Recipes_OreProcessing,
        // which applies GT6's doubled ore yield. Keep this class for the stone tool chain;
        // Loader_Recipes_Handlers' sharpening rows belong to SharpeningRecipes, which also applies
        // the pulverized remainder and the quality-scaled duration.
        for (var material : GTMaterialRegistry.sortedMaterials()) {
            if (material.resolve() != material || !material.isValid() || material.has(MaterialProperty.ANTIMATTER))
                continue;
            var rock = GTItems.getStack(MaterialPrefix.rockGt, material);
            // Original Handlers157 / W162: shredding targets pulver material, not input identity.
            var dust = GTItems.getStack(
                    MaterialPrefix.dustSmall, material.getTargetPulverMaterial().resolve(), 9);
            var composition = rock.isEmpty()
                    ? null
                    : ItemMaterialRegistry.base(rock.getItem()).orElse(null);
            if (!rock.isEmpty()
                    && !dust.isEmpty()
                    && ItemMaterialRegistry.recoveryRejection(rock) == ItemMaterialRegistry.RecoveryRejection.ELIGIBLE
                    && composition != null
                    && composition.components().size() == 1
                    && composition.material().resolve() == material.resolve()) {
                var recipe = new Recipe(
                                new ItemStack[] {rock, ItemStack.EMPTY},
                                new ItemStack[] {dust},
                                null,
                                null,
                                null,
                                Math.max(1, 36L * (material.getToolQuality() + 1L)),
                                16,
                                0)
                        .withMaterialRecovery();
                if (RecoveryRecipePublisher.publish(
                                MachineRecipeMaps.Anvil,
                                RecoveryRecipePublisher.explicit(
                                        recipe.withSource("recovery:stone-tool"), "stone-tool"))
                        != null) ADDED.add(recipe);
            }
        }
        registerStoneExtrusions();
        return ADDED.size();
    }

    /**
     * GT6 {@code BlockStones} and {@code BlockStones}: the stone-equal and
     * cobblestone-equal blocks of every rock type extrude into that rock's plates, rods, bolts,
     * (small) gears and *raw tool heads*, 16 EU/t for 32 ticks — with both mold families
     * ({@code IL.Shape_Extruder_*} and {@code IL.Shape_SimpleEx_*}, the port's
     * {@code extruder_shape_*} / {@code low_heat_extruder_shape_*}). These rows are what makes GT6's
     * stone tools reachable: the raw heads they produce are the ones the sharpening chain finishes
     * (the port's stone tool heads come from of the porting notes).
     *
     * <p>GT6 iterates {@code mEqualBlocks[STONE]} and {@code mEqualBlocks[COBBL]}; the port's
     * equivalent sets are the {@code _stone} and {@code _cobble} blocks of each {@link StoneType}.
     * A type's smooth block is the material's {@code blockSolid} stack, so its rows come from the
     * generic prefix matrix like the dust-block input.</p>
     *
     * <p>Two shapes output blocks rather than material forms: the ingot mold yields the rock's brick
     * variant and the block mold its plain stone variant ({@code ST.make(this, 1, BRICK/STONE)}). For the
     * stone group the block mold therefore re-emits its own input, exactly as in GT6.</p>
     */
    private static final String[][] STONE_EXTRUDER_SHAPES = {
        {"plate", "i:plate:%s:9"},
        {"curvedplate", "i:plateCurved:%s:9"},
        {"rod", "i:stick:%s:18"},
        {"longrod", "i:stickLong:%s:9"},
        {"bolt", "i:bolt:%s:64"},
        {"shovelhead", "i:toolHeadRawShovel:%s:9"},
        {"swordblade", "i:toolHeadRawSword:%s:4"},
        {"hoehead", "i:toolHeadRawHoe:%s:4"},
        {"pickaxehead", "i:toolHeadRawPickaxe:%s:3"},
        {"axehead", "i:toolHeadRawAxe:%s:3"},
        {"gear", "i:gearGt:%s:2"},
        {"smallgear", "i:gearGtSmall:%s:9"},
        {"hammerhead", "i:toolHeadHammer:%s:1"},
    };

    /** {@code IL.Shape_Extruder_*} then {@code IL.Shape_SimpleEx_*}, in GT6's own row order. */
    private static final String[] STONE_EXTRUDER_MOLDS = {"extruder_shape_", "low_heat_extruder_shape_"};

    /** The {shape, output spec} pairs of {@link #registerStoneExtrusions()}, for reporting and tests. */
    public static String[][] stoneExtrusionShapes() {
        return STONE_EXTRUDER_SHAPES.clone();
    }

    /** The mould id prefixes of {@link #registerStoneExtrusions()}, for reporting and tests. */
    public static String[] stoneExtrusionMolds() {
        return STONE_EXTRUDER_MOLDS.clone();
    }

    private static Map<GTMaterial, ItemStack> SMOOTH_BLOCKS;

    /** The smooth block of each rock type; it is the stone material's {@code blockSolid} stack. */
    public static synchronized Map<GTMaterial, ItemStack> smoothStoneBlocks() {
        if (SMOOTH_BLOCKS != null) return SMOOTH_BLOCKS;
        var result = new HashMap<GTMaterial, ItemStack>();
        for (var stone : stoneBlocks()) {
            if (stone.variant() != StoneVariant.SMOOTH) continue;
            result.putIfAbsent(stone.stoneMaterial(), new ItemStack(stone));
        }
        result.putIfAbsent(GTMaterialRegistry.get("Granite"), new ItemStack(Items.POLISHED_GRANITE));
        result.putIfAbsent(GTMaterialRegistry.get("Diorite"), new ItemStack(Items.POLISHED_DIORITE));
        result.putIfAbsent(GTMaterialRegistry.get("Andesite"), new ItemStack(Items.POLISHED_ANDESITE));
        result.putIfAbsent(GTMaterialRegistry.get("Basalt"), new ItemStack(Items.SMOOTH_BASALT));
        return SMOOTH_BLOCKS = result;
    }

    private static List<GTStoneBlock> stoneBlocks() {
        var result = new ArrayList<GTStoneBlock>();
        for (var block : Mc.blocks()) if (block instanceof GTStoneBlock stone) result.add(stone);
        return result;
    }

    private static void registerStoneExtrusions() {
        for (var stone : stoneBlocks()) {
            var variant = stone.variant();
            // BlockStones extrudes aStone, aCobble, aSmooth and aDustBlock. The smooth block is
            // the material's blockSolid stack, so its rows come from the generic prefix matrix;
            // only the stone and cobblestone groups are literal here.
            if (variant != StoneVariant.STONE && variant != StoneVariant.COBBLE) continue;
            var material = stone.stoneMaterial();
            var input = new ItemStack(stone);
            var bricks = blockItem(stone.stoneType().registryId() + "_" + StoneVariant.BRICKS.registrySuffix());
            var plain = blockItem(stone.stoneType().registryId() + "_" + StoneVariant.STONE.registrySuffix());
            for (String family : STONE_EXTRUDER_MOLDS) {
                for (String[] shape : STONE_EXTRUDER_SHAPES) {
                    var out = gregtech.content.recipe.generated.GeneratedRecipeResolver.resolveSpec(
                            String.format(shape[1], material.getName()));
                    extrude(input, mold(family + shape[0]), out);
                }
                extrude(input, mold(family + "ingot"), bricks);
                extrude(input, mold(family + "block"), plain);
            }
        }
    }

    /**
     * BlockStones passes all five flags as {@code F, F, F, F, T}: no optimization ({@code aOptimize=F},
     * so the stone group's block-mold row survives as a literal self-loop instead of collapsing) and no
     * collision check ({@code aCheckForCollisions=F}, because the stone and cobblestone groups register
     * the same moulds for two different inputs and GT6 allows that).
     */
    private static void extrude(ItemStack input, ItemStack mold, ItemStack output) {
        if (input.isEmpty() || mold.isEmpty() || output == null || output.isEmpty()) return;
        var recipe = MachineRecipeMaps.Extruder.register(
                RecipeBuilder.of(16, 32).itemInputs(input, mold).itemOutputs(output),
                RecipeMap.Registration.DEFAULT.withCollisionCheck(false));
        if (recipe != null) {
            ADDED.add(recipe);
            STONE_EXTRUSIONS.add(recipe);
        }
    }

    private static ItemStack mold(String id) {
        var item = gregtech.content.registry.GTTechnological.get(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static ItemStack blockItem(String id) {
        var item = Mc.item(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("gt6ce", id));
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }
}
