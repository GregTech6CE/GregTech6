package gregtech.content.data;

import gregtech.content.material.Materials;
import gregtech.content.recipe.CraftingRecipeCompat;
import gregtech.content.recipe.CreosoteAxleRecipe;
import gregtech.content.recipe.GeneratedCraftingSink;
import gregtech.content.recipe.HandMaterialCraftingRecipes;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.ServerRecipeBook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import gregtech.GregTechConfig;
import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Live-registry GameTests for machine ingredients (#488) and hand crafting (#489, #549). */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineAndHandRecipeCleanupTests {
    private static final String BATCH = "recipe_cleanup";

    private MachineAndHandRecipeCleanupTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void machineRecipeIngredientsFailFastWithoutSilentFallbacks(GameTestHelper helper) {
        var steel = Materials.Steel;

        // Exact resolutions and intentional vanilla ore-dict aliases stay intact.
        helper.assertTrue(
                Map.of("item", "minecraft:glass_pane")
                        .equals(MachineRecipeIngredients.resolve("mat:plate@Glass", steel, 1)),
                "Glass plate resolves to minecraft:glass_pane");
        helper.assertTrue(
                Map.of("item", "minecraft:brick")
                        .equals(MachineRecipeIngredients.resolve("mat:ingot@Brick", steel, 1)),
                "Brick ingot resolves to minecraft:brick");
        helper.assertTrue(
                Map.of("tag", "gt6ce:crafting_inputs/plates/steel")
                        .equals(MachineRecipeIngredients.resolve("mat:plate@Steel", steel, 1)),
                "Steel plate resolves to gt6ce:crafting_inputs/plates/steel tag");
        helper.assertTrue(
                Map.of("item", "gt6ce:casing_machine_steel")
                        .equals(MachineRecipeIngredients.resolve("block:casingMachine@Steel", steel, 1)),
                "Steel machine casing resolves directly");
        helper.assertTrue(
                Map.of("item", "gt6ce:pipe_small_copper")
                        .equals(MachineRecipeIngredients.resolve("pipe:any_small@Copper", steel, 1)),
                "any_small@Copper unwraps single registered pipe choice");
        helper.assertTrue(
                Map.of("item", "gt6ce:compact_sensor_lv")
                        .equals(MachineRecipeIngredients.resolve("il:SENSORS", steel, 1)),
                "il:SENSORS tier 1 resolves to compact_sensor_lv");
        helper.assertTrue(
                Map.of("item", "gt6ce:wire_01_copper")
                        .equals(MachineRecipeIngredients.resolve("wire:1@Copper", steel, 1)),
                "wire:1@Copper resolves directly");

        // Missing items, forms, blocks, pipes, wires, and unknown materials fail fast (no iron_block/casing fallback).
        assertThrows(
                helper,
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("item:gt6ce:nonexistent_cleanup_probe", steel, 1),
                "missing item");
        assertThrows(
                helper,
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("mat:plateDense@Clay", steel, 1),
                "missing dense plate form (no FALLBACKS downgrade)");
        assertThrows(
                helper,
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("mat:rotor@Clay", steel, 1),
                "missing rotor form (no FALLBACKS downgrade)");
        assertThrows(
                helper,
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("mat:wireFine@Clay", steel, 1),
                "missing fine wire form (no FALLBACKS downgrade)");
        assertThrows(
                helper,
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("mat:plateGem@Steel", steel, 1),
                "missing gem plate form (no FALLBACKS downgrade)");
        assertThrows(
                helper,
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("block:casingMachine@Glass", steel, 1),
                "missing casing block (no iron_block fallback)");
        assertThrows(
                helper,
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("pipe:small@Glass", steel, 1),
                "missing pipe (no casing fallback)");
        assertThrows(
                helper,
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("wire:1@Glass", steel, 1),
                "missing wire (no wiresOfSize/casing fallback)");
        assertThrows(
                helper,
                IllegalStateException.class,
                () -> MachineRecipeIngredients.resolve("mat:plate@NoSuchMaterial999", steel, 1),
                "unknown fixed material");
        assertThrows(
                helper,
                IllegalArgumentException.class,
                () -> MachineRecipeIngredients.resolve("part:18002", steel, 1),
                "removed part: spec");
        assertThrows(
                helper,
                IllegalArgumentException.class,
                () -> MachineRecipeIngredients.resolve("oredict:gt:re-battery1", steel, 1),
                "removed oredict: spec");
        assertThrows(
                helper,
                IllegalArgumentException.class,
                () -> MachineRecipeIngredients.resolve("wiretier:2", steel, 1),
                "removed wiretier: spec");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void machineRecipePacksContributeCleanlyWithOptionalStoneSkip(GameTestHelper helper) {
        Map<ResourceLocation, byte[]> generated = new LinkedHashMap<>();
        BasicMachineRecipePack.contribute(generated);
        int afterBasic = generated.size();
        MultiblockRecipePack.contribute(generated);
        int afterMultiblock = generated.size();
        SensorRecipePack.contribute(generated);

        helper.assertTrue(afterBasic > 0, "BasicMachineRecipePack emitted recipes");
        helper.assertTrue(afterMultiblock > afterBasic, "MultiblockRecipePack emitted recipes");
        helper.assertTrue(generated.size() > afterMultiblock, "SensorRecipePack emitted recipes");

        // Optional Livingrock stone rows are skipped cleanly; valid stone/brick rows are emitted.
        for (String skipped : List.of(
                "crucible_faucet_livingrock",
                "mold_livingrock",
                "mold_basin_livingrock",
                "crucible_crossing_livingrock")) {
            helper.assertFalse(
                    MultiblockRecipePack.emittedBlockIds().contains(skipped),
                    "optional external-mod stone row skipped: " + skipped);
        }
        helper.assertTrue(
                MultiblockRecipePack.emittedBlockIds().contains("crucible_faucet_basalt"),
                "basalt crucible faucet emitted");
        helper.assertTrue(
                MultiblockRecipePack.emittedBlockIds().contains("fire_bricks"), "fire_bricks emitted");

        for (var entry : generated.entrySet()) {
            String json = new String(entry.getValue(), StandardCharsets.UTF_8);
            helper.assertFalse(
                    json.contains("minecraft:iron_block"),
                    "no recipe fell back to minecraft:iron_block: " + entry.getKey());
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void handCraftingRowsUseSingleMaterialTagsWithoutDuplicates(GameTestHelper helper) {
        ItemStack plasticRing = GTItems.getStack(MaterialPrefix.ring, Materials.Plastic, 1);
        Ingredient ringIngredient = OriginalHandCraftingRows.materialTagIngredient(MaterialPrefix.ring, Materials.Plastic);
        helper.assertFalse(ringIngredient.isEmpty(), "plastic ring tag ingredient is non-empty");
        helper.assertTrue(ringIngredient.test(plasticRing), "plastic ring tag accepts gt6ce:ring_plastic");
        assertNoDuplicateItems(helper, ringIngredient, "materialTagIngredient(ring, Plastic)");

        Ingredient missingForm =
                OriginalHandCraftingRows.materialTagIngredient(MaterialPrefix.plateDense, GTMaterialRegistry.get("Clay"));
        helper.assertTrue(missingForm.isEmpty(), "missing material form returns Ingredient.EMPTY");

        // Battery cells expose #gt6ce:crafting_inputs/rings/plastic without duplicate items.
        for (String id : List.of("hand/cell/alkaline", "hand/cell/nickel_cadmium")) {
            Recipe<?> recipe = requireRecipe(helper, id);
            boolean matchedPlasticRing = false;
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.test(plasticRing)) {
                    matchedPlasticRing = true;
                    assertNoDuplicateItems(helper, ingredient, id + " plastic ring slot");
                }
            }
            helper.assertTrue(matchedPlasticRing, id + " accepts gt6ce:ring_plastic");
        }

        // Metal storage recipes use single consumer tags without duplicate items, and charging tables use cable_04_gold.
        ItemStack steelPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Steel, 1);
        ItemStack steelRing = GTItems.getStack(MaterialPrefix.ring, Materials.Steel, 1);
        ItemStack steelStick = GTItems.getStack(MaterialPrefix.stick, Materials.Steel, 1);
        ItemStack steelScrew = GTItems.getStack(MaterialPrefix.screw, Materials.Steel, 1);
        ItemStack goldCable = new ItemStack(BuiltInRegistries.ITEM.get(id("cable_04_gold")));
        helper.assertFalse(goldCable.isEmpty(), "gt6ce:cable_04_gold is registered");

        for (String id : List.of(
                "hand/storage/chest_steel",
                "hand/storage/advanced_crafting_table_steel",
                "hand/storage/charging_crafting_table_steel",
                "hand/storage/mass_storage_steel",
                "hand/storage/bottle_crate_steel")) {
            Recipe<?> recipe = requireRecipe(helper, id);
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.test(steelPlate)
                        || ingredient.test(steelRing)
                        || ingredient.test(steelStick)
                        || ingredient.test(steelScrew)) {
                    assertNoDuplicateItems(helper, ingredient, id + " steel material slot");
                }
            }
        }
        Recipe<?> chargingTable = requireRecipe(helper, "hand/storage/charging_crafting_table_steel");
        helper.assertTrue(
                chargingTable.getIngredients().stream().anyMatch(ing -> ing.test(goldCable)),
                "charging_crafting_table_steel uses gt6ce:cable_04_gold");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void handCraftingRowsOmitDuplicateLockerAndRespectCoatedFlag(GameTestHelper helper) {
        // Broken duplicate hand/storage/locker is removed; canonical survival_repairs/locker (StainlessSteel) remains.
        helper.assertTrue(
                byKey(helper, id("hand/storage/locker")).isEmpty(),
                "stale duplicate hand/storage/locker must not be registered");
        Recipe<?> canonicalLocker = requireRecipe(helper, "survival_repairs/locker");
        ItemStack stainlessChest = new ItemStack(BuiltInRegistries.ITEM.get(id("chest_stainless_steel")));
        ItemStack bismuthChest = new ItemStack(BuiltInRegistries.ITEM.get(id("chest_bismuth")));
        helper.assertTrue(
                canonicalLocker.getIngredients().stream().anyMatch(ing -> ing.test(stainlessChest)),
                "survival_repairs/locker uses chest_stainless_steel");
        helper.assertFalse(
                canonicalLocker.getIngredients().stream().anyMatch(ing -> ing.test(bismuthChest)),
                "survival_repairs/locker does not accept chest_bismuth");

        // Coated materials use MaterialProcessingFlag.COATED instead of hardcoded name sets.
        for (String coated : List.of("WoodTreated", "WoodPolished", "SteelGalvanized", "NetherizedDiamond")) {
            var material = GTMaterialRegistry.get(coated);
            helper.assertTrue(OriginalHandCraftingRows.isCoated(material), coated + " is flagged COATED");
        }
        for (String uncoated : List.of("Steel", "Iron", "Bronze")) {
            var material = GTMaterialRegistry.get(uncoated);
            helper.assertFalse(OriginalHandCraftingRows.isCoated(material), uncoated + " is not flagged COATED");
        }
        helper.assertTrue(byKey(helper, id("hand/rod/ingot/steel")).isPresent(), "steel rod hand recipe exists");
        helper.assertTrue(
                byKey(helper, id("hand/rod/ingot/steel_galvanized")).isEmpty(),
                "coated SteelGalvanized excluded from ingot rod recipes");
        helper.assertTrue(
                byKey(helper, id("hand/rod/billet/steel_galvanized")).isEmpty(),
                "coated SteelGalvanized excluded from billet rod recipes");
        helper.assertTrue(
                byKey(helper, id("hand/buzzsaw/plate/steel_galvanized")).isEmpty(),
                "coated SteelGalvanized excluded from buzzsaw hand recipes");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void rodsAndMachineCasingsHaveOneToolRecipe(GameTestHelper helper) {
        // Check the pack before publication as well, so a deduplication pass cannot hide a second source.
        var duplicate = HandMaterialCraftingRecipes.recipes().keySet().stream()
                .map(ResourceLocation::getPath)
                .filter(path -> path.startsWith("hand_material/craft/stick_ingot/")
                        || path.startsWith("hand_material/craft/stick_billet/")
                        || path.startsWith("hand_material/craft/casing_machine/"))
                .findFirst();
        helper.assertTrue(duplicate.isEmpty(), "duplicate built-in hand recipe " + duplicate);

        var rod = GTItems.getStack(MaterialPrefix.stick, Materials.Iron);
        var file = GTToolHelper.displayTool(GTToolType.FILE);
        assertSingleToolCraft(helper, "hand/rod/ingot/iron", rod, 2, 3,
                new ItemStack(Items.IRON_INGOT), ItemStack.EMPTY, ItemStack.EMPTY, file);
        assertSingleToolCraft(helper, "hand/rod/billet/iron", rod, 2, 3,
                GTItems.getStack(MaterialPrefix.billet, Materials.Iron), ItemStack.EMPTY, ItemStack.EMPTY, file);

        // Coated materials keep all four casing grades even though filing them into rods is disabled.
        var material = Materials.SteelGalvanized;
        var longRod = GTItems.getStack(MaterialPrefix.stickLong, material);
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        var grades = Map.of(
                MaterialPrefix.plate, BlockMaterialPrefix.casingMachine,
                MaterialPrefix.plateDouble, BlockMaterialPrefix.casingMachineDouble,
                MaterialPrefix.plateQuadruple, BlockMaterialPrefix.casingMachineQuadruple,
                MaterialPrefix.plateDense, BlockMaterialPrefix.casingMachineDense);
        grades.forEach((form, casing) -> {
            var plate = GTItems.getStack(form, material);
            String path = "hand/machine_casing/" + casing.getRegistryName() + "/steel_galvanized";
            assertSingleToolCraft(helper, path, GTBlocks.getStack(casing, material), 3, 4,
                    longRod, plate, plate, plate, wrench, plate, plate, plate, longRod);
        });
        helper.succeed();
    }

    private static void assertSingleToolCraft(
            GameTestHelper helper, String path, ItemStack output, int side, int toolSlot, ItemStack... slots) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
//? if >=1.21.1 {
        /*var grid = CraftingInput.ofPositioned(side, side, List.of(slots)).input();
        var matches = manager.getRecipesFor(RecipeType.CRAFTING, grid, level).stream()
                .map(RecipeHolder::id).toList();
*///?} else {
        var grid = new TransientCraftingContainer(
                helper.makeMockPlayer().inventoryMenu, side, side, NonNullList.of(ItemStack.EMPTY, slots));
        var matches = manager.getRecipesFor(RecipeType.CRAFTING, grid, level).stream()
                .map(Recipe::getId).toList();
//?}
        helper.assertTrue(matches.equals(List.of(id(path))), path + " expected as the only match, got " + matches);
        var recipe = (ToolShapedRecipe) requireRecipe(helper, path);
        helper.assertTrue(recipe.getGroup().isEmpty(), path + " keeps its own recipe-book button");
        helper.assertFalse(recipe.allowMirror(), path + " must not be mirrored");
        helper.assertFalse(recipe.requiresEmptyFluidContainers(), path + " must not require empty containers");
        helper.assertTrue(ItemStack.matches(output, recipe.assemble(grid, level.registryAccess())), path + " output");
        var worn = slots[toolSlot].copy();
        worn.setDamageValue(worn.getDamageValue() + GTToolHelper.craftDamage(worn));
        var remaining = recipe.getRemainingItems(grid);
        for (int i = 0; i < slots.length; i++) {
            helper.assertTrue(
                    ItemStack.matches(i == toolSlot ? worn : ItemStack.EMPTY, remaining.get(i)),
                    path + " incorrect remainder in slot " + i);
        }
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void legacyHandUnlocksSurviveRecipeBookLoad(GameTestHelper helper) {
        var replacements = Map.of(
                "craft/stick_ingot/iron", "hand/rod/ingot/iron",
                "craft/stick_billet/iron", "hand/rod/billet/iron",
                "craft/casing_machine/plate/steelgalvanized", "hand/machine_casing/casing_machine/steel_galvanized",
                "rocks/graniteblack", "stone/stone_granite_black/rocks_to_cobble");
        replacements.forEach((legacy, current) -> {
            var oldId = StringTag.valueOf(id("hand_material/" + legacy).toString());
            var newId = StringTag.valueOf(id(current).toString());
            var expected = new ListTag();
            expected.add(newId);
            for (boolean alreadyKnown : List.of(false, true)) {
                var known = new ListTag();
                known.add(oldId);
                if (alreadyKnown) known.add(newId);
                var saved = new CompoundTag();
                saved.put("recipes", known);
                if (!alreadyKnown) saved.put("toBeDisplayed", known.copy());

                var book = new ServerRecipeBook();
                book.fromNbt(saved, helper.getLevel().getRecipeManager());
                var result = book.toNbt();
                helper.assertTrue(expected.equals(result.get("recipes")),
                        legacy + " must unlock " + current + " exactly once");
                helper.assertTrue((alreadyKnown ? new ListTag() : expected).equals(result.get("toBeDisplayed")),
                        legacy + " must preserve the pending highlight state");
            }
        });
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void woodenBottleCratesRejectLeafAlloyBolts(GameTestHelper helper) {
        var wood = GTItems.getStack(MaterialPrefix.bolt, GTMaterialRegistry.get("Bamboo"));
        var leaf = GTItems.getStack(MaterialPrefix.bolt, Materials.Steeleaf);
        var fire = GTItems.getStack(MaterialPrefix.bolt, Materials.Fireleaf);
        helper.assertTrue(!wood.isEmpty() && !leaf.isEmpty() && !fire.isEmpty(), "all three bolt types must exist");
        var crates = new java.util.ArrayList<String>();
        crates.add("bottle_crate");
        for (var variant : gregtech.content.storage.BottleCrateVariants.WOODS) crates.add(variant.id());
        for (String crate : crates) {
            var ingredients = requireRecipe(helper, "hand/storage/" + crate).getIngredients();
            for (int slot : new int[] {6, 8}) {
                var bolt = ingredients.get(slot);
                helper.assertTrue(bolt.test(wood), crate + " must accept bamboo bolts");
                helper.assertFalse(bolt.test(leaf) || bolt.test(fire), crate + " must reject leaf alloy bolts");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void originalHandCraftingRuntimeSinkSemantics(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        Set<ResourceLocation> sinkIds = new LinkedHashSet<>();
        Map<ResourceLocation, Recipe<?>> sinkById = new LinkedHashMap<>();
//? if >=1.21.1 {
        /*List<RecipeHolder<?>> batch = new ArrayList<>();
        var sink = GeneratedCraftingSink.batch(batch);
        OriginalHandCraftingRows.add(sink, sinkIds::add);
        for (var holder : batch) {
            helper.assertTrue(
                    sinkById.putIfAbsent(holder.id(), holder.value()) == null,
                    "memory sink emitted duplicate recipe holder ID: " + holder.id());
        }
        Map<ResourceLocation, byte[]> datapackRows = new LinkedHashMap<>();
        boolean rejectedDatapack = false;
        try {
            OriginalHandCraftingRows.add(GeneratedCraftingSink.datapack(datapackRows));
        } catch (UnsupportedOperationException expected) {
            rejectedDatapack = true;
        }
        helper.assertTrue(rejectedDatapack, "datapack sink is rejected upfront by OriginalHandCraftingRows");
        helper.assertTrue(datapackRows.isEmpty(), "rejected datapack sink writes zero partial rows");
*///?} else {
        List<Recipe<?>> batch = new ArrayList<>();
        var sink = GeneratedCraftingSink.batch(batch);
        OriginalHandCraftingRows.add(sink, sinkIds::add);
        for (var recipe : batch) {
            helper.assertTrue(
                    sinkById.putIfAbsent(recipe.getId(), recipe) == null,
                    "memory sink emitted duplicate recipe ID: " + recipe.getId());
        }
        var runtimeScratch = CraftingRecipeCompat.newScratchRecipeManager(access);
        var runtimeSink = GeneratedCraftingSink.runtime(runtimeScratch);
        OriginalHandCraftingRows.add(runtimeSink);
        Set<ResourceLocation> expectedRuntimeIds = new LinkedHashSet<>();
        for (ResourceLocation recipeId : sinkById.keySet()) {
            if (GregTechConfig.recipeEnabled(recipeId.toString())) expectedRuntimeIds.add(recipeId);
        }
        Set<ResourceLocation> actualRuntimeIds = new LinkedHashSet<>();
        for (var recipe : runtimeScratch.getRecipes()) actualRuntimeIds.add(recipe.getId());
        helper.assertTrue(
                actualRuntimeIds.equals(expectedRuntimeIds),
                "runtime(manager) sink commits enabled hand crafting IDs automatically inside"
                        + " OriginalHandCraftingRows.add");
//?}

        helper.assertTrue(sink.writtenCount() > 0, "memory sink emitted hand crafting recipes");
        helper.assertTrue(
                sink.writtenCount() == sinkIds.size() && sinkById.keySet().equals(sinkIds),
                "memory sink writtenCount, recipe map keys, and callback IDs match without duplicates");

        List<Recipe<?>> creosoteAxles =
                sinkById.values().stream().filter(CreosoteAxleRecipe.class::isInstance).toList();
        long shapelessCount = sinkById.values().stream().filter(ToolShapelessRecipe.class::isInstance).count();
        long shapedCount = sinkById.values().stream().filter(ToolShapedRecipe.class::isInstance).count();
        helper.assertTrue(creosoteAxles.size() == 1, "memory sink emitted the finite creosote axle recipe");
        helper.assertTrue(
                creosoteAxles.get(0).getIngredients().stream()
                        .anyMatch(ing -> CraftingRecipeCompat.customIngredientOf(ing) == CreosoteAxleRecipe.creosote()),
                "in-memory creosote axle retains the finite 1000 mB creosote container ingredient");
        helper.assertTrue(shapelessCount > 0, "memory sink emitted transport tool_shapeless recipes");
        helper.assertTrue(shapedCount > 0, "memory sink emitted tool_shaped recipes");

        Recipe<?> steelAxle = sinkById.get(id("hand/axle/axle_steel_1"));
        helper.assertTrue(steelAxle instanceof ToolShapedRecipe, "axle_steel_1 built in memory");
        helper.assertTrue(steelAxle.getGroup().equals("gt.hand"), "steel axle keeps the hand recipe group");
        helper.assertFalse(
                ((ToolShapedRecipe) steelAxle).requiresEmptyFluidContainers(),
                "non-pipe hand recipe does not require empty fluid containers");
        ItemStack steelStick = GTItems.getStack(MaterialPrefix.stick, Materials.Steel, 1);
        boolean matchedSteelStick = false;
        for (Ingredient ingredient : steelAxle.getIngredients()) {
            if (ingredient.test(steelStick)) {
                matchedSteelStick = true;
                assertNoDuplicateItems(helper, ingredient, "in-memory axle_steel_1 stick slot");
            }
        }
        helper.assertTrue(matchedSteelStick, "in-memory axle_steel_1 accepts steel stick tag");

        Recipe<?> shapedPipe = sinkById.get(id("hand/pipe/fluid/pipe_quadruple_steel"));
        helper.assertTrue(
                shapedPipe instanceof ToolShapedRecipe shaped && shaped.requiresEmptyFluidContainers(),
                "shaped fluid pipe bundling recipe enforces empty fluid containers");
        Recipe<?> shapelessPipe = sinkById.get(id("hand/pipe/unpack/pipe_quadruple_steel"));
        helper.assertTrue(
                shapelessPipe instanceof ToolShapelessRecipe shapeless && shapeless.requiresEmptyFluidContainers(),
                "shapeless fluid pipe unpack recipe enforces empty fluid containers");

        Recipe<?> oakClub = sinkById.get(id("hand/wood/club/vanilla/oak_log"));
        helper.assertTrue(oakClub instanceof ToolShapedRecipe, "oak wooden club built in memory");
        ItemStack clubOutput = oakClub.getResultItem(access);
        helper.assertTrue(
                GTToolHelper.getHead(clubOutput)
                                == GTMaterialRegistry.get(gregtech.content.plant.WoodSlabCatalog.material("oak"))
                        && GTToolHelper.getHandle(clubOutput) == GTMaterialRegistry.get("Wood"),
                "in-memory wooden club preserves head and handle material data");
        helper.succeed();
    }

    private static void assertNoDuplicateItems(GameTestHelper helper, Ingredient ingredient, String label) {
        var seen = new HashSet<Item>();
        for (ItemStack stack : ingredient.getItems()) {
            helper.assertTrue(
                    seen.add(stack.getItem()),
                    label + " contains duplicate item option: " + BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
        helper.assertFalse(seen.isEmpty(), label + " resolved to at least one item");
    }

    private static void assertThrows(
            GameTestHelper helper, Class<? extends Throwable> expected, Runnable action, String label) {
        try {
            action.run();
        } catch (Throwable thrown) {
            if (expected.isInstance(thrown)) return;
            helper.fail(label + " threw " + thrown.getClass().getSimpleName() + " instead of "
                    + expected.getSimpleName() + ": " + thrown.getMessage());
            return;
        }
        helper.fail(label + " expected " + expected.getSimpleName() + " but returned normally");
    }

    private static Recipe<?> requireRecipe(GameTestHelper helper, String path) {
        return byKey(helper, id(path))
                .orElseThrow(() -> new AssertionError("Missing expected recipe gt6ce:" + path));
    }

    private static Optional<Recipe<?>> byKey(GameTestHelper helper, ResourceLocation id) {
        var manager = helper.getLevel().getRecipeManager();
//? if >=1.21.1 {
        /*return manager.byKey(id).map(holder -> (Recipe<?>) holder.value());
*///?} else {
        return manager.byKey(id).map(recipe -> (Recipe<?>) recipe);
//?}
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("gt6ce", path);
    }
}
