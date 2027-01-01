package gregtech.content.recipe;

import gregtech.api.material.GTValues;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Modern vanilla stone items retain their own rock material in GT6 machine processing. */
public final class VanillaStoneMachineRecipes {
    private static int added;

    private VanillaStoneMachineRecipes() {}

    public static int register() {
        added = 0;
        meltStone();
        // Preserve the original forms, including the mixed input of a sea lantern.
        recycle(Items.PRISMARINE, 1, new ItemStack(Items.PRISMARINE_SHARD, 4));
        recycle(Items.PRISMARINE_WALL, 1, new ItemStack(Items.PRISMARINE_SHARD, 4));
        recycle(Items.PRISMARINE_SLAB, 1, new ItemStack(Items.PRISMARINE_SHARD, 2));
        recycle(Items.PRISMARINE_STAIRS, 1, new ItemStack(Items.PRISMARINE_SHARD, 3));
        recycle(Items.PRISMARINE_BRICKS, 1, new ItemStack(Items.PRISMARINE_SHARD, 9));
        recycle(Items.PRISMARINE_BRICK_SLAB, 2, new ItemStack(Items.PRISMARINE_SHARD, 9));
        recycle(Items.PRISMARINE_BRICK_STAIRS, 4, new ItemStack(Items.PRISMARINE_SHARD, 27));
        recycle(Items.DARK_PRISMARINE, 1, new ItemStack(Items.PRISMARINE_SHARD, 8));
        recycle(Items.DARK_PRISMARINE_SLAB, 1, new ItemStack(Items.PRISMARINE_SHARD, 4));
        recycle(Items.DARK_PRISMARINE_STAIRS, 1, new ItemStack(Items.PRISMARINE_SHARD, 6));
        recycle(
                Items.SEA_LANTERN,
                1,
                new ItemStack(Items.PRISMARINE_SHARD, 4),
                new ItemStack(Items.PRISMARINE_CRYSTALS, 5));
        for (String[] row : new String[][] {
            {"granite", "Granite", ""},
            {"diorite", "Diorite", ""},
            {"andesite", "Andesite", ""},
            {"basalt", "Basalt", ""},
            {"deepslate", "Deepslate", "minecraft:cobbled_deepslate"},
            {"tuff", "Tuff", ""}
        }) {
            rock(row[0], row[1], row[2]);
            if (row[0].equals("granite") || row[0].equals("diorite") || row[0].equals("andesite"))
                rock("polished_" + row[0], row[1], row[2]);
            if (row[0].equals("basalt")) {
                rock("polished_basalt", row[1], row[2]);
                rock("smooth_basalt", row[1], row[2]);
            }
            if (!row[0].equals("deepslate") && !row[0].equals("tuff")) {
                var material = GTMaterialRegistry.get(row[1]);
                if (material.isValid()) {
                    var dustBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(
                            "gt6ce", BlockMaterialPrefix.blockDust.getBlockId(material)));
                    if (dustBlock != Blocks.AIR
                            && MachineRecipeMaps.addSmelting(new ItemStack(dustBlock), vanilla(row[0]))) added++;
                }
            }
        }
        return added;
    }

    private static void recycle(Item item, int count, ItemStack... outputs) {
        add(
                MachineRecipeMaps.Shredder,
                new Recipe(new ItemStack[] {new ItemStack(item, count)}, outputs, null, null, null, 32L * count, 16, 0)
                        .withMaterialRecovery());
    }

    private static void meltStone() {
        for (String path : new String[] {
            "stone",
            "smooth_stone",
            "stone_slab",
            "smooth_stone_slab",
            "stone_stairs",
            "stone_button",
            "stone_pressure_plate",
            "cobblestone",
            "cobblestone_slab",
            "cobblestone_stairs",
            "cobblestone_wall",
            "mossy_cobblestone",
            "mossy_cobblestone_slab",
            "mossy_cobblestone_stairs",
            "mossy_cobblestone_wall",
            "stone_bricks",
            "stone_brick_slab",
            "stone_brick_stairs",
            "stone_brick_wall",
            "mossy_stone_bricks",
            "mossy_stone_brick_slab",
            "mossy_stone_brick_stairs",
            "mossy_stone_brick_wall",
            "cracked_stone_bricks",
            "chiseled_stone_bricks"
        }) {
            var input = vanilla(path);
            if (input.isEmpty()) continue;
            var data = ItemMaterialRegistry.base(input.getItem()).orElse(null);
            if (data == null
                    || data.components().size() != 1
                    || !data.material().getName().equals("Stone")) continue;
            var stone = GTMaterialRegistry.get("Stone");
            var result = gregtech.engine.recipe.SourceRecyclingMath.singleLiquid(
                    data.amount(),
                    GTValues.U,
                    GTValues.U,
                    144,
                    stone.getDensity(),
                    stone.getMeltingPoint(),
                    stone.getMeltingPoint(),
                    293);
            if (result.millibuckets() <= 0) continue;
            var output = GTFluids.amount("GenMolten_Stone", result.millibuckets());
            if (output == null || output.isEmpty()) continue;
            add(
                    MachineRecipeMaps.Smelter,
                    new Recipe(
                            new ItemStack[] {input},
                            new ItemStack[0],
                            null,
                            null,
                            new FluidAmount[] {output},
                            result.ticks(),
                            16,
                            0));
        }
    }

    private static void rock(String path, String materialName, String cobble) {
        ItemStack input = vanilla(path);
        var material = GTMaterialRegistry.get(materialName);
        if (input.isEmpty() || !material.isValid()) return;
        add(MachineRecipeMaps.Lathe, one(input, GTItems.getStack(MaterialPrefix.stickLong, material, 9), 16));
        var dustBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", BlockMaterialPrefix.blockDust.getBlockId(material)));
        ItemStack dust =
                dustBlock == Blocks.AIR ? GTItems.getStack(MaterialPrefix.dust, material, 9) : new ItemStack(dustBlock);
        add(MachineRecipeMaps.Shredder, one(input, dust, 32));
        if (!cobble.isEmpty()) add(MachineRecipeMaps.Crusher, one(input, item(cobble), 32));
        else {
            ItemStack rocks = GTItems.getStack(MaterialPrefix.rockGt, material, 4);
            if (!rocks.isEmpty()) add(MachineRecipeMaps.Crusher, one(input, rocks, 32));
        }
        for (String moldFamily : new String[] {"extruder_shape_", "low_heat_extruder_shape_"}) {
            for (String[] shape : new String[][] {
                {"plate", "plate", "9"},
                {"curvedplate", "plateCurved", "9"},
                {"rod", "stick", "18"},
                {"longrod", "stickLong", "9"},
                {"bolt", "bolt", "64"},
                {"shovelhead", "toolHeadRawShovel", "9"},
                {"swordblade", "toolHeadRawSword", "4"},
                {"hoehead", "toolHeadRawHoe", "4"},
                {"pickaxehead", "toolHeadRawPickaxe", "3"},
                {"axehead", "toolHeadRawAxe", "3"},
                {"gear", "gearGt", "2"},
                {"smallgear", "gearGtSmall", "9"},
                {"hammerhead", "toolHeadHammer", "1"}
            }) {
                var prefix = gregtech.engine.prefix.PrefixRegistry.byName(shape[1]);
                if (prefix != null)
                    extrude(
                            input,
                            moldFamily + shape[0],
                            GTItems.getStack(prefix, material, Integer.parseInt(shape[2])));
            }
            String base = path.startsWith("polished_")
                    ? path.substring(9)
                    : path.startsWith("smooth_") ? path.substring(7) : path;
            extrude(input, moldFamily + "block", vanilla(base));
            String brick = switch (base) {
                case "basalt" -> "minecraft:polished_basalt";
                case "deepslate" -> "minecraft:deepslate_bricks";
                case "tuff" -> "minecraft:tuff_bricks";
                default -> "";
            };
            if (!brick.isEmpty()) extrude(input, moldFamily + "ingot", item(brick));
        }
    }

    private static void extrude(ItemStack input, String mold, ItemStack output) {
        var shape = GTTechnological.get(mold);
        if (shape == null || output.isEmpty()) return;
        add(
                MachineRecipeMaps.Extruder,
                new Recipe(
                                new ItemStack[] {input.copy(), new ItemStack(shape)},
                                new ItemStack[] {output},
                                null,
                                null,
                                null,
                                32,
                                16,
                                0)
                        .withCatalystInputs(1));
    }

    private static Recipe one(ItemStack input, ItemStack output, long ticks) {
        return new Recipe(new ItemStack[] {input.copy()}, new ItemStack[] {output}, null, null, null, ticks, 16, 0);
    }

    private static void add(RecipeMap map, Recipe recipe) {
        for (var input : recipe.itemInputs) if (input.isEmpty()) return;
        for (var output : recipe.itemOutputs) if (output.isEmpty()) return;
        Recipe accepted = map == MachineRecipeMaps.Smelter || map == MachineRecipeMaps.Shredder
                ? RecoveryRecipePublisher.publish(
                        map,
                        RecoveryRecipePublisher.explicit(recipe.withSource("recovery:vanilla-stone"), "vanilla-stone"))
                : map.addRecipe(recipe, RecipeMap.Registration.DEFAULT.withLogErrors(false));
        if (accepted != null) added++;
    }

    private static ItemStack vanilla(String path) {
        return item("minecraft:" + path);
    }

    private static ItemStack item(String path) {
        var id = path.contains(":") ? path : "gt6ce:" + path;
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }
}
