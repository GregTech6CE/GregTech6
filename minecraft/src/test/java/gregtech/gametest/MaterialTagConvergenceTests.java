package gregtech.gametest;

import com.google.gson.JsonElement;
import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.data.MachineRecipeIngredients;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.RecoveryRecipePublisherTests;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.platform.Mc;
import java.util.HashSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
//? if >=1.21.1 {
/*import com.mojang.serialization.JsonOps;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** End-to-end live-registry GameTests for single-tag consumer convergence and alias isolation. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MaterialTagConvergenceTests {
    private static final String BATCH = "material_tag_convergence";

    private MaterialTagConvergenceTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void formConversionAndHandRecipesEmitSingleTagWithoutDuplicateItems(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        int checked = 0;
        CraftingRecipe copperPlateTiny = null;
        CraftingRecipe smallSteelAxle = null;

        for (var entry : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
//? if >=1.21.1 {
            /*ResourceLocation id = entry.id();
            CraftingRecipe recipe = entry.value();
*///?} else {
            ResourceLocation id = entry.getId();
            CraftingRecipe recipe = entry;
//?}
            if (!"gt6ce".equals(id.getNamespace())) continue;
            String path = id.getPath();
            if (path.equals("hand_material/craft/plate_tiny/copper")) copperPlateTiny = recipe;
            if (path.equals("hand/axle/axle_steel_1")) smallSteelAxle = recipe;
            if (!path.startsWith("form_conversion/")
                    && !path.startsWith("hand_material/")
                    && !path.startsWith("hand/axle/")
                    && !path.startsWith("hand/storage/")
                    && !path.startsWith("hand/cell/")
                    && !path.startsWith("machines/basic/")) {
                continue;
            }
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) continue;
                ItemStack[] candidates = ingredient.getItems();
                helper.assertTrue(candidates.length > 0, "non-empty bound candidates in " + id);
                var seen = new HashSet<Item>();
                for (ItemStack candidate : candidates) {
                    if (candidate.isEmpty()) continue;
                    helper.assertTrue(!candidate.is(Items.BARRIER), "unbound barrier placeholder in " + id);
                    helper.assertTrue(
                            seen.add(candidate.getItem()),
                            "duplicate candidate " + BuiltInRegistries.ITEM.getKey(candidate.getItem()) + " in " + id);
                }
            }
            checked++;
        }
        helper.assertTrue(checked > 50, "checked form_conversion/hand_material/axle recipes (found " + checked + ")");
        helper.assertTrue(copperPlateTiny != null, "found gt6ce:hand_material/craft/plate_tiny/copper");
        helper.assertTrue(smallSteelAxle != null, "found gt6ce:hand/axle/axle_steel_1");

        // Verify representative recipes serialize to the single acyclic consumer tag and match native forms.
        assertRecipeHasSingleTagIngredient(
                helper, copperPlateTiny, "gt6ce:crafting_inputs/plates/copper", stack("plate_copper"));
        assertRecipeHasSingleTagIngredient(
                helper, smallSteelAxle, "gt6ce:crafting_inputs/rods/steel", stack("stick_steel"));

        var copperTag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/copper"));
        var steelTag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/rods/steel"));
        helper.assertTrue(
                stack("plate_copper").is(copperTag), "plate_copper is bound in gt6ce:crafting_inputs/plates/copper");
        helper.assertTrue(
                stack("stick_steel").is(steelTag), "stick_steel is bound in gt6ce:crafting_inputs/rods/steel");

        // Export-only broad groups stay narrow for GT recipes while still exporting to #forge: for external mods.
        helper.assertTrue(
                Map.of("tag", "gt6ce:crafting_inputs/plates/iron")
                        .equals(MachineRecipeIngredients.resolve("mat:plate@Iron", Materials.Iron, 1)),
                "Iron plate machine ingredient resolves to consumer tag");
        helper.assertTrue(
                Map.of("tag", "gt6ce:ore_raw/iron")
                        .equals(MachineRecipeIngredients.resolve("mat:oreRaw@Iron", Materials.Iron, 1)),
                "Iron oreRaw machine ingredient stays on narrow gt6ce:ore_raw/iron tag");
        var gtOreRawIron = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "ore_raw/iron"));
        var forgeRawIron = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "raw_materials/iron"));
        helper.assertTrue(stack("ore_raw_iron").is(gtOreRawIron), "GT ore_raw_iron is in gt6ce:ore_raw/iron");
        helper.assertTrue(stack("ore_raw_iron").is(forgeRawIron), "GT ore_raw_iron exports to forge:raw_materials/iron");
        helper.assertFalse(
                new ItemStack(Items.RAW_IRON).is(gtOreRawIron),
                "vanilla raw_iron must not enter narrow gt6ce:ore_raw/iron");

        var copperSawGrid = grid(
                2, 2, GTToolHelper.displayTool(GTToolType.SAW), ItemStack.EMPTY, ItemStack.EMPTY, stack("plate_copper"));
        ItemStack copperOut = craftViaRecipeManager(helper, copperSawGrid);
        helper.assertTrue(
                copperOut.is(item("plate_tiny_copper")) && copperOut.getCount() == 8,
                "plate_copper + saw crafts 8 tiny copper plates via RecipeManager, got " + copperOut);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void addonMaterialCollidingWithSpellingAliasMatchesBidirectionallyWithoutCrossMatching(
            GameTestHelper helper) {
        var level = helper.getLevel();
        var builtinAluminium = Materials.Aluminium;
        var addonAluminum = GTMaterialRegistry.get(RecoveryRecipePublisherTests.ExistingFormAddon.ALIAS_METAL);

        ItemStack builtinPlate = GTItems.getStack(MaterialPrefix.plate, builtinAluminium, 1);
        ItemStack builtinTiny = GTItems.getStack(MaterialPrefix.plateTiny, builtinAluminium, 1);
        ItemStack addonPlate = GTItems.getStack(MaterialPrefix.plate, addonAluminum, 1);
        ItemStack addonTiny = GTItems.getStack(MaterialPrefix.plateTiny, addonAluminum, 1);
        helper.assertTrue(
                !builtinPlate.isEmpty() && !builtinTiny.isEmpty() && !addonPlate.isEmpty() && !addonTiny.isEmpty(),
                "both built-in Aluminium and addon Aluminum plates/tiny plates exist");

        var builtinConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/aluminium"));
        var addonConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/aluminum"));
        var builtinForge = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "plates/aluminium"));
        var addonForge = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "plates/aluminum"));
        var builtinCommon = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "plates/aluminium"));
        var addonCommon = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "plates/aluminum"));

        helper.assertTrue(builtinPlate.is(builtinConsumer), "built-in plate in built-in consumer tag");
        helper.assertFalse(addonPlate.is(builtinConsumer), "addon plate must not enter built-in consumer tag");
        helper.assertTrue(addonPlate.is(addonConsumer), "addon plate in addon consumer tag");
        helper.assertFalse(builtinPlate.is(addonConsumer), "built-in plate must not enter addon consumer tag");

        helper.assertTrue(builtinPlate.is(builtinForge), "built-in plate in forge:plates/aluminium");
        helper.assertFalse(addonPlate.is(builtinForge), "addon plate must not enter forge:plates/aluminium");
        helper.assertTrue(addonPlate.is(addonForge), "addon plate in forge:plates/aluminum");
        helper.assertFalse(builtinPlate.is(addonForge), "built-in plate must not enter forge:plates/aluminum");
        helper.assertFalse(addonPlate.is(builtinCommon), "addon plate must not enter c:plates/aluminium");
        helper.assertFalse(builtinPlate.is(addonCommon), "built-in plate must not enter c:plates/aluminum");

        // Bidirectional crafting through real RecipeManager.getRecipeFor(): each plate produces its own tiny plate.
        var saw = GTToolHelper.displayTool(GTToolType.SAW);
        ItemStack builtinResult = craftViaRecipeManager(
                helper, grid(2, 2, saw.copy(), ItemStack.EMPTY, ItemStack.EMPTY, builtinPlate.copy()));
        helper.assertTrue(
                builtinResult.is(builtinTiny.getItem()) && builtinResult.getCount() == 8,
                "RecipeManager: built-in Aluminium plate -> 8 built-in tiny plates, got " + builtinResult);

        ItemStack addonResult = craftViaRecipeManager(
                helper, grid(2, 2, saw.copy(), ItemStack.EMPTY, ItemStack.EMPTY, addonPlate.copy()));
        helper.assertTrue(
                addonResult.is(addonTiny.getItem()) && addonResult.getCount() == 8,
                "RecipeManager: addon Aluminum plate -> 8 addon tiny plates, got " + addonResult);

        // Bidirectional crafting through real AdvancedCraftingTableBlockEntity.
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("advanced_crafting_table")).defaultBlockState());
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(table != null, "advanced crafting table placed");

        table.items().setStackInSlot(21, saw.copy());
        table.items().setStackInSlot(25, builtinPlate.copy());
        ItemStack tableBuiltin = table.craftOutput();
        helper.assertTrue(
                tableBuiltin.is(builtinTiny.getItem()) && tableBuiltin.getCount() == 8,
                "AdvancedCraftingTable: built-in Aluminium plate -> 8 built-in tiny plates, got " + tableBuiltin);

        table.items().setStackInSlot(25, addonPlate.copy());
        ItemStack tableAddon = table.craftOutput();
        helper.assertTrue(
                tableAddon.is(addonTiny.getItem()) && tableAddon.getCount() == 8,
                "AdvancedCraftingTable: addon Aluminum plate -> 8 addon tiny plates, got " + tableAddon);

        // Non-colliding spelling aliases (tungsten_steel -> tungstensteel) remain intact.
        var tungstenSteelPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Tungstensteel, 1);
        helper.assertTrue(!tungstenSteelPlate.isEmpty(), "Tungstensteel plate exists");
        var tungstenSteelConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/tungsten_steel"));
        var tungstensteelForge = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "plates/tungstensteel"));
        var tungstensteelCommon = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "plates/tungstensteel"));
        helper.assertTrue(tungstenSteelPlate.is(tungstenSteelConsumer), "tungsten_steel plate in consumer tag");
        helper.assertTrue(tungstenSteelPlate.is(tungstensteelForge), "tungsten_steel exports to forge:plates/tungstensteel");
        helper.assertTrue(tungstenSteelPlate.is(tungstensteelCommon), "tungsten_steel exports to c:plates/tungstensteel");

        helper.succeed();
    }

    private static ItemStack craftViaRecipeManager(GameTestHelper helper, CraftingContainer craftGrid) {
        var level = helper.getLevel();
//? if >=1.21.1 {
        /*var input = craftGrid.asCraftInput();
        var match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        helper.assertTrue(match.isPresent(), "RecipeManager matched crafting grid");
        return match.get().value().assemble(input, level.registryAccess());
*///?} else {
        var match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, craftGrid, level);
        helper.assertTrue(match.isPresent(), "RecipeManager matched crafting grid");
        return match.get().assemble(craftGrid, level.registryAccess());
