package gregtech.gametest;

import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.api.material.GTValues;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.DyeProcessingRecipes;
import gregtech.content.recipe.RecipeInputGroups;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.MaterialUnitRecipe;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testcompat.TestGameCompat;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineRecipeExecutionTests {
    @GameTest(template = "test_empty")
    public static void mixingBowlUsesHighestExecutablePriority(GameTestHelper helper) {
        var bowl = (ProcessingToolBlockEntity) place(helper, "mixing_bowl");
        var map = bowl.recipes();
        var gold = mixerRow(Items.GOLD_INGOT, 1, 10);
        var diamond = mixerRow(Items.DIAMOND, 1, 20);
        var tooPowerful = mixerRow(Items.EMERALD, 64, 30);
        var missingInput = mixerRow(Items.IRON_INGOT, 1, 40);
        var resolved = mixerRow(Items.IRON_INGOT, 1, 40);
        resolved.itemInputs[0] = new ItemStack(Items.NETHER_STAR);
        missingInput.withRuntimeResolver(inputs -> resolved);
        var rows = List.of(gold, diamond, tooPowerful, missingInput);
        try {
            for (var row : rows) helper.assertTrue(map.addRecipe(row) == row, "Mixer fixture row rejected");
            var slots = bowl.inventory();
            slots.setStackInSlot(0, new ItemStack(Items.HEART_OF_THE_SEA, 3));
            slots.setStackInSlot(1, new ItemStack(Items.POPPED_CHORUS_FRUIT, 3));
            int output = map.itemInputSlots;
            helper.assertTrue(bowl.process(null) && slots.getStackInSlot(output).is(Items.DIAMOND),
                    "Bowl must choose the highest priority row it can power and consume");
            slots.setStackInSlot(output, new ItemStack(Items.GOLD_INGOT));
            helper.assertTrue(bowl.process(null) && slots.getStackInSlot(output).getCount() == 2
                    && slots.getStackInSlot(output).is(Items.GOLD_INGOT),
                    "A blocked higher priority output should allow the compatible row");
            slots.setStackInSlot(output, new ItemStack(Items.COBBLESTONE, 64));
            helper.assertTrue(!bowl.process(null) && slots.getStackInSlot(0).getCount() == 1
                    && slots.getStackInSlot(1).getCount() == 1, "Rejected recipes must keep their inputs");
        } finally {
            map.removeAll(rows);
        }
        helper.succeed();
    }

    private static Recipe mixerRow(Item output, int power, int priority) {
        return new Recipe(new ItemStack[]{new ItemStack(Items.HEART_OF_THE_SEA), new ItemStack(Items.POPPED_CHORUS_FRUIT)},
                new ItemStack[]{new ItemStack(output)}, null, null, null, 20, power, 0).withPriority(priority);
    }

    @GameTest(template = "test_empty")
    public static void mixingBowlAgreesWithNativeDyeRecipes(GameTestHelper helper) {
        var bowl = (ProcessingToolBlockEntity) place(helper, "mixing_bowl");
        var map = bowl.recipes();
        var fluids = BlockCapabilities.fluidHandler(bowl, null);
        var colors = DyeColor.values();
        var water = FluidAmount.of(Fluids.WATER, 144);
        for (int first = 0; first < colors.length; first++) {
            for (int second = first + 1; second < colors.length; second++) {
                var left = dye(colors[first]);
                var right = dye(colors[second]);
                var expected = map.findRecipe(List.of(left, right), List.of(water), false, map.itemInputSlots, map.itemOutputSlots);
                helper.assertTrue(expected != null && expected.fluidOutputs.length == 1, "Missing dye row for " + left + " and " + right);
                bowl.inventory().setStackInSlot(0, left);
                bowl.inventory().setStackInSlot(1, right);
                helper.assertTrue(fluids.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 144 && bowl.process(null),
                        "Bowl failed to process " + left + " and " + right);
                var actual = fluids.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
                helper.assertTrue(actual.fluid() == expected.fluidOutputs[0].fluid() && actual.amount() == 216,
                        "Bowl and mixer disagreed for " + colors[first] + " and " + colors[second]);
            }
        }
        helper.succeed();
    }

    private static ItemStack dye(DyeColor color) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("minecraft", color.getName() + "_dye")));
    }

    @GameTest(template = "test_empty")
    public static void machineKeepsInputsWithoutOutputPorts(GameTestHelper helper) {
        var machine = (BasicMachineBlockEntity) place(helper, "compressor_bronze");
        var spec = machine.spec();
        helper.assertTrue(machine.getTanksOutput().length == 0, "Expected a compressor without an output tank");
        var row = new Recipe(new ItemStack[]{new ItemStack(Items.ECHO_SHARD)}, new ItemStack[]{new ItemStack(Items.DIAMOND)},
                null, null, new FluidAmount[]{FluidAmount.of(Fluids.WATER, 1)}, 1, 1, 0).withPriority(20);
        assertRefusedWithoutConsumption(helper, machine, row);

        var noItemSlots = new RecipeMap(RecipeMapSpec.builder("gt.test.recipe.no_item_output", "Test", "textures/gui/test")
                .items(1, 0, 1).fluids(0, 1, 0).build());
        try {
            machine.setSpec(new BasicMachineSpec(spec.id(), spec.namespace(), spec.machineName(), spec.casing(), noItemSlots,
                    spec.energy(), spec.processing(), spec.layout(), spec.auxiliaryEnergy()));
            assertRefusedWithoutConsumption(helper, machine, row);
        } finally {
            machine.setSpec(spec);
            RecipeMap.unregister(noItemSlots);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void latheFitsPartAndExactRemainsInTwoSlots(GameTestHelper helper) {
        var machine = (BasicMachineBlockEntity) place(helper, "lathe_bronze");
        var outlet = machine.autoIORelativeToAbsolute(machine.faceConfig().itemAutoOutput());
        helper.getLevel().setBlockAndUpdate(machine.getBlockPos().relative(outlet), Blocks.STONE.defaultBlockState());
        helper.assertTrue(machine.inputSlots() == 1 && machine.outputSlots() == 2, "Expected the standard lathe layout");
        var rod = GTItems.getStack(MaterialPrefix.stick, Materials.Copper);
        assertLatheBatch(helper, machine, GTItems.getStack(MaterialPrefix.billet, Materials.Copper), rod,
                GTItems.getStack(MaterialPrefix.dustDiv72, Materials.Copper, 12));
        assertLatheBatch(helper, machine, new ItemStack(Items.COPPER_INGOT), rod,
                GTItems.getStack(MaterialPrefix.dustSmall, Materials.Copper, 2));
        var dust = GTItems.getStack(MaterialPrefix.dustDiv72, Materials.Diamond, 9);
        assertLatheBatch(helper, machine, GTItems.getStack(MaterialPrefix.gemChipped, Materials.Diamond),
                GTItems.getStack(MaterialPrefix.bolt, Materials.Diamond), dust);
        assertLatheBatch(helper, machine, GTItems.getStack(MaterialPrefix.gemFlawed, Materials.Diamond),
                GTItems.getStack(MaterialPrefix.bolt, Materials.Diamond, 3), dust);
        helper.succeed();
    }

    private static void assertLatheBatch(GameTestHelper helper, BasicMachineBlockEntity machine,
            ItemStack input, ItemStack part, ItemStack dust) {
        var map = machine.recipeMap();
        var row = map.findRecipe(List.of(input), List.of(), false, map.itemInputSlots, map.itemOutputSlots);
        helper.assertTrue(map.containsInput(input) && row != null && row.itemOutputs.length == 2
                && ItemStack.matches(row.itemOutputs[0], part) && ItemStack.matches(row.itemOutputs[1], dust),
                "Expected an executable two-stack lathe recipe for " + input);
        var inlet = machine.autoIORelativeToAbsolute(machine.faceConfig().itemAutoInput());
        var port = BlockCapabilities.itemHandler(machine, inlet);
        helper.assertTrue(port != null && port.insertItem(0, input.copy(), false).isEmpty(), "Lathe rejected " + input);
        var inventory = machine.inventory();
        for (int tick = 0; tick < 150 && inventory.getStackInSlot(1).isEmpty(); tick++) {
            machine.doInject(machine.spec().energyTag(), null, machine.spec().energyInMax(), 1, true);
            BasicMachineBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
        }
        helper.assertTrue(inventory.getStackInSlot(0).isEmpty()
                && ItemStack.matches(inventory.extractItem(1, 64, false), part)
                && ItemStack.matches(inventory.extractItem(2, 64, false), dust),
                "Wrong lathe output or lost remains for " + input);
    }

    @GameTest(template = "test_empty")
    public static void centrifugeFillsAndProcessesTaggedIsotopeWaters(GameTestHelper helper) {
        var level = helper.getLevel();
        var waters = List.of("Water", "MnWtr", "DistW");
        for (int index = 0; index < waters.size(); index++) {
            String field = waters.get(index);
            var pos = helper.absolutePos(new BlockPos(1 + index, 1, 1));
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "centrifuge_titanium"));
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
            var water = DyeProcessingRecipes.fluid(field, 100_000);
            GTFluidHandler inputFace = null;
            for (Direction side : Direction.values()) {
                var candidate = BlockCapabilities.fluidHandler(level, pos, side);
                if (candidate != null && candidate.fill(water, GTFluidHandler.FluidAction.SIMULATE) == 100_000) {
                    inputFace = candidate;
                    break;
                }
            }
            helper.assertTrue(inputFace != null,
                    "Centrifuge fluid capability did not expose 100,000 mB capacity for " + field);
            helper.assertTrue(inputFace.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 100_000,
                    "Centrifuge did not accept 100,000 mB of " + field);
            helper.assertTrue(
                    machine.getTanksInput()[0].getAmount() == 100_000
                            && machine.getTanksInput()[0].capacity() >= 200_000,
                    "Centrifuge input tank capacity did not scale for tagged fluid " + field);
            helper.assertTrue(
                    machine.doInject(machine.spec().energyTag(), null, machine.spec().energyInMax(), 1, true) == 1,
                    "Centrifuge did not accept its rated energy packet for " + field);
            BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
            helper.assertTrue(
                    machine.recipeDetails() != null
                            && machine.getTanksInput()[0].getAmount() == 0
                            && !machine.inspectionPendingFluids().isEmpty(),
                    "Centrifuge did not start isotope processing and consume 100,000 mB of " + field);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void taggedFluidTankSizesStaySymmetricForMaterialUnitsAndRemoval(GameTestHelper helper) {
        var map = new RecipeMap(RecipeMapSpec.builder("gt.test.recipe.tagged_tank_symmetry", "Test", "textures/gui/test")
                .items(1, 0, 1).fluids(1, 0, 0).build());
        var waters = RecipeInputGroups.waters();
        var keys = List.of("Water", "MnWtr", "DistW").stream()
                .map(field -> BuiltInRegistries.FLUID.getKey(DyeProcessingRecipes.fluid(field, 1).fluid()).toString())
                .toList();
        try {
            var direct = waters.apply(new Recipe(
                    new ItemStack[] {new ItemStack(Items.COBBLESTONE)},
                    new ItemStack[] {new ItemStack(Items.STONE)},
                    null,
                    new FluidAmount[] {waters.stack(12_000)},
                    null,
                    20,
                    16,
                    0), 0);
            helper.assertTrue(map.addRecipe(direct) == direct, "Tagged fixture row rejected");
            for (String key : keys) {
                helper.assertTrue(map.minTankSize(key) == 12_000L,
                        "Expected 12,000 mB minTankSize for " + key + ", got " + map.minTankSize(key));
            }
            helper.assertTrue(map.removeAll(List.of(direct)) == 1, "Failed to remove tagged fixture row");
            for (String key : keys) {
                helper.assertTrue(map.minTankSize(key) == 0L,
                        "Expected symmetric reset to 0 mB after removal for " + key + ", got " + map.minTankSize(key));
            }

            var template = waters.apply(new Recipe(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT)},
                    new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                    null,
                    new FluidAmount[] {waters.stack(25_000)},
                    null,
                    20,
                    16,
                    0), 0);
            var rule = new MaterialUnitRecipe(
                    template, 0, GTMaterialRegistry.get("Iron"), GTValues.U, MaterialUnitIngredient.Rounding.EXACT_RATIO)
                    .source(new ItemStack(Items.IRON_INGOT), GTValues.U);
            helper.assertTrue(rule.publish(map) != null, "MaterialUnitRecipe fixture failed to publish");
            for (String key : keys) {
                helper.assertTrue(map.minTankSize(key) == 25_000L,
                        "Expected 25,000 mB MaterialUnitRecipe minTankSize for " + key + ", got " + map.minTankSize(key));
            }
            rule.remove();
            for (String key : keys) {
                helper.assertTrue(map.minTankSize(key) == 0L,
                        "Expected symmetric reset to 0 mB after MaterialUnitRecipe removal for " + key);
            }
        } finally {
            RecipeMap.unregister(map);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void rollingAndSawingCastBlocksRespectContentsButNotNames(GameTestHelper helper) {
        var copper = GTMaterialRegistry.get("Copper");
        var block = GTBlocks.getStack(BlockMaterialPrefix.blockSolid, copper);
        helper.assertTrue(!block.isEmpty() && !block.is(Items.COPPER_BLOCK), "Expected the GT cast copper block");
        var anvil = new AnvilMenu(0, TestGameCompat.mockPlayer(helper).getInventory());
        anvil.getSlot(0).set(block.copy());
        anvil.setItemName("Lucky");
        var named = anvil.getSlot(2).getItem().copy();
        var plain = MaterialEquivalence.pureBlockForm(block);
        helper.assertTrue(named.is(block.getItem()) && named.getHoverName().getString().equals("Lucky")
                        && plain != null && plain.equals(MaterialEquivalence.processingBlockForm(named))
                        && MaterialEquivalence.pureBlockForm(named) == null,
                "Anvil naming preserves the processing form but forbids plain substitution");
        var loaded = named.copy();
        var items = new ListTag();
        items.add(NbtCompat.saveItem(new ItemStack(Items.DIAMOND), helper.getLevel().registryAccess()));
        StackData.update(loaded, tag -> tag.put("Items", items));
        assertCastCopperProcessing(helper, "rollingmill_steel", block, named, loaded, 0,
                GTItems.getStack(MaterialPrefix.plateDense, copper));
        assertCastCopperProcessing(helper, "buzzsaw_steel", block, named, loaded, 448,
                GTItems.getStack(MaterialPrefix.plate, copper, 8), GTItems.getStack(MaterialPrefix.dust, copper));
        helper.succeed();
    }

    private static void assertCastCopperProcessing(GameTestHelper helper, String id, ItemStack block, ItemStack named,
            ItemStack loaded, int water, ItemStack... expected) {
        List<FluidAmount> fluids = water == 0 ? List.of() : List.of(FluidAmount.of(Fluids.WATER, water));
        int plainTicks = 0;
        for (var input : List.of(block, named)) {
            var machine = (BasicMachineBlockEntity) place(helper, id);
            // Both machines eject finished stacks into air on the right before serverTick returns.
            helper.getLevel().setBlockAndUpdate(machine.getBlockPos().west(), Blocks.STONE.defaultBlockState());
            var map = machine.recipeMap();
            var row = map.findRecipe(List.of(input), fluids, true, map.itemInputSlots, map.itemOutputSlots);
            helper.assertTrue(row != null && !row.matchesItemInput(0, new ItemStack(Items.COPPER_BLOCK))
                            && map.findRecipe(List.of(loaded), fluids, true, map.itemInputSlots, map.itemOutputSlots) == null,
                    id + " must process the cast block, not a storage block or a block carrying contents");
            var port = BlockCapabilities.itemHandler(machine, Direction.EAST);
            helper.assertTrue(port != null && ItemStack.matches(port.insertItem(0, loaded.copy(), false), loaded)
                            && port.insertItem(0, input.copy(), false).isEmpty(),
                    id + " automation must reject stored contents and accept " + input);
            if (water > 0) {
                var top = BlockCapabilities.fluidHandler(machine, Direction.UP);
                helper.assertTrue(top != null && top.fill(fluids.get(0), GTFluidHandler.FluidAction.EXECUTE) == water,
                        id + " must accept the exact coolant amount");
            }
            var slots = machine.inventory();
            int ticks = 0;
            while (slots.getStackInSlot(machine.inputSlots()).isEmpty() && ticks < 600) {
                machine.doInject(machine.spec().energyTag(), Direction.SOUTH, machine.spec().energyInMax(), 1, true);
                BasicMachineBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
                ticks++;
            }
            helper.assertTrue(slots.getStackInSlot(0).isEmpty() && (water == 0 || machine.getTanksInput()[0].getAmount() == 0),
                    id + " must consume one cast block and " + water + " mB water");
            for (int i = 0; i < expected.length; i++) {
                int slot = machine.inputSlots() + i;
                helper.assertTrue(ItemStack.matches(slots.getStackInSlot(slot), expected[i]),
                        id + " expected " + expected[i] + " in slot " + slot + " for " + input.getHoverName().getString()
                                + ", got " + slots.getStackInSlot(slot) + " after " + ticks + " ticks");
                slots.setStackInSlot(slot, ItemStack.EMPTY);
            }
            if (plainTicks == 0) plainTicks = ticks;
            else helper.assertTrue(ticks == plainTicks, id + " processing time must not depend on the name");
            helper.getLevel().removeBlock(machine.getBlockPos(), false);
        }
    }

    private static void assertRefusedWithoutConsumption(GameTestHelper helper, BasicMachineBlockEntity machine, Recipe row) {
        var map = machine.recipeMap();
        try {
            helper.assertTrue(map.addRecipe(row) == row, "Fixture row was rejected");
            var items = machine.autoIOInventory().items();
            items.setStackInSlot(0, new ItemStack(Items.ECHO_SHARD));
            helper.assertTrue(machine.doInject(machine.spec().energyTag(), null, machine.spec().energyInMax(), 1, true) == 1,
                    "Compressor did not accept its rated energy packet");
            BasicMachineBlockEntity.serverTick(helper.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
            helper.assertTrue(items.getStackInSlot(0).is(Items.ECHO_SHARD) && machine.recipeDetails() == null
                    && machine.inspectionPendingFluids().isEmpty() && machine.inspectionPendingItemCount() == 0,
                    "Machine started a batch that cannot deliver all its products");
        } finally {
            map.removeAll(List.of(row));
        }
    }

    private static BlockEntity place(GameTestHelper helper, String id) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return helper.getLevel().getBlockEntity(pos);
    }
}
