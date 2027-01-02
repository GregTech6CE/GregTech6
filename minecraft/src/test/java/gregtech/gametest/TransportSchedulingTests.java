package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static gregtech.gametest.FluidNetworkTests.amount;
import static gregtech.gametest.FluidNetworkTests.drum;
import static gregtech.gametest.FluidNetworkTests.pipe;
import static gregtech.gametest.FluidNetworkTests.water;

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
import gregtech.engine.recipe.Recipe;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.IEnergyBlock;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidHazards;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.testcompat.TestGameCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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

    private TransportSchedulingTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void acidGasNeedsBothProtections(GameTestHelper helper) {
        FluidAmount acid = GTFluids.amount("GenGas_HydrochloricAcid", 1000);
        helper.assertTrue(!acid.isEmpty(), "the hydrochloric acid fixture is registered");
        var fluid = acid.fluid();
        var wood = ((FluidPipeBlock) BuiltInRegistries.BLOCK.get(id("pipe_medium_wood"))).spec();
        var efrine = ((FluidPipeBlock) BuiltInRegistries.BLOCK.get(id("pipe_medium_efrine"))).spec();
        var gold = ((FluidPipeBlock) BuiltInRegistries.BLOCK.get(id("pipe_medium_gold"))).spec();
        helper.assertTrue(FluidHazards.pipeLeakage(fluid, wood.protections()) == 8
                        && FluidHazards.pipeFailure(fluid, 300, wood) == FluidHazards.PipeFailure.ACID,
                "the gas leak cannot substitute for acid protection");
        helper.assertTrue(
                FluidHazards.pipeLeakage(fluid, efrine.protections()) == 0
                        && FluidHazards.pipeFailure(fluid, 300, efrine) == FluidHazards.PipeFailure.ACID
                        && FluidHazards.hasUnprotectedPhysicalHazard(fluid, efrine.protections()),
                "plasma protection leaves the acid hazard active");
        helper.assertTrue(
                FluidHazards.pipeLeakage(fluid, gold.protections()) == 0
                        && FluidHazards.pipeFailure(fluid, 300, gold) == null
                        && !FluidHazards.hasUnprotectedPhysicalHazard(fluid, gold.protections()),
                "a gas-tight, acid-proof pipe can carry the gas without loss");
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

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void idleFluidPipeWakesOnExternalFill(GameTestHelper helper) {
        var inlet = pipe(helper, 1, "pipe_medium_steel", Direction.WEST, Direction.EAST);
        var outlet = pipe(helper, 2, "pipe_medium_steel", Direction.WEST, Direction.EAST);
        var sink = drum(helper, outlet.getBlockPos().east());
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(inlet.isIdle() && outlet.isIdle(), "both pipes are idle before the external fill");
            var face = BlockCapabilities.fluidHandler(inlet, Direction.WEST);
            helper.assertTrue(face.fill(water(80), EXECUTE) == 80 && amount(sink) == 80,
                    "external fill crosses both sleeping pipes synchronously");
            helper.assertTrue(inlet.progressValue(null) == 80 && outlet.progressValue(null) == 80,
                    "both pipes report the transfer");
        });
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(inlet.progressValue(null) == 0 && outlet.progressValue(null) == 0,
                    "both pipes wake to clear progress on the first tick without traffic");
            assertPipeFlow(helper, outlet, 0);
            finish(helper);
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, setupTicks = 3, timeoutTicks = 20)
    public static void pipesOnlyTransferAcrossMutualConnections(GameTestHelper helper) {
        var block = (FluidPipeBlock) BuiltInRegistries.BLOCK.get(id("pipe_medium_steel"));
        var start = placeAt(helper, block, 1, 1);
        var east = placeAt(helper, block, 2, 1);
        var corner = placeAt(helper, block, 2, 2);
        var south = placeAt(helper, block, 1, 2);
        var outside = placeAt(helper, block, 0, 1);
        var sink = drum(helper, south.getBlockPos().above());
        var isolated = drum(helper, outside.getBlockPos().above());
        south.setFaceManuallyDisconnected(Direction.NORTH, true);
        outside.setFaceManuallyDisconnected(Direction.EAST, true);
        openFaces(start, Direction.EAST, Direction.SOUTH, Direction.WEST);
        openFaces(east, Direction.WEST, Direction.SOUTH);
        openFaces(corner, Direction.NORTH, Direction.WEST);
        openFaces(south, Direction.EAST, Direction.UP);
        openFaces(outside, Direction.UP);

        helper.assertTrue(start.fill(water(80), EXECUTE) == 80 && amount(sink) == 80,
                "the southern drum can still be reached around the corner");
        helper.assertTrue(east.progressValue(null) == 80 && corner.progressValue(null) == 80
                        && south.progressValue(null) == 80,
                "the one-sided southern edge cannot shortcut the longer route");
        helper.assertTrue(outside.progressValue(null) == 0 && amount(isolated) == 0,
                "a one-sided edge cannot reach the outside drum");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, setupTicks = 3, timeoutTicks = 20)
    public static void pipeDiagnosticsShowOnlyFlowThroughTheInspectedChannels(GameTestHelper helper) {
        var first = pipe(helper, 1, "pipe_quadruple_bronze", Direction.UP, Direction.EAST);
        var second = pipe(helper, 2, "pipe_quadruple_bronze", Direction.UP, Direction.WEST);
        var near = drum(helper, first.getBlockPos().above());
        var far = drum(helper, second.getBlockPos().above());
        var marked = markedWater(helper, 80);
        helper.assertTrue(near.fill(water(1), EXECUTE) == 1 && far.fill(marked.withAmount(1), EXECUTE) == 1,
                "each drum accepts a different water variant");
        helper.assertTrue(first.fill(water(100), SIMULATE) == 100, "the first drum has room");
        assertPipeFlow(helper, first, 0);
        helper.assertTrue(first.fill(water(100), EXECUTE) == 100 && first.fill(marked, EXECUTE) == 80
                        && near.getFluidInTank(0).equals(water(101))
                        && far.getFluidInTank(0).equals(marked.withAmount(81)),
                "both water variants reach their own drum without losing data");

        assertPipeFlow(helper, first, 180, 100, 80);
        assertPipeFlow(helper, second, 80, 80);
        helper.succeed();
    }

    private static void assertPipeFlow(GameTestHelper helper, FluidPipeBlockEntity pipe, long flow, long... channels) {
        var report = FluidPipeContents.describe(pipe);
        helper.assertTrue(report.size() == channels.length + 1
                        && report.get(0).getContents() instanceof TranslatableContents total
                        && total.getKey().equals("tooltip.gt6ce.pipe.flow")
                        && total.getArgs()[0].equals(flow) && total.getArgs()[1].equals(pipe.progressMaximum(null)),
                "the magnifying glass reports only this pipe's flow, bandwidth and active channels");
        for (int i = 0; i < channels.length; i++) {
            helper.assertTrue(report.get(i + 1).getContents() instanceof TranslatableContents row
                            && row.getKey().equals("tooltip.gt6ce.pipe.channel_flow")
                            && row.getArgs()[0].equals(i + 1) && row.getArgs()[2].equals(channels[i]),
                    "each occupied channel reports its own flow in order");
        }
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

    static FluidAmount markedWater(GameTestHelper helper, int amount) {
        var tag = new CompoundTag();
        tag.putString("FluidName", "minecraft:water");
        tag.putInt("Amount", amount);
        var data = new CompoundTag();
        data.putBoolean("marked", true);
        tag.put("Tag", data);
        return NbtCompat.readFluid(tag, helper.getLevel().registryAccess());
    }

    @GameTest(template = "test_empty", batch = BATCH, setupTicks = 3, timeoutTicks = 20)
    public static void pipeSideFilterRechecksExternalOffers(GameTestHelper helper) {
        var inlet = pipe(helper, 1, "pipe_medium_steel", Direction.UP, Direction.EAST);
        var sink = drum(helper, inlet.getBlockPos().east());
        var side = BlockCapabilities.fluidHandler(inlet, Direction.UP);
        helper.assertTrue(side != null, "the pipe exposes the upward fluid handler");
        var filter = new ItemStack(BuiltInRegistries.ITEM.get(id(CoverUtilityBehaviors.FILTER_FLUID)));
        helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(
                                filter, FluidAmount.of(Fluids.LAVA, 1), helper.getLevel().registryAccess())
                        && inlet.attachCover(Direction.UP, filter),
                "the pipe admits lava only");
        helper.assertTrue(side.fill(water(80), SIMULATE) == 0 && side.fill(water(80), EXECUTE) == 0
                        && amount(sink) == 0,
                "a previously acquired face respects the newly installed filter");
        inlet.removeCover(Direction.UP);
        helper.assertTrue(side.fill(water(80), EXECUTE) == 80 && amount(sink) == 80,
                "removing the filter reopens the same face");
        helper.assertTrue(side.drain(80, EXECUTE).isEmpty() && side.drain(water(80), EXECUTE).isEmpty()
                        && amount(sink) == 80,
                "neither drain overload can recover water delivered to another block");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void siftingAutomationRequiresThePlacedTableAndClosesBeforeRemoval(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = BuiltInRegistries.BLOCK.get(id("sifting_table")).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var detached = new ManualToolBlockEntity(pos, state);
        detached.setLevel(level);
        helper.assertTrue(detached.resolveItemCapability(Direction.UP) == null,
                "An unplaced table at the same coordinates must not publish a handler");
        var table = (ManualToolBlockEntity) level.getBlockEntity(pos);
        var held = itemHandler(helper, pos, Direction.UP);
        var input = deterministicSiftingInput();
        // Model a replacement before the loader notifies the old table of removal.
        var entities = level.getChunkAt(pos).getBlockEntities();
        entities.put(pos, detached);
        try {
            helper.assertTrue(held != null && !input.isEmpty() && held.insertItem(0, input.copy(), false).getCount() == 1
                            && table.work().isEmpty(),
                    "A cached handler must verify the world's current table before committing");
        } finally {
            entities.put(pos, table);
        }
        helper.assertTrue(held != null && !input.isEmpty() && held.insertItem(0, input.copy(), false).isEmpty(),
                "The placed table accepts one input");
        table.dropContents();
        helper.assertTrue(table.work().isEmpty() && held.getSlots() == 0
                        && held.insertItem(0, input.copy(), false).getCount() == 1,
                "The old handler must reject input even before native removal");
        level.removeBlock(pos, false);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void siftingAutomationMatchesOnlyWhatItsSlotCanInsert(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(id("sifting_table")).defaultBlockState());
        var handler = itemHandler(helper, pos, Direction.UP);
        var map = MachineRecipeMaps.Sifting;
        var input = new ItemStack(Items.HEART_OF_THE_SEA, 2);
        var pair = new Recipe(new ItemStack[] {input.copy()}, new ItemStack[] {new ItemStack(Items.NAUTILUS_SHELL)},
                null, null, null, 10, 16, 0);
        try {
            helper.assertTrue(map.addRecipe(pair) == pair
                            && map.findRecipe(java.util.List.of(input), java.util.List.of(), false, 1, 12) == pair,
                    "the full stack must match the manual batch");
            helper.assertTrue(!handler.isItemValid(0, input)
                            && handler.insertItem(0, input, true).getCount() == 2
                            && handler.insertItem(0, input, false).getCount() == 2
                            && handler.getStackInSlot(0).isEmpty(),
                    "one-item automation cannot admit an unprocessable half batch");

            var player = ToolParityRegressionTests.survivalPlayer(helper);
            try {
                player.setItemInHand(InteractionHand.MAIN_HAND, input.copy());
                var table = (ManualToolBlockEntity) helper.getLevel().getBlockEntity(pos);
                table.interact(player, InteractionHand.MAIN_HAND, Direction.UP);
                helper.assertTrue(player.getMainHandItem().isEmpty() && ItemStack.matches(handler.getStackInSlot(0), input),
                        "hand loading must still accept the whole batch");
            } finally {
                player.discard();
            }
        } finally {
            map.unlink(pair);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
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

        table.onChunkUnloaded();
        helper.assertTrue(handler.getSlots() == 0, "Suspension closes a cached sifting handler");
        table.onLoad();
        var fresh = itemHandler(helper, pos, Direction.UP);
        helper.assertTrue(fresh != null && fresh.getSlots() == 13, "A fresh sifting handler must be available after reload");
        helper.assertTrue(handler.getSlots() == 13, "The original sifting table can resume its stable slots");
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
        // Haste III (increment 4 vs threshold 8) exercises two real siftDue steps in <= 10 ticks.
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 200, 2));
        helper.runAfterDelay(2, () -> table.interact(player, InteractionHand.MAIN_HAND, Direction.UP));
        helper.runAfterDelay(14, () -> {
            try {
                ItemStack output = ItemStack.EMPTY;
                for (int slot = 1; slot < handler.getSlots() && output.isEmpty(); slot++) {
                    output = handler.extractItem(slot, 64, false);
                }
                helper.assertFalse(output.isEmpty(), "sifting produced an extractable output");
                helper.assertTrue(handler.getStackInSlot(0).isEmpty(), "the input was consumed");
                helper.assertTrue(handler.insertItem(0, input.copyWithCount(1), false).isEmpty(),
                        "the next input is accepted once the output is drained");
            } catch (Throwable failure) {
                helper.getLevel().getServer().getPlayerList().remove(player);
                throw failure;
            }
        });
        helper.runAfterDelay(26, () -> {
            try {
                ItemStack output = ItemStack.EMPTY;
                for (int slot = 1; slot < handler.getSlots() && output.isEmpty(); slot++) {
                    output = handler.extractItem(slot, 64, false);
                }
                helper.assertFalse(output.isEmpty(), "the standing player resumed sifting for the next input");
                finish(helper);
            } finally {
                helper.getLevel().getServer().getPlayerList().remove(player);
            }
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
