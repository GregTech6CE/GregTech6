package gregtech.gametest;

import gregtech.engine.fluid.GTFluidHandler;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.block.misc.AutoHammerBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.HopperBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.content.transport.pipe.item.ItemPipeBlockEntity;
import gregtech.content.blockentity.machine.LogisticsWireBlockEntity;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import gregtech.content.cover.ComponentCoverEvents;
import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverDisplayInfo;
import gregtech.content.cover.CoverDrops;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.logistics.LogisticsCoverInteraction;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTTanks;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.EventBusBridge;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestGameCompat;
import gregtech.testcompat.TestRecipeCompat;
import gregtech.testcompat.TestSyncCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Filter cover overwrite, item type matching, tool-guard, reset and drop regressions.
 *
 * <p>GT6 {@code CoverFilterItem}, {@code CoverFilterFluid}, {@code CoverRetrieverItem} and the filtered
 * logistics buses take a template from a right-click: a second, different template replaces the stored
 * filter, tools consumed by the host or cover never become samples,
 * the 1×1 self-loop recipes return a clean cover, and a broken host drops the same detached stack a
 * crowbar returns.</p>
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FilterCoverTests {

    private static final String WILDCARD_KEY = "gt.filter.wildcard";
    private static final String INVERTED_KEY = "gt.cover.inverted";
    private static final String LOGISTICS_VALUE_KEY = "gt.logistics.value";

    /** Tools consumed by filter covers or machine/pipe hosts that must never become the filter template. */
    private static final List<GTToolType> COVER_HOST_GUARDED_TOOLS = List.of(
            GTToolType.SOFT_HAMMER,
            GTToolType.SCREWDRIVER,
            GTToolType.MAGNIFYING_GLASS,
            GTToolType.CROWBAR,
            GTToolType.WRENCH);

    /** Tools consumed by logistics buses or logistics wires that must never become the filter template. */
    private static final List<GTToolType> LOGISTICS_GUARDED_TOOLS = List.of(
            GTToolType.SOFT_HAMMER,
            GTToolType.SCREWDRIVER,
            GTToolType.MAGNIFYING_GLASS,
            GTToolType.CROWBAR,
            GTToolType.WIRE_CUTTER);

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

    // ── Broken hosts ────────────────────────────────────────────────────────────

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void machineShellDataFollowsThePlacementPolicy(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        for (var path : List.of(
                "advanced_crafting_table", "dust_funnel", "anvil_bronze", "filter_items_fluids",
                "mixer_bronze", "bathing_pot_wood", "hopper_bronze", "zpm_discharger_advanced",
                "drum_steel", "logistics_tank", "small_stainless_steel_tank_main_valve")) {
            var pos = place(helper, 2, 2, path);
            var owner = level.getBlockEntity(pos);
            var state = level.getBlockState(pos);
            helper.assertTrue(owner != null, "missing entity for " + path);
            var expected = new CompoundTag();
            switch (path) {
                case "dust_funnel" -> expected.putInt("gt.mode", 3);
                case "anvil_bronze" -> expected.putLong("gt.durability", 128);
                case "filter_items_fluids" -> {
                    expected.putBoolean("gt.blacklist", true);
                    expected.put("gt.filter_templates", new ListTag());
                }
            }
            if (!expected.isEmpty()) {
                var saved = NbtCompat.saveWithoutMetadata(owner, lookup);
                saved.merge(expected);
                NbtCompat.loadBlockEntityWithComponents(owner, saved, lookup);
            }
            if (owner instanceof gregtech.content.blockentity.energy.ZpmDischargerBlockEntity zpm) {
                zpm.inventory().insertItem(0, gregtech.content.energy.ZpmEnergy.charged(), false);
                expected.put("gt.zpm.inventory", NbtCompat.saveWithoutMetadata(owner, lookup).getCompound("gt.zpm.inventory"));
            }
            if (owner instanceof gregtech.content.blockentity.machine.TankBlockEntity tank) {
                helper.assertTrue(tank.fill(FluidAmount.of(Fluids.WATER, 360), GTFluidHandler.FluidAction.EXECUTE) == 360,
                        "could not fill " + path);
                expected.put("gt.tank", NbtCompat.saveWithoutMetadata(owner, lookup).getCompound("gt.tank"));
            }
            var drops = Block.getDrops(state, level, pos, owner);
            helper.assertTrue(drops.size() == 1 && drops.get(0).is(state.getBlock().asItem()), "missing shell for " + path);
            var stack = drops.get(0);
            var kept = BlockEntityData.readOrEmpty(stack);
            kept.remove("id");
            helper.assertTrue(kept.equals(expected) && BlockEntityData.has(stack) != expected.isEmpty(),
                    path + " retained incorrect machine data " + kept + ", expected " + expected);
            level.removeBlock(pos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void brokenHostsDropDetachedCovers(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var iron = new ItemStack(Items.IRON_INGOT);

        var machinePos = place(helper, 1, 2, "mixer_bronze");
        var machine = (BasicMachineBlockEntity) helper.getLevel().getBlockEntity(machinePos);
        helper.assertTrue(
                machine != null && machine.attachCover(Direction.UP, new ItemStack(item("item_filter"))),
                "the machine filter cover did not attach");
        helper.assertFalse(ComponentCoverFallback.uses(machine), "the native machine also ran fallback cover storage");
        var saved = NbtCompat.saveWithoutMetadata(machine, lookup);
        helper.assertTrue(
                saved.contains(coverKey(Direction.UP)) && !saved.contains("gt.component_covers"),
                "native and fallback storage must not both save a machine cover");
        var packet = machine.getUpdatePacket();
        var tracked = packet == null ? null : packet.getTag();
        helper.assertTrue(
                tracked != null && tracked.contains(coverKey(Direction.UP))
                        && !tracked.contains("gt.inventory") && !tracked.contains("gt.energy"),
                "tracking must send the native cover without the machine inventory or power");
        helper.assertTrue(
                CoverUtilityBehaviors.setItemFilter(machine.getCover(Direction.UP), iron, lookup),
                "the machine filter cover did not store its filter");
        CoverStackData.putBoolean(machine.getCover(Direction.UP), INVERTED_KEY, true);
        var machineCover = machine.getCover(Direction.UP).copy();
        helper.getLevel().destroyBlock(machinePos, true);
        var machineDrop = singleDrop(helper, machinePos, item("item_filter"), "the broken machine");
        helper.assertTrue(
                sameItem(machineDrop, CoverStackData.detached(machineCover)),
                "the broken machine dropped " + machineDrop + " instead of " + CoverStackData.detached(machineCover));
        helper.assertTrue(
                storedItem(machineDrop, lookup).is(Items.IRON_INGOT),
                "the broken machine lost the item filter on its dropped cover");
        helper.assertTrue(inverted(machineDrop), "the broken machine lost the blacklist flag on its item filter");

        // Reattaching a crowbar-removed/broken blacklisted filter cover preserves blacklist; non-filter covers strip it.
        var freshMachinePos = place(helper, 2, 2, "mixer_bronze");
        var freshMachine = (BasicMachineBlockEntity) helper.getLevel().getBlockEntity(freshMachinePos);
        helper.assertTrue(
                freshMachine != null && freshMachine.attachCover(Direction.UP, machineDrop),
                "the removed blacklisted filter cover did not reattach");
        helper.assertTrue(
                inverted(freshMachine.getCover(Direction.UP))
                        && !freshMachine.coverFilterPermits(Direction.UP, iron),
                "reattaching a blacklisted filter cover lost its blacklist behavior");
        var crowbarRemoved = freshMachine.removeCover(Direction.UP);
        helper.assertTrue(
                inverted(crowbarRemoved) && storedItem(crowbarRemoved, lookup).is(Items.IRON_INGOT),
                "crowbar removal lost the blacklist flag or item template");

        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        helper.assertFalse(
                inverted(CoverStackData.detached(shutter)),
                "detached non-filter cover unexpectedly kept gt.cover.inverted");

        var pipePos = place(helper, 3, 2, "pipe_large_steel");
        var pipe = (FluidPipeBlockEntity) helper.getLevel().getBlockEntity(pipePos);
        helper.assertTrue(
                pipe != null && pipe.attachCover(Direction.UP, new ItemStack(item("fluid_filter"))),
                "the pipe fluid filter cover did not attach");
        helper.assertTrue(
                CoverUtilityBehaviors.setFluidFilter(
                        pipe.getCover(Direction.UP), FluidAmount.of(Fluids.LAVA, 1000), lookup),
                "the pipe fluid filter cover did not store its sample");
        CoverStackData.putBoolean(pipe.getCover(Direction.UP), INVERTED_KEY, true);
        var pipeCover = pipe.getCover(Direction.UP).copy();
        helper.getLevel().destroyBlock(pipePos, true);
        var pipeDrop = singleDrop(helper, pipePos, item("fluid_filter"), "the broken fluid pipe");
        helper.assertTrue(
                sameItem(pipeDrop, CoverStackData.detached(pipeCover)),
                "the broken fluid pipe dropped " + pipeDrop + " instead of " + CoverStackData.detached(pipeCover));
        helper.assertTrue(
                isFluid(storedFluid(pipeDrop, lookup), Fluids.LAVA),
                "the broken fluid pipe lost the fluid sample on its dropped cover");
        helper.assertTrue(inverted(pipeDrop), "the broken fluid pipe lost the blacklist flag on its fluid filter");

        var wirePos = place(helper, 5, 2, "logistics_wire");
        var wire = (LogisticsWireBlockEntity) helper.getLevel().getBlockEntity(wirePos);
        helper.assertTrue(
                wire != null
                        && wire.logisticsCovers()
                                .attach(Direction.UP, new ItemStack(item("filtered_logistics_import_bus_item"))),
                "the filtered item bus did not attach");
        helper.assertTrue(
                LogisticsCoverInteraction.setItemFilter(
                        wire.logisticsCovers(), Direction.UP, iron),
                "the filtered item bus did not store its filter");
        CoverStackData.putInt(wire.logisticsCovers().get(Direction.UP), LOGISTICS_VALUE_KEY, 7);
        var busCover = wire.logisticsCovers().get(Direction.UP).copy();
        helper.getLevel().destroyBlock(wirePos, true);
        var busDrop = singleDrop(
                helper, wirePos, item("filtered_logistics_import_bus_item"), "the broken logistics wire");
        helper.assertTrue(
                sameItem(busDrop, CoverStackData.detached(busCover)),
                "the broken logistics wire dropped " + busDrop + " instead of " + CoverStackData.detached(busCover));
        helper.assertTrue(
                storedItem(busDrop, lookup).is(Items.IRON_INGOT),
                "the broken logistics wire lost the item filter on its dropped bus");
        helper.assertFalse(
                StackData.readOrEmpty(busDrop).contains(LOGISTICS_VALUE_KEY),
                "the broken logistics wire kept the routing priority on its dropped bus");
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

    private static net.minecraft.world.InteractionResult useItemOn(
            net.minecraft.server.level.ServerPlayer player, BlockPos pos, Direction face, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var hit = new BlockHitResult(
                Vec3.atCenterOf(pos)
                        .add(face.getStepX() * 0.5D, face.getStepY() * 0.5D, face.getStepZ() * 0.5D),
                face,
                pos,
                false);
        return player.gameMode.useItemOn(player, player.level(), held, InteractionHand.MAIN_HAND, hit);
    }

    private static BlockHitResult northHit(BlockPos pos, double x, double y) {
        return new BlockHitResult(Vec3.atLowerCornerOf(pos).add(x, y, 0), Direction.NORTH, pos, false);
    }

    private static boolean useScrewdriver(ServerPlayer player, BlockHitResult hit) {
        return player.gameMode.useItemOn(
                player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit).consumesAction();
    }

    @GameTest(template = "test_empty")
    public static void screwdriverSelectsTankPumpsFromTheFront(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = TestGameCompat.serverPlayer(level, "pump-grid", GameType.SURVIVAL);
        try {
            var tool = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            for (var pos : List.of(place(helper, 1, 2, "drum_steel"), place(helper, 3, 2, "creative_fluid_tank"))) {
                var tank = (PanelCoverHost) level.getBlockEntity(pos);
                helper.assertFalse(CoverPlacement.coverGrid(level, pos, player), "a bare tank showed a cover grid");
                for (var side : List.of(Direction.NORTH, Direction.WEST, Direction.SOUTH))
                    helper.assertTrue(tank.attachCover(side, new ItemStack(item("compact_electric_pump_lv"))),
                            "pump did not attach on " + side);
                helper.assertTrue(CoverPlacement.coverGrid(level, pos, player), "missing screwdriver grid");
                int wear = tool.getDamageValue();
                helper.assertTrue(useScrewdriver(player, northHit(pos, .125, .5))
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.WEST)) == 1
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.NORTH)) == 0
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.SOUTH)) == 0
                                && tool.getDamageValue() == wear + 10,
                        "edge must toggle only the side pump and charge once");
                helper.assertTrue(useScrewdriver(player, northHit(pos, .875, .875))
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.SOUTH)) == 1
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.NORTH)) == 0,
                        "corner did not select the back pump");
                helper.assertTrue(useScrewdriver(player, northHit(pos, .5, .5))
                                && ComponentCoverRuntime.visual(tank.getCover(Direction.NORTH)) == 1,
                        "center did not select the front pump");
            }
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void emptyScrewdriverCellsStillOperateTheMachine(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = TestGameCompat.serverPlayer(level, "machine-grid", GameType.SURVIVAL);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.SCREWDRIVER));
            var pos = place(helper, 1, 2, "mixer_bronze");
            var mixer = (BasicMachineBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(mixer.attachCover(Direction.NORTH, new ItemStack(item("item_filter")))
                            && mixer.attachCover(Direction.WEST, new ItemStack(item("cover_controller"))),
                    "mixer covers did not attach");
            helper.assertTrue(useScrewdriver(player, northHit(pos, .125, .5))
                            && inverted(mixer.getCover(Direction.WEST)),
                    "the controller must not forward the already-selected edge a second time");
            helper.assertTrue(useScrewdriver(player, northHit(pos, .875, .5))
                            && !inverted(mixer.getCover(Direction.NORTH))
                            && NbtCompat.saveWithoutMetadata(mixer, level.registryAccess())
                                    .getCompound("gt.machine_tools").getByte("mode") == 1,
                    "empty edge must change machine mode, not the front filter");

            var hopperPos = place(helper, 3, 2, "hopper_bronze");
            var hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
            byte mode = hopper.getMode();
            helper.assertTrue(hopper.attachCover(Direction.UP, new ItemStack(item("shutter_cover")))
                            && useScrewdriver(player, northHit(hopperPos, .5, .875))
                            && inverted(hopper.getCover(Direction.UP)) && hopper.getMode() == mode,
                    "the top cover must take precedence over the hopper");
            helper.assertTrue(useScrewdriver(player, northHit(hopperPos, .5, .5)) && hopper.getMode() != mode,
                    "empty center must still cycle hopper mode");

            var hammerPos = place(helper, 5, 2, "auto_hammer_bronze");
            var hammer = (AutoHammerBlockEntity) level.getBlockEntity(hammerPos);
            var strike = hammer.strikeMode();
            helper.assertTrue(!CoverPlacement.coverGrid(level, hammerPos, player)
                            && useScrewdriver(player, northHit(hammerPos, .5, .5)) && hammer.strikeMode() != strike,
                    "bare auto-hammer must still cycle strike mode");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void directCoverClicksUseTheSameScrewdriverGrid(GameTestHelper helper) {
        var player = mockPlayer(helper);
        var level = helper.getLevel();
        var tool = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        for (var pos : List.of(place(helper, 1, 2, "item_pipe_medium_brass"), place(helper, 3, 2, "mixer_bronze"))) {
            var host = (PanelCoverHost) level.getBlockEntity(pos);
            helper.assertTrue(host.attachCover(Direction.NORTH, new ItemStack(item("item_filter")))
                            && host.attachCover(Direction.WEST, new ItemStack(item("item_filter"))),
                    "filters did not attach");
            helper.assertTrue(click(player, northHit(pos, .125, .5), tool)
                            && inverted(host.getCover(Direction.WEST)) && !inverted(host.getCover(Direction.NORTH)),
                    "direct block use toggled the wrong filter");
            helper.assertTrue(host.attachCover(Direction.EAST, new ItemStack(item("compact_robot_arm_lv"))),
                    "robot arm did not attach");
            int slot = ComponentCoverRuntime.slot(host.getCover(Direction.EAST));
            player.setShiftKeyDown(true);
            helper.assertTrue(click(player, northHit(pos, .875, .5), tool)
                            && ComponentCoverRuntime.slot(host.getCover(Direction.EAST)) == slot - 1,
                    "sneaking must decrement the selected robot arm slot exactly once");
            player.setShiftKeyDown(false);
        }
        var pos = place(helper, 5, 2, "logistics_wire");
        var wire = (LogisticsWireBlockEntity) level.getBlockEntity(pos);
        var covers = wire.logisticsCovers();
        helper.assertTrue(covers.attach(Direction.SOUTH, new ItemStack(item("filtered_logistics_import_bus_item")))
                        && CoverPlacement.coverGrid(level, pos, player)
                        && click(player, northHit(pos, .875, .875), tool)
                        && LogisticsCoverInteraction.value(covers.get(Direction.SOUTH)) == 1,
                "the logistics-only grid must select the rear bus");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void pipeCrowbarReturnsCoverWithoutToolWear(GameTestHelper helper) {
        Player player = mockPlayer(helper);
        player.getAbilities().instabuild = false;
        var crowbar = GTToolHelper.displayTool(GTToolType.CROWBAR);
        int damage = crowbar.getDamageValue();
        var itemPipe = place(helper, 1, 2, "item_pipe_medium_brass");
        var fluidPipe = place(helper, 3, 2, "pipe_large_steel");
        for (BlockPos pos : List.of(itemPipe, fluidPipe)) {
            var host = (gregtech.content.cover.PipeCoverHost) helper.getLevel().getBlockEntity(pos);
            var filter = new ItemStack(item(pos.equals(itemPipe) ? "item_filter" : "fluid_filter"));
            helper.assertTrue(host.attachCover(Direction.UP, filter), "filter attaches to the pipe");
            int count = player.getInventory().countItem(filter.getItem());
            helper.assertTrue(click(player, pos, Direction.UP, crowbar) && host.getCover(Direction.UP).isEmpty(),
                    "a crowbar removes the pipe cover");
            helper.assertTrue(player.getInventory().countItem(filter.getItem()) == count + 1
                            && crowbar.getDamageValue() == damage,
                    "the cover is returned to the player without wearing the crowbar");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void gtBlockEntityFluidCapabilityAndFallbackShutterCover(GameTestHelper helper) {
        var level = helper.getLevel();
        var dumpPos = place(helper, 1, 2, "ender_garbage_dump");
        var dump = level.getBlockEntity(dumpPos);
        helper.assertTrue(
                dump instanceof gregtech.content.blockentity.inventory.EnderGarbageDumpBlockEntity
                        && dump instanceof gregtech.bridge.blockentity.GTBlockEntity
                        && !(dump instanceof gregtech.content.cover.PanelCoverHost),
                "ender_garbage_dump must be a plain GTBlockEntity without cover host ownership");
        var garbage = gregtech.content.world.GarbageData.get(level);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        garbage.trash(water);
        try {
            var openDump = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, dumpPos, Direction.UP);
            helper.assertTrue(
                    openDump != null && openDump.drain(water, FluidAction.SIMULATE).amount() == 1000,
                    "ender_garbage_dump did not expose drainable water capability on UP");
            helper.assertFalse(
                    gregtech.content.cover.CoverAdmission.allowCovers(dump, Direction.UP),
                    "ender_garbage_dump unexpectedly bypassed CoverAdmission");
            helper.assertFalse(
                    CoverPlacement.canPlace(level, dumpPos, Direction.UP, new ItemStack(item("shutter_cover"))),
                    "ender_garbage_dump unexpectedly accepted shutter_cover preview");
        } finally {
            var cleanup = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, dumpPos, Direction.DOWN);
            if (cleanup != null) cleanup.drain(water, FluidAction.EXECUTE);
        }

        // A cached handler must consult the current shutter, even when it predates the cover.
        var boilerPos = place(helper, 3, 2, "steam_boiler_bronze");
        var boiler = level.getBlockEntity(boilerPos);
        helper.assertTrue(
                boiler instanceof gregtech.content.blockentity.machine.BoilerTankBlockEntity
                        && boiler instanceof gregtech.content.cover.PanelCoverHost,
                "steam_boiler_bronze did not bind its GTBlockEntity fallback cover host");
        var boilerHost = (gregtech.content.cover.PanelCoverHost) boiler;
        var openBoiler = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, boilerPos, Direction.NORTH);
        helper.assertTrue(
                openBoiler != null && openBoiler.fill(water, FluidAction.SIMULATE) == 1000,
                "steam_boiler_bronze did not accept water on NORTH before shutter");
        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        helper.assertTrue(
                boilerHost.attachCover(Direction.NORTH, shutter) && boilerHost.panels().shuttered(Direction.NORTH),
                "shutter_cover did not close on steam_boiler_bronze NORTH");
        var shuttered = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, boilerPos, Direction.NORTH);
        helper.assertTrue(
                shuttered != null
                        && shuttered.fill(water, FluidAction.SIMULATE) == 0
                        && openBoiler.fill(water, FluidAction.SIMULATE) == 0,
                "shutter_cover on NORTH did not block fluid fill on steam_boiler_bronze");
        var otherSide = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, boilerPos, Direction.SOUTH);
        helper.assertTrue(
                otherSide != null && otherSide.fill(water, FluidAction.SIMULATE) == 1000,
                "shutter_cover on NORTH unexpectedly blocked fluid fill on SOUTH");
        boilerHost.removeCover(Direction.NORTH);
        var reopened = gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, boilerPos, Direction.NORTH);
        helper.assertTrue(
                reopened != null && reopened.fill(water, FluidAction.SIMULATE) == 1000,
                "removing shutter_cover did not restore fluid fill on NORTH");