//?}
    }

    private static void assertRecipeHasSingleTagIngredient(
            GameTestHelper helper, CraftingRecipe recipe, String expectedTag, ItemStack expectedMember) {
        boolean matchedTag = false;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty() || !ingredient.test(expectedMember)) continue;
            JsonElement json = serializeIngredient(ingredient);
            if (json.isJsonObject()
                    && json.getAsJsonObject().has("tag")
                    && expectedTag.equals(json.getAsJsonObject().get("tag").getAsString())) {
                matchedTag = true;
                break;
            }
        }
        helper.assertTrue(
                matchedTag, "expected single-tag ingredient #" + expectedTag + " matching " + expectedMember);
    }

    private static JsonElement serializeIngredient(Ingredient ingredient) {
//? if >=1.21.1 {
        /*return Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient).getOrThrow();
*///?} else {
        return ingredient.toJson();
//?}
    }

    private static CraftingContainer grid(int width, int height, ItemStack... items) {
        var menu = new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        var container = new TransientCraftingContainer(menu, width, height);
        for (int i = 0; i < items.length && i < width * height; i++) {
            container.setItem(i, items[i]);
        }
        return container;
    }

    private static Item item(String path) {
        return Mc.item(Mc.gregtechId(path));
    }

    private static ItemStack stack(String path) {
        return new ItemStack(item(path));
    }
}
