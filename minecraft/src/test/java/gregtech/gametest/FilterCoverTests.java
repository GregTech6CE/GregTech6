package gregtech.gametest;

import static gregtech.gametest.FilterCoverTestSupport.COVER_HOST_GUARDED_TOOLS;
import static gregtech.gametest.FilterCoverTestSupport.INVERTED_KEY;
import static gregtech.gametest.FilterCoverTestSupport.LOGISTICS_GUARDED_TOOLS;
import static gregtech.gametest.FilterCoverTestSupport.LOGISTICS_VALUE_KEY;
import static gregtech.gametest.FilterCoverTestSupport.WILDCARD_KEY;
import static gregtech.gametest.FilterCoverTestSupport.assertToolsNeverBecomeTheFilter;
import static gregtech.gametest.FilterCoverTestSupport.click;
import static gregtech.gametest.FilterCoverTestSupport.coverKey;
import static gregtech.gametest.FilterCoverTestSupport.craft;
import static gregtech.gametest.FilterCoverTestSupport.display;
import static gregtech.gametest.FilterCoverTestSupport.inverted;
import static gregtech.gametest.FilterCoverTestSupport.isFluid;
import static gregtech.gametest.FilterCoverTestSupport.item;
import static gregtech.gametest.FilterCoverTestSupport.logisticsFluid;
import static gregtech.gametest.FilterCoverTestSupport.logisticsItem;
import static gregtech.gametest.FilterCoverTestSupport.mockPlayer;
import static gregtech.gametest.FilterCoverTestSupport.northHit;
import static gregtech.gametest.FilterCoverTestSupport.place;
import static gregtech.gametest.FilterCoverTestSupport.recipe;
import static gregtech.gametest.FilterCoverTestSupport.sameItem;
import static gregtech.gametest.FilterCoverTestSupport.singleDrop;
import static gregtech.gametest.FilterCoverTestSupport.storedFluid;
import static gregtech.gametest.FilterCoverTestSupport.storedItem;
import static gregtech.gametest.FilterCoverTestSupport.useItemOn;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.LogisticsWireBlockEntity;
import gregtech.content.cover.CoverDisplayInfo;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.logistics.LogisticsCoverInteraction;
import gregtech.content.registry.GTTanks;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.content.transport.pipe.item.ItemPipeBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestGameCompat;
import gregtech.testcompat.TestSyncCompat;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Filter cover overwrite, item/fluid matching, tool-guard, pipe sync, logistics bus, and 1×1 reset regressions.
 *
 * <p>GT6 {@code CoverFilterItem}, {@code CoverFilterFluid}, {@code CoverRetrieverItem} and the filtered
 * logistics buses take a template from a right-click: a second, different template replaces the stored
 * filter, tools consumed by the host or cover never become samples, and the 1×1 self-loop recipes return
 * a clean cover.</p>
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FilterCoverTests {

    private FilterCoverTests() {}

    // ── Item filter ─────────────────────────────────────────────────────────────

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void itemFilterOverwritesAndConsumesRepeatClicksOnMachinesAndPipes(GameTestHelper helper) {
        var player = mockPlayer(helper);
        var lookup = helper.getLevel().registryAccess();
        var machinePos = place(helper, 1, 2, "mixer_bronze");
        var pipePos = place(helper, 3, 2, "item_pipe_medium_brass");
        var machine = (BasicMachineBlockEntity) helper.getLevel().getBlockEntity(machinePos);
        var pipe = (ItemPipeBlockEntity) helper.getLevel().getBlockEntity(pipePos);
        helper.assertTrue(machine != null && pipe != null, "the item filter fixture is incomplete");
        helper.assertTrue(
                machine.attachCover(Direction.UP, new ItemStack(item("item_filter")))
                        && pipe.attachCover(Direction.UP, new ItemStack(item("item_filter"))),
                "item_filter did not attach to the machine and the item pipe");

        var water = new ItemStack(Items.WATER_BUCKET);
        var gold = new ItemStack(Items.GOLD_INGOT);

        helper.assertTrue(
                click(player, machinePos, Direction.UP, water),
                "the machine rejected the first item filter click");
        var configured = machine.getCover(Direction.UP).copy();
        helper.assertTrue(
                storedItem(configured, lookup).is(Items.WATER_BUCKET)
                        && !StackData.readOrEmpty(configured).contains(WILDCARD_KEY)
                        && click(player, machinePos, Direction.UP, water)
                        && sameItem(configured, machine.getCover(Direction.UP))
                        && machine.getTanksInput()[0].isEmpty()
                        && player.getMainHandItem().is(Items.WATER_BUCKET),
                "a repeated sample changed the filter or poured the bucket into the machine");

        helper.assertTrue(
                click(player, machinePos, Direction.UP, gold)
                        && storedItem(machine.getCover(Direction.UP), lookup).is(Items.GOLD_INGOT),
                "a different item did not overwrite the machine filter");

        var iron = new ItemStack(Items.IRON_INGOT);
        helper.assertTrue(
                click(player, pipePos, Direction.UP, iron),
                "the item pipe rejected the first item filter click");
        var pipeCover = pipe.getCover(Direction.UP).copy();
        helper.assertTrue(
                storedItem(pipeCover, lookup).is(Items.IRON_INGOT)
                        && click(player, pipePos, Direction.UP, iron)
                        && sameItem(pipeCover, pipe.getCover(Direction.UP)),
                "a repeated sample passed through or changed the pipe filter");
        helper.assertTrue(
                click(player, pipePos, Direction.UP, gold)
                        && storedItem(pipe.getCover(Direction.UP), lookup).is(Items.GOLD_INGOT),
                "a different item did not overwrite the pipe filter");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void itemFilterIgnoresWearAndDataAndRejectsDisplaysAndConsumedTools(GameTestHelper helper) {
        var player = mockPlayer(helper);
        var lookup = helper.getLevel().registryAccess();
        var machinePos = place(helper, 1, 2, "mixer_bronze");
        var pipePos = place(helper, 3, 2, "item_pipe_medium_brass");
        var machine = (BasicMachineBlockEntity) helper.getLevel().getBlockEntity(machinePos);
        var pipe = (ItemPipeBlockEntity) helper.getLevel().getBlockEntity(pipePos);
        helper.assertTrue(machine != null && pipe != null, "the item filter fixture is incomplete");
        helper.assertTrue(
                machine.attachCover(Direction.UP, new ItemStack(item("item_filter")))
                        && pipe.attachCover(Direction.UP, new ItemStack(item("item_filter"))),
                "item_filter did not attach to the machine and the item pipe");

        var sample = new ItemStack(Items.IRON_PICKAXE);
        sample.setDamageValue(3);
        StackData.putInt(sample, "test", 1);
        var worn = new ItemStack(Items.IRON_PICKAXE);
        worn.setDamageValue(7);
        StackData.putInt(worn, "test", 2);
        var plain = new ItemStack(Items.IRON_PICKAXE);
        var other = new ItemStack(Items.STONE_PICKAXE);

        click(player, machinePos, Direction.UP, sample);
        click(player, pipePos, Direction.UP, sample);
        helper.assertTrue(
                machine.coverFilterPermits(Direction.UP, worn)
                        && pipe.coverPermitsItemTraffic(Direction.UP, worn)
                        && !machine.coverFilterPermits(Direction.UP, other)
                        && !pipe.coverPermitsItemTraffic(Direction.UP, other),
                "machine and pipe filters must compare item types, not wear or data");
        helper.assertTrue(
                !CoverUtilityBehaviors.canSetItemFilter(machine.getCover(Direction.UP), worn, lookup)
                        && click(player, machinePos, Direction.UP, worn)
                        && click(player, pipePos, Direction.UP, worn)
                        && sameItem(storedItem(machine.getCover(Direction.UP), lookup), plain)
                        && sameItem(storedItem(pipe.getCover(Direction.UP), lookup), plain),
                "a different wear or data value must not change the stored item type");

        var waterDisplay = display(lookup, Fluids.WATER);
        // The machine still takes the carrier as fluid, but an item filter must never store it.
        click(player, machinePos, Direction.UP, waterDisplay);
        helper.assertTrue(
                storedItem(machine.getCover(Direction.UP), lookup).is(Items.IRON_PICKAXE),
                "the fluid display carrier replaced the machine item filter");
        helper.assertFalse(
                click(player, pipePos, Direction.UP, waterDisplay),
                "the item pipe item filter consumed a fluid display carrier");
        helper.assertTrue(
                storedItem(pipe.getCover(Direction.UP), lookup).is(Items.IRON_PICKAXE),
                "the fluid display carrier replaced the pipe item filter");

        assertToolsNeverBecomeTheFilter(
                helper,
                player,
                machinePos,
                Direction.UP,
                COVER_HOST_GUARDED_TOOLS,
                () -> {
                    machine.removeCover(Direction.UP);
                    machine.attachCover(Direction.UP, new ItemStack(item("item_filter")));
                    CoverUtilityBehaviors.setItemFilter(
                            machine.getCover(Direction.UP), new ItemStack(Items.IRON_INGOT), lookup);
                },
                () -> storedItem(machine.getCover(Direction.UP), lookup));
        assertToolsNeverBecomeTheFilter(
                helper,
                player,
                pipePos,
                Direction.UP,
                COVER_HOST_GUARDED_TOOLS,
                () -> {
                    pipe.removeCover(Direction.UP);
                    pipe.attachCover(Direction.UP, new ItemStack(item("item_filter")));
                    CoverUtilityBehaviors.setItemFilter(
                            pipe.getCover(Direction.UP), new ItemStack(Items.IRON_INGOT), lookup);
                },
                () -> storedItem(pipe.getCover(Direction.UP), lookup));
        for (var allowedTool : List.of(GTToolType.PICKAXE, GTToolType.WIRE_CUTTER)) {
            var toolStack = GTToolHelper.displayTool(allowedTool);
            helper.assertTrue(
                    click(player, machinePos, Direction.UP, toolStack)
                            && storedItem(machine.getCover(Direction.UP), lookup).is(toolStack.getItem()),
                    allowedTool + " was blocked from becoming the machine item filter");
            helper.assertTrue(
                    click(player, pipePos, Direction.UP, toolStack)
                            && storedItem(pipe.getCover(Direction.UP), lookup).is(toolStack.getItem()),
                    allowedTool + " was blocked from becoming the item pipe filter");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void legacyItemFiltersIgnoreWearAndRetainBlacklist(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var pos = place(helper, 2, 2, "item_pipe_medium_brass");
        var pipe = (ItemPipeBlockEntity) level.getBlockEntity(pos);
        var player = mockPlayer(helper);
        var sample = new ItemStack(Items.IRON_PICKAXE);
        sample.setDamageValue(9);
        var saved = NbtCompat.saveWithoutMetadata(pipe, lookup);
        var faces = List.of(Direction.UP, Direction.DOWN);
        for (var face : faces) {
            var legacy = new ItemStack(item("item_filter"));
            StackData.update(legacy, tag -> {
                tag.put(CoverUtilityBehaviors.FILTER_ITEM_KEY, NbtCompat.saveItem(sample, lookup));
                tag.putBoolean(WILDCARD_KEY, face == Direction.UP);
                tag.putBoolean(INVERTED_KEY, true);
            });
            saved.put(coverKey(face), NbtCompat.saveItem(legacy, lookup));
        }
        NbtCompat.loadBlockEntity(pipe, saved, lookup);
        var plain = new ItemStack(Items.IRON_PICKAXE);
        var other = new ItemStack(Items.STONE_PICKAXE);
        for (var face : faces) {
            var cover = pipe.getCover(face);
            helper.assertTrue(
                    !pipe.coverPermitsItemTraffic(face, plain) && pipe.coverPermitsItemTraffic(face, other),
                    "legacy blacklist used wear or ignored its sample on " + face);
            var lines = CoverDisplayInfo.describe(cover, level);
            helper.assertTrue(
                    lines.stream().anyMatch(line -> line.key().equals("tooltip.gt6ce.cover.filter_target")
                                    && line.arguments()[0] instanceof ItemStack target
                                    && sameItem(target, plain))
                            && lines.stream().anyMatch(line -> line.key().equals("tooltip.gt6ce.cover.filter_item_type"))
                            && lines.stream().noneMatch(line -> line.key().equals("tooltip.gt6ce.cover.filter_wildcard")),
                    "the tooltip described an obsolete matching mode on " + face);
            helper.assertTrue(
                    click(player, pos, face, other)
                            && !StackData.readOrEmpty(cover).contains(WILDCARD_KEY)
                            && !pipe.coverPermitsItemTraffic(face, other)
                            && pipe.coverPermitsItemTraffic(face, plain),
                    "a new sample kept the old flag or lost blacklist mode on " + face);
            helper.assertTrue(
                    click(player, pos, face, GTToolHelper.displayTool(GTToolType.SOFT_HAMMER))
                            && inverted(cover)
                            && storedItem(cover, lookup).isEmpty()
                            && pipe.coverPermitsItemTraffic(face, other),
                    "a soft hammer should clear the sample but retain blacklist mode on " + face);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void legacyCoversStackWithFreshFiltersAfterRemoval(GameTestHelper helper) throws CommandSyntaxException {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var oldSample = TagParser.parseTag("{id:\"minecraft:iron_pickaxe\",Count:1b,tag:{Damage:9}}");
        var plain = new ItemStack(Items.IRON_PICKAXE);
        for (String name : List.of("item_filter", "item_retriever_cover")) {
            var pos = place(helper, 2, 2, "item_pipe_medium_brass");
            var pipe = (ItemPipeBlockEntity) level.getBlockEntity(pos);
            var saved = NbtCompat.saveWithoutMetadata(pipe, lookup);
            var fresh = new ItemStack(item(name));
            CoverStackData.putBoolean(fresh, INVERTED_KEY, true);
            CoverStackData.putInt(fresh, "test.marker", 42);
            for (var face : List.of(Direction.UP, Direction.DOWN)) {
                var legacy = fresh.copy();
                StackData.update(legacy, tag -> {
                    tag.put(CoverUtilityBehaviors.FILTER_ITEM_KEY, oldSample.copy());
                    tag.putBoolean(WILDCARD_KEY, face == Direction.UP);
                });
                saved.put(coverKey(face), NbtCompat.saveItem(legacy, lookup));
            }
            NbtCompat.loadBlockEntity(pipe, saved, lookup);
            helper.assertTrue(CoverUtilityBehaviors.setItemFilter(fresh, plain, lookup), "configure fresh " + name);

            var player = mockPlayer(helper);
            player.getAbilities().instabuild = false;
            var before = pipe.getCover(Direction.UP).copy();
            helper.assertTrue(click(player, pos, Direction.UP, plain) && sameItem(before, pipe.getCover(Direction.UP)),
                    "a repeat click rewrote the legacy " + name);
            player.getInventory().setItem(1, fresh.copy());
            helper.assertTrue(click(player, pos, Direction.UP, GTToolHelper.displayTool(GTToolType.CROWBAR))
                            && player.getInventory().getItem(1).getCount() == 2,
                    "the crowbar did not stack the legacy " + name + " with the fresh one");

            level.destroyBlock(pos, true);
            var drop = singleDrop(helper, pos, item(name), "the untouched lower cover");
            helper.assertTrue(sameItem(drop, fresh), "breaking the pipe did not normalize the legacy " + name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void itemRetrieverCoverOverwritesWithoutWildcard(GameTestHelper helper) {
        var player = mockPlayer(helper);
        var lookup = helper.getLevel().registryAccess();
        var pipePos = place(helper, 1, 2, "item_pipe_medium_brass");
        var pipe = (ItemPipeBlockEntity) helper.getLevel().getBlockEntity(pipePos);
        helper.assertTrue(pipe != null, "the item retriever fixture is missing its pipe");
        helper.assertTrue(
                pipe.attachCover(Direction.UP, new ItemStack(item("item_retriever_cover"))),
                "item_retriever_cover did not attach to the item pipe");

        var iron = new ItemStack(Items.IRON_INGOT);
        helper.assertTrue(
                click(player, pipePos, Direction.UP, iron)
                        && click(player, pipePos, Direction.UP, iron)
                        && storedItem(pipe.getCover(Direction.UP), lookup).is(Items.IRON_INGOT)
                        && !StackData.readOrEmpty(pipe.getCover(Direction.UP)).contains(WILDCARD_KEY),
                "the retriever should handle repeated samples without a wildcard");

        click(player, pipePos, Direction.UP, new ItemStack(Items.DIAMOND));
        helper.assertTrue(
                storedItem(pipe.getCover(Direction.UP), lookup).is(Items.DIAMOND),
                "a different item did not overwrite the retriever filter");

        helper.assertFalse(
                click(player, pipePos, Direction.UP, display(lookup, Fluids.WATER)),
                "the retriever consumed a fluid display carrier");
        helper.assertTrue(
                storedItem(pipe.getCover(Direction.UP), lookup).is(Items.DIAMOND),
                "the fluid display carrier replaced the retriever filter");

        assertToolsNeverBecomeTheFilter(
                helper,
                player,
                pipePos,
                Direction.UP,
                COVER_HOST_GUARDED_TOOLS,
                () -> {
                    pipe.removeCover(Direction.UP);
                    pipe.attachCover(Direction.UP, new ItemStack(item("item_retriever_cover")));
                    CoverUtilityBehaviors.setItemFilter(
                            pipe.getCover(Direction.UP), new ItemStack(Items.IRON_INGOT), lookup);
                },
                () -> storedItem(pipe.getCover(Direction.UP), lookup));
        for (var allowedTool : List.of(GTToolType.PICKAXE, GTToolType.WIRE_CUTTER)) {
            var toolStack = GTToolHelper.displayTool(allowedTool);
            helper.assertTrue(
                    click(player, pipePos, Direction.UP, toolStack)
                            && storedItem(pipe.getCover(Direction.UP), lookup).is(toolStack.getItem()),
                    allowedTool + " was blocked from becoming the retriever filter");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void retrieverMatchesItemTypeAndPreservesTheExtractedStack(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "item_pipe_medium_brass");
        var pipe = (ItemPipeBlockEntity) level.getBlockEntity(pos);
        var sample = new ItemStack(Items.IRON_PICKAXE);
        sample.setDamageValue(8);
        StackData.putInt(sample, "test", 1);
        helper.assertTrue(
                pipe.attachCover(Direction.UP, new ItemStack(item("item_retriever_cover")))
                        && click(mockPlayer(helper), pos, Direction.UP, sample)
                        && sameItem(storedItem(pipe.getCover(Direction.UP), level.registryAccess()),
                                new ItemStack(Items.IRON_PICKAXE)),
                "the retriever did not store just the item type");

        level.setBlockAndUpdate(pos.above(), Blocks.CHEST.defaultBlockState());
        var chest = (Container) level.getBlockEntity(pos.above());
        var worn = new ItemStack(Items.IRON_PICKAXE);
        worn.setDamageValue(27);
        StackData.putInt(worn, "test", 2);
        chest.setItem(0, new ItemStack(Items.STONE_PICKAXE));
        chest.setItem(1, worn.copy());
        helper.succeedWhen(() -> {
            helper.assertTrue(chest.getItem(0).is(Items.STONE_PICKAXE) && chest.getItem(1).isEmpty(),
                    "the retriever should pull only the selected item type");
            helper.assertTrue(sameItem(pipe.getStackInSlot(0), worn),
                    "the retrieved item lost its original wear or data");
        });
    }

    // ── Fluid filter ────────────────────────────────────────────────────────────

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void cannerFilterOnlyGatesNewInputsAfterReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var pos = place(helper, 2, 2, "canner_galvanized_steel");
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var water = FluidAmount.of(Fluids.WATER, 375);
        machine.getTanksInput()[0].setFluid(water);
        var tag = NbtCompat.saveWithoutMetadata(machine, lookup);
        NbtCompat.loadBlockEntity(machine, tag, lookup);
        helper.assertTrue(machine.attachCover(Direction.UP, new ItemStack(item("fluid_filter"))), "attach filter");
        level.setBlockAndUpdate(pos.above(), GTTanks.DRUM_BRONZE.get().defaultBlockState());
        var source = BlockCapabilities.fluidHandler(level, pos.above(), Direction.DOWN);
        helper.assertTrue(source.fill(water, FluidAction.EXECUTE) == 375, "prime source");
        tickCanner(machine);
        var inventory = machine.autoIOInventory();
        helper.assertTrue(water.equals(machine.getFluidInTank(0)) && water.equals(inventory.inputFluids().get(0))
                        && water.equals(source.getFluidInTank(0)),
                "A closed filter must not hide existing input from recipes or admit a new transfer");
        machine.clickFilterCover(Direction.UP, new ItemStack(Items.WATER_BUCKET));
        tickCanner(machine);
        tickCanner(machine);
        helper.assertTrue(water.withAmount(750).equals(inventory.inputFluids().get(0))
                        && source.getFluidInTank(0).isEmpty(),
                "Reopening the filter should add only the new transfer");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void cannerChecksBothFacesBeforeMovingWater(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "canner_galvanized_steel");
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var faces = List.of(Direction.UP, Direction.DOWN);
        for (var face : faces)
            level.setBlockAndUpdate(pos.relative(face), GTTanks.DRUM_BRONZE.get().defaultBlockState());
        var source = BlockCapabilities.fluidHandler(level, pos.above(), Direction.DOWN);
        var water = FluidAmount.of(Fluids.WATER, 250);
        helper.assertTrue(source.fill(water, FluidAction.EXECUTE) == 250, "prime source");
        helper.assertTrue(machine.attachCover(Direction.UP, new ItemStack(item("compact_electric_pump_lv"))), "pump");
        tickCanner(machine);
        helper.assertTrue(source.getFluidInTank(0).amount() == 250 && machine.getTanksInput()[0].isEmpty(),
                "outward pump blocks automatic intake");
        machine.removeCover(Direction.UP);

        helper.assertTrue(machine.getTanksOutput()[0].fill(water, FluidAction.EXECUTE) == 250, "prime output");
        for (var face : faces)
            helper.assertTrue(machine.attachCover(face, new ItemStack(item("fluid_filter"))), "filter on " + face);
        checkCanner(helper, machine, "empty whitelist", 0, 0);
        for (var face : faces) machine.clickFilterCover(face, new ItemStack(Items.LAVA_BUCKET));
        checkCanner(helper, machine, "lava whitelist", 0, 0);
        for (var face : faces) {
            machine.clickFilterCover(face, new ItemStack(Items.WATER_BUCKET));
            machine.configureFilterCover(face, CoverUtilityBehaviors.FilterAction.TOGGLE_MODE);
        }
        checkCanner(helper, machine, "water blacklist", 0, 0);
        for (var face : faces) machine.configureFilterCover(face, CoverUtilityBehaviors.FilterAction.TOGGLE_MODE);

        var player = mockPlayer(helper);
        for (boolean enabled : new boolean[] {false, true}) {
            for (var face : faces) {
                player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.MONKEY_WRENCH));
                machine.useMachineTool(player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
            }
            checkCanner(helper, machine, "water whitelist, automatic=" + enabled, 250, enabled ? 250 : 0);
        }
        helper.succeed();
    }

    private static void tickCanner(BasicMachineBlockEntity machine) {
        machine.doInject(machine.spec().energyTag(), null, machine.spec().energyInMax(), 1, true);
        BasicMachineBlockEntity.serverTick(machine.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
    }

    private static void checkCanner(GameTestHelper helper, BasicMachineBlockEntity machine,
            String mode, int passive, int moved) {
        var level = helper.getLevel();
        var pos = machine.getBlockPos();
        var input = BlockCapabilities.fluidHandler(level, pos, Direction.UP);
        var output = BlockCapabilities.fluidHandler(level, pos, Direction.DOWN);
        var water = FluidAmount.of(Fluids.WATER, 250);
        helper.assertTrue(input.fill(water, FluidAction.SIMULATE) == passive
                && output.drain(water, FluidAction.SIMULATE).amount() == passive, mode + " sided access");
        helper.assertTrue(machine.fill(water, FluidAction.SIMULATE) == 250
                && machine.drain(water, FluidAction.SIMULATE).amount() == 250, mode + " internal access");
        tickCanner(machine);
        var source = BlockCapabilities.fluidHandler(level, pos.above(), Direction.DOWN);
        var sink = BlockCapabilities.fluidHandler(level, pos.below(), Direction.UP);
        helper.assertTrue(source.getFluidInTank(0).amount() == 250 - moved
                && machine.getTanksInput()[0].getAmount() == moved, mode + " auto input");
        helper.assertTrue(machine.getTanksOutput()[0].getAmount() == 250 - moved
                && sink.getFluidInTank(0).amount() == moved, mode + " auto output");
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 100)
    public static void fluidFilterOverwritesOnPipesAndMachines(GameTestHelper helper) {
        var player = mockPlayer(helper);
        var lookup = helper.getLevel().registryAccess();
        var pipe = FluidNetworkTests.pipe(helper, 1, "pipe_large_steel", Direction.UP, Direction.DOWN);
        var pipePos = pipe.getBlockPos();
        var sink = FluidNetworkTests.drum(helper, pipePos.below());
        var machinePos = place(helper, 3, 2, "mixer_bronze");
        var machine = (BasicMachineBlockEntity) helper.getLevel().getBlockEntity(machinePos);
        helper.assertTrue(sink != null && machine != null, "the fluid filter fixture is incomplete");
        helper.assertTrue(
                pipe.attachCover(Direction.UP, new ItemStack(item("fluid_filter")))
                        && machine.attachCover(Direction.UP, new ItemStack(item("fluid_filter"))),
                "fluid_filter did not attach to the fluid pipe and the machine");

        var water = new ItemStack(Items.WATER_BUCKET);
        var lava = new ItemStack(Items.LAVA_BUCKET);
        var lavaDisplay = display(lookup, Fluids.LAVA);

        helper.assertTrue(
                click(player, pipePos, Direction.UP, water),
                "the fluid pipe rejected the first fluid filter click");
        helper.assertTrue(
                isFluid(storedFluid(pipe.getCover(Direction.UP), lookup), Fluids.WATER),
                "the fluid pipe did not store the water sample");
        var inlet = BlockCapabilities.fluidHandler(pipe, Direction.UP);
        var bucket = FluidAmount.of(Fluids.WATER, 1000);
        helper.assertTrue(inlet != null && inlet.fill(bucket, FluidAction.SIMULATE) == 1000
                        && sink.getFluidInTank(0).isEmpty(),
                "the matching filter must let water through without pouring the sample");
        helper.assertTrue(click(player, pipePos, Direction.UP, water)
                        && player.getMainHandItem().is(Items.WATER_BUCKET) && sink.getFluidInTank(0).isEmpty(),
                "a repeated water sample must be intercepted even when the block is used directly");

        click(player, pipePos, Direction.UP, lava);
        helper.assertTrue(
                isFluid(storedFluid(pipe.getCover(Direction.UP), lookup), Fluids.LAVA),
                "a lava bucket did not overwrite the pipe filter");
        helper.assertTrue(inlet.fill(bucket, FluidAction.EXECUTE) == 0 && sink.getFluidInTank(0).isEmpty(),
                "overwriting the filter must block water without delivering either sample");

        // Repeating the same fluid leaves the filter unchanged and still blocks pouring into the pipe.
        helper.assertTrue(click(player, pipePos, Direction.UP, lavaDisplay) && sink.getFluidInTank(0).isEmpty(),
                "a creative tank matching the lava sample must not pour through the filter");
        helper.assertTrue(isFluid(storedFluid(pipe.getCover(Direction.UP), lookup), Fluids.LAVA),
                "a repeated lava click changed the pipe filter");

        var saved = NbtCompat.saveWithoutMetadata(pipe, lookup);
        helper.assertTrue(
                saved.contains(coverKey(Direction.UP)), "the pipe snapshot dropped its cover");
        helper.assertTrue(
                isFluid(storedFluid(NbtCompat.readItem(saved.getCompound(coverKey(Direction.UP)), lookup), lookup),
                        Fluids.LAVA),
                "the pipe filter did not survive saveWithoutMetadata");

        helper.assertTrue(
                click(player, machinePos, Direction.UP, water),
                "the machine rejected the first fluid filter click");
        helper.assertTrue(
                isFluid(storedFluid(machine.getCover(Direction.UP), lookup), Fluids.WATER),
                "the machine did not store the water sample");

        click(player, machinePos, Direction.UP, lava);
        helper.assertTrue(
                isFluid(storedFluid(machine.getCover(Direction.UP), lookup), Fluids.LAVA),
                "a lava bucket did not overwrite the machine filter");
        helper.assertTrue(
                machine.getTanksInput()[0].isEmpty(), "the lava sample leaked into the machine input tank");

        // As on the pipe, the repeated sample only leaves the filter alone.
        click(player, machinePos, Direction.UP, lavaDisplay);
        helper.assertTrue(
                isFluid(storedFluid(machine.getCover(Direction.UP), lookup), Fluids.LAVA),
                "a repeated lava click changed the machine filter");

        var update = NbtCompat.getUpdateTag(machine, lookup);
        helper.assertTrue(
                update.contains(coverKey(Direction.UP)), "the machine update tag dropped its cover");
        helper.assertTrue(
                isFluid(storedFluid(NbtCompat.readItem(update.getCompound(coverKey(Direction.UP)), lookup), lookup),
                        Fluids.LAVA),
                "the machine filter did not survive getUpdateTag");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void itemPipeSyncClearsTheLastCoverWithoutSendingInventory(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var pos = place(helper, 1, 2, "item_pipe_medium_brass");
        var pipe = (ItemPipeBlockEntity) helper.getLevel().getBlockEntity(pos);
        var replica = new ItemPipeBlockEntity(pos, pipe.getBlockState());
        pipe.insertItem(0, new ItemStack(Items.GOLD_INGOT), false);
        helper.assertTrue(pipe.attachCover(Direction.UP, new ItemStack(item("item_filter")))
                        && pipe.clickFilterCover(Direction.UP, new ItemStack(Items.IRON_INGOT)),
                "the item pipe stores a filter and a separate inventory stack");

        var snapshot = NbtCompat.getUpdateTag(pipe, lookup);
        helper.assertFalse(snapshot.contains("gt.items") || snapshot.contains("gt.disabled_inputs")
                        || snapshot.contains("gt.disabled_outputs"),
                "the item pipe sends no inventory or disabled IO fields");
        TestSyncCompat.handleUpdateTag(replica, snapshot, lookup);
        helper.assertTrue(storedItem(replica.getCover(Direction.UP), lookup).is(Items.IRON_INGOT),
                "the chunk snapshot applies the filter");
        helper.assertTrue(replica.getStackInSlot(0).isEmpty(), "the chunk snapshot omits the server inventory");

        pipe.removeCover(Direction.UP);
        var packet = pipe.getUpdatePacket();
        helper.assertTrue(packet.getTag() != null, "an empty cover snapshot survives packet creation");
        TestSyncCompat.onDataPacket(replica, packet, lookup);
        helper.assertTrue(replica.getCover(Direction.UP).isEmpty(), "the update clears the last cover");
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 100)
    public static void fluidPipeChunkAndPacketSyncApplyFlowAndCoverState(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var pipe = FluidNetworkTests.pipe(helper, 1, "pipe_medium_steel", Direction.UP, Direction.DOWN);
        var sink = FluidNetworkTests.drum(helper, pipe.getBlockPos().below());
        var replica = new FluidPipeBlockEntity(pipe.getBlockPos(), pipe.getBlockState());
        var water = FluidAmount.of(Fluids.WATER, 80);
        helper.assertTrue(pipe.fill(water, FluidAction.EXECUTE) == 80 && sink.getFluidInTank(0).equals(water)
                        && pipe.attachCover(Direction.UP, new ItemStack(item("fluid_filter"))),
                "the pipe delivered water and now has a filter");
        var snapshot = NbtCompat.getUpdateTag(pipe, lookup);
        TestSyncCompat.handleUpdateTag(replica, snapshot, lookup);
        helper.assertTrue(!snapshot.contains("gt.tank.0") && replica.progressValue(null) == 80
                        && !replica.getCover(Direction.UP).isEmpty(),
                "the chunk snapshot applies throughput and cover without inventing stored fluid");

        pipe.removeCover(Direction.UP);
        helper.assertTrue(pipe.fill(water, FluidAction.EXECUTE) == 80, "the uncovered pipe delivers another 80 mB");
        var packet = pipe.getUpdatePacket();
        TestSyncCompat.onDataPacket(replica, packet, lookup);
        helper.assertTrue(replica.progressValue(null) == 160 && replica.getFluidInTank(0).isEmpty()
                        && replica.getCover(Direction.UP).isEmpty() && sink.getFluidInTank(0).amount() == 160,
                "the incremental update changes throughput and clears the cover, not the receiver");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void fluidPipeCoverChangesInvalidateTheSidedCapability(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 1, 2, "pipe_medium_steel");
        var pipe = (FluidPipeBlockEntity) level.getBlockEntity(pos);
        var side = Direction.UP;
//? if >=1.21.1 {
        /*var cache = net.neoforged.neoforge.capabilities.BlockCapabilityCache.create(
                net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, level, pos, side);
        var before = cache.getCapability();
        helper.assertTrue(before != null, "the pipe provides a sided capability");
*///?} else {
        var cap = net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER;
        var before = pipe.getCapability(cap, side);
        var otherSide = pipe.getCapability(cap, Direction.DOWN);
        helper.assertTrue(before.isPresent() && otherSide.isPresent(), "the pipe provides sided capabilities");
//?}
        helper.assertTrue(pipe.attachCover(side, new ItemStack(item("fluid_filter"))), "the filter attaches to the pipe");
//? if >=1.21.1 {
        /*var covered = cache.getCapability();
        helper.assertTrue(covered != null && covered != before, "the NeoForge block cache refreshed the covered face");
*///?} else {
        var covered = pipe.getCapability(cap, side);
        helper.assertTrue(!before.isPresent() && covered.isPresent(), "Forge replaces the covered face's handle");
        helper.assertTrue(otherSide.isPresent(), "the other side's handle stays usable");
//?}
        pipe.removeCover(side);
//? if >=1.21.1 {
        /*var uncovered = cache.getCapability();
        helper.assertTrue(uncovered != null && uncovered != covered, "the NeoForge block cache refreshed the uncovered face");
*///?} else {
        helper.assertTrue(!covered.isPresent() && pipe.getCapability(cap, side).isPresent(),
                "Forge also replaces the handle after cover removal");
//?}
        helper.succeed();
    }

    // ── Filtered logistics buses ────────────────────────────────────────────────

    @GameTest(template = "test_empty")
    public static void cutterSelectsBusQuotaOrWireConnection(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "logistics_wire");
        var wire = (LogisticsWireBlockEntity) level.getBlockEntity(pos);
        var covers = wire.logisticsCovers();
        var player = TestGameCompat.serverPlayer(level, "cutter-grid", GameType.SURVIVAL);
        try {
            var hand = InteractionHand.MAIN_HAND;
            var cutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
            player.setItemInHand(hand, cutter);
            var bus = new ItemStack(item("filtered_logistics_import_bus_item"));
            var west = northHit(pos, .125, .5);
            helper.assertFalse(CoverPlacement.coverGrid(level, pos, player), "a bare wire uses its connection grid");
            helper.assertTrue(covers.attach(Direction.WEST, bus) && CoverPlacement.coverGrid(level, pos, player),
                    "the cutter must see a side bus");
            int wear = cutter.getDamageValue();
            helper.assertTrue(player.gameMode.useItemOn(player, level, cutter, hand, west).consumesAction()
                            && LogisticsCoverInteraction.targetStackSize(covers.get(Direction.WEST)) == 1
                            && !wire.canLogistics(Direction.WEST) && cutter.getDamageValue() == wear + 1,
                    "an edge click must adjust the side bus once, not connect its face");
            helper.assertTrue(covers.attach(Direction.NORTH, bus)
                            && covers.attach(Direction.SOUTH, new ItemStack(item("filtered_logistics_import_bus_fluid")))
                            && CoverPlacement.quotaFaces(level, pos) == (1 << Direction.WEST.ordinal() | 1 << Direction.NORTH.ordinal()),
                    "only buses with a target stack size should show quota markers");
            player.gameMode.useItemOn(player, level, cutter, hand, west);
            helper.assertTrue(click(player, west, cutter)
                            && LogisticsCoverInteraction.targetStackSize(covers.get(Direction.WEST)) == 3
                            && LogisticsCoverInteraction.targetStackSize(covers.get(Direction.NORTH)) == 0,
                    "event and direct clicks must ignore the front bus when aiming west");
            wear = cutter.getDamageValue();
            player.gameMode.useItemOn(player, level, cutter, hand, northHit(pos, .875, .875));
            helper.assertTrue(!wire.canLogistics(Direction.SOUTH) && cutter.getDamageValue() == wear,
                    "the non-adjustable rear bus still blocks reconnection without charging the cutter");
            var east = northHit(pos, .875, .5);
            helper.assertTrue(player.gameMode.useItemOn(player, level, cutter, hand, east).consumesAction()
                            && wire.canLogistics(Direction.EAST)
                            && click(player, east, cutter) && !wire.canLogistics(Direction.EAST)
                            && LogisticsCoverInteraction.targetStackSize(covers.get(Direction.NORTH)) == 0,
                    "an empty edge must still open and close the wire instead of changing the front quota");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void logisticsFilteredBusesOverwriteFiltersAndIgnoreTools(GameTestHelper helper) {
        var player = mockPlayer(helper);
        var lookup = helper.getLevel().registryAccess();
        var itemWirePos = place(helper, 1, 2, "logistics_wire");
        var fluidWirePos = place(helper, 3, 2, "logistics_wire");
        var itemWire = (LogisticsWireBlockEntity) helper.getLevel().getBlockEntity(itemWirePos);
        var fluidWire = (LogisticsWireBlockEntity) helper.getLevel().getBlockEntity(fluidWirePos);
        helper.assertTrue(itemWire != null && fluidWire != null, "the logistics fixture is incomplete");
        helper.assertTrue(
                itemWire
                                .logisticsCovers()
                                .attach(Direction.UP, new ItemStack(item("filtered_logistics_import_bus_item")))
                        && fluidWire
                                .logisticsCovers()
                                .attach(Direction.UP, new ItemStack(item("filtered_logistics_import_bus_fluid"))),
                "the filtered logistics buses did not attach");

        click(player, itemWirePos, Direction.UP, new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(
                logisticsItem(itemWire, Direction.UP, lookup).is(Items.IRON_INGOT),
                "the filtered item bus did not store the iron filter");
        click(player, itemWirePos, Direction.UP, new ItemStack(Items.GOLD_INGOT));
        helper.assertTrue(
                logisticsItem(itemWire, Direction.UP, lookup).is(Items.GOLD_INGOT),
                "a different item did not overwrite the bus filter");

        helper.assertFalse(
                click(player, itemWirePos, Direction.UP, display(lookup, Fluids.WATER)),
                "the filtered item bus consumed a fluid display carrier");
        helper.assertTrue(
                logisticsItem(itemWire, Direction.UP, lookup).is(Items.GOLD_INGOT),
                "the fluid display carrier replaced the bus filter");

        assertToolsNeverBecomeTheFilter(
                helper,
                player,
                itemWirePos,
                Direction.UP,
                LOGISTICS_GUARDED_TOOLS,
                () -> {
                    itemWire.logisticsCovers().remove(Direction.UP);
                    itemWire.logisticsCovers()
                            .attach(Direction.UP, new ItemStack(item("filtered_logistics_import_bus_item")));
                    LogisticsCoverInteraction.setItemFilter(
                            itemWire.logisticsCovers(), Direction.UP, new ItemStack(Items.IRON_INGOT));
                },
                () -> logisticsItem(itemWire, Direction.UP, lookup));
        var pickaxe = GTToolHelper.displayTool(GTToolType.PICKAXE);
        helper.assertTrue(
                click(player, itemWirePos, Direction.UP, pickaxe)
                        && logisticsItem(itemWire, Direction.UP, lookup).is(pickaxe.getItem()),
                "non-consumed GT pickaxe was blocked from becoming the logistics bus filter");

        click(player, fluidWirePos, Direction.UP, new ItemStack(Items.WATER_BUCKET));
        helper.assertTrue(
                isFluid(logisticsFluid(fluidWire, Direction.UP, lookup), Fluids.WATER),
                "the filtered fluid bus did not store the water sample");
        click(player, fluidWirePos, Direction.UP, new ItemStack(Items.LAVA_BUCKET));
        helper.assertTrue(
                isFluid(logisticsFluid(fluidWire, Direction.UP, lookup), Fluids.LAVA),
                "a lava bucket did not overwrite the fluid bus filter");
        click(player, fluidWirePos, Direction.UP, display(lookup, Fluids.LAVA));
        helper.assertTrue(
                isFluid(logisticsFluid(fluidWire, Direction.UP, lookup), Fluids.LAVA),
                "a repeated lava click changed the fluid bus filter");
        helper.succeed();
    }

    // ── 1×1 reset recipes ───────────────────────────────────────────────────────

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void craftingGridResetClearsCoverData(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var iron = new ItemStack(Items.IRON_INGOT);
        var water = FluidAmount.of(Fluids.WATER, 1000);

        for (String path : List.of("item_filter", "fluid_filter", "item_retriever_cover")) {
            var cover = new ItemStack(item(path));
            if (path.equals("fluid_filter")) {
                helper.assertTrue(
                        CoverUtilityBehaviors.setFluidFilter(cover, water, lookup),
                        "the fluid filter fixture did not store its sample");
            } else {
                helper.assertTrue(
                        CoverUtilityBehaviors.setItemFilter(cover, iron, lookup),
                        path + " fixture did not store its item filter");
                CoverStackData.putBoolean(cover, WILDCARD_KEY, true);
            }
            CoverStackData.putBoolean(cover, INVERTED_KEY, true);
            helper.assertTrue(StackData.hasAnyData(cover), path + " fixture carries no cover data");

            var reset = recipe(helper, "logistics/" + path + "_reset");
            helper.assertTrue(
                    reset.getType() == RecipeType.CRAFTING, path + "_reset is not a crafting recipe");
            var result = craft(helper, reset, cover);
            helper.assertFalse(result.isEmpty(), path + "_reset assembled nothing");
            helper.assertTrue(
                    result.is(item(path)) && result.getCount() == 1, path + "_reset returned " + result);
            helper.assertFalse(
                    StackData.hasAnyData(result),
                    path + "_reset kept cover data: " + StackData.read(result));
            helper.assertTrue(
                    sameItem(result, new ItemStack(item(path))),
                    path + "_reset does not stack with a fresh cover");
        }

        // The cycle recipe that yields the filtered item bus still resolves from a configured export bus.
        var exportBus = new ItemStack(item("filtered_logistics_export_bus_item"));
        helper.assertTrue(
                CoverUtilityBehaviors.setItemFilter(exportBus, iron, lookup),
                "the export bus fixture did not store its item filter");
        CoverStackData.putInt(exportBus, LOGISTICS_VALUE_KEY, 7);
        var cycle = recipe(helper, "logistics/logistics_cycle_item_import");
        helper.assertTrue(
                cycle.getType() == RecipeType.CRAFTING, "the item import cycle is not a crafting recipe");
        var cycled = craft(helper, cycle, exportBus);
        helper.assertTrue(
                cycled.is(item("filtered_logistics_import_bus_item")) && cycled.getCount() == 1,
                "the item import cycle did not resolve from a configured export bus");
        helper.assertFalse(
                StackData.hasAnyData(cycled), "the item import cycle kept the export bus data");
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 100)
    public static void renamedCoversAndCoverSampleUseItemOnPath(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();

        // Renamed covers carry custom name data without gt.cover.inverted custom data; reading state must not throw.
        for (String path : List.of("item_filter", "fluid_filter", "item_retriever_cover")) {
            var renamed = new ItemStack(item(path));
            gregtech.bridge.platform.Mc.setCustomName(renamed, net.minecraft.network.chat.Component.literal("Renamed"));
            helper.assertFalse(
                    gregtech.content.cover.MachineCoverSpec.inverted(renamed),
                    path + " with only custom name resolved as inverted");
            helper.assertFalse(
                    gregtech.content.cover.MachineCoverSpec.strong(renamed),
                    path + " with only custom name resolved as strong");
        }

        var wirePos = place(helper, 1, 2, "logistics_wire");
        var machinePos = place(helper, 3, 2, "mixer_bronze");
        var itemPipePos = place(helper, 5, 2, "item_pipe_medium_brass");
        var fluidPipe = FluidNetworkTests.pipe(helper, 1, 4, "pipe_large_steel", Direction.UP, Direction.DOWN);
        var fluidPipePos = fluidPipe.getBlockPos();
        var sink = FluidNetworkTests.drum(helper, fluidPipePos.below());
        var wire = (LogisticsWireBlockEntity) level.getBlockEntity(wirePos);
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(machinePos);
        var itemPipe = (ItemPipeBlockEntity) level.getBlockEntity(itemPipePos);
        helper.assertTrue(
                wire != null && machine != null && itemPipe != null && sink != null,
                "the useItemOn fixture is incomplete");
        helper.assertTrue(
                wire.logisticsCovers().attach(Direction.UP, new ItemStack(item("filtered_logistics_import_bus_item")))
                        && machine.attachCover(Direction.UP, new ItemStack(item("item_filter")))
                        && itemPipe.attachCover(Direction.UP, new ItemStack(item("item_filter")))
                        && fluidPipe.attachCover(Direction.UP, new ItemStack(item("fluid_filter"))),
                "failed to attach covers for useItemOn fixture");

        var player = TestGameCompat.serverPlayer(
                level, "filter-cover-test", net.minecraft.world.level.GameType.SURVIVAL);
        try {
            player.setShiftKeyDown(false);
            player.initInventoryMenu();

            // Standing clicks with items that double as covers (repeater, redstone torch) must configure templates.
            for (var sample : List.of(Items.REPEATER, Items.REDSTONE_TORCH)) {
                var stack = new ItemStack(sample);
                helper.assertTrue(
                        useItemOn(player, wirePos, Direction.UP, stack.copy()).consumesAction()
                                && logisticsItem(wire, Direction.UP, lookup).is(sample),
                        "filtered logistics bus rejected cover-capable item " + sample);
                helper.assertTrue(
                        useItemOn(player, machinePos, Direction.UP, stack.copy()).consumesAction()
                                && storedItem(machine.getCover(Direction.UP), lookup).is(sample),
                        "machine item_filter rejected cover-capable item " + sample);
                helper.assertTrue(
                        useItemOn(player, itemPipePos, Direction.UP, stack.copy()).consumesAction()
                                && storedItem(itemPipe.getCover(Direction.UP), lookup).is(sample),
                        "item pipe item_filter rejected cover-capable item " + sample);
            }

            // Repeating the same fluid container on fluid_filter keeps intercepting consistently without pouring.
            var waterBucket = new ItemStack(Items.WATER_BUCKET);
            helper.assertTrue(
                    useItemOn(player, fluidPipePos, Direction.UP, waterBucket).consumesAction()
                            && isFluid(storedFluid(fluidPipe.getCover(Direction.UP), lookup), Fluids.WATER)
                            && sink.getFluidInTank(0).isEmpty() && player.getMainHandItem().is(Items.WATER_BUCKET),
                    "first water bucket click did not store sample cleanly");
            helper.assertTrue(
                    useItemOn(player, fluidPipePos, Direction.UP, waterBucket).consumesAction()
                            && isFluid(storedFluid(fluidPipe.getCover(Direction.UP), lookup), Fluids.WATER)
                            && sink.getFluidInTank(0).isEmpty()
                            && player.getMainHandItem().is(Items.WATER_BUCKET),
                    "repeated water bucket click leaked into the pipe behind fluid_filter");
            var water = FluidAmount.of(Fluids.WATER, 1000);
            var inlet = BlockCapabilities.fluidHandler(fluidPipe, Direction.UP);
            helper.assertTrue(inlet != null && inlet.fill(water, FluidAction.EXECUTE) == 1000
                            && sink.getFluidInTank(0).equals(water),
                    "the matching filter must still pass an actual transfer to the drum");
        } finally {
            player.discard();
        }
        helper.succeed();
    }
}
