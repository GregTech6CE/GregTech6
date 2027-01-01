package gregtech.gametest;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonFluids;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.api.material.GTValues;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.fluid.FluidAmount;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.MaterialUnitRecipe;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.recipe.RecipeMap;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.testcompat.TestGameCompat;
import gregtech.bridge.stack.StackData;
import gregtech.bridge.platform.Mc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Registration contracts of {@link RecipeMap}: the single deletion entry, added-row capture and
 * the collision candidates. Temporary rows live on scratch maps, never on built-in maps.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class RecipeMapRegistrationTests {
    private static final String BATCH = "recipe_map_registration";
    private static final ItemStack[] NO_ITEMS = new ItemStack[0];
    private static final FluidAmount[] NO_FLUIDS = new FluidAmount[0];
    private static final AddonFluidStack[] NO_ADDON_FLUIDS = new AddonFluidStack[0];

    private RecipeMapRegistrationTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void addonFluidLookupsUseThePlatformBinding(GameTestHelper helper) {
        var water = AddonFluids.still("Water", 250);
        var flowing = AddonFluids.fluid("Water", AddonFluids.Kind.FLOWING, 125);
        helper.assertTrue(water.fluid() == Fluids.WATER && water.amount() == 250, "still water");
        helper.assertTrue(flowing.fluid() == Fluids.FLOWING_WATER && flowing.amount() == 125, "flowing water");
        helper.assertTrue(AddonFluids.still("Water", 0).isEmpty()
                && AddonFluids.fluid("Water", null, 1).isEmpty()
                && AddonFluids.still("NoSuchAddonFluid", 1).isEmpty(), "invalid requests return an empty stack");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void addonRecipeSnapshotsStayDetached(GameTestHelper helper) {
        String name = "gt.test.recipe.addon.snapshots";
        var host = map(helper, name);
        try {
            var api = AddonRecipes.map(name);
            var input = stack(Items.IRON_INGOT, 2);
            var water = fluid(Fluids.WATER, 100);
            var builder = AddonRecipes.Line.builder().itemInputs(input).fluidInputs(water)
                    .itemOutputs(stack(Items.GOLD_INGOT, 1)).presenceFluidInputs(0);
            input.setCount(4);
            var largerWater = water.withAmount(200);
            var presence = builder.build();
            var consumed = builder.presenceFluidInputs().build();
            presence.itemInputs()[0].setCount(7);
            consumed.fluidInputs()[0] = fluid(Fluids.LAVA, 3);
            helper.assertTrue(presence.itemInputs()[0].getCount() == 2 && presence.fluidInputs()[0].amount() == 1
                    && consumed.fluidInputs()[0].amount() == 100, "builder reuse and getters preserve snapshots");
            var added = api.add(consumed);
            helper.assertTrue(added != null, "addon row registered");
            added.itemOutputs()[0].setCount(9);
            var found = api.find(List.of(input), List.of(largerWater), false, 9, 9);
            helper.assertTrue(found != null && found.itemOutputs()[0].getCount() == 1, "stored outputs are isolated");

            var stored = AddonRecipes.Line.read(new ItemStack[] {ItemStack.EMPTY}, consumed.itemOutputs(),
                    NO_ADDON_FLUIDS, NO_ADDON_FLUIDS, 1, 0, 0, null, null);
            try {
                api.add(stored);
                helper.fail("empty slots can be read but cannot be resubmitted");
            } catch (IllegalArgumentException expected) {
                helper.assertTrue(stored.itemInputs()[0].isEmpty(), "reading preserves an empty slot");
            }

            var emptyFluid = AddonRecipes.Line.read(consumed.itemInputs(), consumed.itemOutputs(),
                    new AddonFluidStack[] {AddonFluidStack.EMPTY}, NO_ADDON_FLUIDS, 1, 0, 0, null, null);
            helper.assertTrue(emptyFluid.fluidInputs()[0].isEmpty(), "reading preserves an empty fluid slot");
            try {
                api.add(emptyFluid);
                helper.fail("an empty fluid slot cannot be resubmitted");
            } catch (IllegalArgumentException expected) {
                helper.assertTrue(expected.getMessage().contains("Fluid input 0"), "rejected the empty fluid input");
            }

            api.addDynamic((items, fluids) -> {
                items.get(0).setCount(5);
                return null;
            });
            api.addDynamic((items, fluids) -> AddonRecipes.Line.builder().itemInputs(items.get(0))
                    .fluidInputs(fluids.get(0)).itemOutputs(stack(Items.GOLD_INGOT, 1)).build());
            var offered = stack(Items.DIAMOND, 1);
            var dynamic = host.findRecipe(List.of(offered), List.of(fluidAmount(Fluids.WATER, 200)), false, 9, 9);
            helper.assertTrue(dynamic != null && dynamic.itemInputs[0].getCount() == 1 && offered.getCount() == 1
                    && dynamic.fluidInputs[0].amount() == 200 && largerWater.amount() == 200,
                    "dynamic providers receive independent machine inputs");
        } finally {
            RecipeMap.unregister(name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void addonChoicesRejectEmptyIdentitiesAndMissingTagIds(GameTestHelper helper) {
        for (var values : List.of(Set.of(Items.AIR), Set.of(Items.AIR, Items.FEATHER),
                Set.of(Fluids.EMPTY), Set.of(Fluids.EMPTY, Fluids.WATER))) {
            try {
                new AddonRecipes.InputChoices<>(values, Set.of());
            } catch (IllegalArgumentException expected) {
                continue;
            }
            helper.fail("accepted an empty identity in " + values);
        }
        var line = AddonRecipes.Line.builder().itemInputs(stack(Items.FEATHER, 1))
                .fluidInputs(fluid(Fluids.WATER, 100)).build();
        var missing = Collections.<Integer, ResourceLocation>singletonMap(0, null);
        for (boolean item : new boolean[] {true, false}) {
            try {
                line.withInputTags(item ? missing : Map.of(), item ? Map.of() : missing);
            } catch (NullPointerException expected) {
                continue;
            }
            helper.fail("accepted a null " + (item ? "item" : "fluid") + " tag id");
        }
        var pending = Map.of(0, ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "pending"));
        var tagged = line.withInputTags(pending, pending);
        helper.assertTrue(tagged.itemTags().equals(pending) && tagged.fluidTags().equals(pending),
                "valid tag ids survive before binding");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void addonDisplayAndMaterialRowsKeepTheirOutputs(GameTestHelper helper) {
        String name = "gt.test.recipe.addon.material";
        var host = map(helper, name);
        try {
            var api = AddonRecipes.map(name);
            var input = stack(Items.IRON_INGOT, 1);
            var output = stack(Items.GOLD_INGOT, 1);
            var line = new AddonRecipes.Line(new ItemStack[] {input}, new ItemStack[] {output},
                    NO_ADDON_FLUIDS, NO_ADDON_FLUIDS, 20, 16, 0);
            output.setCount(2);
            var display = api.addDisplay(line);
            helper.assertTrue(display != null && display.itemOutputs()[0].getCount() == 1
                    && api.find(List.of(input), List.of(), false, 9, 9) == null, "display rows cannot run");

            var iron = new MaterialUnitIngredient("Iron", GTValues.U, List.of("ingot"),
                    MaterialUnitIngredient.Rounding.EXACT_RATIO);
            var rule = api.addMaterial(line, 0, iron);
            helper.assertTrue(rule != null && iron.equals(rule.materialInputs().get(0))
                    && line.materialInputs().isEmpty(), "material registration preserves the original line");
            var batch = api.find(List.of(input), List.of(), false, 9, 9);
            helper.assertTrue(batch != null && batch.itemOutputs()[0].getCount() == 1, "material batch keeps the output");
            assertMaterialSource(helper, host, input, Items.GOLD_INGOT, true);
        } finally {
            RecipeMap.unregister(host);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void materialUnitsAcceptGlassPaneAliasWithoutDiscardingData(GameTestHelper helper) {
        var host = map(helper, "gt.test.recipe.addon.glass_alias");
        try {
            var api = AddonRecipes.map(host.internalName);
            var pane = stack(Items.GLASS_PANE, 1);
            var line = AddonRecipes.Line.builder().itemInputs(pane)
                    .itemOutputs(stack(Items.FEATHER, 1)).duration(20).energyPerTick(16).build();
            var glass = new MaterialUnitIngredient("Glass", GTValues.U, List.of("plateGem"),
                    MaterialUnitIngredient.Rounding.EXACT_RATIO);
            helper.assertTrue(api.addMaterial(line, 0, glass) != null && api.hasItemInput(pane)
                            && api.find(List.of(pane), List.of(), false, 9, 9) != null,
                    "a plateGem input explicitly accepts the vanilla glass pane");
            assertMaterialSource(helper, host, pane, Items.FEATHER, true);
        } finally {
            RecipeMap.unregister(host);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void boxinatorPacksGlassPanesWithoutMakingThemSubstitutes(GameTestHelper helper) {
        var map = MachineRecipeMaps.Boxinator;
        var pane = stack(Items.GLASS_PANE, 9);
        var plate = GTItems.getStack(MaterialPrefix.plateGem, Materials.Glass, 9);
        var block = GTBlocks.getStack(BlockMaterialPrefix.blockPlateGem, Materials.Glass);
        var selector = stack(GTTechnological.selectorTag(9), 1);
        var form = ItemMaterialForms.formOf(pane);
        helper.assertTrue(form != null && form.prefix() == MaterialPrefix.plate && form.material() == Materials.Glass
                        && !MaterialEquivalence.canSubstitute(pane, plate) && !MaterialEquivalence.canSubstitute(plate, pane),
                "the pane remains plate/Glass even when used as a gem plate");
        var templates = map.recipeRows.stream().filter(row -> row.materialInputDisplay(0) != null
                && ItemStack.matches(row.getOutput(0), block)).toList();
        helper.assertTrue(templates.size() == 1, "both inputs must share one displayed gem plate conversion");
        var template = templates.get(0);
        var sources = map.viewerMaterialInputs(template, template.materialInputDisplay(0));
        for (var input : List.of(pane, plate, renamed(helper, pane))) {
            var row = map.findRecipe(List.of(input, selector), List.of(), false, 2, 1);
            helper.assertTrue(map.containsInput(input) && sources.stream().anyMatch(s -> s.is(input.getItem()))
                            && row != null && ItemStack.matches(row.getOutput(0), block)
                            && ItemStack.matches(row.itemInputs[0], input),
                    "the built-in boxinator must accept and display " + input);
        }
        var marked = pane.copy();
        StackData.putBoolean(marked, "marked", true);
        helper.assertTrue(!map.containsInput(marked)
                        && map.findRecipe(List.of(marked, selector), List.of(), false, 2, 1) == null
                        && map.findRecipe(List.of(pane.copyWithCount(8), selector), List.of(), false, 2, 1) == null,
                "the alias cannot discard business data or pack fewer than nine panes");
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var machineBlock = BuiltInRegistries.BLOCK.get(Mc.gregtechId("boxinator_galvanized_steel"));
        // Keep the north-facing machine's right-hand outlet from ejecting into air.
        level.setBlockAndUpdate(pos.west(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, machineBlock.defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var port = BlockCapabilities.itemHandler(machine, Direction.UP);
        var items = machine.autoIOInventory().items();
        for (var order : List.of(List.of(pane, selector), List.of(selector, pane))) {
            for (int slot = 0; slot < order.size(); slot++)
                helper.assertTrue(port != null && port.insertItem(slot, order.get(slot).copy(), false).isEmpty(),
                        "the machine must accept panes and circuit 9 in either order: " + order);
            for (int tick = 0; tick < 16 && items.getStackInSlot(machine.inputSlots()).isEmpty(); tick++) {
                machine.doInject(machine.spec().energyTag(), Direction.DOWN, machine.spec().energyInMax(), 1, true);
                BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
            }
            helper.assertTrue(items.getStackInSlot(order.indexOf(pane)).isEmpty()
                            && ItemStack.matches(items.getStackInSlot(order.indexOf(selector)), selector)
                            && ItemStack.matches(items.getStackInSlot(machine.inputSlots()), block),
                    "nine panes make one gem plate block without consuming the selector");
            items.setStackInSlot(machine.inputSlots(), ItemStack.EMPTY);
            items.setStackInSlot(order.indexOf(selector), ItemStack.EMPTY);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void unboxinatorReturnsCompositeCarriers(GameTestHelper helper) {
        for (var prefix : List.of(MaterialPrefix.arrowGtWood, MaterialPrefix.bulletGtSmall)) {
            var input = GTItems.getStack(prefix, Materials.Iron);
            var carrier = GTItems.getStack(prefix, Materials.Empty);
            var part = prefix == MaterialPrefix.arrowGtWood ? MaterialPrefix.toolHeadArrow : MaterialPrefix.dustTiny;
            var row = MachineRecipeMaps.Unboxinator.findRecipe(List.of(input), List.of(), false, 1, 2);
            helper.assertTrue(!carrier.isEmpty() && row != null && row.itemOutputs.length == 2
                            && ItemStack.matches(row.getOutput(0), GTItems.getStack(part, Materials.Iron))
                            && ItemStack.matches(row.getOutput(1), carrier),
                    "composite unboxing returns the payload and carrier for " + input);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void materialUnitBlockAliasesMatchViewerAndBatch(GameTestHelper helper) {
        var iron = GTMaterialRegistry.get("Iron");
        var vanilla = stack(Items.IRON_BLOCK, 1);
        var legacy = GTBlocks.getStack(BlockMaterialPrefix.blockIngot, iron);
        var ingredient = new MaterialUnitIngredient("Iron", 9 * GTValues.U, List.of("blockIngot"),
                MaterialUnitIngredient.Rounding.EXACT_RATIO);
        for (boolean explicit : List.of(false, true)) {
            var host = map(helper, "gt.test.recipe.block_alias." + explicit);
            try {
                var api = AddonRecipes.map(host.internalName);
                if (explicit) {
                    // A bootstrap rule may only list the canonical source, requiring alias lookup.
                    var template = row(new ItemStack[] {GTItems.getStack(MaterialPrefix.unit, iron)}, NO_FLUIDS);
                    new MaterialUnitRecipe(template, 0, iron, ingredient.amount(), ingredient.rounding())
                            .source(vanilla, ingredient.amount()).publish(host);
                } else {
                    var line = AddonRecipes.Line.builder().itemInputs(vanilla)
                            .itemOutputs(stack(Items.GOLD_INGOT, 1)).duration(20).energyPerTick(16).build();
                    api.addMaterial(line, 0, ingredient);
                }
                var template = host.recipeRows.iterator().next();
                var alternatives = host.viewerMaterialInputs(template, template.materialInputDisplay(0));
                for (var block : List.of(vanilla, legacy)) {
                    helper.assertTrue(api.hasItemInput(block) && api.find(List.of(block), List.of(), false, 9, 9) != null
                                    && alternatives.stream().anyMatch(input -> input.is(block.getItem())),
                            "both full iron block identities are accepted and displayed: " + block);
                    assertMaterialSource(helper, host, block, Items.GOLD_INGOT, !explicit || block.is(Items.IRON_BLOCK));
                }
            } finally {
                RecipeMap.unregister(host);
            }
        }
        helper.succeed();
    }

    private static ItemStack renamed(GameTestHelper helper, ItemStack plain) {
        var anvil = new AnvilMenu(0, TestGameCompat.mockPlayer(helper).getInventory());
        anvil.getSlot(0).set(plain.copy());
        anvil.setItemName("Lucky");
        var named = anvil.getSlot(2).getItem().copy();
        helper.assertTrue(named.is(plain.getItem()) && named.getHoverName().getString().equals("Lucky"),
                "the anvil really renamed " + plain);
        return named;
    }

    private static void assertMaterialSource(
            GameTestHelper helper, RecipeMap map, ItemStack plain, Item output, boolean direct) {
        var named = renamed(helper, plain);
        for (var input : List.of(plain, named)) {
            var row = map.findRecipe(List.of(input), List.of(), false, 9, 9);
            if (!direct && input == named) {
                helper.assertTrue(!map.containsInput(input) && row == null, "implicit substitutes must be clean");
                continue;
            }
            helper.assertTrue(map.containsInput(input) && row != null && row.durationTicks == 20
                            && row.itemOutputs.length == 1 && ItemStack.matches(row.itemOutputs[0], stack(output, 1)),
                    "admission, yield and timing for " + input);
            var left = RecipeInputs.consume(row, List.of(input.copyWithCount(2)), List.of(), 1);
            helper.assertTrue(left != null && ItemStack.matches(left.items().get(0), input),
                    "consumption leaves the other material item intact");
            helper.assertTrue(RecipeInputs.consume(row, List.of(input == plain ? named : plain), List.of(), 1) == null,
                    "batches cannot mix blank and renamed inputs");
        }
        var marked = plain.copy();
        StackData.putBoolean(marked, "marked", true);
        var loaded = named.copy();
        var items = new ListTag();
        items.add(NbtCompat.saveItem(stack(Items.DIAMOND, 1), helper.getLevel().registryAccess()));
        StackData.update(loaded, tag -> tag.put("Items", items));
        var cached = map.findRecipe(List.of(plain), List.of(), false, 9, 9);
        for (var rejected : List.of(marked, loaded)) {
            helper.assertTrue(!map.containsInput(rejected)
                            && map.findRecipe(List.of(rejected), List.of(), false, 9, 9) == null
                            && RecipeInputs.consume(cached, List.of(rejected), List.of(), 1) == null,
                    "admission and cached batches must not discard business data on " + rejected);
        }
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void addonChoicesSurviveMaterialBatchResolution(GameTestHelper helper) {
        var host = map(helper, "gt.test.recipe.addon.choices");
        try {
            var api = AddonRecipes.map(host.internalName);
            var inputs = new AddonRecipes.InputChoices<>(Set.of(Items.FEATHER, Items.FLINT), Set.of());
            var fluids = new AddonRecipes.InputChoices<Fluid>(Set.of(Fluids.WATER, Fluids.LAVA), Set.of());
            var line = AddonRecipes.Line.builder()
                    .itemInputs(stack(Items.IRON_INGOT, 1), stack(Items.FEATHER, 1))
                    .fluidInputs(fluid(Fluids.WATER, 500))
                    .itemOutputs(stack(Items.GOLD_INGOT, 1))
                    .keptInputs(1).duration(20).energyPerTick(16).build()
                    .withInputChoices(Map.of(1, inputs), Map.of(0, fluids));
            var iron = new MaterialUnitIngredient("Iron", GTValues.U, List.of("ingot"),
                    MaterialUnitIngredient.Rounding.EXACT_RATIO);
            var template = api.addMaterial(line, 0, iron);
            helper.assertTrue(template != null && template.itemChoices().equals(line.itemChoices())
                            && template.fluidChoices().equals(line.fluidChoices()),
                    "the template keeps both groups");
            var flint = stack(Items.FLINT, 1);
            helper.assertTrue(api.hasItemInput(flint) && host.minTankSize("minecraft:lava") == 500,
                    "material rules admit alternate catalysts and size tanks for every fluid");
            var batch = api.find(List.of(stack(Items.IRON_INGOT, 1), flint),
                    List.of(fluid(Fluids.LAVA, 500)), false, 9, 9);
            helper.assertTrue(batch != null && inputs.equals(batch.itemChoices().get(1))
                            && fluids.equals(batch.fluidChoices().get(0)),
                    "the resolved batch keeps both groups");
            helper.assertTrue(host.removeRecipesByInput(flint) && !api.hasItemInput(flint)
                            && api.find(List.of(stack(Items.IRON_INGOT, 1), flint),
                                    List.of(fluid(Fluids.LAVA, 500)), false, 9, 9) == null,
                    "removing by an alternate catalyst deactivates the whole material rule");
            helper.assertTrue(api.addMaterial(line, 0, iron) != null
                            && host.removeRecipesByInput(stack(Items.FEATHER, 1)) && !api.hasItemInput(flint),
                    "removing by the representative has the same effect");
        } finally {
            RecipeMap.unregister(host);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void materialAuxiliariesUseOrdinaryAdmissionKeys(GameTestHelper helper) {
        var host = map(helper, "gt.test.recipe.auxiliary");
        try {
            var api = AddonRecipes.map(host.internalName);
            var rod = GTItems.getStack(MaterialPrefix.stick, GTMaterialRegistry.get("Steel"), 1);
            var external = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_STEEL_ROD_C);
            var feather = stack(Items.FEATHER, 1);
            var ingot = stack(Items.IRON_INGOT, 1);
            var line = AddonRecipes.Line.builder().itemInputs(ingot, rod, feather)
                    .itemOutputs(stack(Items.GOLD_INGOT, 1)).duration(20).energyPerTick(16).build();
            var iron = new MaterialUnitIngredient("Iron", GTValues.U, List.of("ingot"),
                    MaterialUnitIngredient.Rounding.EXACT_RATIO);
            helper.assertTrue(RecipeInputs.matches(rod, external), "the external rod is an ordinary steel substitute");
            helper.assertTrue(api.addMaterial(line, 0, iron) != null && api.hasItemInput(external)
                            && api.find(List.of(ingot, external, feather), List.of(), false, 9, 9) != null,
                    "material templates admit equivalent auxiliary items");
            var template = host.recipeRows.iterator().next();
            template.withItemChoices(2, new AddonRecipes.InputChoices<>(Set.of(Items.FLINT), Set.of()));
            host.invalidateLookup();
            helper.assertTrue(api.hasItemInput(external) && !api.hasItemInput(feather)
                            && api.find(List.of(ingot, external, stack(Items.FLINT, 1)), List.of(), false, 9, 9) != null,
                    "changing a different slot preserves rod admission and invalidates the cached batch");
        } finally {
            RecipeMap.unregister(host);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void localChoicesIgnorePlaceholderProperties(GameTestHelper helper) {
        var mold = GTTechnological.get("extruder_shape_plate");
        var pot = Mc.item(Mc.gregtechId("fluid_measuring_pot"));
        var handler = StackCompat.fluidHandlerOrThrow(stack(pot, 1));
        helper.assertTrue(handler.fill(fluidAmount(Fluids.WATER, 400), FluidCompat.EXECUTE) == 400, "filled measuring pot");
        var filled = List.of(handler.getContainer());
        var coal = List.of(stack(Items.COAL, 1));
        var choices = new AddonRecipes.InputChoices<>(Set.of(Items.COAL, Items.FLINT, pot), Set.of());
        for (var representative : List.of(Items.FEATHER, mold, pot)) {
            var recipe = row(new ItemStack[] {stack(representative, 1)}, NO_FLUIDS).withItemChoices(0, choices);
            var left = RecipeInputs.consume(recipe, coal, List.of(), 1);
            helper.assertTrue(left != null && left.items().get(0).isEmpty()
                            && RecipeInputs.consume(recipe, coal, List.of(), 8) == null,
                    "a private slot consumes one coal per operation with " + representative);
            helper.assertTrue(RecipeInputs.consume(recipe, filled, List.of(), 1) != null,
                    "an empty placeholder cannot impose an empty-container requirement");
            recipe.withEmptyContainerInputs().withCatalystInputs(0);
            helper.assertTrue(RecipeInputs.consume(recipe, filled, List.of(), 1) == null,
                    "explicit empty-container rules apply to the offered pot");
            var kept = RecipeInputs.consume(recipe, coal, List.of(), 8);
            helper.assertTrue(kept != null && kept.items().get(0).getCount() == 1,
                    "explicit catalysts are reserved once and returned");
        }
        var legacy = row(new ItemStack[] {stack(mold, 1)}, NO_FLUIDS);
        helper.assertTrue(legacy.isCatalystInput(0)
                        && legacy.withItemTagInput(0, ItemTags.PLANKS.location()).isCatalystInput(0),
                "ordinary molds and single tags retain implicit catalyst behavior");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void groupedRemovalFollowsInputChangesAndIncludesInactiveRows(GameTestHelper helper) {
        var host = map(helper, "gt.test.recipe.grouped.removal");
        try {
            var coal = stack(Items.COAL, 1);
            var feather = stack(Items.FEATHER, 1);
            var choices = new AddonRecipes.InputChoices<>(Set.of(Items.COAL, Items.FLINT), Set.of());
            var changed = row(new ItemStack[] {feather}, NO_FLUIDS);
            host.addRecipe(changed);
            helper.assertTrue(host.containsInput(feather), "the original row admits its concrete input");
            changed.withItemChoices(0, choices);
            host.invalidateLookup();
            var plainCoal = row(new ItemStack[] {coal}, NO_FLUIDS);
            var legacyCoal = GTItems.getCreativeStack(MaterialPrefix.gem, GTMaterialRegistry.get("Coal"));
            helper.assertTrue(plainCoal.matchesItemInput(0, legacyCoal) && !changed.matchesItemInput(0, legacyCoal)
                            && host.findCollision(plainCoal) == null,
                    "ordinary coal also accepts the GT gem alias outside this group");
            var coalOnly = row(new ItemStack[] {coal}, NO_FLUIDS)
                    .withItemChoices(0, new AddonRecipes.InputChoices<>(Set.of(Items.COAL), Set.of()));
            helper.assertTrue(host.findRecipe(List.of(coal), List.of(), false, 9, 9) == changed
                            && host.findCollision(coalOnly) == changed,
                    "the changed group covers an explicit coal-only slot");
            helper.assertTrue(!host.containsInput(feather) && !host.removeRecipesByInput(feather)
                            && host.removeRecipesByInput(coal), "removal follows the changed slot");
            for (var input : List.of(coal, stack(Items.FLINT, 1))) {
                var disabled = row(new ItemStack[] {coal}, NO_FLUIDS).withItemChoices(0, choices);
                disabled.enabled = false;
                host.addRecipe(disabled);
                var display = row(new ItemStack[] {coal}, NO_FLUIDS).withItemChoices(0, choices);
                host.addRecipe(display, RecipeMap.Registration.DISPLAY);
                helper.assertTrue(host.recipeRows.size() == 2 && !host.containsInput(input)
                                && host.removeRecipesByInput(input) && host.recipeRows.isEmpty(),
                        "either member removes disabled and display rows without admitting them");
            }
        } finally {
            RecipeMap.unregister(host);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void groupedRemovalKeepsConcreteItemSemantics(GameTestHelper helper) {
        var host = map(helper, "gt.test.recipe.grouped.concrete");
        try {
            var marked = stack(Items.FEATHER, 1);
            StackData.putBoolean(marked, "marked", true);
            var fluidOnly = row(new ItemStack[] {marked}, new FluidAmount[] {fluidAmount(Fluids.WATER, 100)})
                    .withFluidTagInput(0, FluidTags.WATER.location());
            var mixed = row(new ItemStack[] {marked, stack(Items.STICK, 1)}, NO_FLUIDS)
                    .withItemTagInput(1, ItemTags.PLANKS.location());
            helper.assertTrue(host.addRecipe(fluidOnly) == fluidOnly && host.addRecipe(mixed) == mixed,
                    "both grouped rows registered");
            helper.assertFalse(host.removeRecipesByInput(stack(Items.STICK, 1)), "a tag placeholder is not a member");
            helper.assertTrue(host.removeRecipesByInput(stack(Items.FEATHER, 1)) && host.recipeRows.isEmpty(),
                    "ordinary slots still remove by item even with different stack data");

            var rod = GTItems.getStack(MaterialPrefix.stick, GTMaterialRegistry.get("Steel"), 1);
            var external = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_STEEL_ROD_C);
            var alias = row(new ItemStack[] {rod}, new FluidAmount[] {fluidAmount(Fluids.WATER, 100)})
                    .withFluidTagInput(0, FluidTags.WATER.location());
            helper.assertTrue(host.addRecipe(alias) == alias, "fluid-tagged steel rod row registered");
            alias.enabled = false;
            helper.assertFalse(host.removeRecipesByInput(external), "aliases do not remove inactive concrete slots");
            alias.enabled = true;
            helper.assertTrue(host.removeRecipesByInput(external), "live rows still match the external steel rod");
        } finally {
            RecipeMap.unregister(host);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void builderKeepsNormalizationAndRegistrationOptions(GameTestHelper helper) {
        String name = "gt.test.recipe.builder";
        var map = map(helper, name);
        try {
            var input = stack(Items.IRON_INGOT, 4);
            var optimized = map.register(RecipeBuilder.of(16, 64)
                    .itemInputs(input)
                    .itemOutputs(stack(Items.GOLD_INGOT, 4), ItemStack.EMPTY)
                    .optimize(true));
            helper.assertTrue(optimized != null && optimized.durationTicks == 16 && optimized.energyPerTick == 16,
                    "optimization divides time and counts and keeps power");
            helper.assertTrue(optimized.itemInputs[0].getCount() == 1 && input.getCount() == 4
                    && optimized.itemOutputs.length == 1 && optimized.itemOutputs[0].getCount() == 1,
                    "normalization copies stacks and trims trailing empty outputs");

            var display = map.register(RecipeBuilder.of(16, 64)
                    .itemInputs(stack(Items.COPPER_INGOT, 4))
                    .itemOutputs(stack(Items.GOLD_INGOT, 4), ItemStack.EMPTY,
                            stack(Items.DIAMOND, 4), ItemStack.EMPTY)
                    .chances(10000, 0, 2500, 10000)
                    .optimize(true), RecipeMap.Registration.DISPLAY.withHidden(true));
            helper.assertTrue(display != null && display.hidden && display.fakeRecipe && display.durationTicks == 64,
                    "display and hidden flags survive registration, and a chance output prevents optimization");
            helper.assertTrue(display.itemOutputs.length == 3 && display.itemOutputs[1].isEmpty()
                    && display.getOutputChance(2) == 2500, "interior empty slots preserve chance alignment");
            helper.assertTrue(map.findRecipe(List.of(stack(Items.COPPER_INGOT, 4)), List.of(), false, 9, 9) == null,
                    "a display row cannot run in a machine");

            int collapsedBefore = RecipeMap.collapsedByMap().getOrDefault(name, 0);
            var collapsed = map.register(RecipeBuilder.of(16, 16)
                    .itemInputs(stack(Items.BRICK, 1))
                    .itemOutputs(stack(Items.BRICK, 1))
                    .optimize(true));
            helper.assertTrue(collapsed == null
                    && RecipeMap.collapsedByMap().getOrDefault(name, 0) == collapsedBefore + 1,
                    "register records a row collapsed by optimization on the map");
        } finally {
            RecipeMap.unregister(name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void removalEntryClearsEveryIndex(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.removal");
        try {
            var itemRow = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            var fluidRow = row(new ItemStack[] {stack(Items.COPPER_INGOT, 1)}, new FluidAmount[] {fluidAmount(Fluids.WATER, 100)});
            helper.assertTrue(map.addRecipe(itemRow) == itemRow, "item row registered");
            helper.assertTrue(map.addRecipe(fluidRow) == fluidRow, "fluid row registered");
            helper.assertTrue(map.recipesByInputItem.get(Items.IRON_INGOT).contains(itemRow), "item index holds the row");
            helper.assertTrue(map.recipesByInputFluid.get(waterKey()).contains(fluidRow), "fluid index holds the row");

            helper.assertTrue(map.removeAll(List.of(itemRow, fluidRow)) == 2, "both rows removed");
            helper.assertTrue(map.recipeRows.isEmpty(), "no stored rows remain");
            helper.assertTrue(map.recipesByInputItem.isEmpty(), "item index is empty");
            helper.assertTrue(map.recipesByInputFluid.isEmpty(), "fluid index is empty");
            helper.assertTrue(map.removeAll(List.of(itemRow)) == 0, "a second removal is a no-op");
            helper.assertFalse(map.unlink(itemRow), "unlink reports a missing row");
        } finally {
            RecipeMap.unregister("gt.test.recipe.removal");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void removalEntryDropsEveryFluidIndexEntry(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.removal.zero");
        try {
            // 1.20.1 Forge normalises a zero-sized stack to an empty one, so a native zero-amount
            // representative only exists on platforms that keep it; both must end without an entry.
            var zero = fluidAmount(Fluids.WATER, 0);
            var row = row(NO_ITEMS, new FluidAmount[] {zero});
            helper.assertTrue(map.addRecipe(row) == row, "catalyst row registered");
            if (zero.fluid() != Fluids.EMPTY)
                helper.assertTrue(map.recipesByInputFluid.get(waterKey()) != null, "indexed by its fluid");
            helper.assertTrue(map.removeAll(List.of(row)) == 1, "row removed");
            helper.assertTrue(map.recipesByInputFluid.isEmpty(), "no fluid index entry survives the removal");
        } finally {
            RecipeMap.unregister("gt.test.recipe.removal.zero");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void captureRecordsOnlySurvivingNewRows(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.capture");
        try {
            var first = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            var second = row(new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            var third = row(new ItemStack[] {stack(Items.COPPER_INGOT, 1)}, NO_FLUIDS);
            var dropped = row(new ItemStack[] {stack(Items.BRICK, 1)}, NO_FLUIDS);

            var captured = new ArrayList<Recipe>();
            map.captureAdditions(captured, () -> {
                map.add(first);
                map.add(first);
                map.add(dropped);
                map.unlink(dropped);
            });
            helper.assertTrue(captured.equals(List.of(first)), "duplicate add and dropped row are not additions: " + captured);

            var outer = new ArrayList<Recipe>();
            var inner = new ArrayList<Recipe>();
            map.captureAdditions(outer, () -> {
                map.captureAdditions(inner, () -> map.add(second));
                map.add(third);
            });
            helper.assertTrue(inner.equals(List.of(second)), "inner scope sees its own addition: " + inner);
            helper.assertTrue(outer.equals(List.of(second, third)), "outer scope sees nested additions: " + outer);

            var aborted = new ArrayList<Recipe>();
            boolean thrown = false;
            try {
                map.captureAdditions(aborted, () -> {
                    map.add(row(new ItemStack[] {stack(Items.EMERALD, 1)}, NO_FLUIDS));
                    throw new IllegalStateException("probe");
                });
            } catch (IllegalStateException expected) {
                thrown = true;
            }
            helper.assertTrue(thrown, "the failure propagates");
            helper.assertTrue(aborted.isEmpty(), "a failing scope records nothing");

            var foreign = new ArrayList<Recipe>();
            var other = row(new ItemStack[] {stack(Items.QUARTZ, 1)}, NO_FLUIDS);
            map.captureAdditions(foreign, () -> {
                var thread = new Thread(() -> map.add(other), "capture-probe");
                thread.start();
                try {
                    thread.join();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            });
            helper.assertTrue(foreign.isEmpty(), "another thread's row is not captured: " + foreign);
            helper.assertTrue(map.recipeRows.contains(other), "the other thread's row is still registered");
        } finally {
            RecipeMap.unregister("gt.test.recipe.capture");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void collisionKeepsCountsAndDistinctInputs(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.collision");
        try {
            var existing = row(new ItemStack[] {stack(Items.IRON_INGOT, 2)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(existing) == existing, "base row registered");

            var smaller = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(smaller) == smaller, "a smaller count is not covered");

            var covered = row(new ItemStack[] {stack(Items.IRON_INGOT, 2)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(covered) == null, "the same count is covered");

            var extra = row(new ItemStack[] {stack(Items.IRON_INGOT, 2), stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(extra) == null, "an extra input still covers the base row");

            var unrelated = row(new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(unrelated) == unrelated, "an unrelated input is accepted");
        } finally {
            RecipeMap.unregister("gt.test.recipe.collision");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void collisionFollowsInPlaceInputChange(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.collision.mutation");
        try {
            var existing = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(existing) == existing, "base row registered");

            existing.itemInputs[1] = stack(Items.COPPER_INGOT, 1);
            map.invalidateLookup();

            var replaced = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), stack(Items.COPPER_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(replaced) == null, "the changed row still covers the new inputs");

            var original = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(original) == original, "the old input is no longer covered");
        } finally {
            RecipeMap.unregister("gt.test.recipe.collision.mutation");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void batchCollisionIndexFollowsBaselineReindex(GameTestHelper helper) {
        String name = "gt.test.recipe.collision.batch_reindex";
        var map = map(helper, name);
        try {
            var baseline = row(new ItemStack[] {stack(Items.IRON_INGOT, 2)}, NO_FLUIDS);
            var baselineDuplicate = row(new ItemStack[] {stack(Items.IRON_INGOT, 2)}, NO_FLUIDS);
            var temporary = row(new ItemStack[] {stack(Items.DIAMOND, 1)}, NO_FLUIDS);
            var temporaryDuplicate = row(new ItemStack[] {stack(Items.DIAMOND, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(baseline) == baseline, "baseline row registered");
            map.captureBaseline(null);

            helper.assertTrue(
                    map.addRecipes(List.of(baselineDuplicate, temporary, temporaryDuplicate)).equals(List.of(temporary)),
                    "batch rejects duplicates of existing rows and rows accepted in that batch");
            helper.assertTrue(map.reindexBaseline() == 1, "rebuild restores just the baseline");
            helper.assertTrue(map.findCollision(baselineDuplicate) == baseline
                            && map.findCollision(temporaryDuplicate) == null,
                    "collision index only contains the rebuilt baseline");
            helper.assertTrue(map.addRecipes(List.of(temporaryDuplicate)).equals(List.of(temporaryDuplicate)),
                    "a later batch can register the removed input");
        } finally {
            RecipeMap.unregister(name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void collisionKeepsPresenceAndAnvilRules(GameTestHelper helper) {
        var presence = map(helper, "gt.test.recipe.collision.presence");
        try {
            var existing = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new FluidAmount[] {fluidAmount(Fluids.WATER, 1)}).withPresenceFluidInputs(0);
            helper.assertTrue(presence.addRecipe(existing) == existing, "presence row registered");

            var withoutFluid = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(presence.addRecipe(withoutFluid) == withoutFluid, "a missing presence gate is not covered");

            var withFluid = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, new FluidAmount[] {fluidAmount(Fluids.WATER, 0)});
            helper.assertTrue(presence.addRecipe(withFluid) == null, "a present fluid covers the gate");
        } finally {
            RecipeMap.unregister("gt.test.recipe.collision.presence");
        }

        var anvil = map(helper, "gt.recipe.anvil.test");
        try {
            var existing = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), ItemStack.EMPTY}, NO_FLUIDS);
            helper.assertTrue(anvil.addRecipe(existing) == existing, "anvil row registered");

            var compact = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(anvil.addRecipe(compact) == compact, "a different empty work area is not covered");

            var sameSlots = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), ItemStack.EMPTY}, NO_FLUIDS);
            helper.assertTrue(anvil.addRecipe(sameSlots) == null, "the same empty work area is covered");
        } finally {
            RecipeMap.unregister("gt.recipe.anvil.test");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void collisionHandlesZeroAmountFluids(GameTestHelper helper) {
        var zero = fluidAmount(Fluids.WATER, 0);
        if (zero.fluid() == Fluids.EMPTY) {
            // This platform stores no native zero-amount representative; nothing can be reached that way.
            helper.succeed();
            return;
        }
        var map = map(helper, "gt.test.recipe.collision.zero");
        try {
            var catalyst = row(NO_ITEMS, new FluidAmount[] {zero});
            helper.assertTrue(map.addRecipe(catalyst) == catalyst, "zero-amount catalyst row registered");

            var otherItem = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(otherItem) == otherItem, "an unrelated row does not reach it");

            var sameFluid = row(NO_ITEMS, new FluidAmount[] {fluidAmount(Fluids.WATER, 0)});
            helper.assertTrue(map.addRecipe(sameFluid) == null, "a shared fluid reaches it");
        } finally {
            RecipeMap.unregister("gt.test.recipe.collision.zero");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void collisionFallsBackForManyInputs(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.collision.fallback", 12);
        try {
            var existing = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(existing) == existing, "base row registered");

            var wide = new ItemStack[] {
                    stack(Items.IRON_INGOT, 1), stack(Items.GOLD_INGOT, 1), stack(Items.COPPER_INGOT, 1),
                    stack(Items.BRICK, 1), stack(Items.EMERALD, 1), stack(Items.REDSTONE, 1),
                    stack(Items.LAPIS_LAZULI, 1), stack(Items.AMETHYST_SHARD, 1), stack(Items.QUARTZ, 1),
                    stack(Items.COAL, 1), stack(Items.DIAMOND, 1)};
            var candidate = row(wide, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(candidate) == null, "the pool scan still finds the base row");

            var unrelated = row(new ItemStack[] {stack(Items.GOLD_INGOT, 1), stack(Items.COAL, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(unrelated) == unrelated, "an unrelated wide row is accepted");
        } finally {
            RecipeMap.unregister("gt.test.recipe.collision.fallback");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void collisionKeepsConditionVariantsAndRejectsDuplicates(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.conditions");
        try {
            var base = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(base) == base, "base row registered");

            var differentPower = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 32, 0);
            helper.assertTrue(map.addRecipe(differentPower) == differentPower,
                    "a different energy is a legitimate condition variant");

            var differentSpecial = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 300);
            helper.assertTrue(map.addRecipe(differentSpecial) == differentSpecial,
                    "a different special value is a legitimate condition variant");
            var visible = new ArrayList<Recipe>();
            map.visitDisplayRows((recipe, index) -> visible.add(recipe));
            helper.assertTrue(visible.containsAll(List.of(base, differentPower, differentSpecial)),
                    "power and special requirements remain distinct in viewers");

            var duplicate = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
            helper.assertTrue(map.addRecipe(duplicate) == null,
                    "the same inputs and conditions are still rejected as a duplicate");
        } finally {
            RecipeMap.unregister("gt.test.recipe.conditions");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void displayTracksSelectionAndRestoresFallbackForItemsAndFluids(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.display");
        try {
            for (boolean fluid : new boolean[] {false, true}) {
                var items = fluid ? NO_ITEMS : new ItemStack[] {stack(Items.IRON_INGOT, 1)};
                var fluids = fluid ? new FluidAmount[] {fluidAmount(Fluids.WATER, 100)} : NO_FLUIDS;
                var fallback = row(items, fluids);
                var owner = new Recipe(items, new ItemStack[] {stack(Items.DIAMOND, 1)},
                        new long[] {5000}, fluids, NO_FLUIDS, 40, 16, 0).withPriority(1);
                if (fluid) owner.withCatalystFluidInputs(0);
                else owner.withCatalystInputs(0);
                helper.assertTrue(map.addRecipe(fallback) == fallback && map.addRecipe(owner) == owner,
                        "both the catalyst route and its consuming fallback remain registered");
                var visible = new ArrayList<Recipe>();
                map.visitDisplayRows((recipe, index) -> visible.add(recipe));
                helper.assertTrue(visible.equals(List.of(owner)), "only the selected yield is displayed");
                map.unlink(owner);
                visible.clear();
                map.visitDisplayRows((recipe, index) -> visible.add(recipe));
                helper.assertTrue(visible.equals(List.of(fallback)), "removing the owner restores the fallback");
                map.unlink(fallback);
            }
        } finally {
            RecipeMap.unregister(map.internalName);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void lookupPrefersExplicitPriorityOverRegistrationOrder(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.priority");
        try {
            var high = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.DIAMOND, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0)
                    .withPriority(10);
            var low = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
            // Register the winner first, then the loser: the answer must not depend on either order.
            helper.assertTrue(map.addRecipe(high) == high, "high-priority row registered");
            helper.assertTrue(map.addRecipe(low) == low, "low-priority row is a distinct variant");

            var found = map.findRecipe(java.util.List.of(stack(Items.IRON_INGOT, 1)), java.util.List.of(),
                    false, 9, 9);
            helper.assertTrue(found == high, "the explicit priority wins regardless of order: " + found);

            var second = map(helper, "gt.test.recipe.priority.reverse");
            try {
                var laterHigh = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                        new ItemStack[] {stack(Items.DIAMOND, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0)
                        .withPriority(10);
                var reverseLow = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                        new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
                helper.assertTrue(second.addRecipe(reverseLow) == reverseLow, "low-priority row registered first");
                helper.assertTrue(second.addRecipe(laterHigh) == laterHigh, "high-priority row registered later");
                var reverse = second.findRecipe(java.util.List.of(stack(Items.IRON_INGOT, 1)), java.util.List.of(),
                        false, 9, 9);
                helper.assertTrue(reverse == laterHigh, "priority beats later publication order: " + reverse);
            } finally {
                RecipeMap.unregister("gt.test.recipe.priority.reverse");
            }
        } finally {
            RecipeMap.unregister("gt.test.recipe.priority");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void dynamicProvidersFollowPriorityAndFallThrough(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.dynamic.priority");
        try {
            var lowRow = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
            var highRow = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.DIAMOND, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
            map.addDynamicRecipes(0, (items, fluids) -> lowRow);
            map.addDynamicRecipes(10, (items, fluids) -> highRow);
            helper.assertTrue(java.util.Arrays.equals(new long[] {10, 0}, map.dynamicProviderPriorities()),
                    "providers are ordered by priority: " + java.util.Arrays.toString(map.dynamicProviderPriorities()));

            var found = map.findRecipe(java.util.List.of(stack(Items.IRON_INGOT, 1)), java.util.List.of(),
                    false, 9, 9);
            helper.assertTrue(found == highRow, "the higher-priority provider answers first: " + found);

            // A provider whose row does not fit the actual input must not hide a later provider.
            var other = map(helper, "gt.test.recipe.dynamic.fallthrough");
            try {
                var mismatched = new Recipe(new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                        new ItemStack[] {stack(Items.DIAMOND, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
                var fallback = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                        new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
                other.addDynamicRecipes(10, (items, fluids) -> mismatched);
                other.addDynamicRecipes(0, (items, fluids) -> fallback);
                var resolved = other.findRecipe(java.util.List.of(stack(Items.IRON_INGOT, 1)), java.util.List.of(),
                        false, 9, 9);
                helper.assertTrue(resolved == fallback, "an unusable high-priority answer falls through: " + resolved);
            } finally {
                RecipeMap.unregister("gt.test.recipe.dynamic.fallthrough");
            }
        } finally {
            RecipeMap.unregister("gt.test.recipe.dynamic.priority");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void adapterPublishesDatapackAndAddonRowsWithProvenance(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.adapter");
        try {
            var datapack = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0)
                    .withPriority(5);
            helper.assertTrue(gregtech.engine.recipe.MachineRecipeAdapter.addStatic(
                            map, datapack, "datapack:test") == datapack, "datapack row published");
            helper.assertTrue("datapack:test".equals(datapack.source),
                    "datapack provenance recorded: " + datapack.source);
            helper.assertTrue(datapack.priority == 5, "datapack priority recorded");

            var addon = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.COPPER_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
            helper.assertTrue(gregtech.engine.recipe.MachineRecipeAdapter.addStatic(
                            map, addon, gregtech.engine.recipe.MachineRecipeAdapter.SOURCE_ADDON) == addon,
                    "an addon row with another priority is a distinct variant");
            helper.assertTrue(gregtech.engine.recipe.MachineRecipeAdapter.SOURCE_ADDON.equals(addon.source),
                    "addon provenance recorded: " + addon.source);
            var found = map.findRecipe(java.util.List.of(stack(Items.IRON_INGOT, 1)), java.util.List.of(),
                    false, 9, 9);
            helper.assertTrue(found == datapack, "the datapack priority outranks the neutral addon row: " + found);

            var duplicate = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0)
                    .withPriority(5);
            helper.assertTrue(gregtech.engine.recipe.MachineRecipeAdapter.addStatic(
                            map, duplicate, gregtech.engine.recipe.MachineRecipeAdapter.SOURCE_ADDON) == null,
                    "the adapter still rejects identical conditions");

            var dynamicMap = map(helper, "gt.test.recipe.adapter.dynamic");
            try {
                var low = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                        new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
                var high = new Recipe(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                        new ItemStack[] {stack(Items.DIAMOND, 1)}, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0);
                gregtech.engine.recipe.MachineRecipeAdapter.addDynamic(dynamicMap, 1, (items, fluids) -> low);
                gregtech.engine.recipe.MachineRecipeAdapter.addDynamic(dynamicMap, 9, (items, fluids) -> high);
                helper.assertTrue(java.util.Arrays.equals(
                                new long[] {9, 1}, dynamicMap.dynamicProviderPriorities()),
                        "adapter dynamic providers keep priority order: "
                                + java.util.Arrays.toString(dynamicMap.dynamicProviderPriorities()));
                helper.assertTrue(dynamicMap.findRecipe(
                                java.util.List.of(stack(Items.IRON_INGOT, 1)), java.util.List.of(), false, 9, 9) == high,
                        "the higher-priority adapter provider answers first");
            } finally {
                RecipeMap.unregister("gt.test.recipe.adapter.dynamic");
            }
        } finally {
            RecipeMap.unregister("gt.test.recipe.adapter");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void presenceAndConsumedFluidRowsCoexist(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.presence.consume");
        try {
            var presence = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new FluidAmount[] {fluidAmount(Fluids.WATER, 1)}).withPresenceFluidInputs(0);
            var consumed = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new FluidAmount[] {fluidAmount(Fluids.WATER, 100)});
            helper.assertTrue(map.addRecipe(presence) == presence, "presence row registered");
            helper.assertTrue(map.addRecipe(consumed) == consumed,
                    "same-input consumed row is a condition variant, not a duplicate");
            helper.assertTrue(map.recipeRows.size() == 2, "both condition variants remain");
        } finally {
            RecipeMap.unregister("gt.test.recipe.presence.consume");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void guardedRowDoesNotRejectTheWideRow(GameTestHelper helper) {
        var map = map(helper, "gt.test.recipe.guard.wide");
        try {
            var guarded = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS)
                    .withItemInputGuard(0, offered -> offered.getCount() == 1);
            var wide = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            helper.assertTrue(map.addRecipe(guarded) == guarded, "guarded row registered");
            helper.assertTrue(map.addRecipe(wide) == wide,
                    "an opaque guard does not prove the wide row is a duplicate");
            helper.assertTrue(map.recipeRows.size() == 2, "both rows remain");
        } finally {
            RecipeMap.unregister("gt.test.recipe.guard.wide");
        }
        helper.succeed();
    }

    private static RecipeMap map(GameTestHelper helper, String name) {
        return map(helper, name, 9);
    }

    private static RecipeMap map(GameTestHelper helper, String name, int inputSlots) {
        helper.assertTrue(RecipeMap.RECIPE_MAPS.get(name) == null, "scratch map name is free: " + name);
        return new RecipeMap(RecipeMapSpec.builder(name, "Test", "textures/gui/test")
                .items(inputSlots, 9, 0)
                .fluids(9, 9, 0)
                .build());
    }

    private static Recipe row(ItemStack[] inputs, FluidAmount[] fluidInputs) {
        return new Recipe(inputs, new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null,
                fluidInputs, NO_FLUIDS, 20, 16, 0);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static FluidAmount fluidAmount(net.minecraft.world.level.material.Fluid fluid, int amount) {
        return FluidAmount.of(fluid, amount);
    }

    private static AddonFluidStack fluid(net.minecraft.world.level.material.Fluid fluid, int amount) {
        return AddonFluidStack.of(fluid, amount);
    }

    private static String waterKey() {
        return Mc.fluidId(Fluids.WATER).toString();
    }
}
