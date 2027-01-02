package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.multiblock.LargeMachineParts;
import gregtech.content.multiblock.VonDaGraaggSpawnInhibitor;
import gregtech.content.registry.GTMultiblocks;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.engine.multiblock.tracking.ClientFormedSync;
import gregtech.engine.multiblock.tracking.Footprint;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructurePlan;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.multiblock.tracking.WorldStructureClaims;
import gregtech.engine.recipe.Recipe;
import gregtech.gametest.AddonEnergyPort;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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
public final class ControllerLifecycleTests {
    @GameTest(template = "test_empty", batch = "controller_lifecycle", timeoutTicks = 40)
    public static void declaredItemSourceKeepsTheVanillaInventoryBinding(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var source = pos.east(2);
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("compressor_bronze")).defaultBlockState());
        level.setBlockAndUpdate(source, Blocks.BARREL.defaultBlockState());
        var barrel = (BarrelBlockEntity) level.getBlockEntity(source);
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        machine.connect();
        var row = new Recipe(new ItemStack[]{new ItemStack(Items.ECHO_SHARD)},
                new ItemStack[]{new ItemStack(Items.DIAMOND)}, null, null, null, 1, 1, 0);
        try {
            helper.assertTrue(machine.recipeMap().addRecipe(row) == row, "Compressor fixture row rejected");
            barrel.setItem(0, new ItemStack(Items.ECHO_SHARD, 3));
            barrel.setItem(1, new ItemStack(Items.ECHO_SHARD, 5));
            machine.autoIO.inputItemsAt(source, Direction.UP);
            var received = machine.autoIOInventory().items().getStackInSlot(0);
            helper.assertTrue(barrel.isEmpty() && received.is(Items.ECHO_SHARD) && received.getCount() == 8,
                    "Repeated native queries must not retire an unchanged barrel between debits");
        } finally {
            machine.recipeMap().removeAll(List.of(row));
        }
        helper.succeed();
    }

    private static final StructureDefinition EMPTY_STRUCTURE = new StructureDefinition.Custom() {
        @Override
        public ClaimPolicy claimPolicy() {
            return ClaimPolicy.ATOMIC;
        }

        @Override
        public Footprint watchFootprint(TrackedMultiblock machine) {
            return Footprint.EMPTY;
        }

        @Override
        public Footprint declaredFootprint(TrackedMultiblock machine) {
            return Footprint.EMPTY;
        }
    };

    private static final class PassiveController extends MachineBlockEntity implements TrackedMultiblock {
        Runnable onInvalidate = () -> {};

        PassiveController(BlockPos pos) {
            super(BlockEntityType.BARREL, pos, Blocks.BARREL.defaultBlockState(), StateFormat.FLAT_LOCAL);
            var tank = new FluidTankGT(1000);
            exposeFluids(side -> tank);
            installStructure(this);
            seal();
        }

        @Override
        protected void invalidateMachinePorts() {
            var callback = onInvalidate;
            onInvalidate = () -> {};
            callback.run();
            super.invalidateMachinePorts();
        }

        @Override
        public StructureDefinition structureDefinition() {
            return EMPTY_STRUCTURE;
        }

        @Override
        public boolean scanStructure() {
            return true;
        }
    }

    private static void install(GameTestHelper helper, PassiveController host) {
        var level = helper.getLevel();
        level.setBlockAndUpdate(host.getBlockPos(), host.getBlockState());
        // Publish the chunk entry without firing onLoad: these tests control the loader callback explicitly.
        level.getChunkAt(host.getBlockPos()).setBlockEntity(host);
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle")
    public static void passiveControllerRetriesPublicationAndOnlyMirrorsFormation(GameTestHelper helper) {
        var host = new PassiveController(helper.absolutePos(new BlockPos(1, 1, 1)));
        host.setLevel(helper.getLevel());
        host.onLoad();
        helper.assertTrue(StructureTracking.tracker(host) == null, "Do not attach before the chunk publishes the host");
        install(helper, host);
        helper.assertTrue(!StructureTracking.query(host) && host.canMutate(),
                "First query after publication must attach the passive host before its first scan");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(StructureTracking.query(host), "Passive host must form"))
                .thenExecute(() -> {
                    var tag = new CompoundTag();
                    host.writeUpdateTag(tag, helper.getLevel().registryAccess());
                    helper.assertTrue(tag.size() == 1 && tag.getBoolean(ClientFormedSync.KEY),
                            "A local controller must only publish its formed state");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle")
    public static void unloadingDuringResumeSuspendsTrackingAndRetainedPorts(GameTestHelper helper) {
        var host = new PassiveController(helper.absolutePos(new BlockPos(1, 1, 1)));
        install(helper, host);
        host.onLoad();
        var original = StructureTracking.tracker(host);
        var pipe = host.resolveGTFluidCapability(null);
        host.onChunkUnloaded();
        helper.assertTrue(original != null && original.unloading(), "Unload must suspend tracking");
        host.onInvalidate = host::onChunkUnloaded;
        host.onLoad();
        helper.assertTrue(!host.canMutate() && host.resolveGTFluidCapability(null) == null && pipe.getTanks() == 0,
                "Unload during resume must revoke both held and new views");
        helper.assertTrue(StructureTracking.tracker(host) == original && original.unloading(),
                "An interrupted resume must leave the old tracker suspended");
        host.onLoad();
        var resumed = StructureTracking.tracker(host);
        helper.assertTrue(resumed != null && resumed != original && !resumed.unloading()
                        && host.canMutate() && pipe.getTanks() == 1,
                "A later load must resume the shell and retained port together");
        host.onLoad();
        helper.assertTrue(StructureTracking.tracker(host) == resumed, "A repeated load must not replace live tracking");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle")
    public static void suspendedControllerRequiresLoadAndNestedResumePublishesOnce(GameTestHelper helper) {
        var host = new PassiveController(helper.absolutePos(new BlockPos(1, 1, 1)));
        var placed = new PassiveController(helper.absolutePos(new BlockPos(2, 1, 1)));
        install(helper, placed);
        helper.assertTrue(!StructureTracking.query(placed) && StructureTracking.tracker(placed) != null,
                "A first query before load must register the placed controller for scanning");
        install(helper, host);
        host.onInvalidate = host::onChunkUnloaded;
        host.onLoad();
        helper.assertTrue(StructureTracking.tracker(host) == null && !StructureTracking.query(host),
                "Lazy access must not publish an interrupted initial load");
        StructureTracking.invalidate(host);
        helper.assertTrue(StructureTracking.tracker(host) == null && host.resolveGTFluidCapability(null) == null
                        && !host.canMutate(), "Invalidation cannot resume a suspended controller");
        host.onLoad();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(StructureTracking.query(placed) && StructureTracking.query(host)
                                && host.canMutate(), "Both lazy placement and explicit resume must form"))
                .thenExecute(() -> {
                    var previous = StructureTracking.tracker(host);
                    host.onChunkUnloaded();
                    host.onInvalidate = () -> {
                        host.onChunkUnloaded();
                        host.onLoad();
                        helper.assertTrue(!StructureTracking.query(host) && StructureTracking.tracker(host) == previous,
                                "Nested load must not publish a partially resumed controller");
                    };
                    host.onLoad();
                    var resumed = StructureTracking.tracker(host);
                    helper.assertTrue(resumed != null && resumed != previous && host.canMutate(),
                            "Outermost load must publish the new tracker");
                    host.tick();
                    helper.assertTrue(StructureTracking.tracker(host) == resumed, "Tick must not attach a second tracker");
                })
                .thenWaitUntil(() -> helper.assertTrue(StructureTracking.query(host), "Resumed controller must reform"))
                .thenSucceed();
    }

    private static BasicMachineBlockEntity fluidMachine(GameTestHelper helper, BlockPos pos) {
        var level = helper.getLevel();
        level.setBlockAndUpdate(pos, Mc.block(Mc.id("gt6ce_api_test", "ports_api_receiver")).defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        machine.connect();
        return machine;
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle")
    public static void removedReceiverRefundsThroughTheLiveNeighbourPort(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var receiver = fluidMachine(helper, pos);
        var source = fluidMachine(helper, pos.east());
        var water = FluidAmount.of(Fluids.WATER, 500);
        var output = source.getTanksOutput()[0];
        output.setFluid(water);
        output.setOnChanged(() -> {
            if (output.isEmpty()) helper.getLevel().removeBlock(pos, false);
        });
        try {
            receiver.autoIO.inputFluids(Direction.EAST);
            helper.assertTrue(receiver.isRemoved() && output.isEmpty(), "Removal must happen inside the debit");
            helper.assertTrue(water.equals(source.getTanksInput()[0].getFluid())
                            && source.getTanksInput()[1].isEmpty() && receiver.getTanksInput()[0].isEmpty(),
                    "Removal retires the adjacent cache, not the source's live refund port");
        } finally {
            output.setOnChanged(source::inventoryChanged);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle")
    public static void automaticAndPassiveDrainsSkipTheSameFilteredTank(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var source = fluidMachine(helper, pos);
        var receiver = fluidMachine(helper, pos.east());
        var water = FluidAmount.of(Fluids.WATER, 500);
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        var filter = new ItemStack(Mc.item(Mc.gregtechId("fluid_filter")));
        helper.assertTrue(source.attachCover(Direction.EAST, filter)
                        && CoverUtilityBehaviors.setFluidFilter(source.getCover(Direction.EAST), water,
                                helper.getLevel().registryAccess()), "Water filter must attach to the outlet");
        var outputs = source.getTanksOutput();
        outputs[0].setFluid(lava);
        outputs[1].setFluid(water);
        var input = receiver.getTanksInput()[0];
        input.setFluid(water, input.getCapacity() - 125);
        var pipe = BlockCapabilities.fluidHandler(source, Direction.EAST);
        helper.assertTrue(pipe != null && water.equals(pipe.drain(500, FluidAction.SIMULATE))
                        && pipe.drain(lava, FluidAction.SIMULATE).isEmpty(),
                "Passive extraction must skip the denied lava tank");
        source.autoIO.outputFluids(Direction.EAST);
        helper.assertTrue(lava.equals(outputs[0].getFluid()) && water.minus(125).equals(outputs[1].getFluid())
                        && input.getAmount() == input.getCapacity() && receiver.getTanksInput()[1].isEmpty(),
                "Automatic output must debit only the accepted water and never transfer lava");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle", timeoutTicks = 100)
    public static void declaredFluidSourceSettlesOnceEvenWhenItsWallRebinds(GameTestHelper helper) {
        var level = helper.getLevel();
        var firstPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var secondPos = firstPos.south(2);
        var controller = Mc.block(Mc.id("gt6ce_api_test", "ports_api_test")).defaultBlockState();
        var steel = LargeMachineParts.block(18009).defaultBlockState();
        for (var pos : List.of(firstPos, secondPos)) {
            level.setBlockAndUpdate(pos, controller);
            for (var cell : List.of(pos.east(), pos.east().above(), pos.east(2), pos.south()))
                level.setBlockAndUpdate(cell, steel);
        }
        // A separate wall lets the callback change its claim without dismantling either shell.
        var source = firstPos.east(3);
        var target = secondPos.east(3);
        level.setBlockAndUpdate(source, steel);
        level.setBlockAndUpdate(target, Mc.block(Mc.id("gt6ce_api_test", "ports_api_receiver")).defaultBlockState());
        var first = (LargeRecipeMachineBlockEntity) level.getBlockEntity(firstPos);
        var second = (LargeRecipeMachineBlockEntity) level.getBlockEntity(secondPos);
        var wall = (MultiblockPortBlockEntity) level.getBlockEntity(source);
        var receiver = (BasicMachineBlockEntity) level.getBlockEntity(target);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(first.isStructureOk() && second.isStructureOk(),
                        "Both fluid controllers must form"))
                .thenExecute(() -> {
                    var water = FluidAmount.of(Fluids.WATER, 500);
                    var output = first.getTanksOutput()[0];
                    var state = receiver.getBlockState();
                    var rotated = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
                    receiver.connect();
                    wall.bind(firstPos, Role.FLUID_IO);
                    output.setFluid(water);
                    output.setOnChanged(() -> {
                        wall.release(firstPos);
                        wall.bind(secondPos, Role.FLUID_IO);
                        level.setBlockAndUpdate(target, rotated);
                    });
                    try {
                        var cached = BlockCapabilities.fluidHandler(wall, Direction.UP);
                        helper.assertTrue(cached != null && water.equals(cached.drain(water, FluidAction.SIMULATE)),
                                "The wall must expose the first controller's water");
                        receiver.autoIO.inputFluidsAt(source, Direction.UP);
                        helper.assertTrue(output.isEmpty() && wall.isBoundTo(secondPos),
                                "Draining the first controller must rebind the wall");
                        helper.assertTrue(first.getFluidInTank(0).isEmpty() && second.getFluidInTank(0).isEmpty()
                                        && water.equals(receiver.getFluidInTank(0))
                                        && water.equals(receiver.autoIOInventory().inputFluids().get(0)),
                                "Rotation must not undo a receipt or redirect it through the rebound wall");
                        level.setBlockAndUpdate(target, state);
                        receiver.autoIO.inputFluidsAt(source, Direction.UP);
                        helper.assertTrue(water.equals(receiver.autoIOInventory().inputFluids().get(0)),
                                "Restoring the route must not deliver the same receipt twice");
                        var probe = water.withAmount(1);
                        helper.assertTrue(cached.fill(probe, FluidAction.EXECUTE) == 1
                                        && probe.equals(second.getFluidInTank(0)),
                                "The retained wall capability must now write to the second controller");
                    } finally {
                        output.setOnChanged(first::inventoryChanged);
                        wall.release(firstPos);
                        wall.release(secondPos);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle", timeoutTicks = 40)
    public static void onlyTheCurrentHeatExchangerRepairsItsLegacyFacing(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = GTMultiblocks.HEAT_EXCHANGER_MAIN.get().defaultBlockState();
        var old = state.setValue(BlockStateProperties.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var machine = (LargeHeatExchangerControllerBlockEntity) level.getBlockEntity(pos);
        machine.onChunkUnloaded();
        level.setBlockAndUpdate(pos, old);
        machine.onLoad();
        helper.assertTrue(level.getBlockState(pos) == state, "The resumed exchanger did not restore its bottom face");
        level.setBlockAndUpdate(pos, old);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        machine.onLoad();
        helper.assertTrue(level.getBlockState(pos).is(Blocks.STONE), "The old exchanger overwrote its replacement");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle", timeoutTicks = 100)
    public static void lightningRodsShareStrikesOnlyWhileLoaded(GameTestHelper helper) {
        var first = (LightningRodControllerBlockEntity) build(helper, 17998, 1);
        var second = (LightningRodControllerBlockEntity) build(helper, 17998, 4);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(first.isStructureOk() && second.isStructureOk(),
                        "Both lightning rods must form"))
                .thenExecute(() -> {
                    helper.assertTrue(first.strikeCandidates() == 2, "Both rods compete for a strike");
                    second.onChunkUnloaded();
                    helper.assertTrue(!second.isStructureOk() && first.strikeCandidates() == 1,
                            "A suspended rod must not compete, even when its controller is still present");
                    second.setRemoved();
                    second.clearRemoved();
                    StructureTracking.invalidate(second);
                    helper.assertTrue(!second.isStructureOk() && StructureTracking.tracker(second) == null,
                            "Clearing native removal must not let a query recreate a suspended tracker");
                    second.onLoad();
                    second.onLoad();
                })
                .thenWaitUntil(() -> helper.assertTrue(second.isStructureOk(), "The same controller must reform"))
                .thenExecute(() -> {
                    helper.assertTrue(first.strikeCandidates() == 2, "The reloaded rod competes exactly once");
                    second.context.batch(() -> {
                        second.onChunkUnloaded();
                        second.onLoad();
                        helper.assertTrue(first.strikeCandidates() == 1, "A deferred attachment is not yet live");
                    });
                })
                .thenWaitUntil(() -> helper.assertTrue(second.isStructureOk(), "The deferred rod must reform"))
                .thenExecute(() -> {
                    helper.assertTrue(first.strikeCandidates() == 2, "Deferred attachment restores strike competition");
                    helper.getLevel().removeBlock(second.getBlockPos(), false);
                    helper.assertTrue(first.strikeCandidates() == 1, "A removed rod no longer competes");
                    helper.getLevel().removeBlock(first.getBlockPos(), false);
                })
                .thenSucceed();
    }

    // Another rod within 256 blocks participates in the strike count of the lifecycle test.
    @GameTest(template = "test_empty", batch = "lightning_output", timeoutTicks = 100)
    public static void lightningOutputCannotBeExtractedAgainDuringDelivery(GameTestHelper helper) {
        var rod = (LightningRodControllerBlockEntity) build(helper, 17998, 2);
        var level = helper.getLevel();
        long packet = LightningRodControllerBlockEntity.PACKET;
        var target = rod.getBlockPos().below();
        var receiver = new AddonEnergyPort(target, packet) {
            int deliveries;

            @Override
            public long doEnergyInjection(EnergyType type, Direction side, long size, long amount, boolean execute) {
                helper.assertTrue(type == EnergyType.EU && side == Direction.UP && size == packet
                        && amount == 2 && execute, "The live outlet offers both packets to the block below");
                deliveries++;
                helper.assertTrue(rod.doEnergyExtraction(type, Direction.DOWN, size, amount, true) == 0,
                        "A nested pull must not spend a packet already being pushed");
                return 1;
            }
        };
        level.setBlockAndUpdate(target, Blocks.BARREL.defaultBlockState());
        level.setBlockEntity(receiver);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(rod.isStructureOk(), "Lightning rod must form"))
                .thenExecute(() -> {
                    var saved = NbtCompat.saveWithoutMetadata(rod, level.registryAccess());
                    saved.putLong("gt.energy", 2 * packet);
                    NbtCompat.loadBlockEntity(rod, saved, level.registryAccess());
                    rod.tick();
                    helper.assertTrue(receiver.deliveries == 1 && rod.getEnergyStored(EnergyType.EU, null) == packet,
                            "Only the first packet was accepted");
                    helper.assertTrue(rod.doEnergyExtraction(EnergyType.EU, Direction.DOWN, packet, 2, true) == 1
                            && rod.getEnergyStored(EnergyType.EU, null) == 0, "The unspent packet remains pullable");
                    level.removeBlock(rod.getBlockPos(), false);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle", timeoutTicks = 100)
    public static void drillWallsRespectTheSoftLimitAndSuspendWithTheController(GameTestHelper helper) {
        var drill = (BedrockDrillControllerBlockEntity) build(helper, 17999, 2);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(drill.isStructureOk(), "Drill must form"))
                .thenExecute(() -> {
                    var ru = EnergyType.RU;
                    helper.assertTrue(drill.injectPortEnergy(Role.ENERGY_INPUT, ru, -4096, 10, false) == 10
                            && drill.getEnergyStored(ru, null) == 0, "A negative RU packet quote cannot charge the drill");
                    helper.assertTrue(drill.injectPortEnergy(Role.ENERGY_INPUT, ru, -4096, 10, true) == 10
                            && drill.getEnergyStored(ru, null) == 40960
                            && drill.getEnergyCapacity(ru, null) == 40000, "The last complete batch can cross the working limit");
                    helper.assertTrue(drill.doEnergyInjection(ru, null, 1024, 1, true) == 0,
                            "A full drill must reject the next batch");
                    var level = helper.getLevel();
                    var saved = NbtCompat.saveWithoutMetadata(drill, level.registryAccess());
                    helper.assertTrue(saved.getLong("gt.drill_energy") == 40960, "The drill saves the untruncated stock");
                    NbtCompat.loadBlockEntity(drill, saved, level.registryAccess());
                    helper.assertTrue(drill.getEnergyStored(ru, null) == 40960, "Reload preserves the excess");
                    drill.onChunkUnloaded();
                    helper.assertTrue(drill.injectPortEnergy(Role.ENERGY_INPUT, ru, 1024, 1, true) == 0,
                            "An unloaded drill cannot take a port packet");
                    level.removeBlock(drill.getBlockPos(), false);
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle")
    public static void logisticsControllerStandbyAndDirectInjectionRespectSuspension(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(pos, GTMultiblocks.LOGISTICS_CORE.get().defaultBlockState());
        var core = (LogisticsCoreControllerBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(core.doEnergyInjection(EnergyType.EU, Direction.NORTH, 256, 1, true) == 1
                && core.storedEU() == 256, "The controller accepts a whole packet before its shell forms");
        core.tick();
        helper.assertTrue(core.storedEU() == 236, "The unformed controller pays 20 EU standby");
        var saved = NbtCompat.saveWithoutMetadata(core, level.registryAccess());
        saved.putLong("gt.energy", 64);
        NbtCompat.loadBlockEntity(core, saved, level.registryAccess());
        core.onChunkUnloaded();
        helper.assertTrue(!core.canLogistics(null), "A suspended core must leave the logistics network");
        helper.assertTrue(core.doInject(EnergyType.EU, Direction.NORTH, 256, 1, true) == 0 && core.storedEU() == 64,
                "Suspended controller must reject direct storage writes before the overload gate");
        core.onLoad();
        helper.assertTrue(core.doEnergyInjection(EnergyType.EU, Direction.NORTH, 256, 1, true) == 1
                && core.storedEU() == 320, "Reattaching restores the original storage and soft gate");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "controller_lifecycle", timeoutTicks = 100)
    public static void spawnFieldNeedsAPoweredTickAfterReload(GameTestHelper helper) {
        var machine = (VonDaGraaggControllerBlockEntity) build(helper, 17996, 2);
        var pos = machine.getBlockPos();
        var level = helper.getLevel();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "Spawn inhibitor must form"))
                .thenExecute(() -> {
                    powerField(helper, machine);
                    machine.onChunkUnloaded();
                    helper.assertTrue(machine.doInject(EnergyType.EU, Direction.DOWN, 256, 1, true) == 0
                            && machine.storedEnergy() == 0, "An unloaded field cannot be recharged through a retained controller");
                    helper.assertTrue(!machine.isStructureOk() && !inhibits(helper, pos),
                            "Suspending the controller immediately unregisters the field");
                    machine.onLoad();
                    helper.assertTrue(machine.currentRange() > 0 && !inhibits(helper, pos),
                            "The saved display range does not enable an unvalidated field");
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "The same tower must reform"))
                .thenExecute(() -> {
                    helper.assertTrue(pos.equals(WorldStructureClaims.owner(level, pos.east())),
                            "The resumed controller owns its shell");
                    powerField(helper, machine);
                    helper.assertTrue(machine.injectPortEnergy(Role.ENERGY_INPUT, EnergyType.EU, 4096, 2, true) == 2
                            && machine.storedEnergy() == 8192, "Field wall injections may exceed nominal capacity");
                    machine.tick();
                    helper.assertTrue(machine.storedEnergy() == 4096, "A field drains at most 4096 EU per tick");
                    var state = machine.getBlockState();
                    var saved = NbtCompat.saveWithoutMetadata(machine, level.registryAccess());
                    NbtCompat.loadBlockEntity(machine, saved, level.registryAccess());
                    helper.assertTrue(machine.currentRange() > 0 && !inhibits(helper, pos),
                            "Reloading online must withdraw the old field until the next powered step");
                    powerField(helper, machine);
                    level.removeBlock(pos, false);
                    helper.assertTrue(WorldStructureClaims.owner(level, pos.east()) == null,
                            "Removing the resumed controller releases its shell");
                    level.setBlockAndUpdate(pos, state);
                    var replacement = (VonDaGraaggControllerBlockEntity) level.getBlockEntity(pos);
                    NbtCompat.loadBlockEntity(replacement, saved, level.registryAccess());
                    helper.assertTrue(replacement.currentRange() > 0 && !inhibits(helper, pos),
                            "A replacement must not inherit the old field registration");
                    level.removeBlock(pos, false);
                })
                .thenSucceed();
    }

    private static void powerField(GameTestHelper helper, VonDaGraaggControllerBlockEntity machine) {
        helper.assertTrue(machine.doEnergyInjection(EnergyType.EU, Direction.DOWN, 256, 1, true) == 1,
                "The controller accepts one packet from below");
        machine.tick();
        helper.assertTrue(inhibits(helper, machine.getBlockPos()), "A powered tick registers the spawn field");
    }

    private static boolean inhibits(GameTestHelper helper, BlockPos pos) {
        return VonDaGraaggSpawnInhibitor.inhibitsSpawn(helper.getLevel(), pos.getX(), pos.getY(), pos.getZ());
    }

    private static TrackedMultiblock build(GameTestHelper helper, int id, int x) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(x, 1, 2));
        level.setBlockAndUpdate(pos, GTMultiblocks.findPart(id).get().defaultBlockState());
        var machine = (TrackedMultiblock) level.getBlockEntity(pos);
        for (var cell : StructurePlan.preview(StructurePlan.compile(machine))) {
            level.setBlockAndUpdate(pos.offset(cell.offset()), cell.specification().block().defaultBlockState());
        }
        return machine;
    }
}
