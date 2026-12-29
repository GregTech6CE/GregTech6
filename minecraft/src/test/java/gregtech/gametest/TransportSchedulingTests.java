package gregtech.gametest;

import gregtech.GregTechConfig;
import gregtech.api.addon.platform.AddonEnergy;
import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.block.misc.ChargingCraftingTableBlockEntity;
import gregtech.content.blockentity.energy.ElectricWireBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidPipeContents;
import gregtech.content.blockentity.tool.ManualToolBlockEntity;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.energy.ElectricNetwork;
import gregtech.content.transport.energy.ElectricNetworks;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.IEnergyBlock;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazard;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.testcompat.TestGameCompat;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Wire snapshots, lazy overload counters, the idle fluid-pipe wake path and the sifting table's automation handler. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class TransportSchedulingTests {
    private static final String BATCH = "transport_scheduling";
    private static final String LOCAL_BATCH = "local_fluid_pipes";

    private TransportSchedulingTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void acidGasNeedsBothProtections(GameTestHelper helper) {
        FluidAmount acid = GTFluids.amount("GenGas_HydrochloricAcid", 1000);
        helper.assertTrue(!acid.isEmpty(), "the hydrochloric acid fixture is registered");
        var fluid = acid.fluid();
        helper.assertTrue(FluidHazards.pipeLosses(fluid, Set.of()).equals(new FluidHazards.PipeLosses(8, 0, 16)),
                "acid and gas leakage stack independently");
        var gasAndPlasmaProof = Set.of(FluidHazard.GAS, FluidHazard.PLASMA);
        helper.assertTrue(
                FluidHazards.pipeLosses(fluid, gasAndPlasmaProof).equals(new FluidHazards.PipeLosses(0, 0, 16))
                        && FluidHazards.hasUnprotectedPhysicalHazard(fluid, gasAndPlasmaProof),
                "plasma protection leaves the acid hazard active");
        var gasAndAcidProof = Set.of(FluidHazard.GAS, FluidHazard.ACID);
        helper.assertTrue(
                FluidHazards.pipeLosses(fluid, gasAndAcidProof).equals(new FluidHazards.PipeLosses(0, 0, 0))
                        && !FluidHazards.hasUnprotectedPhysicalHazard(fluid, gasAndAcidProof),
                "the two relevant protections stop both losses and allow admission");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void wireSnapshotTracksConnectionChanges(GameTestHelper helper) {
        ElectricWireBlockEntity lower = placeWire(helper, 2);
        ElectricWireBlockEntity upper = placeWire(helper, 3);
        helper.runAfterDelay(2, () -> {
            ElectricNetwork network = ElectricNetworks.networkOf(lower);
            helper.assertTrue(network != null && network.contains(upper), "both wires share one snapshot");
            var connected = lower.getBlockState();
            helper.getLevel().setBlockAndUpdate(at(helper, 2), connected.setValue(ElectricWireBlock.UP, false));
            helper.assertFalse(network.valid(), "opening a connection invalidates the snapshot");
            helper.assertTrue(lower.network() == null, "invalid membership is released");
            helper.getLevel().setBlockAndUpdate(at(helper, 2), connected.setValue(ElectricWireBlock.UP, true));
            ElectricNetwork rebuilt = ElectricNetworks.networkOf(lower);
            helper.assertTrue(rebuilt != null && rebuilt != network && rebuilt.contains(upper),
                    "reconnecting rebuilds the component");
            finish(helper);
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void unsupportedEnergyIsRejectedBeforeTransfer(GameTestHelper helper) {
        // Deliberately accept every type so a device-specific EU filter cannot mask a missing host check.
        class Probe extends AddonEnergyPort {
            int typeChecks;

            Probe() { super(BlockPos.ZERO, 32); }

            @Override
            public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
                typeChecks++;
                return true;
            }
        }
        class NativeProbe extends Probe implements IEnergyBlock {}

        // Native overrides such as relays can bypass the default packet gate.
        var forwarding = new NativeProbe() {
            @Override
            public long doEnergyInjection(EnergyType type, Direction side, long size, long amount, boolean execute) {
                throw new AssertionError("unsupported injection was forwarded");
            }

            @Override
            public long doEnergyExtraction(EnergyType type, Direction side, long size, long amount, boolean execute) {
                throw new AssertionError("unsupported extraction was forwarded");
            }
        };
        for (var type : new EnergyType[] {EnergyType.of("Custom"), null}) {
            helper.assertTrue(AddonEnergy.inject(forwarding, type, Direction.UP, 32, 1, true) == 0
                            && AddonEnergy.extract(forwarding, type, Direction.UP, 32, 1, true) == 0,
                    "the addon helper must reject unsupported types before native dispatch");
        }

        for (var port : new Probe[] {new Probe(), new NativeProbe()}) {
            for (var type : new EnergyType[] {EnergyType.of("Custom"), null}) {
                for (boolean execute : new boolean[] {false, true}) {
                    helper.assertTrue(port.doEnergyInjection(type, null, 1, 1, execute) == 0,
                            "an unsupported packet must not be consumed as undervoltage");
                    helper.assertTrue(port.doEnergyExtraction(type, null, 32, 1, execute) == 0,
                            "unsupported extraction reached the endpoint");
                    helper.assertTrue(AddonEnergy.inject(port, type, null, 32, 1, execute) == 0
                                    && AddonEnergy.extract(port, type, null, 32, 1, execute) == 0,
                            "the addon helper must reject unsupported types in both directions");
                }
            }
            helper.assertTrue(port.typeChecks == 0, "the host must reject unsupported types before device queries");
            helper.assertTrue(port.doEnergyInjection(EnergyType.EU, null, 32, 1, true) == 1
                            && port.doEnergyExtraction(EnergyType.EU, null, 32, 1, true) == 1,
                    "a null side remains valid for unsided EU transfers");
        }
        finish(helper);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void addonEnergyPortCanPowerNativeWire(GameTestHelper helper) {
        var wire = placeWire(helper, 2);
        var table = placeChargingTable(helper, 1);
        helper.runAfterDelay(2, () -> {
            long voltage = wire.voltage();
            var addon = new AddonEnergyPort(at(helper, 3), voltage);
            var target = helper.getLevel().getBlockEntity(at(helper, 2));
            helper.assertTrue(target instanceof EnergyBlock port && port.getEnergyTypes(Direction.UP).contains(EnergyType.EU),
                    "a native wire exposes EU to the public API");
            helper.assertTrue(helper.getLevel().getBlockEntity(at(helper, 1)) instanceof EnergyBlock,
                    "the charging table is also a public energy endpoint");
            helper.assertTrue(EnergyTransfer.insertEnergyInto(EnergyType.EU, Direction.DOWN, voltage, 1, addon) == 1,
                    "GT can fill an addon port through its default gate");
            helper.assertTrue(EnergyTransfer.extractEnergyFrom(EnergyType.EU, Direction.DOWN, voltage, 1, addon) == 1,
                    "GT can extract from an addon port through its default gate");
            helper.assertTrue(EnergyTransfer.insertEnergyInto(EnergyType.EU, Direction.DOWN, voltage, 1, addon) == 1,
                    "the extracted packet frees the buffer");
            helper.assertTrue(addon.sendTo(target, Direction.NORTH, true) == 0, "a disconnected face rejects the packet");
            helper.assertTrue(AddonEnergy.inject(wire, EnergyType.EU, Direction.UP, voltage, 1, false) == 1,
                    "the addon helper dispatches to the wire's simulation rather than its raw storage hook");
            helper.assertTrue(addon.sendTo(target, Direction.UP, false) == 1, "an addon can simulate through the public port");
            var battery = (ChemicalBatteryItem) table.items().getStackInSlot(16).getItem();
            helper.assertTrue(wire.transferredAmperes() == 0 && battery.stored(table.items().getStackInSlot(16)) == 0,
                    "simulation does not transfer energy");
            helper.assertTrue(addon.sendTo(target, Direction.UP, true) == 1, "one addon packet enters the wire");
            helper.assertTrue(addon.getEnergyOffered(EnergyType.EU, Direction.DOWN, voltage) == 0
                            && wire.transferredAmperes() == 1
                            && battery.stored(table.items().getStackInSlot(16)) == voltage - wire.lossPerBlock(),
                    "the addon is debited once and the battery receives the post-loss voltage");
            finish(helper);
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void wireInjectionUsesSnapshotAndPublishesPreviousTick(GameTestHelper helper) {
        ElectricWireBlockEntity lower = placeWire(helper, 2);
        placeWire(helper, 3);
        placeChargingTable(helper, 1);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(lower.doEnergyInjection(GregTechTags.Energy.EU, Direction.UP, lower.voltage(), 1, true) == 1,
                    "the charging table accepts one packet through the snapshot");
            helper.assertTrue(lower.transferredAmperes() == 1, "the traversal counts the accepted ampere");
        });
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(lower.lastWattage() > 0, "the previous tick's post-loss wattage is published");
            helper.assertTrue(lower.transferredAmperes() == 0, "the next window starts empty");
            finish(helper);
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void wireOverloadBurnsAtTheNextLevelTick(GameTestHelper helper) {
        ElectricWireBlockEntity wire = placeWire(helper, 2);
        placeChargingTable(helper, 1);
        helper.runAfterDelay(2, () -> {
            long overload = wire.voltage() + wire.lossPerBlock() + 1;
            for (int i = 0; i < 16; i++) {
                helper.assertTrue(wire.doEnergyInjection(GregTechTags.Energy.EU, Direction.UP, overload, 1, true) == 1,
                        "each overload packet is delivered and counted");
            }
            helper.assertTrue(wire.burnCounter() == 16, "sixteen overload events saturate the burn counter");
            helper.assertTrue(helper.getLevel().getBlockState(at(helper, 2)).is(wire.getBlockState().getBlock()),
                    "burning waits for the level tick");
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(helper.getLevel().getBlockState(at(helper, 2)).getBlock() == Blocks.FIRE,
                    "the start-of-tick queue replaces the overloaded cable with fire");
            finish(helper);
        });
    }

    @BeforeBatch(batch = LOCAL_BATCH)
    public static void enableLocalFluidDistribution(ServerLevel level) {
        GregTechConfig.overrideFluidDistributionForTesting(GregTechConfig.FluidDistribution.LOCAL);
    }

    @AfterBatch(batch = LOCAL_BATCH)
    public static void restoreLocalFluidDistribution(ServerLevel level) {
        GregTechConfig.overrideFluidDistributionForTesting(null);
    }

    @GameTest(template = "test_empty", batch = LOCAL_BATCH, timeoutTicks = 100)
    public static void idleFluidPipeWakesOnExternalFill(GameTestHelper helper) {
        FluidPipeBlockEntity lower = placePipe(helper, 2);
        FluidPipeBlockEntity upper = placePipe(helper, 3);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(lower.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE) > 0,
                    "external fill is accepted");
            helper.assertFalse(lower.isIdle(), "the filled pipe leaves idle state");
        });
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(upper.gibblValue(null) > 0, "the woken pipe distributes into the network");
            finish(helper);
        });
    }

    @GameTest(template = "test_empty", batch = LOCAL_BATCH, timeoutTicks = 60)
    public static void localWakeRespectsOddThenEvenPhases(GameTestHelper helper) {
        var block = (FluidPipeBlock) BuiltInRegistries.BLOCK.get(id("pipe_medium_steel"));
        var rows = new FluidPipeBlockEntity[2][4];
        // Enrol each downstream pipe before the one that will wake it.
        for (int row = 0; row < rows.length; row++) {
            for (int x = 3; x >= 0; x--) rows[row][x] = placeHorizontalPipe(helper, block, x, 1 + 3 * row, 4);
        }
        helper.runAfterDelay(35, () -> {
            for (var row : rows) {
                helper.assertTrue(row[1].isIdle(), "downstream pipe must start idle");
                row[0].fill(FluidAmount.of(Fluids.WATER, 80), GTFluidHandler.FluidAction.EXECUTE);
            }
        });
        helper.runAfterDelay(36, () -> {
            for (var row : rows) {
                BlockPos start = row[0].getBlockPos();
                boolean odd = ((start.getX() + start.getY() + start.getZ()) & 1) != 0;
                helper.assertTrue(row[0].gibblValue(null) == 40 && row[1].gibblValue(null) == (odd ? 20 : 40)
                                && row[2].gibblValue(null) == (odd ? 20 : 0) && row[3].gibblValue(null) == 0,
                        "only an odd start may wake a second hop in this LOCAL tick");
            }
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = LOCAL_BATCH, timeoutTicks = 20)
    public static void localPipesOnlyTransferAcrossMutualConnections(GameTestHelper helper) {
        var block = (FluidPipeBlock) BuiltInRegistries.BLOCK.get(id("pipe_medium_steel"));
        var start = placeAt(helper, block, 1, 1);
        var east = placeAt(helper, block, 2, 1);
        var corner = placeAt(helper, block, 2, 2);
        var south = placeAt(helper, block, 1, 2);
        var outside = placeAt(helper, block, 0, 1);
        south.setFaceManuallyDisconnected(Direction.NORTH, true);
        outside.setFaceManuallyDisconnected(Direction.EAST, true);
        openFaces(start, Direction.EAST, Direction.SOUTH, Direction.WEST);
        openFaces(east, Direction.WEST, Direction.SOUTH);
        openFaces(corner, Direction.NORTH, Direction.WEST);
        openFaces(south, Direction.EAST);
        openFaces(outside);
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        start.fill(FluidAmount.of(Fluids.WATER, 80), execute);
        south.fill(FluidAmount.of(Fluids.WATER, 20), execute);
        outside.fill(FluidAmount.of(Fluids.WATER, 17), execute);

        var report = FluidPipeContents.describe(start);
        helper.assertTrue(report.size() == 3 && report.get(2).getString().startsWith("100 "),
                "inspection reaches the south pipe around the corner but excludes the one-sided outside pipe");
        FluidPipeBlockEntity.serverTick(helper.getLevel(), start.getBlockPos(), start.getBlockState(), start);
        helper.assertTrue(start.gibblValue(null) == 40 && east.gibblValue(null) == 40 && corner.gibblValue(null) == 0,
                "one pipe update only shares with its immediate neighbour");
        helper.assertTrue(south.gibblValue(null) == 20 && outside.gibblValue(null) == 17,
                "neither one-sided connection accepts fluid");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = LOCAL_BATCH, timeoutTicks = 20)
    public static void localPipesPreserveWaterVariantsDuringDiffusion(GameTestHelper helper) {
        var block = (FluidPipeBlock) BuiltInRegistries.BLOCK.get(id("pipe_quadruple_bronze"));
        var first = placeHorizontalPipe(helper, block, 0, 2, 2);
        var second = placeHorizontalPipe(helper, block, 1, 2, 2);
        var plain = FluidAmount.of(Fluids.WATER, 100);
        var marked = markedWater(helper, 80);
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        first.fill(plain, execute);
        first.fill(marked, execute);
        var report = FluidPipeContents.describe(first);
        helper.assertTrue(report.size() == 5 && report.get(3).getString().startsWith("100 ")
                        && report.get(4).getString().startsWith("80 "),
                "network rows retain both variants in first-seen order");

        FluidPipeBlockEntity.serverTick(helper.getLevel(), first.getBlockPos(), first.getBlockState(), first);
        for (var pipe : new FluidPipeBlockEntity[] {first, second}) {
            var firstSlot = pipe.getFluidInTank(0);
            var secondSlot = pipe.getFluidInTank(1);
            helper.assertTrue(StackCompat.sameFluid(firstSlot, plain) && firstSlot.amount() == 50
                            && StackCompat.sameFluid(secondSlot, marked) && secondSlot.amount() == 40,
                    "each water variant levels its own channel and retains its data");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = LOCAL_BATCH, timeoutTicks = 20)
    public static void pipeDiagnosticsShowFullStoredAmounts(GameTestHelper helper) {
        var block = (FluidPipeBlock) BuiltInRegistries.BLOCK.get(id("pipe_medium_steel"));
        var first = placeHorizontalPipe(helper, block, 0, 2, 2);
        var second = placeHorizontalPipe(helper, block, 1, 2, 2);
        restoreWaterAmount(helper, first, 5_000_000_000L);
        restoreWaterAmount(helper, second, Long.MAX_VALUE);
        var report = FluidPipeContents.describe(first);
        helper.assertTrue(report.size() == 3 && report.get(0).getString().startsWith("5_000_000_000 ")
                        && report.get(2).getString().startsWith("9_223_372_041_854_775_807 "),
                "both local storage and component totals retain the full legacy quantities");
        helper.succeed();
    }

    private static FluidPipeBlockEntity placeAt(GameTestHelper helper, FluidPipeBlock block, int x, int z) {
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return (FluidPipeBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static void openFaces(FluidPipeBlockEntity pipe, Direction... faces) {
        var state = pipe.getBlockState().getBlock().defaultBlockState();
        for (Direction face : faces) state = state.setValue(FluidPipeBlock.propFor(face), true);
        pipe.getLevel().setBlock(pipe.getBlockPos(), state, Block.UPDATE_CLIENTS);
    }

    private static void restoreWaterAmount(GameTestHelper helper, FluidPipeBlockEntity pipe, long amount) {
        var lookup = helper.getLevel().registryAccess();
        var contents = new CompoundTag();
        contents.put("Fluid", NbtCompat.saveFluid(FluidAmount.of(Fluids.WATER, 1), lookup));
        contents.putLong("Amount", amount);
        var tag = new CompoundTag();
        tag.put("gt.tank.0", contents);
        NbtCompat.loadBlockEntity(pipe, tag, lookup);
    }

    static FluidAmount markedWater(GameTestHelper helper, int amount) {
        var tag = new CompoundTag();
        tag.putString("FluidName", "minecraft:water");
        tag.putInt("Amount", amount);
        var data = new CompoundTag();
        data.putBoolean("marked", true);
        tag.put("Tag", data);
        return NbtCompat.readFluid(tag, helper.getLevel().registryAccess());
    }

    @GameTest(template = "test_empty", batch = LOCAL_BATCH, timeoutTicks = 20)
    public static void localPipeSideFilterUsesFirstStoredFluid(GameTestHelper helper) {
        var block = (FluidPipeBlock) BuiltInRegistries.BLOCK.get(id("pipe_quadruple_bronze"));
        var pipe = placeAt(helper, block, 1, 1);
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        var filter = new ItemStack(BuiltInRegistries.ITEM.get(id(CoverUtilityBehaviors.FILTER_FLUID)));
        openFaces(pipe, Direction.UP);
        pipe.fill(FluidAmount.of(Fluids.WATER, 80), execute);
        pipe.fill(FluidAmount.of(Fluids.LAVA, 50), execute);
        helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(
                                filter, FluidAmount.of(Fluids.LAVA, 1), helper.getLevel().registryAccess())
                        && pipe.attachCover(Direction.UP, filter),
                "the pipe admits lava only");
        var side = BlockCapabilities.fluidHandler(pipe, Direction.UP);
        helper.assertTrue(side != null, "the pipe exposes the upward fluid handler");
        helper.assertTrue(side.drain(100, execute).isEmpty() && pipe.gibblValue(null) == 130,
                "the filter refuses an untyped drain when the first stored fluid is water");
        pipe.removeCover(Direction.UP);
        var water = side.drain(100, execute);
        helper.assertTrue(water.fluid() == Fluids.WATER && water.amount() == 80,
                "the same face drains the first fluid after the filter is removed");
        helper.assertTrue(pipe.attachCover(Direction.UP, filter), "the filter can be put back");
        var lava = side.drain(100, execute);
        helper.assertTrue(lava.fluid() == Fluids.LAVA && lava.amount() == 50,
                "the filter admits the new first fluid");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 120)
    public static void siftingTableAcceptsAutomationInputAndOutput(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlockAndUpdate(pos,
                BuiltInRegistries.BLOCK.get(id("sifting_table")).defaultBlockState());
        if (!(helper.getLevel().getBlockEntity(pos) instanceof ManualToolBlockEntity table)) {
            helper.fail("sifting table block entity missing");
            return;
        }
        GTItemHandler handler = itemHandler(helper, pos, Direction.UP);
        if (handler == null) {
            helper.fail("sifting table exposes no item handler");
            return;
        }

        ItemStack input = deterministicSiftingInput();
        helper.assertFalse(input.isEmpty(), "a deterministic sifting row exists");
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.STICK), false).getCount() == 1,
                "a non-siftable item is rejected");
        helper.assertTrue(handler.insertItem(0, input.copyWithCount(3), false).getCount() == 2,
                "the input slot holds one item");
        helper.assertTrue(handler.getStackInSlot(0).is(input.getItem())
                        && handler.getStackInSlot(0).getCount() == 1,
                "the input slot received the sifting input");
        helper.assertTrue(handler.insertItem(0, input.copyWithCount(1), false).getCount() == 1,
                "an occupied input slot rejects further insertion");
        helper.assertTrue(handler.extractItem(0, 1, false).isEmpty(), "the input slot is not extractable");
        helper.assertTrue(handler.insertItem(1, input.copyWithCount(1), false).getCount() == 1,
                "output slots are not insertable");

        ServerPlayer player = placeSiftingPlayer(helper, pos);
        helper.runAfterDelay(2, () -> table.interact(player, InteractionHand.MAIN_HAND, Direction.UP));
        helper.runAfterDelay(60, () -> {
            ItemStack output = ItemStack.EMPTY;
            for (int slot = 1; slot < handler.getSlots() && output.isEmpty(); slot++) {
                output = handler.extractItem(slot, 64, false);
            }
            helper.assertFalse(output.isEmpty(), "sifting produced an extractable output");
            helper.assertTrue(handler.getStackInSlot(0).isEmpty(), "the input was consumed");
            helper.assertTrue(handler.insertItem(0, input.copyWithCount(1), false).isEmpty(),
                    "the next input is accepted once the output is drained");
        });
        helper.runAfterDelay(110, () -> {
            ItemStack output = ItemStack.EMPTY;
            for (int slot = 1; slot < handler.getSlots() && output.isEmpty(); slot++) {
                output = handler.extractItem(slot, 64, false);
            }
            helper.assertFalse(output.isEmpty(), "the standing player resumed sifting for the next input");
            helper.getLevel().getServer().getPlayerList().remove(player);
            finish(helper);
        });
    }

    /** A real server player in the player list; the 1.20.1 helper's bare connection has no channel. */
    private static ServerPlayer placeSiftingPlayer(GameTestHelper helper, BlockPos pos) {
        var player = TestGameCompat.placedServerPlayer(helper.getLevel(), "sifting-test");
        player.moveTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 0, 90);
        return player;
    }

    private static GTItemHandler itemHandler(GameTestHelper helper, BlockPos pos, Direction side) {
        return BlockCapabilities.itemHandler(helper.getLevel(), pos, side);
    }

    /** The first row whose first output is guaranteed, so the sifting result is not random. */
    private static ItemStack deterministicSiftingInput() {
        for (var row : MachineRecipeMaps.Sifting.recipeRows) {
            if (!row.enabled || row.fakeRecipe || row.itemInputs.length != 1 || row.itemInputs[0].isEmpty()
                    || row.itemInputs[0].getCount() != 1 || row.getOutputChance(0) < 10000
                    || row.itemOutputs.length == 0 || row.itemOutputs[0].isEmpty()) continue;
            ItemStack candidate = row.itemInputs[0].copyWithCount(1);
            var match = MachineRecipeMaps.Sifting.findRecipe(
                    java.util.List.of(candidate), java.util.List.of(), false, 1, 12);
            if (match != null && match.getOutputChance(0) >= 10000 && match.itemOutputs.length > 0
                    && !match.itemOutputs[0].isEmpty()) return candidate;
        }
        return ItemStack.EMPTY;
    }

    private static BlockPos at(GameTestHelper helper, int height) {
        return helper.absolutePos(new BlockPos(0, height, 0));
    }

    private static FluidPipeBlockEntity placeHorizontalPipe(
            GameTestHelper helper, FluidPipeBlock block, int x, int y, int length) {
        BlockPos pos = helper.absolutePos(new BlockPos(x, y, 0));
        var state = block.defaultBlockState();
        if (x > 0) state = state.setValue(FluidPipeBlock.WEST, true);
        if (x < length - 1) state = state.setValue(FluidPipeBlock.EAST, true);
        helper.getLevel().setBlockAndUpdate(pos, state);
        return (FluidPipeBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static FluidPipeBlock fluidPipeBlock() {
        return (FluidPipeBlock) BuiltInRegistries.BLOCK.stream()
                .filter(candidate -> candidate instanceof FluidPipeBlock)
                .findFirst()
                .orElseThrow();
    }

    private static ResourceLocation id(String path) {
        return Mc.id("gt6ce", path);
    }

    private static ElectricWireBlock wireBlock() {
        return BuiltInRegistries.BLOCK.stream()
                .filter(block -> block instanceof ElectricWireBlock)
                .map(block -> (ElectricWireBlock) block)
                .filter(block -> block.spec().insulated() && block.spec().size() == 1)
                .min(java.util.Comparator.comparingLong(block -> block.spec().voltage()))
                .orElseThrow();
    }

    private static ElectricWireBlockEntity placeWire(GameTestHelper helper, int height) {
        var state = wireBlock().defaultBlockState()
                .setValue(ElectricWireBlock.UP, true)
                .setValue(ElectricWireBlock.DOWN, true);
        helper.getLevel().setBlockAndUpdate(at(helper, height), state);
        return (ElectricWireBlockEntity) helper.getLevel().getBlockEntity(at(helper, height));
    }

    private static ChargingCraftingTableBlockEntity placeChargingTable(GameTestHelper helper, int height) {
        Block block = BuiltInRegistries.BLOCK.get(id("charging_crafting_table"));
        helper.getLevel().setBlockAndUpdate(at(helper, height), block.defaultBlockState());
        var table = (ChargingCraftingTableBlockEntity) helper.getLevel().getBlockEntity(at(helper, height));
        table.items().setStackInSlot(16,
                new ItemStack(GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM, 1)));
        return table;
    }

    private static FluidPipeBlockEntity placePipe(GameTestHelper helper, int height) {
        var state = fluidPipeBlock().defaultBlockState()
                .setValue(FluidPipeBlock.UP, true)
                .setValue(FluidPipeBlock.DOWN, true);
        helper.getLevel().setBlockAndUpdate(at(helper, height), state);
        return (FluidPipeBlockEntity) helper.getLevel().getBlockEntity(at(helper, height));
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void pressureValvePreviewMatchesAttachOnMultiTankAndConnectedPipes(GameTestHelper helper) {
        var level = helper.getLevel();
        FluidPipeBlockEntity single = placePipe(helper, 2);
        placePipe(helper, 3);
        level.setBlockAndUpdate(at(helper, 4), BuiltInRegistries.BLOCK.get(id("pipe_quadruple_bronze")).defaultBlockState());
        level.setBlockAndUpdate(at(helper, 5), BuiltInRegistries.BLOCK.get(id("mixer_bronze")).defaultBlockState());
        var quad = (FluidPipeBlockEntity) level.getBlockEntity(at(helper, 4));
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(at(helper, 5));
        var valve = new ItemStack(BuiltInRegistries.ITEM.get(id("pressure_value")));

        helper.runAfterDelay(2, () -> {
            helper.assertTrue(CoverPlacement.canPlace(level, at(helper, 2), Direction.EAST, valve),
                    "single-tank fluid pipe preview allows pressure valve on open face");
            helper.assertFalse(CoverPlacement.canPlace(level, at(helper, 2), Direction.UP, valve),
                    "single-tank fluid pipe preview rejects pressure valve facing another fluid pipe");
            helper.assertFalse(single.attachCover(Direction.UP, valve),
                    "single-tank fluid pipe attach rejects pressure valve facing another fluid pipe");
            helper.assertFalse(CoverPlacement.canPlace(level, at(helper, 4), Direction.EAST, valve),
                    "quadruple fluid pipe preview rejects pressure valve");
            helper.assertFalse(quad.attachCover(Direction.EAST, valve),
                    "quadruple fluid pipe attach rejects pressure valve");
            helper.assertFalse(CoverPlacement.canPlace(level, at(helper, 5), Direction.UP, valve),
                    "basic machine preview rejects pressure valve");
            helper.assertFalse(machine.attachCover(Direction.UP, valve),
                    "basic machine attach rejects pressure valve");
            helper.assertTrue(single.attachCover(Direction.EAST, valve),
                    "single-tank fluid pipe attaches pressure valve on open face");
            for (int height = 2; height <= 5; height++) {
                if (level.getBlockEntity(at(helper, height)) instanceof FluidPipeBlockEntity pipe) {
                    for (Direction face : Direction.values()) pipe.removeCover(face);
                }
                level.setBlockAndUpdate(at(helper, height), Blocks.AIR.defaultBlockState());
            }
            finish(helper);
        });
    }

    private static void finish(GameTestHelper helper) {
        helper.succeed();
    }
}
