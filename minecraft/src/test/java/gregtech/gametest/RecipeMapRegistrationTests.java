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
import gregtech.content.recipe.DyeProcessingRecipes;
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
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.recipe.RecipeMap;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.testcompat.TestGameCompat;
import gregtech.bridge.stack.StackData;
import gregtech.bridge.platform.Mc;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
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
    public static void taggedFluidRecipeStillMixesSplitUntaggedItems(GameTestHelper helper) {
        var plainDust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Lapis"), 1);
        var renamedDust = plainDust.copy();
        Mc.setCustomName(renamedDust, Component.literal("Renamed Lapis"));
        var water = DyeProcessingRecipes.fluid("Water", 1000);

        var row = MachineRecipeMaps.Injector.findRecipe(
                List.of(plainDust.copy(), renamedDust.copy()), List.of(water), false, 9, 9);
        helper.assertTrue(row != null && row.fluidTag(0) != null,
                "fluid-tagged IC2 coolant recipe must match plain + renamed lapis dust");
        var remaining = RecipeInputs.consume(row, List.of(plainDust.copy(), renamedDust.copy()), List.of(water), 1);
        helper.assertTrue(remaining != null, "RecipeInputs.consume must accept plain + renamed lapis dust");
        helper.assertTrue(
                remaining.items().get(0).isEmpty() && remaining.items().get(1).isEmpty(),
                "both split lapis dust stacks must be consumed");
        helper.assertTrue(remaining.fluids().get(0).isEmpty(), "water must be consumed");

        // Tagged fluids still stay homogeneous: 500 mB Water + 500 mB Mineral Water must not satisfy 1000 mB.
        var mixedWaters = List.of(
                DyeProcessingRecipes.fluid("Water", 500), DyeProcessingRecipes.fluid("MnWtr", 500));
        helper.assertTrue(
                RecipeInputs.consume(row, List.of(plainDust.copy(), renamedDust.copy()), mixedWaters, 1) == null,
                "distinct fluids in a fluid tag must not be mixed for one slot demand");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void taggedItemRecipePreservesUntaggedSplitWhileKeepingTagHomogeneous(GameTestHelper helper) {
        var crushed = GTItems.getStack(MaterialPrefix.crushed, GTMaterialRegistry.get("Copper"), 1);
        var renamedCrushed = crushed.copy();
        Mc.setCustomName(renamedCrushed, Component.literal("Renamed Crushed Copper"));
        var sodium = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("SodiumPersulfate"), 1);
        var potassium = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("PotassiumPersulfate"), 1);
        var water = DyeProcessingRecipes.fluid("Water", 900);

        var row = MachineRecipeMaps.Bath.findRecipe(
                List.of(crushed.copy(), sodium.copy()), List.of(water), false, 9, 9);
        helper.assertTrue(row != null && row.itemTag(1) != null && row.fluidTag(0) != null,
                "persulfate bath row must carry both item and fluid tags");

        // Parallel 2: untagged crushed ore mixes plain + renamed, while tagged reagent uses 2x SodiumPersulfate.
        var ok = RecipeInputs.consume(
                row,
                List.of(crushed.copy(), renamedCrushed.copy(), sodium.copyWithCount(2)),
                List.of(DyeProcessingRecipes.fluid("Water", 1800)),
                2);
        helper.assertTrue(ok != null, "untagged crushed ore must mix plain + renamed stacks even when another slot is tagged");
        helper.assertTrue(
                ok.items().get(0).isEmpty() && ok.items().get(1).isEmpty() && ok.items().get(2).isEmpty(),
                "all parallel-2 item inputs must be consumed");

        // Tagged reagent slot must still refuse mixing SodiumPersulfate + PotassiumPersulfate.
        var mixedSalt = RecipeInputs.consume(
                row,
                List.of(crushed.copyWithCount(2), sodium.copy(), potassium.copy()),
                List.of(DyeProcessingRecipes.fluid("Water", 1800)),
                2);
        helper.assertTrue(mixedSalt == null, "distinct reagents in an item tag must not be mixed for one slot demand");
        helper.succeed();
    }

    private static RecipeMap map(GameTestHelper helper, String name) {
        helper.assertTrue(RecipeMap.RECIPE_MAPS.get(name) == null, "scratch map name is free: " + name);
        return new RecipeMap(RecipeMapSpec.builder(name, "Test", "textures/gui/test")
                .items(9, 9, 0)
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
}