//? if <1.21.1 {
        var gt = (gregtech.bridge.blockentity.GTBlockEntity) boiler;
        var fluid = net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER;
        var north = gt.getCapability(fluid, Direction.NORTH);
        var south = gt.getCapability(fluid, Direction.SOUTH);
        helper.assertTrue(north.isPresent() && north == gt.getCapability(fluid, Direction.NORTH),
                "the same source should reuse its derived capability");
        gt.invalidateBlockCapability(Direction.NORTH);
        helper.assertTrue(!north.isPresent() && south.isPresent() && gt.getCapability(fluid, Direction.NORTH).isPresent(),
                "invalidating one source must retire only its derived capability");
//?}
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void panelItemFallbackRespectsHopperGrid(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = TestGameCompat.serverPlayer(level, "panel-grid", GameType.SURVIVAL);
        try {
            player.setShiftKeyDown(true);
            var pos = place(helper, 1, 2, "hopper_bronze");
            var hopper = (PanelCoverHost) level.getBlockEntity(pos);
            var west = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(.125, 1, .5), Direction.UP, pos, false);
            for (String id : List.of("panel_wood", "panel_concrete_red")) {
                var panel = new ItemStack(item(id), 2);
                player.setItemInHand(InteractionHand.MAIN_HAND, panel);
                helper.assertTrue(CoverPlacement.coverGrid(level, pos, player)
                                && !CoverPlacement.canPlace(level, pos, Direction.WEST, panel)
                                && CoverPlacement.canPlace(level, pos, Direction.UP, panel),
                        id + " must only fit on top of a hopper");
                player.gameMode.useItemOn(player, level, panel, InteractionHand.MAIN_HAND, west);
                helper.assertTrue(!hopper.hasAttachedCovers() && panel.getCount() == 2,
                        id + " attached to the top after the west edge was refused");
                var up = new UseOnContext(player, InteractionHand.MAIN_HAND, northHit(pos, .5, .875));
                helper.assertTrue(panel.getItem().useOn(up).consumesAction()
                                && hopper.getCover(Direction.UP).is(panel.getItem()) && panel.getCount() == 1,
                        id + " item use must install exactly one panel on the selected top face");
                hopper.removeCover(Direction.UP);
            }
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void advancedCraftingTableCoversFollowFacing(GameTestHelper helper) {
        checkTableCovers(helper, "advanced_crafting_table", 1, Direction.NORTH);
        checkTableCovers(helper, "advanced_crafting_table", 3, Direction.EAST);
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void chargingCraftingTableCoversFollowFacing(GameTestHelper helper) {
        checkTableCovers(helper, "charging_crafting_table", 1, Direction.NORTH);
        checkTableCovers(helper, "charging_crafting_table", 3, Direction.EAST);
        helper.succeed();
    }

    private static void checkTableCovers(GameTestHelper helper, String path, int x, Direction front) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(x, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front));
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        var left = front.getCounterClockWise();
        var right = front.getClockWise();
        var allowed = List.of(Direction.DOWN, left, right);
        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        for (var side : Direction.values()) {
            helper.assertTrue(CoverPlacement.canPlace(level, pos, side, shutter) == allowed.contains(side),
                    path + " facing " + front + ": wrong preview on " + side);
            if (!allowed.contains(side))
                helper.assertFalse(table.attachCover(side, shutter), path + " accepted a shutter on " + side);
        }

        // Automation slot 0 is output-only; slot 1 is the first storage slot.
        var stack = new ItemStack(Items.COBBLESTONE);
        var cached = BlockCapabilities.itemHandler(level, pos, left);
        helper.assertTrue(cached != null && cached.insertItem(1, stack, true).isEmpty(), path + " not open on " + left);
        helper.assertTrue(table.attachCover(left, shutter), path + " failed to attach on " + left);
        var gated = BlockCapabilities.itemHandler(level, pos, left);
        var other = BlockCapabilities.itemHandler(level, pos, right);
        helper.assertTrue(gated != null && gated.insertItem(1, stack, true).getCount() == 1
                        && cached.insertItem(1, stack, true).getCount() == 1,
                path + " shutter failed to gate fresh and cached handlers on " + left);
        helper.assertTrue(other != null && other.insertItem(1, stack, true).isEmpty(), path + " also blocked " + right);
        helper.assertTrue(table.attachCover(right, shutter), path + " failed to attach on " + right);

        var player = mockPlayer(helper);
        player.getAbilities().instabuild = false;
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, shutter.copy());
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, -0.5D, 0), Direction.DOWN, pos, false);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(event));
        helper.assertTrue(event.isCanceled() && player.getMainHandItem().isEmpty() && table.panels().shuttered(Direction.DOWN),
                path + " did not install the bottom shutter on right click");

        var loaded = (AdvancedCraftingTableBlockEntity) reloadOnce(helper, table, coverKey(left));
        try {
            for (var side : Direction.values())
                helper.assertTrue(loaded.panels().shuttered(side) == allowed.contains(side),
                        path + " facing " + front + ": wrong shutter state after reload on " + side);
            table.removeCover(left);
            helper.assertTrue(cached.insertItem(1, stack, true).isEmpty(), path + " stayed closed after removal");
            // A detached machine cannot borrow the open table's port at the same position.
            loaded.setLevel(level);
            helper.assertTrue(loaded.componentItems(left) == null, path + " exposed a port before placement");
            level.setBlockEntity(loaded);
            var restored = loaded.componentItems(left);
            helper.assertTrue(restored != null && restored.insertItem(1, stack, true).getCount() == 1,
                    path + " lost the item gate after reload on " + left);
            loaded.removeCover(left);
            helper.assertTrue(restored.insertItem(1, stack, true).isEmpty() && cached.getSlots() == 0,
                    path + " did not reopen only the replacement's port");
        } finally {
            if (level.getBlockEntity(pos) == loaded) level.removeBlockEntity(pos);
            else loaded.setRemoved();
        }
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void fullLoadReadsEachCoverOnceAndPartialUpdatesPreserveSlots(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var boiler = level.getBlockEntity(place(helper, 1, 2, "steam_boiler_bronze"));
        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        helper.assertTrue(((PanelCoverHost) boiler).attachCover(Direction.NORTH, shutter), "boiler accepts shutter");
        var partial = NbtCompat.getUpdateTag(boiler, lookup);
        helper.assertFalse(partial.contains(coverKey(Direction.NORTH)) || partial.contains("gt.component_covers"),
                "ordinary machine updates must not duplicate the cover sync");
        var loaded = reloadOnce(helper, boiler, coverKey(Direction.NORTH));
        try {
            var host = (PanelCoverHost) loaded;
            helper.assertTrue(host.panels().shuttered(Direction.NORTH), "shutter survives full load");
            NbtCompat.loadBlockEntityWithComponents(loaded, partial, lookup);
            helper.assertTrue(host.panels().shuttered(Direction.NORTH), "partial update retained the shutter");
            var empty = new CompoundTag();
            empty.putBoolean("gt.component_covers", true);
            ComponentCoverFallback.read(loaded, empty, lookup);
            helper.assertTrue(host.getCover(Direction.NORTH).isEmpty(), "authoritative empty sync cleared the shutter");
        } finally {
            loaded.setRemoved();
        }

        var wire = (LogisticsWireBlockEntity) level.getBlockEntity(place(helper, 3, 2, "logistics_wire"));
        var bus = new ItemStack(item("filtered_logistics_import_bus_item"));
        helper.assertTrue(wire.logisticsCovers().attach(Direction.UP, bus), "wire accepts bus");
        var restored = (LogisticsWireBlockEntity) reloadOnce(helper, wire, "gt.logistics.cover." + Direction.UP.ordinal());
        try {
            helper.assertTrue(restored.logisticsCovers().get(Direction.UP).is(bus.getItem()), "logistics slot survived");
            helper.assertTrue(ComponentCoverFallback.active().contains(restored), "logistics-only host tracked after load");
            restored.setRemoved();
            helper.assertFalse(ComponentCoverFallback.active().contains(restored), "removal cleared tracking");
            restored.clearRemoved();
            helper.assertTrue(ComponentCoverFallback.active().contains(restored), "revival restored tracking");
        } finally {
            restored.setRemoved();
        }
        helper.succeed();
    }

    private static BlockEntity reloadOnce(GameTestHelper helper, BlockEntity original, String key) {
        class CountingTag extends CompoundTag {
            int reads;

            @Override
            public CompoundTag getCompound(String name) {
                if (key.equals(name)) reads++;
                return super.getCompound(name);
            }
        }
        var tag = new CountingTag();
        var loaded = TestSyncCompat.reload(original, tag, helper.getLevel().registryAccess());
        helper.assertTrue(loaded != null && tag.reads == 1, "expected one read of " + key + ", got " + tag.reads);
        return loaded;
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void legacyVesselCoversAreSilentlyDiscardedWithoutDecoratingFaces(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 1, 2, "bathing_pot_wood");
        var pot = (ProcessingToolBlockEntity) level.getBlockEntity(pos);
        var face = Direction.NORTH;
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var open = BlockCapabilities.fluidHandler(level, pos, face);
        helper.assertTrue(open != null && open == pot.resolveGTFluidCapability(face)
                        && open.fill(water, FluidAction.SIMULATE) == 1000,
                "empty vessel must expose the machine port without a cover wrapper");
        var shutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(shutter, INVERTED_KEY, true);
        helper.assertFalse(pot.attachCover(face, shutter), "new covers on vessels are forbidden");
        var lookup = level.registryAccess();
        var legacy = NbtCompat.saveWithoutMetadata(pot, lookup);
        legacy.putBoolean("gt.component_covers", true);
        legacy.put(coverKey(face), NbtCompat.saveItem(shutter, lookup));
        NbtCompat.loadBlockEntityWithComponents(pot, legacy, lookup);
        helper.assertTrue(pot.getCover(face).isEmpty(), "legacy cover NBT on disallowed vessel must be silently discarded");
        var resaved = NbtCompat.saveWithoutMetadata(pot, lookup);
        helper.assertFalse(resaved.contains("gt.component_covers") || resaved.contains(coverKey(face)),
                "disallowed vessel must not re-save discarded cover NBT");
        var afterLoad = BlockCapabilities.fluidHandler(level, pos, face);
        helper.assertTrue(afterLoad == open && afterLoad.fill(water, FluidAction.SIMULATE) == 1000,
                "vessel fluid port must stay unwrapped after loading legacy cover NBT");
        var player = mockPlayer(helper);
        player.getAbilities().instabuild = false;
        player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.SCREWDRIVER));
        helper.assertFalse(CoverPlacement.coverGrid(level, pos, player), "disallowed vessel must not show screwdriver grid");
        player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.CROWBAR));
        helper.assertFalse(CoverPlacement.coverGrid(level, pos, player), "disallowed vessel must not show crowbar grid");
        var chestPos = helper.absolutePos(new BlockPos(3, 1, 2));
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        var chest = level.getBlockEntity(chestPos);
        helper.assertTrue(chest != null && !(chest instanceof PanelCoverHost), "vanilla chests are not GT cover hosts");
        helper.succeed();
    }

    // ── Phase 1 zero-mixin cover host regressions (#633) ────────────────────────

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void setLevelSendBlockUpdatedDoesNotRecurseOnForeignOrGtHost(GameTestHelper helper) {
        var level = helper.getLevel();

        // 1. Foreign (non-GT) EntityBlock calling sendBlockUpdated inside setLevel before chunk.blockEntities.put
        var foreignPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var chestState = Blocks.CHEST.defaultBlockState();
        level.setBlockAndUpdate(foreignPos, chestState);
        var foreignChunk = level.getChunkAt(foreignPos);
        foreignChunk.removeBlockEntity(foreignPos);
        var foreignDepth = new int[] {0};
        var foreignBe = new net.minecraft.world.level.block.entity.ChestBlockEntity(foreignPos, chestState) {
            @Override
            public void setLevel(net.minecraft.world.level.Level world) {
                super.setLevel(world);
                foreignDepth[0]++;
                if (foreignDepth[0] > 4) throw new AssertionError("re-entrant setLevel recursion on foreign block");
                world.sendBlockUpdated(foreignPos, chestState, chestState, Block.UPDATE_ALL);
                chestState.getSignal(world, foreignPos, Direction.NORTH);
                chestState.isFaceSturdy(world, foreignPos, Direction.UP);
                // Assert inside setLevel before LevelChunk#setBlockEntity puts foreignBe into blockEntities:
                // on unpatched global mixins, sendBlockUpdated lazily creates a second vanilla ChestBlockEntity here.
                helper.assertFalse(
                        foreignChunk.getBlockEntities().containsKey(foreignPos),
                        "foreign sendBlockUpdated/signal query created a block entity during setLevel");
            }
        };
        foreignChunk.setBlockEntity(foreignBe);
        helper.assertTrue(foreignDepth[0] == 1, "foreign setLevel should run once, ran " + foreignDepth[0]);
        helper.assertTrue(
                foreignChunk.getBlockEntities().get(foreignPos) == foreignBe,
                "foreign block entity was replaced during setLevel");

        // 2. GT cover host calling sendBlockUpdated/getSignal/isFaceSturdy inside setLevel before put
        var gtPos = place(helper, 3, 1, "steam_boiler_bronze");
        var boilerState = level.getBlockState(gtPos);
        var gtChunk = level.getChunkAt(gtPos);
        gtChunk.removeBlockEntity(gtPos);
        var gtDepth = new int[] {0};
        var gtBe = new gregtech.content.blockentity.machine.BoilerTankBlockEntity(gtPos, boilerState) {
            @Override
            public void setLevel(net.minecraft.world.level.Level world) {
                super.setLevel(world);
                gtDepth[0]++;
                if (gtDepth[0] > 4) throw new AssertionError("re-entrant setLevel recursion on GT cover host");
                world.sendBlockUpdated(gtPos, boilerState, boilerState, Block.UPDATE_ALL);
                boilerState.getSignal(world, gtPos, Direction.NORTH);
                boilerState.getDirectSignal(world, gtPos, Direction.NORTH);
                boilerState.isFaceSturdy(world, gtPos, Direction.UP);
                helper.assertFalse(
                        gtChunk.getBlockEntities().containsKey(gtPos),
                        "GT cover host sendBlockUpdated/signal query created a block entity during setLevel");
            }
        };
        gtChunk.setBlockEntity(MachineDefinition.finish(gtBe));
        helper.assertTrue(gtDepth[0] == 1, "GT cover host setLevel should run once, ran " + gtDepth[0]);
        helper.assertTrue(
                gtChunk.getBlockEntities().get(gtPos) == gtBe,
                "GT cover host block entity was replaced during setLevel");

        // 3. Read-only collision queries through Level and PathNavigationRegion must not promote pendingBlockEntities
        gtChunk.removeBlockEntity(gtPos);
        var pendingTag = new net.minecraft.nbt.CompoundTag();
        pendingTag.putString("id", "DUMMY");
        pendingTag.putInt("x", gtPos.getX());
        pendingTag.putInt("y", gtPos.getY());
        pendingTag.putInt("z", gtPos.getZ());
        gtChunk.setBlockEntityNbt(pendingTag);
        boilerState.getCollisionShape(level, gtPos);
        helper.assertFalse(
                gtChunk.getBlockEntities().containsKey(gtPos),
                "Level collision query promoted pending block entity");
        helper.assertTrue(
                gtChunk.getBlockEntityNbt(gtPos) != null,
                "Level collision query consumed pending block entity tag");

        var navRegion = new net.minecraft.world.level.PathNavigationRegion(
                level, gtPos.offset(-1, -1, -1), gtPos.offset(1, 1, 1));
        net.minecraft.world.level.pathfinder.WalkNodeEvaluator.getFloorLevel(navRegion, gtPos.above());
        helper.assertFalse(
                gtChunk.getBlockEntities().containsKey(gtPos),
                "PathNavigationRegion collision query promoted pending block entity");
        helper.assertTrue(
                gtChunk.getBlockEntityNbt(gtPos) != null,
                "PathNavigationRegion collision query consumed pending block entity tag");

        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void everyAdmittedCoverHostImplementsCoverHostBlockWithDynamicShape(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var missingHost = new ArrayList<String>();
        var missingDynamic = new ArrayList<String>();
        var orphanedHost = new ArrayList<String>();
        for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
            var id = entry.getKey().location();
            if (!"gt6ce".equals(id.getNamespace())) continue;
            Block block = entry.getValue();
            if (!(block instanceof net.minecraft.world.level.block.EntityBlock entityBlock)) continue;
            BlockState state = block.defaultBlockState();
            BlockEntity be = entityBlock.newBlockEntity(pos, state);
            if (be == null) continue;
            boolean supports = be instanceof gregtech.content.blockentity.CoveredBlockEntity covered
                    && covered.supportsCovers();
            if (supports) {
                if (!(block instanceof gregtech.content.cover.CoverHostBlock)) missingHost.add(id.getPath());
                if (!block.hasDynamicShape()) missingDynamic.add(id.getPath());
            } else if (block instanceof gregtech.content.cover.CoverHostBlock) {
                orphanedHost.add(id.getPath());
            }
        }
        helper.assertTrue(missingHost.isEmpty(), "admitted cover hosts missing CoverHostBlock: " + missingHost);
        helper.assertTrue(missingDynamic.isEmpty(), "admitted cover hosts missing dynamicShape(): " + missingDynamic);
        helper.assertTrue(orphanedHost.isEmpty(), "non-cover blocks still implementing CoverHostBlock: " + orphanedHost);

        // Verify solid hosts retain isSolid()/blocksMotion() after enabling dynamicShape()
        for (var solidId : List.of("mixer_bronze", "steam_boiler_bronze", "canner_galvanized_steel")) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", solidId));
            helper.assertTrue(block != Blocks.AIR, "missing expected solid fixture " + solidId);
            BlockState state = block.defaultBlockState();
            helper.assertTrue(state.isSolid(), solidId + " must stay solid after enabling dynamicShape()");
            helper.assertTrue(state.blocksMotion(), solidId + " must block motion after enabling dynamicShape()");
        }
        // Verify non-solid pipe hosts stay non-solid
        for (var nonSolidId : List.of("item_pipe_medium_brass", "pipe_medium_steel")) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", nonSolidId));
            helper.assertTrue(block != Blocks.AIR, "missing expected non-solid fixture " + nonSolidId);
            helper.assertFalse(block.defaultBlockState().isSolid(), nonSolidId + " should remain non-solid");
        }
        // Verify refused non-signal GT EntityBlocks are no longer forced to isSignalSource() == true
        Block refusedBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "ender_garbage_dump"));
        helper.assertTrue(refusedBlock != Blocks.AIR, "missing refused fixture ender_garbage_dump");
        helper.assertFalse(
                refusedBlock.defaultBlockState().isSignalSource(),
                "ender_garbage_dump must not report isSignalSource() without cover support");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void coverHostCollisionSupportSignalAndWalkWorkWithoutGlobalMixins(GameTestHelper helper) {
        var level = helper.getLevel();
        var pipePos = place(helper, 1, 1, "item_pipe_medium_brass");
        var pipeState = level.getBlockState(pipePos);
        var pipe = (ItemPipeBlockEntity) level.getBlockEntity(pipePos);
        helper.assertTrue(pipe != null, "missing pipe block entity");

        helper.assertFalse(
                pipeState.isFaceSturdy(level, pipePos, Direction.UP),
                "bare item pipe top face should not be sturdy");
        double bareMaxY = pipeState.getCollisionShape(level, pipePos).max(Direction.Axis.Y);
        helper.assertTrue(bareMaxY < 1.0D, "bare item pipe collision should stay below y=1, got " + bareMaxY);

        helper.assertTrue(
                pipe.attachCover(Direction.UP, new ItemStack(item("shutter_cover"))),
                "attaching shutter cover to pipe top failed");
        helper.assertTrue(
                pipeState.getCollisionShape(level, pipePos).max(Direction.Axis.Y) == 1.0D,
                "2-arg getCollisionShape must include attached cover without CoverCollisionMixin");
        helper.assertTrue(
                pipeState.isFaceSturdy(level, pipePos, Direction.UP),
                "isFaceSturdy must return true on solid-covered pipe face without CoverCollisionMixin");

        // Redstone signal via PanelCover on non-BasicMachine cover host
        var boilerPos = place(helper, 3, 2, "steam_boiler_bronze");
        var boilerState = level.getBlockState(boilerPos);
        var boiler = (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(boilerPos);
        helper.assertTrue(boiler != null, "missing boiler block entity");
        helper.assertTrue(boilerState.isSignalSource(), "cover host must report isSignalSource");
        level.setBlockAndUpdate(boilerPos.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        helper.assertTrue(
                boiler.attachCover(Direction.SOUTH, new ItemStack(item("redstone_conductor_cover_accept"))),
                "attaching redstone accept cover failed");
        helper.assertTrue(
                boiler.attachCover(Direction.NORTH, new ItemStack(item("redstone_conductor_cover_emit"))),
                "attaching redstone emit cover failed");
        boiler.panels().afterTick();
        helper.assertTrue(
                boilerState.getSignal(level, boilerPos, Direction.SOUTH) == 15,
                "weak redstone signal from cover failed without CoverSignalMixin");

        // Asphalt cover walk boost via Block.stepOn without CoverWalkMixin
        var asphaltPos = place(helper, 5, 2, "steam_boiler_bronze");
        var asphaltState = level.getBlockState(asphaltPos);
        var asphaltBoiler =
                (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(asphaltPos);
        helper.assertTrue(asphaltBoiler != null, "missing asphalt boiler");
        helper.assertTrue(
                asphaltBoiler.attachCover(Direction.UP, new ItemStack(item("panel_asphalt"))),
                "attaching asphalt panel failed");
        var walker = mockPlayer(helper);
        walker.setOnGround(true);
        walker.setDeltaMovement(0.1D, 0.0D, 0.0D);
        asphaltState.getBlock().stepOn(level, asphaltPos, asphaltState, walker);
        helper.assertTrue(
                walker.getDeltaMovement().x > 0.1D,
                "asphalt cover walk boost failed without CoverWalkMixin, dx=" + walker.getDeltaMovement().x);

        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void bottleCrateAndCantileverScaffoldKeepWrenchFullSelection(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = mockPlayer(helper);
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);

        // 1. gt6ce:bottle_crate (default outline 0..6/16, collision 0..10/16)
        var cratePos = place(helper, 1, 1, "bottle_crate");
        var crateState = level.getBlockState(cratePos);
        var crateFrom = new Vec3(cratePos.getX() - 0.5D, cratePos.getY() + 0.5D, cratePos.getZ() + 0.5D);
        var crateTo = new Vec3(cratePos.getX() + 1.5D, cratePos.getY() + 0.5D, cratePos.getZ() + 0.5D);

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var bareCrateHit = level.clip(new net.minecraft.world.level.ClipContext(
                crateFrom,
                crateTo,
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        helper.assertTrue(
                bareCrateHit.getType() == net.minecraft.world.phys.HitResult.Type.MISS,
                "bare-hand mid-height ray must miss bottle_crate default outline");

        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        var wrenchCrateHit = level.clip(new net.minecraft.world.level.ClipContext(
                crateFrom,
                crateTo,
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        helper.assertTrue(
                wrenchCrateHit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                        && wrenchCrateHit.getBlockPos().equals(cratePos),
                "wrench mid-height ray must hit bottle_crate full selection");
        helper.assertTrue(
                crateState
                                .getCollisionShape(
                                        level,
                                        cratePos,
                                        net.minecraft.world.phys.shapes.CollisionContext.of(player))
                                .max(Direction.Axis.Y)
                        == 10.0D / 16.0D,
                "bottle_crate physical collision must remain 10/16 high while holding wrench");

        // 2. gt6ce:scaffold_lead[design=0] (cantilever ledge outline 10..16/16, collision 14..16/16)
        var scaffoldPos = helper.absolutePos(new BlockPos(3, 1, 1));
        Block scaffoldBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "scaffold_lead"));
        helper.assertTrue(
                scaffoldBlock instanceof gregtech.content.block.tool.ScaffoldBlock,
                "missing scaffold_lead fixture");
        var scaffoldState = scaffoldBlock
                .defaultBlockState()
                .setValue(gregtech.content.block.tool.ScaffoldBlock.DESIGN, 0);
        level.setBlockAndUpdate(scaffoldPos, scaffoldState);
        var scaffoldFrom = new Vec3(scaffoldPos.getX() - 0.5D, scaffoldPos.getY() + 0.5D, scaffoldPos.getZ() + 0.5D);
        var scaffoldTo = new Vec3(scaffoldPos.getX() + 1.5D, scaffoldPos.getY() + 0.5D, scaffoldPos.getZ() + 0.5D);

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var bareScaffoldHit = level.clip(new net.minecraft.world.level.ClipContext(
                scaffoldFrom,
                scaffoldTo,
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        helper.assertTrue(
                bareScaffoldHit.getType() == net.minecraft.world.phys.HitResult.Type.MISS,
                "bare-hand mid-height ray must miss cantilever scaffold default outline");

        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        var wrenchScaffoldHit = level.clip(new net.minecraft.world.level.ClipContext(
                scaffoldFrom,
                scaffoldTo,
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        helper.assertTrue(
                wrenchScaffoldHit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                        && wrenchScaffoldHit.getBlockPos().equals(scaffoldPos),
                "wrench mid-height ray must hit cantilever scaffold full selection");
        var scaffoldCollision = scaffoldState.getCollisionShape(
                level, scaffoldPos, net.minecraft.world.phys.shapes.CollisionContext.of(player));
        helper.assertTrue(
                scaffoldCollision.min(Direction.Axis.Y) == 14.0D / 16.0D
                        && scaffoldCollision.max(Direction.Axis.Y) == 1.0D,
                "cantilever scaffold physical collision must remain 14..16/16 while holding wrench");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void coverHostsBindDropAndRemovalLifecycle(GameTestHelper helper) {
        var missing = new ArrayList<String>();
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!"gt6ce".equals(id.getNamespace())
                    || !(block instanceof gregtech.content.cover.CoverHostBlock)) continue;
            try {
                var onDestroyed = block.getClass()
                        .getMethod(
                                "onDestroyedByPlayer",
                                BlockState.class,
                                net.minecraft.world.level.Level.class,
                                BlockPos.class,
                                Player.class,
                                boolean.class,
                                net.minecraft.world.level.material.FluidState.class);
                var canDropExplosion = block.getClass()
                        .getMethod(
                                "canDropFromExplosion",
                                BlockState.class,
                                net.minecraft.world.level.BlockGetter.class,
                                BlockPos.class,
                                net.minecraft.world.level.Explosion.class);
                var onExploded = block.getClass()
                        .getMethod(
                                "onBlockExploded",
                                BlockState.class,
                                net.minecraft.world.level.Level.class,
                                BlockPos.class,
                                net.minecraft.world.level.Explosion.class);
                var onRemove = block.getClass()
                        .getMethod(
                                "onRemove",
                                BlockState.class,
                                net.minecraft.world.level.Level.class,
                                BlockPos.class,
                                BlockState.class,
                                boolean.class);
                var playerDestroy = block.getClass()
                        .getMethod(
                                "playerDestroy",
                                net.minecraft.world.level.Level.class,
                                Player.class,
                                BlockPos.class,
                                BlockState.class,
                                BlockEntity.class,
                                ItemStack.class);
                var getDrops = block.getClass()
                        .getMethod(
                                "getDrops",
                                BlockState.class,
                                net.minecraft.world.level.storage.loot.LootParams.Builder.class);
                if (!gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(onDestroyed.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(
                                canDropExplosion.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(
                                onExploded.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(onRemove.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(
                                playerDestroy.getDeclaringClass())
                        || !gregtech.content.cover.CoverHostBlock.class.isAssignableFrom(
                                getDrops.getDeclaringClass())) {
                    missing.add(id.toString());
                }
            } catch (NoSuchMethodException e) {
                missing.add(id + ":" + e.getMessage());
            }
        }
        helper.assertTrue(
                missing.isEmpty(),
                "CoverHostBlock implementations missing native drop/removal hooks: " + missing);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 100)
    public static void coverRemovalAndDropLifecycleWithoutMixins(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");

        // 1. Same-block state change (rotation) must not detach covers or spawn drops.
        var rotatePos = place(helper, 1, 1, "mixer_bronze");
        var rotateBe = (BasicMachineBlockEntity) level.getBlockEntity(rotatePos);
        helper.assertTrue(
                rotateBe != null && rotateBe.attachCover(Direction.UP, new ItemStack(shutter)),
                "mixer_bronze should accept shutter_cover");
        var rotateState = level.getBlockState(rotatePos);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(rotatePos).inflate(1.5D)).forEach(ItemEntity::discard);
        level.setBlockAndUpdate(
                rotatePos, rotateState.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        helper.assertTrue(
                level.getBlockEntity(rotatePos) instanceof PanelCoverHost stillHost
                        && stillHost.getCover(Direction.UP).is(shutter),
                "same-block state update must keep attached cover");
        helper.assertTrue(
                level.getEntitiesOfClass(ItemEntity.class, new AABB(rotatePos).inflate(1.5D)).stream()
                        .noneMatch(e -> e.getItem().is(shutter)),
                "same-block state update must not drop attached cover");

        // 2. Non-player block replacement drops attached cover and clears fallback tracking.
        var boilerPos = place(helper, 1, 3, "steam_boiler_bronze");
        var boilerBe = level.getBlockEntity(boilerPos);
        helper.assertTrue(
                boilerBe instanceof PanelCoverHost boilerHost
                        && boilerHost.attachCover(Direction.NORTH, new ItemStack(shutter)),
                "steam_boiler_bronze should accept shutter_cover");
        helper.assertTrue(
                ComponentCoverFallback.active().contains(boilerBe),
                "covered steam_boiler_bronze should be tracked by ComponentCoverFallback");
        level.setBlockAndUpdate(boilerPos, Blocks.AIR.defaultBlockState());
        singleDrop(helper, boilerPos, shutter, "non-player replacement of steam_boiler_bronze");
        helper.assertFalse(
                ComponentCoverFallback.active().contains(boilerBe),
                "non-player replacement must clear ComponentCoverFallback tracking");
        level.getEntitiesOfClass(ItemEntity.class, new AABB(boilerPos).inflate(2.0D)).forEach(ItemEntity::discard);

        // 3. Survival bare-hand break (cannot harvest tool-required host) still drops detached cover to world.
        var wrongToolPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var wrongToolBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.BookShelfBlock shelf
                        && !shelf.variant().metal()
                        && b.defaultBlockState().requiresCorrectToolForDrops())
                .findFirst()
                .orElseThrow();
        level.setBlockAndUpdate(wrongToolPos, wrongToolBlock.defaultBlockState());
        var wrongToolBe = level.getBlockEntity(wrongToolPos);
        helper.assertTrue(
                wrongToolBe instanceof PanelCoverHost wrongToolHost
                        && wrongToolHost.attachCover(Direction.UP, new ItemStack(shutter)),
                "BookShelfBlock for wrong-tool break should accept shutter_cover");
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            survival.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            helper.assertFalse(
                    level.getBlockState(wrongToolPos).canHarvestBlock(level, wrongToolPos, survival),
                    "bare hand must not harvest axe-only BookShelfBlock");
            helper.assertTrue(survival.gameMode.destroyBlock(wrongToolPos), "bare-hand break should remove block");
            singleDrop(helper, wrongToolPos, shutter, "wrong-tool survival break");
            helper.assertTrue(
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(wrongToolPos).inflate(2.0D)).stream()
                            .noneMatch(e -> e.getItem().is(wrongToolBlock.asItem())),
                    "wrong-tool survival break must not drop BookShelfBlock");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(wrongToolPos).inflate(2.0D))
                    .forEach(ItemEntity::discard);

            // 4. Portable tank with fluid + cover: survival wrench break preserves fluid and strips cover NBT.
            var filledTankPos = place(helper, 3, 3, "drum_bronze");
            var filledTank =
                    (gregtech.content.blockentity.machine.TankBlockEntity) level.getBlockEntity(filledTankPos);
            helper.assertTrue(
                    filledTank != null
                            && filledTank.fill(FluidAmount.of(Fluids.WATER, 2000), FluidAction.EXECUTE) == 2000
                            && filledTank.attachCover(Direction.UP, new ItemStack(shutter)),
                    "filled drum_bronze should accept water and shutter_cover");
            var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
            survival.getInventory().clearContent();
            survival.setItemInHand(InteractionHand.MAIN_HAND, wrench);
            helper.assertTrue(survival.gameMode.destroyBlock(filledTankPos), "wrench break should remove drum_bronze");
            helper.assertTrue(
                    survival.getInventory().countItem(shutter) == 1,
                    "wrench break should auto-collect detached shutter_cover from drum_bronze");
            ItemStack collectedDrum = ItemStack.EMPTY;
            for (int i = 0; i < survival.getInventory().getContainerSize(); i++) {
                var stack = survival.getInventory().getItem(i);
                if (stack.is(item("drum_bronze"))) collectedDrum = stack;
            }
            helper.assertTrue(!collectedDrum.isEmpty(), "wrench break should collect drum_bronze");
            var drumData = gregtech.bridge.stack.BlockEntityData.read(collectedDrum);
            helper.assertTrue(drumData != null && drumData.contains("gt.tank"), "drum_bronze drop must keep fluid NBT");
            helper.assertFalse(
                    drumData.contains("gt_cover_" + Direction.UP.ordinal())
                            || drumData.contains("gt.battery_cover_0")
                            || drumData.contains("gt.logistics.cover.0")
                            || drumData.contains("gt.component_covers")
                            || drumData.contains("gt.cover.stopped"),
                    "drum_bronze drop must strip cover NBT keys: " + drumData);
            var syntheticDrop = new ItemStack(item("drum_bronze"));
            var expectedTag = drumData.copy();
            expectedTag.putString("addon:setting", "keep");
            var syntheticTag = expectedTag.copy();
            syntheticTag.putString("gt_cover_0", "x");
            syntheticTag.putString("gt.component_covers", "x");
            syntheticTag.putBoolean("gt.cover.stopped", true);
            syntheticTag.putString("gt.battery_cover_0", "x");
            syntheticTag.putString("gt.logistics.cover.0", "x");
            gregtech.bridge.stack.BlockEntityData.write(syntheticDrop, syntheticTag);
            gregtech.content.cover.CoverDrops.capture(
                    GTTanks.DRUM_BRONZE.get().defaultBlockState(), level, filledTank, List.of(syntheticDrop));
            var cleanedTag = gregtech.bridge.stack.BlockEntityData.read(syntheticDrop);
            helper.assertTrue(
                    expectedTag.equals(cleanedTag),
                    "CoverDrops.capture must strip only cover keys: " + cleanedTag);

            // 5. Laser converters produce a clean shell even when covered.
            var laserPos = helper.absolutePos(new BlockPos(5, 1, 1));
            var laserBlock = BuiltInRegistries.BLOCK.stream()
                    .filter(b -> b instanceof gregtech.content.block.energy.LaserConverterBlock)
                    .findFirst()
                    .orElseThrow();
            level.setBlockAndUpdate(laserPos, laserBlock.defaultBlockState());
            var laserBe = level.getBlockEntity(laserPos);
            helper.assertTrue(
                    laserBe instanceof PanelCoverHost laserHost
                            && laserHost.attachCover(Direction.UP, new ItemStack(shutter)),
                    "LaserConverterBlock should accept shutter_cover");
            var laserDrops = Block.getDrops(
                    level.getBlockState(laserPos), level, laserPos, laserBe, survival, wrench);
            helper.assertTrue(
                    laserDrops.size() == 1 && !gregtech.bridge.stack.BlockEntityData.has(laserDrops.get(0)),
                    "Laser converter must not write runtime data to its shell");
            level.setBlockAndUpdate(laserPos, Blocks.AIR.defaultBlockState());
            level.getEntitiesOfClass(ItemEntity.class, new AABB(laserPos).inflate(2.0D)).forEach(ItemEntity::discard);

            // 6. FreshCFoamBlock hardening drops attached cover cleanly.
            var foamPos = place(helper, 5, 3, "cfoam_fresh");
            var foamBe = (gregtech.content.blockentity.CFoamBlockEntity) level.getBlockEntity(foamPos);
            helper.assertTrue(
                    foamBe != null && foamBe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "cfoam_fresh should accept shutter_cover");
            helper.assertTrue(foamBe.dry(), "cfoam_fresh should harden to cfoam");
            singleDrop(helper, foamPos, shutter, "hardening cfoam_fresh");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(foamPos).inflate(2.0D)).forEach(ItemEntity::discard);

            // 7. Orphan onDestroyedByPlayer(willHarvest=true) without playerDestroy flushes on tick post.
            var orphanPos = place(helper, 1, 5, "mixer_bronze");
            var orphanBe = (BasicMachineBlockEntity) level.getBlockEntity(orphanPos);
            helper.assertTrue(
                    orphanBe != null && orphanBe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "orphan mixer_bronze should accept shutter_cover");
            var orphanState = level.getBlockState(orphanPos);
            helper.assertTrue(
                    orphanState.onDestroyedByPlayer(
                            level, orphanPos, survival, true, level.getFluidState(orphanPos)),
                    "direct onDestroyedByPlayer should remove block");
            helper.assertTrue(
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(orphanPos).inflate(2.0D)).isEmpty(),
                    "detached cover should be staged until playerDestroy or tick flush");
            gregtech.content.cover.ComponentCoverFallbackEvents.onLevelTickPost(level);
            singleDrop(helper, orphanPos, shutter, "stale harvest safety flush");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(orphanPos).inflate(2.0D)).forEach(ItemEntity::discard);

            // 8. Creative player break drops attached cover to world.
            var creativePos = place(helper, 3, 5, "mixer_bronze");
            var creativeBe = (BasicMachineBlockEntity) level.getBlockEntity(creativePos);
            helper.assertTrue(
                    creativeBe != null && creativeBe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "creative mixer_bronze should accept shutter_cover");
            var creative = ToolParityRegressionTests.survivalPlayer(helper);
            try {
                creative.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                helper.assertTrue(creative.gameMode.destroyBlock(creativePos), "creative break should remove block");
                singleDrop(helper, creativePos, shutter, "creative break of mixer_bronze");
                level.getEntitiesOfClass(ItemEntity.class, new AABB(creativePos).inflate(2.0D))
                        .forEach(ItemEntity::discard);
            } finally {
                creative.discard();
            }

            // 9. Chunk unload (setRemoved) clears tracking without dropping covers; NBT retains cover.
            var unloadPos = place(helper, 5, 5, "steam_boiler_bronze");
            var unloadBe =
                    (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(unloadPos);
            helper.assertTrue(
                    unloadBe != null && unloadBe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "unload steam_boiler_bronze should accept shutter_cover");
            helper.assertTrue(
                    ComponentCoverFallback.active().contains(unloadBe),
                    "covered steam_boiler_bronze should be tracked before unload");
            var savedBeforeUnload = NbtCompat.saveWithoutMetadata(unloadBe, level.registryAccess());
            level.getEntitiesOfClass(ItemEntity.class, new AABB(unloadPos).inflate(2.0D))
                    .forEach(ItemEntity::discard);
            unloadBe.setRemoved();
            helper.assertFalse(
                    ComponentCoverFallback.active().contains(unloadBe),
                    "setRemoved must stop tracking without dropping covers");
            helper.assertTrue(
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(unloadPos).inflate(2.0D)).stream()
                            .noneMatch(e -> e.getItem().is(shutter)),
                    "setRemoved must not drop covers");
            var reloadedBoiler = gregtech.content.multiblock.MachineDefinition.finish(
                    new gregtech.content.blockentity.machine.BoilerTankBlockEntity(
                            unloadPos, level.getBlockState(unloadPos)));
            NbtCompat.loadBlockEntity(reloadedBoiler, savedBeforeUnload, level.registryAccess());
            helper.assertTrue(
                    reloadedBoiler.getCover(Direction.UP).is(shutter),
                    "cover NBT must survive chunk unload/reload");

            // 10. EnchantmentHarvestMixin smelts player-mined oak logs, while never smelting detached covers.
            var fireTool = GTToolHelper.displayTool(GTToolType.WRENCH);
            gregtech.bridge.stack.EnchantmentCompat.upgradeAll(
                    fireTool,
                    java.util.Map.of(ResourceLocation.parse("minecraft:fire_aspect"), 3),
                    level.registryAccess());
            var logPos = helper.absolutePos(new BlockPos(2, 1, 5));
            level.setBlockAndUpdate(logPos, Blocks.OAK_LOG.defaultBlockState());
            var smeltedLog = Block.getDrops(
                    level.getBlockState(logPos), level, logPos, null, survival, fireTool);
            helper.assertTrue(
                    smeltedLog.size() == 1 && smeltedLog.get(0).is(Items.CHARCOAL),
                    "EnchantmentHarvestMixin must still smelt oak logs with Fire Aspect III: " + smeltedLog);

            var smeltPos = place(helper, 4, 5, "mixer_bronze");
            var smeltBe = (BasicMachineBlockEntity) level.getBlockEntity(smeltPos);
            helper.assertTrue(smeltBe != null, "smelt fixture mixer_bronze missing");
            gregtech.content.cover.CoverDrops.beginPlayerHarvest(survival, smeltBe);
            gregtech.content.cover.CoverDrops.dropCover(smeltBe, new ItemStack(Items.OAK_LOG));
            gregtech.content.cover.CoverDrops.enterPlayerDestroy(level, smeltPos, smeltBe, survival);
            var endToEndDrops = Block.getDrops(
                    level.getBlockState(smeltPos), level, smeltPos, smeltBe, survival, fireTool);
            helper.assertTrue(
                    endToEndDrops.size() == 2
                            && endToEndDrops.get(0).is(item("mixer_bronze"))
                            && endToEndDrops.get(1).is(Items.OAK_LOG),
                    "end-to-end Block.getDrops with Fire Aspect III must not smelt detached cover: " + endToEndDrops);

            gregtech.content.cover.CoverDrops.beginPlayerHarvest(survival, smeltBe);
            gregtech.content.cover.CoverDrops.dropCover(smeltBe, new ItemStack(Items.OAK_LOG));
            gregtech.content.cover.CoverDrops.enterPlayerDestroy(level, smeltPos, smeltBe, survival);
            var combined = gregtech.content.cover.CoverDrops.appendHarvestDrops(
                    level, smeltPos, smeltBe, survival, List.of(new ItemStack(Items.OAK_LOG)));
            var afterSmelt = gregtech.content.tool.EnchantmentHarvest.smelt(level, fireTool, combined);
            helper.assertTrue(
                    afterSmelt.size() == 2
                            && afterSmelt.get(0).is(Items.CHARCOAL)
                            && afterSmelt.get(1).is(Items.OAK_LOG),
                    "Fire Aspect III must smelt base drop but leave appended detached cover untouched: " + afterSmelt);

            // 11. Replacing a covered fluid pipe next to another fluid pipe must not trigger mid-onRemove neighbor crash.
            var adjPipeA = place(helper, 2, 3, "pipe_large_steel");
            var adjPipeB = place(helper, 3, 3, "pipe_large_steel");
            var pipeABe = (FluidPipeBlockEntity) level.getBlockEntity(adjPipeA);
            helper.assertTrue(
                    pipeABe != null && pipeABe.attachCover(Direction.UP, new ItemStack(shutter)),
                    "adjacent pipe_large_steel should accept shutter_cover");
            level.setBlockAndUpdate(adjPipeA, Blocks.AIR.defaultBlockState());
            singleDrop(helper, adjPipeA, shutter, "replacing covered fluid pipe next to neighbor pipe");
            helper.assertTrue(
                    level.getBlockEntity(adjPipeB) instanceof FluidPipeBlockEntity,
                    "neighbor fluid pipe should remain intact");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(adjPipeA).inflate(2.0D)).forEach(ItemEntity::discard);

            // 12. Breaking a BasicMachineBlockEntity with a strong-signal cover notifies 2-block-away redstone dust.
            var strongPos = place(helper, 1, 2, "mixer_bronze");
            var solidPos = strongPos.east();
            var dustPos = strongPos.east(2);
            level.setBlockAndUpdate(solidPos, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(dustPos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(dustPos, Blocks.REDSTONE_WIRE.defaultBlockState());
            var strongBe = (BasicMachineBlockEntity) level.getBlockEntity(strongPos);
            var detector = new ItemStack(item("activity_detector_running"));
            CoverStackData.putBoolean(detector, INVERTED_KEY, true);
            helper.assertTrue(
                    strongBe != null
                            && strongBe.attachCover(Direction.EAST, detector)
                            && strongBe.panels().configure(Direction.EAST, true, false)
                            && strongBe.getStrongRedstoneSignal(Direction.EAST) == 15,
                    "strong inverted activity_detector_running should emit 15 on EAST");
            helper.assertTrue(
                    level.getBlockState(dustPos).getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER)
                            == 15,
                    "solid neighbor should conduct strong cover signal to redstone dust");
            level.setBlockAndUpdate(strongPos, Blocks.AIR.defaultBlockState());
            helper.assertTrue(
                    level.getBlockState(dustPos).getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER) == 0,
                    "removing strong-signal covered host must de-power redstone dust across solid neighbor");
            singleDrop(helper, strongPos, item("activity_detector_running"), "strong-signal mixer_bronze removal");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(strongPos).inflate(2.0D)).forEach(ItemEntity::discard);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void dynamiteBatchRemovalOfControlledShutteredFluidPipeLeavesAirAndDropsAllCovers(
            GameTestHelper helper) {
        runControlledShutteredPipeBatchRemoval(helper, "pipe_tiny_steel", true);
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void dynamiteBatchRemovalOfControlledShutteredItemPipeLeavesAirAndDropsAllCovers(
            GameTestHelper helper) {
        runControlledShutteredPipeBatchRemoval(helper, "item_pipe_medium_brass", true);
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void fillStyleBatchRemovalOfControlledShutteredPipeLeavesAirAndDropsAllCovers(
            GameTestHelper helper) {
        runControlledShutteredPipeBatchRemoval(helper, "pipe_tiny_steel", false);
    }

    private static void runControlledShutteredPipeBatchRemoval(
            GameTestHelper helper, String pipePath, boolean dynamite) {
        var level = helper.getLevel();
        var pipePos = place(helper, 2, 2, pipePath);
        var redstonePos = pipePos.north();
        var pipeBe = level.getBlockEntity(pipePos);
        var controller = item("cover_controller");
        var shutter = item("shutter_cover");
        helper.assertTrue(
                pipeBe instanceof PanelCoverHost host
                        && host.attachCover(Direction.NORTH, new ItemStack(controller))
                        && host.attachCover(Direction.DOWN, new ItemStack(shutter))
                        && host.attachCover(Direction.EAST, new ItemStack(shutter)),
                pipePath + " should accept cover_controller and two shutter_covers");
        level.setBlockAndUpdate(redstonePos, Blocks.REDSTONE_BLOCK.defaultBlockState());
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(
                            !((PanelCoverHost) pipeBe).panels().shuttered(Direction.EAST),
                            pipePath + " east shutter should open under powered cover_controller");
                    var box = new AABB(pipePos).inflate(4.0D);
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

                    if (dynamite) {
                        gregtech.content.tool.DynamiteExplosion.detonate(level, pipePos.west(), 100f, 0);
                    } else {
                        level.setBlockAndUpdate(redstonePos, Blocks.AIR.defaultBlockState());
                        level.setBlockAndUpdate(pipePos, Blocks.AIR.defaultBlockState());
                    }

                    helper.assertTrue(
                            level.getBlockState(pipePos).isAir(),
                            pipePath + " must stay air after batch removal, found " + level.getBlockState(pipePos));
                    helper.assertTrue(
                            level.getBlockState(redstonePos).isAir(),
                            "north redstone block must be air after batch removal");
                    int pipes = countItemEntities(level, box, item(pipePath));
                    int controllers = countItemEntities(level, box, controller);
                    int shutters = countItemEntities(level, box, shutter);
                    helper.assertTrue(
                            pipes == (dynamite ? 1 : 0) && controllers == 1 && shutters == 2,
                            pipePath
                                    + " batch removal drop mismatch: pipes="
                                    + pipes
                                    + ", controllers="
                                    + controllers
                                    + ", shutters="
                                    + shutters);
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void pressurizedBoilerBreakDestroysCoversWithHost(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");
        var steamFluid = gregtech.content.registry.GTFluids.still("Steam");
        helper.assertTrue(
                steamFluid != null && gregtech.content.registry.GTFluids.isPresent(steamFluid),
                "Steam fluid must be registered");
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);

            // 1. Single-block bronze boiler at barometer 5/31 (64,000 L steam): survival wrench break explodes host
            // and destroys attached covers with it (live-or-die-with-host parity rule).
            var boilerPos = place(helper, 2, 2, "steam_boiler_bronze");
            var boilerBe = (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(boilerPos);
            helper.assertTrue(
                    boilerBe != null
                            && boilerBe.attachCover(Direction.NORTH, new ItemStack(shutter))
                            && boilerBe.attachCover(Direction.EAST, new ItemStack(shutter)),
                    "steam_boiler_bronze should accept two shutter_covers");
            boilerBe.steamTank().setFluid(FluidAmount.of(steamFluid.get(), 1), 64_000L);
            helper.assertTrue(
                    boilerBe.barometerValue() > 4,
                    "steam_boiler_bronze should be pressurized above 4/31, got " + boilerBe.barometerValue());
            var box = new AABB(boilerPos).inflate(5.0D);
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
            survival.getInventory().clearContent();
            survival.setItemInHand(InteractionHand.MAIN_HAND, wrench.copy());
            survival.gameMode.destroyBlock(boilerPos);
            helper.assertTrue(
                    level.getBlockState(boilerPos).isAir(),
                    "pressurized steam_boiler_bronze must be destroyed on survival break");
            helper.assertTrue(
                    survival.getInventory().countItem(shutter) == 0
                            && countItemEntities(level, box, shutter) == 0
                            && survival.getInventory().countItem(item("steam_boiler_bronze")) == 0
                            && countItemEntities(level, box, item("steam_boiler_bronze")) == 0,
                    "pressurized steam_boiler_bronze self-explosion must destroy both host and covers");

            // 2. Large boiler controller (17201) pressurized above 4/31: survival break destroys covers with host.
            var largePos = helper.absolutePos(new BlockPos(2, 1, 2));
            var largeBlock = BuiltInRegistries.BLOCK.stream()
                    .filter(b -> b instanceof gregtech.content.block.machine.OriginalLargeBoilerControllerBlock lb
                            && lb.variant().originalId() == 17201)
                    .findFirst()
                    .orElseThrow();
            level.setBlockAndUpdate(largePos, largeBlock.defaultBlockState());
            var largeBe = (gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity)
                    level.getBlockEntity(largePos);
            helper.assertTrue(
                    largeBe != null
                            && largeBe.attachCover(Direction.NORTH, new ItemStack(shutter))
                            && largeBe.attachCover(Direction.EAST, new ItemStack(shutter)),
                    "large boiler 17201 should accept two shutter_covers");
            var largeTag = NbtCompat.saveWithoutMetadata(largeBe, level.registryAccess());
            var steamTank = new gregtech.engine.fluid.FluidTankGT(largeBe.variant().steamCapacity());
            steamTank.setFluid(FluidAmount.of(steamFluid.get(), 1), largeBe.variant().steamCapacity() / 4);
            var steamNbt = new net.minecraft.nbt.CompoundTag();
            steamTank.writeToNBT(steamNbt, level.registryAccess());
            largeTag.put("gt.steam", steamNbt);
            NbtCompat.loadBlockEntity(largeBe, largeTag, level.registryAccess());
            helper.assertTrue(
                    largeBe.barometerValue() > 4,
                    "large boiler 17201 should be pressurized above 4/31, got " + largeBe.barometerValue());
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
            survival.getInventory().clearContent();
            survival.setItemInHand(InteractionHand.MAIN_HAND, wrench.copy());
            survival.gameMode.destroyBlock(largePos);
            helper.assertTrue(
                    level.getBlockState(largePos).isAir(),
                    "pressurized large boiler 17201 must be destroyed on survival break");
            helper.assertTrue(
                    survival.getInventory().countItem(shutter) == 0
                            && countItemEntities(level, box, shutter) == 0
                            && survival.getInventory().countItem(largeBlock.asItem()) == 0
                            && countItemEntities(level, box, largeBlock.asItem()) == 0,
                    "pressurized large boiler self-explosion must destroy both host and covers");
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void externalExplosionAndOverloadFollowHostDropFateForCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");
        var steamFluid = gregtech.content.registry.GTFluids.still("Steam");
        helper.assertTrue(
                steamFluid != null && gregtech.content.registry.GTFluids.isPresent(steamFluid),
                "Steam fluid must be registered");

        // 1. External explosion where host drops (GT dynamite on bronze mixer): covers drop alongside host.
        var mixerPos = place(helper, 2, 2, "mixer_bronze");
        var mixerBe = (BasicMachineBlockEntity) level.getBlockEntity(mixerPos);
        helper.assertTrue(
                mixerBe != null
                        && mixerBe.attachCover(Direction.NORTH, new ItemStack(shutter))
                        && mixerBe.attachCover(Direction.EAST, new ItemStack(shutter)),
                "mixer_bronze should accept two shutter_covers");
        var mixerBox = new AABB(mixerPos).inflate(4.0D);
        level.getEntitiesOfClass(ItemEntity.class, mixerBox).forEach(ItemEntity::discard);
        gregtech.content.tool.DynamiteExplosion.detonate(level, mixerPos.west(), 100f, 0);
        helper.assertTrue(
                level.getBlockState(mixerPos).isAir()
                        && countItemEntities(level, mixerBox, item("mixer_bronze")) == 1
                        && countItemEntities(level, mixerBox, shutter) == 2,
                "external explosion that drops host must also drop attached covers");
        level.getEntitiesOfClass(ItemEntity.class, mixerBox).forEach(ItemEntity::discard);

        // 2. External explosion where host does not drop (GT dynamite on pressurized bronze boiler): covers vanish.
        var boilerPos = place(helper, 2, 2, "steam_boiler_bronze");
        var boilerBe = (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(boilerPos);
        helper.assertTrue(
                boilerBe != null
                        && boilerBe.attachCover(Direction.NORTH, new ItemStack(shutter))
                        && boilerBe.attachCover(Direction.EAST, new ItemStack(shutter)),
                "steam_boiler_bronze should accept two shutter_covers");
        boilerBe.steamTank().setFluid(FluidAmount.of(steamFluid.get(), 1), 64_000L);
        gregtech.content.tool.DynamiteExplosion.detonate(level, boilerPos.west(), 100f, 0);
        helper.assertTrue(
                level.getBlockState(boilerPos).isAir()
                        && countItemEntities(level, mixerBox, item("steam_boiler_bronze")) == 0
                        && countItemEntities(level, mixerBox, shutter) == 0,
                "external explosion that yields no host drop must also destroy attached covers");

        // 3. MachineOverload low-power self-destruction (no world explosion entity damage): covers still vanish
        // deterministically and strong-signal neighbor dust still de-powers.
        var overloadPos = place(helper, 1, 2, "mixer_bronze");
        var solidPos = overloadPos.east();
        var dustPos = overloadPos.east(2);
        level.setBlockAndUpdate(solidPos, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(dustPos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(dustPos, Blocks.REDSTONE_WIRE.defaultBlockState());
        var overloadBe = (BasicMachineBlockEntity) level.getBlockEntity(overloadPos);
        var detector = new ItemStack(item("activity_detector_running"));
        CoverStackData.putBoolean(detector, INVERTED_KEY, true);
        helper.assertTrue(
                overloadBe != null
                        && overloadBe.attachCover(Direction.EAST, detector)
                        && overloadBe.panels().configure(Direction.EAST, true, false)
                        && level.getBlockState(dustPos)
                                        .getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER)
                                == 15,
                "overload fixture strong-signal cover should power dust across solid block");
        var overloadBox = new AABB(overloadPos).inflate(4.0D);
        level.getEntitiesOfClass(ItemEntity.class, overloadBox).forEach(ItemEntity::discard);
        gregtech.engine.energy.MachineOverload.explode(overloadBe, 0.5F);
        helper.assertTrue(
                level.getBlockState(overloadPos).isAir()
                        && level.getBlockState(dustPos)
                                        .getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER)
                                == 0
                        && countItemEntities(level, overloadBox, item("mixer_bronze")) == 0
                        && countItemEntities(level, overloadBox, item("activity_detector_running")) == 0,
                "machine overload must destroy covers deterministically and de-power 2-block redstone dust");

        // 4. Vanilla level.explode (ExplosionInteraction.BLOCK): pressurized boiler yields no drop -> covers vanish.
        var vanillaBoilerPos = place(helper, 2, 2, "steam_boiler_bronze");
        var vanillaBoiler =
                (gregtech.content.blockentity.machine.BoilerTankBlockEntity) level.getBlockEntity(vanillaBoilerPos);
        helper.assertTrue(
                vanillaBoiler != null
                        && vanillaBoiler.attachCover(Direction.NORTH, new ItemStack(shutter))
                        && vanillaBoiler.attachCover(Direction.EAST, new ItemStack(shutter)),
                "vanilla explosion boiler fixture should accept two shutter_covers");
        vanillaBoiler.steamTank().setFluid(FluidAmount.of(steamFluid.get(), 1), 64_000L);
        var vanillaBox = new AABB(vanillaBoilerPos).inflate(5.0D);
        level.getEntitiesOfClass(ItemEntity.class, vanillaBox).forEach(ItemEntity::discard);
        level.explode(
                null,
                vanillaBoilerPos.getX() + 0.5D,
                vanillaBoilerPos.getY() + 0.5D,
                vanillaBoilerPos.getZ() + 0.5D,
                4.0F,
                net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
        helper.assertTrue(
                level.getBlockState(vanillaBoilerPos).isAir()
                        && countItemEntities(level, vanillaBox, item("steam_boiler_bronze")) == 0
                        && countItemEntities(level, vanillaBox, shutter) == 0,
                "vanilla explosion destroying pressurized boiler without host drop must also destroy covers");

        // 5. Same-tick non-explosion getDrops preview must never leak into a subsequent drop-less onBlockExploded.
        var previewPos = place(helper, 4, 2, "mixer_bronze");
        var previewBe = (BasicMachineBlockEntity) level.getBlockEntity(previewPos);
        helper.assertTrue(
                previewBe != null && previewBe.attachCover(Direction.UP, new ItemStack(shutter)),
                "preview-before-explosion fixture should accept shutter_cover");
        var previewState = level.getBlockState(previewPos);
        var previewDrops = previewState.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        Vec3.atCenterOf(previewPos))
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, previewBe));
        helper.assertTrue(!previewDrops.isEmpty(), "non-explosion preview should see host drop");
        var previewBox = new AABB(previewPos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, previewBox).forEach(ItemEntity::discard);
        var dummyExplosion = new net.minecraft.world.level.Explosion(
                level,
                null,
                previewPos.getX() + 0.5D,
                previewPos.getY() + 0.5D,
                previewPos.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        previewState.onBlockExploded(level, previewPos, dummyExplosion);
        helper.assertTrue(
                level.getBlockState(previewPos).isAir() && countItemEntities(level, previewBox, shutter) == 0,
                "non-explosion getDrops preview must not cause covers to pop on a drop-less onBlockExploded");

        // 6. Interleaved getDrops on block B between block A's canDropFromExplosion/getDrops and onBlockExploded
        // must not overwrite block A's explosion drop tracking.
        var posA = place(helper, 1, 4, "mixer_bronze");
        var posB = place(helper, 4, 4, "mixer_bronze");
        var beA = (BasicMachineBlockEntity) level.getBlockEntity(posA);
        var beB = (BasicMachineBlockEntity) level.getBlockEntity(posB);
        helper.assertTrue(
                beA != null && beB != null && beA.attachCover(Direction.UP, new ItemStack(shutter)),
                "interleaved explosion fixture should accept shutter_cover");
        var stateA = level.getBlockState(posA);
        var stateB = level.getBlockState(posB);
        var expA = new net.minecraft.world.level.Explosion(
                level,
                null,
                posA.getX() + 0.5D,
                posA.getY() + 0.5D,
                posA.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        helper.assertTrue(stateA.canDropFromExplosion(level, posA, expA), "block A should allow explosion drops");
        var dropsA = stateA.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        Vec3.atCenterOf(posA))
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, beA));
        helper.assertTrue(!dropsA.isEmpty(), "block A should produce explosion drop");
        // Interleave a non-explosion getDrops query on unrelated block B.
        stateB.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        Vec3.atCenterOf(posB))
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, beB));
        var boxA = new AABB(posA).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, boxA).forEach(ItemEntity::discard);
        stateA.onBlockExploded(level, posA, expA);
        helper.assertTrue(
                level.getBlockState(posA).isAir() && countItemEntities(level, boxA, shutter) == 1,
                "interleaved getDrops on block B must not clobber block A's explosion cover drop");
        level.getEntitiesOfClass(ItemEntity.class, boxA).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void dynamiteOnLargeBoilerPreservesCalcificationEfficiency(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var largeBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.machine.OriginalLargeBoilerControllerBlock lb
                        && lb.variant().originalId() == 17201)
                .findFirst()
                .orElseThrow();
        level.setBlockAndUpdate(pos, largeBlock.defaultBlockState());
        var boiler =
                (gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(boiler != null, "large boiler 17201 missing");
        var cfg = new net.minecraft.nbt.CompoundTag();
        cfg.putInt("gt.efficiency", 8700);
        boiler.loadItemConfig(cfg);
        var shutter = item("shutter_cover");
        helper.assertTrue(
                boiler.efficiency() == 8700 && boiler.attachCover(Direction.NORTH, new ItemStack(shutter)),
                "large boiler 17201 should hold efficiency 8700 and accept shutter_cover");
        var box = new AABB(pos).inflate(4.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        gregtech.content.tool.DynamiteExplosion.detonate(level, pos.west(), 100f, 0);
        helper.assertTrue(level.getBlockState(pos).isAir(), "large boiler 17201 should be removed by dynamite");
        var droppedController = singleDrop(helper, pos, largeBlock.asItem(), "dynamite large boiler 17201");
        singleDrop(helper, pos, shutter, "dynamite large boiler 17201 cover");
        var data = gregtech.bridge.stack.BlockEntityData.read(droppedController);
        helper.assertTrue(
                data != null
                        && data.getInt("gt.efficiency") == 8700
                        && !data.contains("gt.heat")
                        && !data.contains("gt.steam")
                        && !data.contains("gt.water")
                        && !data.contains("gt_cover_" + Direction.NORTH.ordinal())
                        && !data.contains("gt.component_covers"),
                "dynamite large boiler drop must preserve gt.efficiency=8700 without runtime/cover tags: " + data);

        var placedPos = helper.absolutePos(new BlockPos(4, 1, 2));
        level.setBlockAndUpdate(placedPos, largeBlock.defaultBlockState());
        largeBlock.setPlacedBy(level, placedPos, level.getBlockState(placedPos), null, droppedController);
        var placedBoiler = (gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity)
                level.getBlockEntity(placedPos);
        helper.assertTrue(
                placedBoiler != null && placedBoiler.efficiency() == 8700,
                "re-placed large boiler 17201 must restore efficiency 8700, got "
                        + (placedBoiler == null ? "null" : placedBoiler.efficiency()));
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void automatedBottleCrateStacksWithManualBottleCrate(GameTestHelper helper) {
        var level = helper.getLevel();
        var manualPos = place(helper, 1, 1, "bottle_crate");
        var autoPos = place(helper, 5, 5, "bottle_crate");
        var manualCrate =
                (gregtech.content.blockentity.inventory.BottleCrateBlockEntity) level.getBlockEntity(manualPos);
        var autoCrate = (gregtech.content.blockentity.inventory.BottleCrateBlockEntity) level.getBlockEntity(autoPos);
        helper.assertTrue(manualCrate != null && autoCrate != null, "bottle crates missing");

        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            // Manual crate: player right-click center cell (slot 4) with one glass bottle.
            survival.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
            var centerHit = new BlockHitResult(
                    new Vec3(manualPos.getX() + 0.5D, manualPos.getY() + 0.375D, manualPos.getZ() + 0.5D),
                    Direction.UP,
                    manualPos,
                    false);
            TestGameCompat.useItemOn(
                    level.getBlockState(manualPos),
                    survival.getMainHandItem(),
                    level,
                    survival,
                    InteractionHand.MAIN_HAND,
                    centerHit);
            helper.assertTrue(
                    manualCrate.items().getStackInSlot(4).is(Items.GLASS_BOTTLE),
                    "manual right-click should place glass bottle into center slot 4");

            // Automated crate: insert glass bottle via top item capability into slot 4 (no cover ever attached).
            var topHandler = BlockCapabilities.itemHandler(level, autoPos, Direction.UP);
            helper.assertTrue(
                    topHandler != null && topHandler.insertItem(4, new ItemStack(Items.GLASS_BOTTLE), false).isEmpty(),
                    "top item capability should insert glass bottle into center slot 4");
            var savedAuto = NbtCompat.saveWithoutMetadata(autoCrate, level.registryAccess());
            helper.assertFalse(
                    savedAuto.contains("gt.component_covers"),
                    "capability access on uncovered bottle crate must not allocate gt.component_covers: " + savedAuto);

            // Harvest both with a diamond axe via real destroyBlock.
            var axe = new ItemStack(Items.DIAMOND_AXE);
            var manualBox = new AABB(manualPos).inflate(2.0D);
            var autoBox = new AABB(autoPos).inflate(2.0D);
            level.getEntitiesOfClass(ItemEntity.class, manualBox).forEach(ItemEntity::discard);
            level.getEntitiesOfClass(ItemEntity.class, autoBox).forEach(ItemEntity::discard);
            survival.setItemInHand(InteractionHand.MAIN_HAND, axe.copy());
            helper.assertTrue(survival.gameMode.destroyBlock(manualPos), "diamond axe should break manual crate");
            survival.setItemInHand(InteractionHand.MAIN_HAND, axe.copy());
            helper.assertTrue(survival.gameMode.destroyBlock(autoPos), "diamond axe should break auto crate");

            var manualDrop = singleDrop(helper, manualPos, item("bottle_crate"), "manual bottle_crate");
            var autoDrop = singleDrop(helper, autoPos, item("bottle_crate"), "automated bottle_crate");
            var autoData = gregtech.bridge.stack.BlockEntityData.read(autoDrop);
            helper.assertTrue(
                    autoData != null && !autoData.contains("gt.component_covers"),
                    "automated bottle_crate drop must not contain gt.component_covers: " + autoData);
            helper.assertTrue(
                    StackCompat.mergeable(manualDrop, autoDrop),
                    "manual and automated bottle crates with identical contents must stack");
            level.getEntitiesOfClass(ItemEntity.class, manualBox).forEach(ItemEntity::discard);
            level.getEntitiesOfClass(ItemEntity.class, autoBox).forEach(ItemEntity::discard);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void previewGetDropsBeforePlayerDestroyDoesNotConsumeStagedCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "mixer_bronze");
        var be = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var shutter = item("shutter_cover");
        helper.assertTrue(
                be != null && be.attachCover(Direction.UP, new ItemStack(shutter)),
                "mixer_bronze should accept shutter_cover");
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
            survival.getInventory().clearContent();
            survival.setItemInHand(InteractionHand.MAIN_HAND, wrench);
            var state = level.getBlockState(pos);
            helper.assertTrue(
                    state.onDestroyedByPlayer(level, pos, survival, true, level.getFluidState(pos)),
                    "onDestroyedByPlayer should remove mixer_bronze and stage cover");

            // Simulate an external listener previewing Block.getDrops before formal playerDestroy.
            var preview = Block.getDrops(state, level, pos, be, survival, wrench);
            helper.assertTrue(
                    preview.stream().noneMatch(s -> s.is(shutter)),
                    "non-settling getDrops preview must not hand out staged covers: " + preview);

            // Formal settlement must still deliver the cover once (auto-collected or popped), never 0 or 2.
            var box = new AABB(pos).inflate(2.0D);
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
            state.getBlock().playerDestroy(level, survival, pos, state, be, wrench);
            gregtech.content.cover.ComponentCoverFallbackEvents.onLevelTickPost(level);
            int totalShutters = survival.getInventory().countItem(shutter) + countItemEntities(level, box, shutter);
            int totalMixers = survival.getInventory().countItem(item("mixer_bronze"))
                    + countItemEntities(level, box, item("mixer_bronze"));
            helper.assertTrue(
                    totalShutters == 1 && totalMixers == 1,
                    "formal playerDestroy after preview must yield 1 mixer and 1 shutter, got mixers="
                            + totalMixers
                            + ", shutters="
                            + totalShutters);
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void directDropResourcesWithoutPlayerDestroyDropsCoverOnce(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");
        var directPos = place(helper, 1, 2, "mixer_bronze");
        var directBe = (BasicMachineBlockEntity) level.getBlockEntity(directPos);
        var orphanPos = place(helper, 5, 2, "mixer_bronze");
        var orphanBe = (BasicMachineBlockEntity) level.getBlockEntity(orphanPos);
        helper.assertTrue(
                directBe != null
                        && orphanBe != null
                        && directBe.attachCover(Direction.UP, new ItemStack(shutter))
                        && orphanBe.attachCover(Direction.UP, new ItemStack(shutter)),
                "direct and orphan mixer_bronze fixtures should accept shutter_cover");

        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        survival.getInventory().clearContent();
        survival.setItemInHand(InteractionHand.MAIN_HAND, wrench);

        var directState = level.getBlockState(directPos);
        var directBox = new AABB(directPos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, directBox).forEach(ItemEntity::discard);
        helper.assertTrue(
                directState.onDestroyedByPlayer(level, directPos, survival, true, level.getFluidState(directPos)),
                "direct removal should remove mixer_bronze and stage cover");
        directState.getBlock().destroy(level, directPos, directState);
        Block.dropResources(directState, level, directPos, directBe, survival, wrench);

        var orphanState = level.getBlockState(orphanPos);
        var orphanBox = new AABB(orphanPos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, orphanBox).forEach(ItemEntity::discard);
        helper.assertTrue(
                orphanState.onDestroyedByPlayer(level, orphanPos, survival, true, level.getFluidState(orphanPos)),
                "orphan removal should remove mixer_bronze and stage cover");

        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    try {
                        int totalMixers = survival.getInventory().countItem(item("mixer_bronze"))
                                + countItemEntities(level, directBox, item("mixer_bronze"));
                        int directShutters = survival.getInventory().countItem(shutter)
                                + countItemEntities(level, directBox, shutter);
                        int orphanShutters = countItemEntities(level, orphanBox, shutter);
                        helper.assertTrue(
                                totalMixers == 1 && directShutters == 1,
                                "direct dropResources without playerDestroy must yield 1 mixer and 1 shutter, got mixers="
                                        + totalMixers
                                        + ", shutters="
                                        + directShutters);
                        helper.assertTrue(
                                orphanShutters == 1,
                                "orphan onDestroyedByPlayer without settlement must flush exactly 1 shutter, got "
                                        + orphanShutters);
                    } finally {
                        survival.discard();
                        level.getEntitiesOfClass(ItemEntity.class, directBox).forEach(ItemEntity::discard);
                        level.getEntitiesOfClass(ItemEntity.class, orphanBox).forEach(ItemEntity::discard);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 60)
    public static void breakingUniversalExtenderResetsAdjacentMachineControl(GameTestHelper helper) {
        var level = helper.getLevel();
        var extenderBlock = (gregtech.content.block.misc.SourceExtenderBlock)
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "universal_extender"));
        var northFacing = extenderBlock
                .defaultBlockState()
                .setValue(gregtech.content.block.misc.SourceExtenderBlock.FACING, Direction.NORTH);

        // 1. Universal extender with unpowered redstone_machine_switch stops mixer to its north.
        var mixerPos = place(helper, 1, 2, "mixer_bronze");
        var switchExtPos = helper.absolutePos(new BlockPos(1, 1, 3));
        level.setBlockAndUpdate(switchExtPos, northFacing);
        var mixer = (BasicMachineBlockEntity) level.getBlockEntity(mixerPos);
        var switchExt = (gregtech.content.block.misc.ExtenderBlockEntity) level.getBlockEntity(switchExtPos);
        var machineSwitch = item("redstone_machine_switch");
        helper.assertTrue(
                mixer != null
                        && switchExt != null
                        && switchExt.attachCover(Direction.UP, new ItemStack(machineSwitch)),
                "switch universal_extender fixture should accept redstone_machine_switch");

        // 2. Universal extender with powered redstone_selector sets LV motor mode to 15.
        var motorPos = place(helper, 4, 2, "electric_motor_lv");
        var selExtPos = helper.absolutePos(new BlockPos(4, 1, 3));
        level.setBlockAndUpdate(selExtPos, northFacing);
        var motor = (gregtech.content.blockentity.energy.EnergyNodeBlockEntity) level.getBlockEntity(motorPos);
        var selExt = (gregtech.content.block.misc.ExtenderBlockEntity) level.getBlockEntity(selExtPos);
        var selector = item("redstone_selector");
        helper.assertTrue(
                motor != null && selExt != null && selExt.attachCover(Direction.UP, new ItemStack(selector)),
                "selector universal_extender fixture should accept redstone_selector");
        level.setBlockAndUpdate(selExtPos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());

        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertFalse(
                            mixer.machineControl(null).enabled(),
                            "unpowered redstone_machine_switch on extender should stop north mixer");
                    helper.assertTrue(
                            motor.machineControl(null).mode() == 15,
                            "powered redstone_selector on extender should set north motor mode to 15, got "
                                    + motor.machineControl(null).mode());
                    var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
                    survival.getInventory().clearContent();
                    survival.setItemInHand(InteractionHand.MAIN_HAND, wrench);
                    var switchBox = new AABB(switchExtPos).inflate(2.0D);
                    var selBox = new AABB(selExtPos).inflate(2.0D);
                    level.getEntitiesOfClass(ItemEntity.class, switchBox).forEach(ItemEntity::discard);
                    level.getEntitiesOfClass(ItemEntity.class, selBox).forEach(ItemEntity::discard);
                    helper.assertTrue(
                            survival.gameMode.destroyBlock(switchExtPos),
                            "wrench should break switch universal_extender");
                    helper.assertTrue(
                            survival.gameMode.destroyBlock(selExtPos),
                            "wrench should break selector universal_extender");
                    int switches = survival.getInventory().countItem(machineSwitch)
                            + countItemEntities(level, switchBox, machineSwitch);
                    int selectors = survival.getInventory().countItem(selector)
                            + countItemEntities(level, selBox, selector);
                    helper.assertTrue(
                            switches == 1 && selectors == 1,
                            "breaking both extenders must yield exactly 1 switch and 1 selector, got "
                                    + switches
                                    + ", "
                                    + selectors);
                    level.getEntitiesOfClass(ItemEntity.class, switchBox).forEach(ItemEntity::discard);
                    level.getEntitiesOfClass(ItemEntity.class, selBox).forEach(ItemEntity::discard);
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(
                                mixer.machineControl(null).enabled(),
                                "north mixer must re-enable after removing controlling universal_extender");
                        var mixerTag = NbtCompat.saveWithoutMetadata(mixer, level.registryAccess());
                        helper.assertFalse(
                                mixerTag.getBoolean("gt.control_stopped"),
                                "mixer NBT must not keep gt.control_stopped=true after extender removal: " + mixerTag);
                        helper.assertTrue(
                                motor.machineControl(null).mode() == 0,
                                "north motor mode must reset to 0 after removing selector universal_extender, got "
                                        + motor.machineControl(null).mode());
                    } finally {
                        survival.discard();
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 80)
    public static void burningWoodenPipePreservesDrainIntakeBatch(GameTestHelper helper) {
        var level = helper.getLevel();
        var pipePos = helper.absolutePos(new BlockPos(3, 2, 3));
        var sourcePos = pipePos.west();
        var drumPos = pipePos.east();

        for (var side : Direction.values()) {
            if (side != Direction.EAST) level.setBlockAndUpdate(sourcePos.relative(side), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(sourcePos, Blocks.LAVA.defaultBlockState());
        var woodPipe = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "pipe_medium_wood"));
        level.setBlockAndUpdate(
                pipePos,
                woodPipe.defaultBlockState()
                        .setValue(gregtech.content.transport.pipe.fluid.FluidPipeBlock.WEST, true)
                        .setValue(gregtech.content.transport.pipe.fluid.FluidPipeBlock.EAST, true));
        level.setBlockAndUpdate(drumPos, GTTanks.DRUM_STEEL.get().defaultBlockState());

        var pipe = (FluidPipeBlockEntity) level.getBlockEntity(pipePos);
        var drum = (gregtech.content.blockentity.machine.TankBlockEntity) level.getBlockEntity(drumPos);
        var drainItem = item(gregtech.content.cover.CoverAttachmentBehaviors.DRAIN);
        helper.assertTrue(
                pipe != null
                        && drum != null
                        && level.getFluidState(sourcePos).isSource()
                        && pipe.attachCover(Direction.WEST, new ItemStack(drainItem)),
                "wood pipe lava drain fixture should initialize cleanly");
        var box = new AABB(pipePos).inflate(3.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        level.getBlockState(pipePos).isAir(),
                        "wooden pipe should burn down after intaking lava"))
                .thenExecute(() -> {
                    helper.assertFalse(
                            level.getFluidState(sourcePos).isSource(),
                            "lava source should have been drained into the cover batch");
                    helper.assertTrue(
                            drum.getFluidInTank(0).isEmpty(),
                            "drum should receive 0 mB when wooden pipe burns on lava intake");
                    var droppedDrain = singleDrop(helper, pipePos, drainItem, "burned wooden pipe drain cover");
                    var tag = StackData.read(droppedDrain);
                    long storedAmount = tag == null ? 0L : tag.getCompound("gt.cover.intake").getLong("Amount");
                    helper.assertTrue(
                            storedAmount == 1000L,
                            "dropped drain cover must preserve 1000 mB intake batch on mid-dispatch burn, got "
                                    + storedAmount
                                    + " ("
                                    + tag
                                    + ")");
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void extraGetDropsDuringExplosionDoesNotClobberCoverDrop(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = place(helper, 2, 2, "mixer_bronze");
        var be = level.getBlockEntity(pos);
        var shutter = item("shutter_cover");
        helper.assertTrue(
                be instanceof PanelCoverHost host && host.attachCover(Direction.UP, new ItemStack(shutter)),
                "mixer_bronze should accept shutter_cover");

        var state = level.getBlockState(pos);
        var explosion = new net.minecraft.world.level.Explosion(
                level,
                null,
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var emitted = new ArrayList<ItemStack>();
        var box = new AABB(pos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        var emptyDropsProbe = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        Vec3.atCenterOf(pos))
                .withParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, be);
//? if >=1.21.1 {
        /*state.onExplosionHit(level, pos, explosion, (stack, dropPos) -> {
            emitted.add(stack);
            // Extra drops query returning empty during the same explosion must not overwrite the recorded true.
            gregtech.content.cover.CoverHostHooks.drops(state, emptyDropsProbe, List.of());
        });
*///?} else {
        if (state.canDropFromExplosion(level, pos, explosion)) {
            emitted.addAll(state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                            Vec3.atCenterOf(pos))
                    .withParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                    .withOptionalParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, be)));
            // Extra drops query returning empty during the same explosion must not overwrite the recorded true.
            gregtech.content.cover.CoverHostHooks.drops(state, emptyDropsProbe, List.of());
        }
        state.onBlockExploded(level, pos, explosion);
//?}
        helper.assertTrue(
                level.getBlockState(pos).isAir()
                        && emitted.size() == 1
                        && countItemEntities(level, box, shutter) == 1,
                "extra getDrops during explosion must not clobber cover drop, emitted="
                        + emitted.size()
                        + ", shutters="
                        + countItemEntities(level, box, shutter));
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void extraCanDropFromExplosionDuringExplosionDoesNotClobberCoverDrop(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = item("shutter_cover");

        // 1. Same host + same Explosion repeated canDropFromExplosion inside drop callback must stay idempotent.
        var pos = place(helper, 2, 2, "mixer_bronze");
        var be = level.getBlockEntity(pos);
        helper.assertTrue(
                be instanceof PanelCoverHost host && host.attachCover(Direction.UP, new ItemStack(shutter)),
                "mixer_bronze should accept shutter_cover on top");
        var state = level.getBlockState(pos);
        var explosion = new net.minecraft.world.level.Explosion(
                level,
                null,
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var box = new AABB(pos).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
//? if >=1.21.1 {
        /*state.onExplosionHit(level, pos, explosion, (stack, dropPos) -> {
            Block.popResource(level, dropPos, stack);
            state.canDropFromExplosion(level, pos, explosion);
        });
*///?} else {
        if (state.canDropFromExplosion(level, pos, explosion)) {
            for (var drop : state.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                            Vec3.atCenterOf(pos))
                    .withParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, ItemStack.EMPTY)
                    .withOptionalParameter(
                            net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, be))) {
                Block.popResource(level, pos, drop);
                state.canDropFromExplosion(level, pos, explosion);
            }
        }
        state.onBlockExploded(level, pos, explosion);
//?}
        helper.assertTrue(
                level.getBlockState(pos).isAir()
                        && countItemEntities(level, box, item("mixer_bronze")) == 1
                        && countItemEntities(level, box, shutter) == 1,
                "repeated canDropFromExplosion for same explosion must keep host and cover drop, hosts="
                        + countItemEntities(level, box, item("mixer_bronze"))
                        + ", shutters="
                        + countItemEntities(level, box, shutter));
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        // 2. Different Explosion instances remain isolated: a prior recorded probe cannot make a later no-drop blast
        // leak covers.
        var posB = place(helper, 4, 2, "mixer_bronze");
        var beB = level.getBlockEntity(posB);
        helper.assertTrue(
                beB instanceof PanelCoverHost hostB && hostB.attachCover(Direction.UP, new ItemStack(shutter)),
                "second mixer_bronze should accept shutter_cover on top");
        var stateB = level.getBlockState(posB);
        var priorBlast = new net.minecraft.world.level.Explosion(
                level,
                null,
                posB.getX() + 0.5D,
                posB.getY() + 0.5D,
                posB.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var realBlast = new net.minecraft.world.level.Explosion(
                level,
                null,
                posB.getX() + 0.5D,
                posB.getY() + 0.5D,
                posB.getZ() + 0.5D,
                2.0F,
                false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var boxB = new AABB(posB).inflate(2.0D);
        level.getEntitiesOfClass(ItemEntity.class, boxB).forEach(ItemEntity::discard);
        stateB.canDropFromExplosion(level, posB, priorBlast);
        Block.getDrops(stateB, level, posB, beB);
        stateB.canDropFromExplosion(level, posB, realBlast);
        stateB.onBlockExploded(level, posB, realBlast);
        helper.assertTrue(
                level.getBlockState(posB).isAir() && countItemEntities(level, boxB, shutter) == 0,
                "different explosion instance must reset prior drop state rather than leak covers, shutters="
                        + countItemEntities(level, boxB, shutter));
        level.getEntitiesOfClass(ItemEntity.class, boxB).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 60)
    public static void dynamiteOnCraftingTablesPreservesRecoveredFluids(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var shutter = item("shutter_cover");
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            verifyDynamiteCraftingTableRefunds(helper, survival, "advanced_crafting_table", false, 2, shutter, lookup);
            verifyDynamiteCraftingTableRefunds(helper, survival, "charging_crafting_table", true, 5, shutter, lookup);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    private static void verifyDynamiteCraftingTableRefunds(
            GameTestHelper helper,
            net.minecraft.server.level.ServerPlayer survival,
            String path,
            boolean withWestShutter,
            int z,
            Item shutter,
            HolderLookup.Provider lookup) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, z));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(table != null, path + " entity missing");

        var saved = NbtCompat.saveWithoutMetadata(table, lookup);
        var refunds = new ListTag();
        refunds.add(NbtCompat.saveFluid(FluidAmount.of(Fluids.WATER, 360), lookup));
        saved.put("gt.crafting.refunds", refunds);
        NbtCompat.loadBlockEntityWithComponents(table, saved, lookup);
        // Also populate inventory and toggle a runtime mode to verify only gt.crafting.refunds survives on the item.
        table.items().setStackInSlot(35, new ItemStack(Items.COBBLESTONE, 3));
        table.toggleMode(true, false);
        if (withWestShutter) {
            helper.assertTrue(
                    table.attachCover(Direction.WEST, new ItemStack(shutter)),
                    path + " should accept west shutter_cover");
        }

        var loadedTag = NbtCompat.saveWithoutMetadata(table, lookup);
        helper.assertTrue(
                readRefundWaterAmount(loadedTag, lookup) == 360L,
                path + " fixture failed to load 360 mB refund water: " + loadedTag);

        var box = new AABB(pos).inflate(4.0D);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        gregtech.content.tool.DynamiteExplosion.detonate(level, pos.east(), 100f, 0);
        helper.assertTrue(level.getBlockState(pos).isAir(), path + " should be removed by dynamite");

        var droppedTable = singleDrop(helper, pos, block.asItem(), "dynamite " + path);
        int droppedCovers = countItemEntities(level, box, shutter);
        helper.assertTrue(
                droppedCovers == (withWestShutter ? 1 : 0),
                path + " expected " + (withWestShutter ? 1 : 0) + " dropped shutter, got " + droppedCovers);
        var dropData = BlockEntityData.read(droppedTable);
        helper.assertTrue(
                dropData != null
                        && readRefundWaterAmount(dropData, lookup) == 360L
                        && !dropData.contains("Inventory")
                        && !dropData.contains("Modes")
                        && !dropData.contains("gt_cover_" + Direction.WEST.ordinal())
                        && !dropData.contains("gt.component_covers")
                        && !dropData.contains("gt.cover.stopped"),
                path + " dynamite drop must keep only gt.crafting.refunds=360mB water: " + dropData);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        // Place the dropped stack back with a survival player and verify refunds restore cleanly.
        var placedPos = helper.absolutePos(new BlockPos(5, 2, z));
        var floorPos = placedPos.below();
        level.setBlockAndUpdate(floorPos, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(placedPos, Blocks.AIR.defaultBlockState());
        var stackToPlace = droppedTable.copy();
        survival.setPos(placedPos.getX() + 0.5D, placedPos.getY() + 1.0D, placedPos.getZ() + 2.0D);
        survival.setItemInHand(InteractionHand.MAIN_HAND, stackToPlace);
        var hit = new BlockHitResult(Vec3.atCenterOf(floorPos).add(0, 0.5D, 0), Direction.UP, floorPos, false);
        var result = survival.gameMode.useItemOn(survival, level, stackToPlace, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(
                result.consumesAction() && level.getBlockState(placedPos).is(block),
                path + " dropped stack should place back cleanly, result=" + result);
        var replaced = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(placedPos);
        helper.assertTrue(replaced != null, path + " replaced entity missing");
        var replacedTag = NbtCompat.saveWithoutMetadata(replaced, lookup);
        helper.assertTrue(
                readRefundWaterAmount(replacedTag, lookup) == 360L
                        && (replaced.modes() & 1) == 0
                        && replaced.items().getStackInSlot(35).isEmpty()
                        && !replaced.hasAttachedCovers(),
                path + " replaced table must restore 360 mB refund without inventory/modes/covers: " + replacedTag);
        level.removeBlock(placedPos, false);
        level.removeBlock(floorPos, false);
    }

    private static long readRefundWaterAmount(CompoundTag tag, HolderLookup.Provider lookup) {
        long total = 0L;
        for (var entry : tag.getList("gt.crafting.refunds", 10)) {
            if (!(entry instanceof CompoundTag compound)) continue;
            var fluid = NbtCompat.readFluid(compound, lookup);
            if (fluid != null && fluid.fluid() == Fluids.WATER) total += fluid.amount();
        }
        return total;
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 60)
    public static void explodingLargeCrucibleDestroysAttachedCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(3, 2, 3));
        var controller = gregtech.content.registry.GTMultiblocks.findPart(17302).get();
        var wall = gregtech.content.multiblock.LargeMachineParts.block(18002).defaultBlockState();
        level.setBlockAndUpdate(origin, controller.defaultBlockState());
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                for (int y = 0; y <= 2; y++) {
                    if (x != 0 || z != 0) level.setBlockAndUpdate(origin.offset(x, y, z), wall);
                }
            }
        }
        var crucible = (gregtech.content.blockentity.machine.LargeCrucibleControllerBlockEntity)
                level.getBlockEntity(origin);
        var shutter = item("shutter_cover");
        helper.assertTrue(crucible != null, "large crucible controller entity missing");
        var box = new AABB(origin).inflate(6.0D);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        crucible.isStructureOk(), "large crucible fixture should form before explosive test"))
                .thenExecute(() -> {
                    helper.assertTrue(
                            crucible.attachCover(Direction.DOWN, new ItemStack(shutter)),
                            "formed large crucible controller should accept shutter_cover on bottom face");
                    long heatPerK = gregtech.engine.machine.crucible.ThermalStep.requiredEnergy(
                            crucible.spec().smeltingThermalMassKg());
                    crucible.insertHeat((1450 - crucible.getTemperature()) * heatPerK, false);
                    var items = BlockCapabilities.itemHandler(level, origin, Direction.UP);
                    helper.assertTrue(
                            items != null && items.insertItem(0, new ItemStack(Items.GUNPOWDER), false).isEmpty(),
                            "formed large crucible should accept gunpowder");
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        level.getBlockState(origin).isAir(),
                        "heated large crucible with gunpowder should self-explode"))
                .thenExecute(() -> {
                    helper.assertTrue(
                            countItemEntities(level, box, shutter) == 0,
                            "exploding large crucible must destroy attached cover with host, got "
                                    + countItemEntities(level, box, shutter));
                    level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
                })
                .thenSucceed();
    }

    private static int countItemEntities(
            net.minecraft.server.level.ServerLevel level, AABB box, Item expected) {
        int count = 0;
        for (var entity : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (entity.getItem().is(expected)) count += entity.getItem().getCount();
        }
        return count;
    }

    // ── Shared fixtures ─────────────────────────────────────────────────────────

    /** Places a GT block at a relative test position and returns its absolute position. */
    private static BlockPos place(GameTestHelper helper, int x, int z, String path) {
        var pos = helper.absolutePos(new BlockPos(x, 1, z));
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return pos;
    }

    /** A server-side player without a client connection, as the other cover tests use. */
    private static Player mockPlayer(GameTestHelper helper) {
        return TestGameCompat.mockPlayer(helper);
    }

    /** Right-clicks one block face with {@code held} through the block's own use path. */
    private static boolean click(Player player, BlockPos pos, Direction face, ItemStack held) {
        var hit = new BlockHitResult(
                Vec3.atCenterOf(pos)
                        .add(face.getStepX() * 0.5D, face.getStepY() * 0.5D, face.getStepZ() * 0.5D),
                face,
                pos,
                false);
        return click(player, hit, held);
    }

    private static boolean click(Player player, BlockHitResult hit, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var level = player.level();
        BlockState state = level.getBlockState(hit.getBlockPos());
        return TestGameCompat.useItemOn(state, held, level, player, InteractionHand.MAIN_HAND, hit);
    }

    /**
     * Clicks every guarded tool on one filter cover and checks the tool never becomes the stored filter.
     *
     * <p>{@code reinstall} restores a clean cover holding an iron filter, because a crowbar click removes
     * the cover and a soft-hammer click clears the filter.</p>
     */
    private static void assertToolsNeverBecomeTheFilter(GameTestHelper helper, Player player, BlockPos pos,
            Direction face, List<GTToolType> guardedTools, Runnable reinstall, Supplier<ItemStack> filter) {
        for (var type : guardedTools) {
            reinstall.run();
            helper.assertTrue(
                    filter.get().is(Items.IRON_INGOT),
                    "the tool guard fixture lost its iron filter before " + type);
            click(player, pos, face, GTToolHelper.displayTool(type));
            var stored = filter.get();
            helper.assertTrue(
                    stored.isEmpty() || stored.is(Items.IRON_INGOT),
                    type + " wrote itself into the item filter: " + stored);
        }
    }

    /** The item stored under {@code gt.filter.item} on a cover stack. */
    private static ItemStack storedItem(ItemStack cover, HolderLookup.Provider lookup) {
        return CoverUtilityBehaviors.itemFilter(cover, lookup);
    }

    /** The fluid stored under {@code gt.filter.fluid} on a cover stack. */
    private static FluidAmount storedFluid(ItemStack cover, HolderLookup.Provider lookup) {
        return CoverUtilityBehaviors.fluidFilter(cover, lookup);
    }

    /** The item filter of a filtered logistics bus. */
    private static ItemStack logisticsItem(LogisticsWireBlockEntity wire, Direction face,
            HolderLookup.Provider lookup) {
        return LogisticsCoverInteraction.itemFilter(wire.logisticsCovers().get(face), lookup);
    }

    /** The fluid filter of a filtered logistics bus. */
    private static FluidAmount logisticsFluid(LogisticsWireBlockEntity wire, Direction face,
            HolderLookup.Provider lookup) {
        return LogisticsCoverInteraction.fluidFilter(wire.logisticsCovers().get(face), lookup);
    }

    /** A pre-filled creative fluid tank carrying 1000 mB of {@code fluid}. */
    private static ItemStack display(HolderLookup.Provider lookup, net.minecraft.world.level.material.Fluid fluid) {
        return gregtech.engine.fluid.CreativeFluidTankData.createStack(FluidAmount.of(fluid, 1000), lookup);
    }

    private static boolean isFluid(FluidAmount stack, net.minecraft.world.level.material.Fluid fluid) {
        return stack.fluid() == fluid && stack.amount() == 1000;
    }

    private static boolean inverted(ItemStack cover) {
        return StackData.getBoolean(cover, INVERTED_KEY, false);
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void massStorageFrontCoversHideDisplayAndBlockPanelClicks(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = new ItemStack(item("shutter_cover"));
        var itemFilter = new ItemStack(item("item_filter"));
        var decorative = new ItemStack(item("crafting_table_cover"));
        var itemBarrelBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.inventory.ItemBarrelBlock)
                .findFirst()
                .orElseThrow();
        var massStorageBlocks = List.of(
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mass_storage_steel")),
                BuiltInRegistries.BLOCK.get(
                        ResourceLocation.fromNamespaceAndPath("gt6ce", "logistics_mass_storage_steel")),
                itemBarrelBlock);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var interactPlayer = mockPlayer(helper);
        for (var block : massStorageBlocks) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var be = level.getBlockEntity(pos);
            helper.assertTrue(
                    be instanceof gregtech.content.blockentity.inventory.MassStorageBlockEntity store
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, shutter)
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.NORTH, itemFilter)
                            && store.attachCover(Direction.UP, shutter.copy())
                            && store.attachCover(Direction.NORTH, itemFilter.copy()),
                    block + " must accept functional covers");
            var store = (gregtech.content.blockentity.inventory.MassStorageBlockEntity) be;
            var front = store.getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            // Non-opaque cover on front: face remains visible, but front panel click is blocked.
            helper.assertTrue(
                    front == Direction.NORTH && store.hasCoverOn(front) && store.isFaceVisible(),
                    block + " non-opaque front cover must keep face visible and mark front covered");
            var centerFront = new BlockHitResult(
                    new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ()), front, pos, false);
            interactPlayer.setShiftKeyDown(false);
            interactPlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 4));
            var coveredUse = ((gregtech.content.block.inventory.MassStorageBlock) block)
                    .useBlock(store.getBlockState(), level, pos, interactPlayer, InteractionHand.MAIN_HAND, centerFront);
            helper.assertTrue(
                    coveredUse == net.minecraft.world.InteractionResult.PASS && store.stored() == 0,
                    block + " must ignore front deposit while front face is covered");

            // Opaque cover on front: hides front display and still blocks front panel click.
            store.removeCover(front);
            helper.assertTrue(
                    !store.hasCoverOn(front) && store.isFaceVisible() && store.attachCover(front, decorative.copy()),
                    block + " must accept opaque cover on front");
            helper.assertFalse(
                    store.isFaceVisible(),
                    block + " opaque front cover must hide front item/numeral display");

            // Removing front cover restores visibility and front panel deposit.
            store.removeCover(front);
            helper.assertTrue(
                    !store.hasCoverOn(front) && store.isFaceVisible(),
                    block + " removing front cover must restore front visibility");
            var uncoveredUse = ((gregtech.content.block.inventory.MassStorageBlock) block)
                    .useBlock(store.getBlockState(), level, pos, interactPlayer, InteractionHand.MAIN_HAND, centerFront);
            helper.assertTrue(
                    uncoveredUse.consumesAction() && store.stored() == 4,
                    block + " must accept front deposit once front cover is removed");

            // Logistics cover on front of LogisticsMassStorageBlockEntity also blocks front panel click.
            if (store instanceof gregtech.content.logistics.LogisticsCoverHost logistics) {
                var bus = new ItemStack(item("generic_logistics_storage_bus"));
                helper.assertTrue(
                        logistics.logisticsCovers().attach(front, bus)
                                && store.hasCoverOn(front)
                                && store.isFaceVisible(),
                        block + " logistics front cover must mark front covered without hiding display");
                interactPlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 2));
                var busBlocked = ((gregtech.content.block.inventory.MassStorageBlock) block)
                        .useBlock(
                                store.getBlockState(), level, pos, interactPlayer, InteractionHand.MAIN_HAND, centerFront);
                helper.assertTrue(
                        busBlocked == net.minecraft.world.InteractionResult.PASS && store.stored() == 4,
                        block + " must ignore front deposit while logistics cover occupies front face");
                logistics.logisticsCovers().remove(front);
            }
            store.removeCover(Direction.UP);
            level.removeBlock(pos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void massStorageAutomaticOutputRespectsBottomCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var storagePos = helper.absolutePos(new BlockPos(2, 2, 2));
        var belowPos = storagePos.below();
        var storageBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "mass_storage_steel"));
        level.setBlockAndUpdate(belowPos, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(storagePos, storageBlock.defaultBlockState());
        var store = (gregtech.content.blockentity.inventory.MassStorageBlockEntity) level.getBlockEntity(storagePos);
        var barrel = (net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(belowPos);
        helper.assertTrue(store != null && barrel != null, "missing mass storage or vanilla barrel fixture");

        helper.assertTrue(store.insert(new ItemStack(Items.IRON_INGOT, 4)) == 4, "failed to load iron ingots");
        store.toggleAutoOutput();
        var closedShutter = new ItemStack(item("shutter_cover"));
        CoverStackData.putBoolean(closedShutter, INVERTED_KEY, true);
        helper.assertTrue(
                store.attachCover(Direction.DOWN, closedShutter) && store.isCoverShuttered(Direction.DOWN),
                "closed shutter must seal bottom face of mass storage");
        var bottomCap = gregtech.bridge.capability.BlockCapabilities.itemHandler(level, storagePos, Direction.DOWN);
        helper.assertTrue(
                bottomCap != null && bottomCap.extractItem(0, 4, true).isEmpty(),
                "closed bottom shutter must block simulated bottom capability extraction");

        store.tickAutomaticOutput();
        helper.assertTrue(
                store.stored() == 4 && barrel.getItem(0).isEmpty(),
                "closed bottom shutter must block automatic output into container below");

        // Opening the shutter restores automatic output into the barrel below.
        helper.assertTrue(
                store.panels().configure(Direction.DOWN, false, false) && !store.isCoverShuttered(Direction.DOWN),
                "configuring shutter should open bottom face");
        store.tickAutomaticOutput();
        helper.assertTrue(
                store.stored() == 0 && barrel.getItem(0).is(Items.IRON_INGOT) && barrel.getItem(0).getCount() == 4,
                "opening bottom shutter must restore automatic output into container below");

        // Verify the drop-into-air ejection path also honors a closed bottom shutter.
        level.removeBlock(belowPos, false);
        var dropBox = new AABB(belowPos).inflate(1.0);
        level.getEntitiesOfClass(ItemEntity.class, dropBox).forEach(ItemEntity::discard);
        helper.assertTrue(store.insert(new ItemStack(Items.IRON_INGOT, 3)) == 3, "failed to reload iron ingots");
        helper.assertTrue(
                store.panels().configure(Direction.DOWN, false, false) && store.isCoverShuttered(Direction.DOWN),
                "re-closing shutter must seal bottom face before air ejection");
        store.tickAutomaticOutput();
        helper.assertTrue(
                store.stored() == 3
                        && level.getEntitiesOfClass(ItemEntity.class, dropBox, e -> e.getItem().is(Items.IRON_INGOT))
                                .isEmpty(),
                "closed bottom shutter must block air ejection below");

        helper.assertTrue(
                store.panels().configure(Direction.DOWN, false, false) && !store.isCoverShuttered(Direction.DOWN),
                "re-opening shutter must allow air ejection");
        store.tickAutomaticOutput();
        var dropped = level.getEntitiesOfClass(ItemEntity.class, dropBox, e -> e.getItem().is(Items.IRON_INGOT));
        helper.assertTrue(
                store.stored() == 0 && dropped.size() == 1 && dropped.get(0).getItem().getCount() == 3,
                "opening bottom shutter must restore air ejection below");
        dropped.forEach(ItemEntity::discard);
        store.removeCover(Direction.DOWN);
        level.removeBlock(storagePos, false);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void massStorageToolsBypassItemFilterWithoutOverwritingSample(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = (gregtech.content.block.inventory.MassStorageBlock) BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "mass_storage_steel"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var store = (gregtech.content.blockentity.inventory.MassStorageBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(store != null, "missing mass storage fixture");
        var front = store.getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
        var filter = new ItemStack(item("item_filter"));
        helper.assertTrue(store.attachCover(front, filter), "failed to attach front item filter");

        var player = mockPlayer(helper);
        player.setShiftKeyDown(false);
        var frontHit = new BlockHitResult(
                new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ()), front, pos, false);

        // Set iron ingot as filter sample via the real RightClickBlock cover event path.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT));
        var sampleEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, frontHit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(sampleEvent));
        helper.assertTrue(
                sampleEvent.isCanceled() && storedItem(store.getCover(front), lookup).is(Items.IRON_INGOT),
                "iron ingot click must configure front item filter sample");

        // Monkey wrench must not overwrite filter sample and must reach host mode toggle.
        var monkeyWrench = GTToolHelper.displayTool(GTToolType.MONKEY_WRENCH);
        player.setItemInHand(InteractionHand.MAIN_HAND, monkeyWrench);
        var monkeyEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, frontHit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(monkeyEvent));
        helper.assertTrue(
                !monkeyEvent.isCanceled() && storedItem(store.getCover(front), lookup).is(Items.IRON_INGOT),
                "monkey wrench must bypass item filter without overwriting its iron ingot sample");
        var monkeyUse = block.useBlock(store.getBlockState(), level, pos, player, InteractionHand.MAIN_HAND, frontHit);
        helper.assertTrue(
                monkeyUse.consumesAction() && store.autoOutput(),
                "monkey wrench must still toggle mass storage auto-output");

        // Wire cutter must not overwrite filter sample and must reach host overflow toggle.
        var wireCutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
        player.setItemInHand(InteractionHand.MAIN_HAND, wireCutter);
        var cutterEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, frontHit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(cutterEvent));
        helper.assertTrue(
                !cutterEvent.isCanceled() && storedItem(store.getCover(front), lookup).is(Items.IRON_INGOT),
                "wire cutter must bypass item filter without overwriting its iron ingot sample");
        var cutterUse = block.useBlock(store.getBlockState(), level, pos, player, InteractionHand.MAIN_HAND, frontHit);
        helper.assertTrue(
                cutterUse.consumesAction() && store.emitsOverflow(),
                "wire cutter must still toggle mass storage overflow");

        // Screwdriver keeps cover configuration priority (toggles filter invert instead of host filter-reset).
        boolean wasInverted = inverted(store.getCover(front));
        var screwdriver = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
        player.setItemInHand(InteractionHand.MAIN_HAND, screwdriver);
        var screwEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, frontHit);
        ComponentCoverEvents.use(EventBusBridge.rightClickBlock(screwEvent));
        helper.assertTrue(
                screwEvent.isCanceled()
                        && inverted(store.getCover(front)) != wasInverted
                        && storedItem(store.getCover(front), lookup).is(Items.IRON_INGOT)
                        && !store.resetsFilter(),
                "screwdriver must still prioritize toggling filter mode over host filter-reset");

        store.removeCover(front);
        level.removeBlock(pos, false);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void fluidBarrelsAndCanistersAcceptOnlyDecorativeCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var shutter = new ItemStack(item("shutter_cover"));
        var fluidFilter = new ItemStack(item("fluid_filter"));
        var crafting = new ItemStack(item("crafting_table_cover"));
        var blank = new ItemStack(item("blank_cover"));
        var warning = new ItemStack(item("warning_cover"));
        helper.assertTrue(
                gregtech.content.cover.CoverAdmission.isDecorative(crafting)
                        && gregtech.content.cover.CoverAdmission.isDecorative(blank)
                        && gregtech.content.cover.CoverAdmission.isDecorative(warning)
                        && !gregtech.content.cover.CoverAdmission.isDecorative(shutter),
                "decorative cover classification mismatch");

        var plasticCanisterBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.machine.TankBlock tank
                        && tank.spec().type() == gregtech.engine.machine.TankSpec.TankType.PLASTIC_CANISTER)
                .findFirst()
                .orElseThrow();
        for (var block : List.of(
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel")),
                plasticCanisterBlock)) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var be = level.getBlockEntity(pos);
            helper.assertTrue(
                    be instanceof PanelCoverHost host
                            && !gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, shutter)
                            && !gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, fluidFilter)
                            && !CoverPlacement.canPlace(level, pos, Direction.UP, shutter)
                            && !host.attachCover(Direction.UP, shutter.copy()),
                    block + " must refuse functional covers");
            var host = (PanelCoverHost) be;
            for (var decorative : List.of(crafting, blank, warning)) {
                helper.assertTrue(
                        gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, decorative)
                                && CoverPlacement.canPlace(level, pos, Direction.UP, decorative)
                                && host.attachCover(Direction.UP, decorative.copy()),
                        block + " must preview and attach decorative cover " + decorative);
                host.removeCover(Direction.UP);
            }
            level.removeBlock(pos, false);
        }
        for (var path : List.of("drum_steel", "logistics_tank")) {
            var tankPos = place(helper, 2, 2, path);
            var be = level.getBlockEntity(tankPos);
            helper.assertTrue(
                    be instanceof PanelCoverHost host
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.UP, shutter)
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.NORTH, blank)
                            && gregtech.content.cover.CoverAdmission.allowCover(be, Direction.SOUTH, warning)
                            && host.attachCover(Direction.UP, shutter.copy())
                            && host.attachCover(Direction.NORTH, blank.copy())
                            && host.attachCover(Direction.SOUTH, warning.copy()),
                    path + " must accept both functional and decorative covers");
            var host = (PanelCoverHost) be;
            host.removeCover(Direction.UP);
            host.removeCover(Direction.NORTH);
            host.removeCover(Direction.SOUTH);
            level.removeBlock(tankPos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void disallowedHostsRefuseCoversAndKeepDynamicShapeAndLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var shutter = new ItemStack(item("shutter_cover"));
        var decorative = new ItemStack(item("crafting_table_cover"));
        var chestBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "chest_steel"));
        var zpmBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.energy.ZpmModuleBlock)
                .findFirst()
                .orElseThrow();
        var portalBlock = BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof gregtech.content.block.misc.DungeonPortalBlock)
                .findFirst()
                .orElseThrow();
        var disallowedBlocks = List.of(
                chestBlock,
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.inventory.LootChestBlock)
                        .findFirst()
                        .orElseThrow(),
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.energy.ChemicalBatteryBlock)
                        .findFirst()
                        .orElseThrow(),
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.energy.PowerCellBlock)
                        .findFirst()
                        .orElseThrow(),
                zpmBlock,
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.FluidSpringBlock)
                        .findFirst()
                        .orElseThrow(),
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.RockBlock)
                        .findFirst()
                        .orElseThrow(),
                gregtech.content.registry.GTSandwich.SANDWICH_BLOCK.get(),
                portalBlock,
                BuiltInRegistries.BLOCK.stream()
                        .filter(b -> b instanceof gregtech.content.block.misc.PileBlock)
                        .findFirst()
                        .orElseThrow(),
                BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "bathing_pot_wood")));
        for (var block : disallowedBlocks) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var be = level.getBlockEntity(pos);
            helper.assertFalse(
                    block instanceof gregtech.content.cover.CoverHostBlock,
                    block + " must not implement CoverHostBlock");
            helper.assertTrue(be != null, block + " must create its BlockEntity");
            if (!(be instanceof gregtech.content.blockentity.machine.MachineBlockEntity)) {
                helper.assertFalse(be instanceof PanelCoverHost, block + " BE must not implement PanelCoverHost");
            }
            helper.assertFalse(
                    gregtech.content.cover.CoverAdmission.allowAnyCover(be)
                            || CoverPlacement.canPlace(level, pos, Direction.UP, shutter)
                            || CoverPlacement.canPlace(level, pos, Direction.UP, decorative),
                    block + " must refuse all covers");
            level.removeBlock(pos, false);
        }

        // Signal-emitting non-cover blocks retain isSignalSource() after leaving CoveredBlock.
        var sandwichBlock = gregtech.content.registry.GTSandwich.SANDWICH_BLOCK.get();
        helper.assertTrue(
                sandwichBlock.defaultBlockState().isSignalSource()
                        && portalBlock.defaultBlockState().isSignalSource(),
                "SandwichBlock and DungeonPortalBlock must remain redstone signal sources");

        // SandwichBlock retains dynamicShape() so 2-arg and 3-arg collision queries match live entity height.
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, sandwichBlock.defaultBlockState());
        var sandwichState = level.getBlockState(pos);
        var sandwich = (gregtech.content.blockentity.misc.SandwichBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(sandwich != null, "missing sandwich fixture");
        double defaultHeight = sandwich.sizePixels() / 16.0;
        helper.assertTrue(
                sandwichState.getCollisionShape(level, pos).max(Direction.Axis.Y) == defaultHeight
                        && sandwichState
                                        .getCollisionShape(
                                                level, pos, net.minecraft.world.phys.shapes.CollisionContext.empty())
                                        .max(Direction.Axis.Y)
                                == defaultHeight,
                "default sandwich 2-arg and 3-arg collision shapes must both match entity height");
        sandwich.seedBase(new ItemStack(item("toast")));
        double toastHeight = sandwich.sizePixels() / 16.0;
        helper.assertTrue(
                toastHeight < defaultHeight
                        && sandwichState.getCollisionShape(level, pos).max(Direction.Axis.Y) == toastHeight
                        && sandwichState
                                        .getCollisionShape(
                                                level, pos, net.minecraft.world.phys.shapes.CollisionContext.empty())
                                        .max(Direction.Axis.Y)
                                == toastHeight,
                "single-toast sandwich 2-arg and 3-arg collision shapes must both match updated entity height");
        level.removeBlock(pos, false);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5)).forEach(ItemEntity::discard);

        // Decoupled blocks still settle native loot and preserve portable device payloads (MetalChest, ZpmModule).
        level.setBlockAndUpdate(pos, zpmBlock.defaultBlockState());
        var zpmBe = (gregtech.content.blockentity.energy.ZpmModuleBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(zpmBe != null, "missing zpm fixture");
        zpmBe.initializeDungeonEnergy(true);
        var zpmDrops = net.minecraft.world.level.block.Block.getDrops(
                level.getBlockState(pos), level, pos, zpmBe);
        helper.assertTrue(
                zpmDrops.size() == 1
                        && zpmDrops.get(0).is(zpmBlock.asItem())
                        && zpmBe.energy() > 0
                        && gregtech.content.energy.ZpmEnergy.stored(zpmDrops.get(0)) == zpmBe.energy(),
                "ZpmModuleBlock getDrops must preserve stored energy via native loot table: " + zpmDrops);
        level.removeBlock(pos, false);

        level.setBlockAndUpdate(pos, chestBlock.defaultBlockState());
        var chestDrops = net.minecraft.world.level.block.Block.getDrops(
                level.getBlockState(pos), level, pos, level.getBlockEntity(pos));
        helper.assertTrue(
                chestDrops.size() == 1 && chestDrops.get(0).is(chestBlock.asItem()),
                "MetalChestBlock getDrops must settle shell via native loot table: " + chestDrops);
        level.removeBlock(pos, false);

        // Harvesting a PileBlock defers onRemove's fallback spill so playerDestroy rolls the loot table once.
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            var platePile = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "plate_pile"));
            level.setBlockAndUpdate(pos, platePile.defaultBlockState());
            var pileBe = (gregtech.content.blockentity.misc.PileBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(
                    pileBe != null && pileBe.add(new ItemStack(item("plate_iron"), 4)) == 4,
                    "failed to seed plate_pile");
            var pileState = level.getBlockState(pos);
            var box = new AABB(pos).inflate(1.5);
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
            helper.assertTrue(
                    pileState.onDestroyedByPlayer(level, pos, survival, true, level.getFluidState(pos)),
                    "survival break of plate_pile must succeed");
            helper.assertTrue(
                    level.getEntitiesOfClass(ItemEntity.class, box).isEmpty() && !pileBe.isEmpty(),
                    "harvesting break of plate_pile must defer spill from onRemove to getDrops");
            platePile.playerDestroy(level, survival, pos, pileState, pileBe, ItemStack.EMPTY);
            var pileDrops = level.getEntitiesOfClass(
                    ItemEntity.class, box, e -> e.getItem().is(item("plate_iron")));
            helper.assertTrue(
                    pileDrops.size() == 1 && pileDrops.get(0).getItem().getCount() == 4,
                    "playerDestroy must drop pile contents through loot table once: " + pileDrops);
            pileDrops.forEach(ItemEntity::discard);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "cover_drop_lifecycle", timeoutTicks = 40)
    public static void pileBlockSneakingStillRoutesAllowBlockUse(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var platePile = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "plate_pile"));
        level.setBlockAndUpdate(pos, platePile.defaultBlockState());
        var pile = (gregtech.content.blockentity.misc.PileBlockEntity) level.getBlockEntity(pos);
        var plateItem = new ItemStack(item("plate_iron"));
        helper.assertTrue(pile != null && pile.canAccept(plateItem), "empty plate pile must accept plate_iron");
        var player = mockPlayer(helper);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, plateItem.copy());
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        var baseContext = EventBusBridge.rightClickBlock(event);
        var allowed = new boolean[] {false};
        ComponentCoverEvents.use(new gregtech.platform.BlockRightClickContext() {
            @Override
            public net.minecraft.world.level.Level level() {
                return baseContext.level();
            }

            @Override
            public net.minecraft.world.entity.player.Player player() {
                return baseContext.player();
            }

            @Override
            public InteractionHand hand() {
                return baseContext.hand();
            }

            @Override
            public BlockPos pos() {
                return baseContext.pos();
            }

            @Override
            public BlockHitResult hitVec() {
                return baseContext.hitVec();
            }

            @Override
            public ItemStack itemStack() {
                return baseContext.itemStack();
            }

            @Override
            public boolean isCanceled() {
                return baseContext.isCanceled();
            }

            @Override
            public void cancel(net.minecraft.world.InteractionResult result) {
                baseContext.cancel(result);
            }

            @Override
            public boolean isBlockUseDenied() {
                return baseContext.isBlockUseDenied();
            }

            @Override
            public void allowBlockUse() {
                allowed[0] = true;
                baseContext.allowBlockUse();
            }

            @Override
            public void denyBlockUse() {
                baseContext.denyBlockUse();
            }

            @Override
            public void denyItemUse() {
                baseContext.denyItemUse();
            }
        });
        helper.assertTrue(
                !event.isCanceled() && allowed[0],
                "sneaking right-click on PileBlockEntity must still call allowBlockUse()");
        level.removeBlock(pos, false);
        helper.succeed();
    }

    /** The flat cover key a host stores one face under. */
    private static String coverKey(Direction face) {
        return "gt_cover_" + face.ordinal();
    }

    /** Resolves a GT recipe id or fails with the missing id. */
    private static Recipe<?> recipe(GameTestHelper helper, String path) {
        var id = ResourceLocation.fromNamespaceAndPath("gt6ce", path);
        var recipe = RecipeLookupCompat.byKey(helper.getLevel().getRecipeManager(), id);
        if (recipe == null) throw new IllegalStateException("missing recipe " + id);
        return recipe;
    }

    /** Matches and assembles a recipe in a 1×1 grid, or returns an empty stack when it does not match. */
    private static ItemStack craft(GameTestHelper helper, Recipe<?> recipe, ItemStack input) {
        var crafting = (CraftingRecipe) recipe;
        var items = List.of(input.copy());
        if (!TestRecipeCompat.matches(crafting, 1, 1, items, helper.getLevel())) return ItemStack.EMPTY;
        return TestRecipeCompat.assemble(crafting, 1, 1, items, helper.getLevel().registryAccess());
    }

    /** Whether two stacks are the same item with the same data on the active loader. */
    private static boolean sameItem(ItemStack left, ItemStack right) {
        return StackCompat.sameItem(left, right);
    }

    /** The single item entity of {@code expected} the broken host left behind. */
    private static ItemStack singleDrop(GameTestHelper helper, BlockPos pos, Item expected, String label) {
        var found = new ArrayList<ItemStack>();
        for (var entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2.0D)))
            if (entity.getItem().is(expected)) found.add(entity.getItem());
        helper.assertTrue(found.size() == 1, label + " dropped " + found.size() + " " + expected);
        return found.get(0);
    }

    private static Item item(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
    }
}
