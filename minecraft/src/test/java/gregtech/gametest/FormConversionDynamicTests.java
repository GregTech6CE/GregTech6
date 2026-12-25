package gregtech.gametest;

import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.FormConversionCraftingRecipe;
import gregtech.content.recipe.FormConversionRules;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.recipe.ShapelessRecipeTooltipIndex;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.bridge.platform.Mc;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** End-to-end GameTests for dynamic crafting-grid material form conversions. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FormConversionDynamicTests {
    private static final String BATCH = "form_conversion_dynamic";

    private FormConversionDynamicTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void dynamicFormConversionReplacesStaticRows(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        FormConversionCraftingRecipe dynamic = null;
        int staticFormConversions = 0;
        int redundantAxial = 0;

        for (var entry : RecipeLookupCompat.entries(manager)) {
            if (!(entry.recipe() instanceof CraftingRecipe recipe)) continue;
            ResourceLocation id = entry.id();
            if ("gt6ce".equals(id.getNamespace())) {
                if (id.getPath().startsWith("form_conversion/")) staticFormConversions++;
                if (id.getPath().startsWith("axial/block_plate_") || id.getPath().startsWith("axial/unpack_")) {
                    redundantAxial++;
                }
                if (FormConversionRules.RECIPE_ID.equals(id) && recipe instanceof FormConversionCraftingRecipe found) {
                    dynamic = found;
                }
            }
        }

        helper.assertTrue(
                staticFormConversions == 0,
                "no static gt6ce:form_conversion/* recipes remain (found " + staticFormConversions + ")");
        helper.assertTrue(
                redundantAxial == 0,
                "no redundant axial plate pack/unpack recipes remain (found " + redundantAxial + ")");
        helper.assertTrue(dynamic != null && dynamic.isSpecial(), "dynamic gt6ce:form_conversion recipe is loaded");

        // Multi-variant 1ToY selects output by leading empty slots modulo variants.
        var ironDust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 1);
        var ironDustTiny = GTItems.getStack(MaterialPrefix.dustTiny, Materials.Iron, 1);
        var ironDustSmall = GTItems.getStack(MaterialPrefix.dustSmall, Materials.Iron, 1);
        assertCraft(helper, gridAt(3, 3, 0, ironDust), ironDustTiny.getItem(), 9);
        assertCraft(helper, gridAt(3, 3, 1, ironDust), ironDustSmall.getItem(), 4);
        assertCraft(helper, gridAt(3, 3, 4, ironDust), ironDustTiny.getItem(), 9);
        assertCraft(helper, gridAt(3, 3, 5, ironDust), ironDustSmall.getItem(), 4);

        // Bone meal keeps white_dye at slot 2+ while dust conversions keep slots 0 and 1.
        var boneMeal = new ItemStack(Items.BONE_MEAL);
        var boneTiny = GTItems.getStack(MaterialPrefix.dustTiny, GTMaterialRegistry.get("Bone"), 1);
        var boneSmall = GTItems.getStack(MaterialPrefix.dustSmall, GTMaterialRegistry.get("Bone"), 1);
        assertCraft(helper, gridAt(3, 3, 0, boneMeal), boneTiny.getItem(), 9);
        assertCraft(helper, gridAt(3, 3, 1, boneMeal), boneSmall.getItem(), 4);
        assertCraft(helper, gridAt(3, 3, 2, boneMeal), Items.WHITE_DYE, 1);

        // XToY requires same material/prefix across all occupied slots and canonicalizes outputs.
        var ironNugget = new ItemStack(Items.IRON_NUGGET);
        assertCraft(
                helper,
                grid(
                        3,
                        3,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget),
                Items.IRON_INGOT,
                1);
        assertNoCraft(
                helper,
                grid(
                        3,
                        3,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        ironNugget,
                        new ItemStack(Items.GOLD_NUGGET)),
                "mixed iron and gold nuggets must not convert");

        // Plate tiny -> itemCasing (source alias casingSmall) works for 5 -> 1 and 9 -> 2.
        var ironPlateTiny = GTItems.getStack(MaterialPrefix.plateTiny, Materials.Iron, 1);
        var ironCasing = GTItems.getStack(MaterialPrefix.itemCasing, Materials.Iron, 1);
        assertCraft(
                helper,
                grid(3, 3, ironPlateTiny, ironPlateTiny, ironPlateTiny, ironPlateTiny, ironPlateTiny),
                ironCasing.getItem(),
                1);
        assertCraft(
                helper,
                grid(
                        3,
                        3,
                        ironPlateTiny,
                        ironPlateTiny,
                        ironPlateTiny,
                        ironPlateTiny,
                        ironPlateTiny,
                        ironPlateTiny,
                        ironPlateTiny,
                        ironPlateTiny,
                        ironPlateTiny),
                ironCasing.getItem(),
                2);

        // Secondary vanilla form (glass_pane -> plate/Glass) packs to blockPlate Glass.
        var glassBlockPlate = GTBlocks.getStack(BlockMaterialPrefix.blockPlate, Materials.Glass);
        if (!glassBlockPlate.isEmpty()) {
            var pane = new ItemStack(Items.GLASS_PANE);
            assertCraft(
                    helper,
                    grid(3, 3, pane, pane, pane, pane, pane, pane, pane, pane, pane),
                    glassBlockPlate.getItem(),
                    1);
        }

        // ShapelessRecipeTooltipIndex still records dynamic single-input conversion amounts.
        helper.assertTrue(
                ShapelessRecipeTooltipIndex.inputAmounts(MaterialPrefix.gemFlawed, Materials.Diamond).contains(1),
                "tooltip index retains dynamic crushed -> gemFlawed entry");
        helper.assertTrue(
                ShapelessRecipeTooltipIndex.inputAmounts(MaterialPrefix.oreRaw, Materials.Iron).contains(1),
                "tooltip index retains dynamic ore -> oreRaw entry");

        // Replaced redundant axial plate pack/unpack rows are served dynamically for Graphene.
        var graphene = GTMaterialRegistry.get("Graphene");
        var graphenePlate = GTItems.getStack(MaterialPrefix.plate, graphene, 1);
        var grapheneBlockPlate = GTBlocks.getStack(BlockMaterialPrefix.blockPlate, graphene);
        helper.assertTrue(!graphenePlate.isEmpty() && !grapheneBlockPlate.isEmpty(), "graphene plate forms exist");
        assertCraft(
                helper,
                grid(
                        3,
                        3,
                        graphenePlate,
                        graphenePlate,
                        graphenePlate,
                        graphenePlate,
                        graphenePlate,
                        graphenePlate,
                        graphenePlate,
                        graphenePlate,
                        graphenePlate),
                grapheneBlockPlate.getItem(),
                1);
        assertCraft(helper, gridAt(3, 3, 2, grapheneBlockPlate), graphenePlate.getItem(), 9);

        // Missing single-input output still reserves its modulo offset (iron oreRaw has no gem at offset 0).
        var ironOreRaw = GTItems.getStack(MaterialPrefix.oreRaw, Materials.Iron, 1);
        assertNoCraft(helper, gridAt(3, 3, 0, ironOreRaw), "iron oreRaw has no gem conversion at slot 0");

        // All cached entries have unique deterministic IDs and reuse the same snapshot while state is unchanged.
        var entriesA = FormConversionRules.allEntries();
        var entriesB = FormConversionRules.allEntries();
        helper.assertTrue(entriesA == entriesB && !entriesA.isEmpty(), "allEntries reuses cached snapshot");
        var uniqueIds = new HashSet<ResourceLocation>(entriesA.size());
        for (var entry : entriesA) {
            helper.assertTrue(uniqueIds.add(entry.id()), "duplicate FormConversionRules entry id " + entry.id());
        }

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void ruleFilterSynchronizesBackendAndCatalog(GameTestHelper helper) {
        var ironDust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 1);
        var ironDustTiny = GTItems.getStack(MaterialPrefix.dustTiny, Materials.Iron, 1);
        var ironDustSmall = GTItems.getStack(MaterialPrefix.dustSmall, Materials.Iron, 1);

        assertCraft(helper, gridAt(3, 3, 1, ironDust), ironDustSmall.getItem(), 4);
        helper.assertTrue(
                FormConversionRules.entriesForInput(ironDust).stream()
                        .anyMatch(e -> e.conversion().output().equals("dustSmall")),
                "Iron dust -> dustSmall present before filter");

        try (var ignored = FormConversionRules.addFilter(
                (in, out, mat, count) -> !(in.equals("dust") && out.equals("dustSmall") && mat.equals("Iron")))) {
            assertNoCraft(helper, gridAt(3, 3, 1, ironDust), "filtered Iron dust -> dustSmall rejected on backend");
            assertCraft(helper, gridAt(3, 3, 0, ironDust), ironDustTiny.getItem(), 9);
            helper.assertTrue(
                    FormConversionRules.entriesForInput(ironDust).stream()
                            .noneMatch(e -> e.conversion().output().equals("dustSmall")),
                    "filtered Iron dust -> dustSmall hidden from viewer entries");
            helper.assertTrue(
                    FormConversionRules.allEntries().stream()
                            .noneMatch(e -> e.conversion().input().equals("dust")
                                    && e.conversion().output().equals("dustSmall")
                                    && e.material().getName().equals("Iron")),
                    "filtered entry omitted from cached allEntries");
        } catch (Exception failure) {
            throw new AssertionError("filter close failed", failure);
        }

        assertCraft(helper, gridAt(3, 3, 1, ironDust), ironDustSmall.getItem(), 4);
        helper.assertTrue(
                FormConversionRules.entriesForInput(ironDust).stream()
                        .anyMatch(e -> e.conversion().output().equals("dustSmall")),
                "Iron dust -> dustSmall restored after filter removal");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void advancedCraftingTableUpdatesOutputWhenMovingFormSlot(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("advanced_crafting_table")).defaultBlockState());
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(table != null, "advanced crafting table placed");

        var ironDust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 1);
        var ironTiny = GTItems.getStack(MaterialPrefix.dustTiny, Materials.Iron, 1);
        var ironSmall = GTItems.getStack(MaterialPrefix.dustSmall, Materials.Iron, 1);

        // Slot 21 is grid slot 0 (even -> 9x dustTiny); slot 22 is grid slot 1 (odd -> 4x dustSmall).
        table.items().setStackInSlot(21, ironDust.copy());
        var evenOut = table.craftOutput();
        helper.assertTrue(
                evenOut.is(ironTiny.getItem()) && evenOut.getCount() == 9,
                "advanced crafting table slot 0 crafts 9x dustTiny, got " + evenOut);

        table.items().setStackInSlot(21, ItemStack.EMPTY);
        table.items().setStackInSlot(22, ironDust.copy());
        var oddOut = table.craftOutput();
        helper.assertTrue(
                oddOut.is(ironSmall.getItem()) && oddOut.getCount() == 4,
                "advanced crafting table slot 1 crafts 4x dustSmall after move, got " + oddOut);

        // Backing display recipe for XToY (e.g. 4x dustSmall/Redstone -> redstone) fits 3x3 for AE2 crafting encoding.
        var redstoneSmall = GTItems.getStack(MaterialPrefix.dustSmall, Materials.Redstone, 1);
        var redstoneEntries = FormConversionRules.entriesForInput(redstoneSmall);
        var redstonePack = redstoneEntries.stream()
                .filter(e -> e.conversion().inputCount() == 4 && e.output().is(Items.REDSTONE))
                .findFirst()
                .orElseThrow();
        var backing = FormConversionRules.displayRecipe(
                redstonePack, FormConversionRules.inputIngredient(redstonePack));
        helper.assertTrue(
                backing != null
                        && backing.canCraftInDimensions(3, 3)
                        && backing.getIngredients().size() == 4
                        && backing.getIngredients().stream().noneMatch(i -> i.isEmpty()),
                "4x dustSmall/Redstone display recipe exposes 4 non-empty ingredients fitting 3x3");
        assertCraft(helper, grid(3, 3, redstoneSmall, redstoneSmall, redstoneSmall, redstoneSmall), Items.REDSTONE, 1);
        assertCraft(helper, grid(2, 2, redstoneSmall, redstoneSmall, redstoneSmall, redstoneSmall), Items.REDSTONE, 1);
        var ironRaw = GTItems.getStack(MaterialPrefix.oreRaw, Materials.Iron, 1);
        assertCraft(helper, gridAt(3, 3, 0, new ItemStack(Items.IRON_ORE)), ironRaw.getItem(), 1);

        helper.succeed();
    }

    private static void assertCraft(
            GameTestHelper helper, TransientCraftingContainer grid, net.minecraft.world.item.Item expected, int count) {
        var out = craft(helper, grid);
        helper.assertTrue(
                out.is(expected) && out.getCount() == count,
                "expected " + count + "x " + expected + ", got " + out);
    }

    private static void assertNoCraft(GameTestHelper helper, TransientCraftingContainer grid, String message) {
        var out = craft(helper, grid);
        helper.assertTrue(out.isEmpty(), message + ", got " + out);
    }

    private static ItemStack craft(GameTestHelper helper, TransientCraftingContainer grid) {
        var level = helper.getLevel();
        var query = RecipeLookupCompat.craftingQuery(grid);
        var match = query.find(level.getRecipeManager(), level);
        return match == null ? ItemStack.EMPTY : query.assemble(match, level.registryAccess());
    }

    private static TransientCraftingContainer grid(int width, int height, ItemStack... items) {
        var container = new TransientCraftingContainer(
                new AbstractContainerMenu(null, -1) {
                    @Override
                    public ItemStack quickMoveStack(Player player, int index) {
                        return ItemStack.EMPTY;
                    }

                    @Override
                    public boolean stillValid(Player player) {
                        return true;
                    }
                },
                width,
                height);
        for (int i = 0; i < items.length && i < width * height; i++) {
            container.setItem(i, items[i].copy());
        }
        return container;
    }

    private static TransientCraftingContainer gridAt(int width, int height, int slot, ItemStack stack) {
        var container = grid(width, height);
        container.setItem(slot, stack.copy());
        return container;
    }
}
