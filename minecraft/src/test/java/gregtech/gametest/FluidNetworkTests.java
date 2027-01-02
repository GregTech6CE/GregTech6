package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static net.minecraft.core.Direction.UP;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import gregtech.api.material.GTValues;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.energy.ReactorCoreBlockEntity;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.MoldBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.blockentity.machine.TankTestAccess;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.nuclear.ReactorCoolants;
import gregtech.content.nuclear.ReactorPorts;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidPipeContents;
import gregtech.content.transport.pipe.fluid.FluidPipeTickPhases;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.FluidTankGT;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Observe real level ticks after the initially empty pipes have had time to connect and sleep. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FluidNetworkTests {
    static final String BATCH = "network_fluid_pipes";
    private static final String MEDIUM = "pipe_medium_steel";
    private static final String TINY = "pipe_tiny_steel";
    private static final String QUAD = "pipe_quadruple_bronze";

    private FluidNetworkTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkCrossesSleepingPipesAtTheNarrowestRate(GameTestHelper helper) {
        var source = supplier(helper, 0, MEDIUM, EAST);
        var narrow = pipe(helper, 1, TINY, WEST, EAST);
        var last = pipe(helper, 2, MEDIUM, WEST, EAST);
        var sink = drum(helper, last.getBlockPos().east());
        long rate = narrow.spec().bandwidthPerTank();
        helper.runAfterDelay(3, () -> fill(helper, source, water(2 * rate)));
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(sink) == rate && amount(source) == rate,
                    "a single level tick must deliver one bottleneck allowance across the whole line");
            helper.assertTrue(amount(narrow) == 0 && amount(last) == 0,
                    "transit must not leave fluid in intermediate tanks");
            helper.assertTrue(narrow.progressValue(null) == rate && last.progressValue(null) == rate,
                    "each intermediate sensor counts only the fluid actually delivered");
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(amount(sink) == 2 * rate && amount(source) == 0,
                    "the next tick renews the allowance and drains the remaining supply");
            helper.assertTrue(narrow.progressValue(null) == rate, "the counter must not accumulate across ticks");
        });
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(narrow.progressValue(null) == 0 && last.progressValue(null) == 0,
                    "the first idle tick clears transit progress");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void externalOffersAreSynchronousAndShareThePhysicalAllowance(GameTestHelper helper) {
        var inlet = pipe(helper, 1, MEDIUM, WEST, EAST);
        var last = pipe(helper, 2, MEDIUM, WEST, EAST);
        var face = BlockCapabilities.fluidHandler(inlet, WEST);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(face.fill(water(1000), EXECUTE) == 0 && face.getTankCapacity(0) == 0,
                    "no receiver means no accepted volume or hidden tank");
            var out = drum(helper, last.getBlockPos().east());
            helper.assertTrue(face.fill(water(1000), SIMULATE) == 600 && face.fill(water(1000), SIMULATE) == 600
                            && amount(out) == 0 && last.progressValue(null) == 0,
                    "probing twice spends neither bandwidth nor inventory");
            helper.assertTrue(face.fill(water(350), EXECUTE) == 350 && amount(out) == 350,
                    "a successful call has delivered before returning");
            // Rebuilding the component must not reset the pipe's actual ledger.
            gregtech.content.transport.pipe.fluid.FluidPipeNetworks.invalidate(inlet);
            helper.assertTrue(face.fill(water(1000), EXECUTE) == 250 && face.fill(water(1), EXECUTE) == 0
                            && face.drain(1000, EXECUTE).isEmpty() && amount(out) == 600 && amount(inlet) == 0,
                    "all writers share 600 mB on this channel despite a topology rebuild");
            var saved = NbtCompat.saveWithoutMetadata(inlet, helper.getLevel().registryAccess());
            helper.assertTrue(!saved.contains("gt.tank.0"), "normal NETWORK transit never saves inventory");
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(face.fill(water(1000), EXECUTE) == 600, "new tick renews the physical allowance");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void trafficExpiresEvenWhenThePipeMissesItsTicker(GameTestHelper helper) {
        var level = helper.getLevel();
        var inlet = pipe(helper, 1, MEDIUM, WEST, EAST);
        drum(helper, inlet.getBlockPos().east());
        helper.runAfterDelay(3, () -> {
            fill(helper, BlockCapabilities.fluidHandler(inlet, WEST), water(100));
            helper.assertTrue(inlet.progressValue(null) == 100 && FluidPipeContents.describe(inlet).size() == 2,
                    "a synchronous offer immediately shows both total and channel flow");
            // Keep the same ledger but leave this pipe out of the next level tick.
            level.getChunkAt(inlet.getBlockPos()).removeBlockEntity(inlet.getBlockPos());
        });
        helper.runAfterDelay(4, () -> {
            level.setBlockEntity(inlet);
//? if <1.21.1 {
            // Forge invalidates capabilities on removal; reusing this instance only clears its removed flag.
            inlet.reviveCaps();
//?}
            var update = NbtCompat.getUpdateTag(inlet, level.registryAccess());
            helper.assertTrue(inlet.progressValue(null) == 0 && FluidPipeContents.describe(inlet).size() == 1
                            && update.getLong("gt.transferred") == 0,
                    "both the counter and channel list expire without a pipe tick");
            fill(helper, BlockCapabilities.fluidHandler(inlet, WEST), water(600));
            helper.assertTrue(inlet.progressValue(null) == 600,
                    "expiration does not affect the current physical allowance");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void queuedOffersCannotOutliveTheSourceShutter(GameTestHelper helper) {
        var level = helper.getLevel();
        for (boolean creative : new boolean[] {false, true}) {
            var pipe = pipe(helper, 1, creative ? 3 : 1, MEDIUM, UP, EAST);
            var sink = drum(helper, pipe.getBlockPos().east());
            var pos = pipe.getBlockPos().above();
            MachineBlockEntity source = creative ? creativeTank(helper, pos, water(1)) : drum(helper, pos);
            if (source instanceof TankBlockEntity finite) {
                fill(helper, finite, water(1000));
                finite.toggleAutoOutput();
            } else ((CreativeFluidTankBlockEntity) source).toggleAutoOutput();
            var down = Direction.DOWN;
            var shutter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover")));
            CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
            source.tick();
            helper.assertTrue(source.attachCover(down, shutter) && source.isCoverShuttered(down),
                    "close outlet after enqueue, before pipe routing");
            FluidPipeTickPhases.end(level);
            helper.assertTrue(amount(sink) == 0 && (creative || amount((TankBlockEntity) source) == 1000),
                    "withdrawn offer spent no fluid, creative=" + creative);
            source.removeCover(down);
            source.tick();
            FluidPipeTickPhases.end(level);
            long rate = pipe.spec().bandwidthPerTank();
            helper.assertTrue(amount(sink) == rate && (creative || amount((TankBlockEntity) source) == 1000 - rate),
                    "only the renewed offer may spend bandwidth, creative=" + creative + ", received=" + amount(sink));
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void creativeTankAutoOutputRespectsPipeBandwidthWithoutStoringFluid(GameTestHelper helper) {
        var inlet = pipe(helper, 1, MEDIUM, UP, EAST);
        var sink = drum(helper, inlet.getBlockPos().east());
        var pos = inlet.getBlockPos().above();
        var block = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "creative_fluid_tank"));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        var source = (CreativeFluidTankBlockEntity) helper.getLevel().getBlockEntity(pos);
        long rate = inlet.spec().bandwidthPerTank();
        helper.runAfterDelay(3, () -> {
            source.setLockedFluid(water(1000));
            source.toggleAutoOutput();
        });
        helper.runAfterDelay(4, () -> helper.assertTrue(sink.getFluidInTank(0).equals(water(rate)) && amount(inlet) == 0,
                "an infinite source can deliver only one tick of bandwidth, with no pipe inventory"));
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(sink.getFluidInTank(0).equals(water(2 * rate)) && amount(inlet) == 0
                            && source.getFluidAmountLong(0) == Long.MAX_VALUE,
                    "the next tick renews bandwidth without depleting the creative tank");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void creativeAndFiniteSourcesShareTheSameBottleneck(GameTestHelper helper) {
        var finite = supplier(helper, 1, MEDIUM, EAST);
        var trunk = pipe(helper, 2, MEDIUM, WEST, UP, EAST);
        var infinite = creativeTank(helper, trunk.getBlockPos().above(), water(1));
        var outlet = drum(helper, trunk.getBlockPos().east());
        helper.runAfterDelay(3, () -> {
            fill(helper, finite, water(1200));
            infinite.toggleAutoOutput();
        });
        helper.runAfterDelay(4, () -> helper.assertTrue(amount(finite) == 900 && amount(outlet) == 600,
                "an infinite source cannot spend the entire allowance ahead of a finite supplier"));
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(amount(finite) == 600 && amount(outlet) == 1200
                            && infinite.getFluidAmountLong(0) == Long.MAX_VALUE,
                    "both sources contribute 300 mB per tick without depleting the creative tank");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void sharedWithdrawalCeilingSurvivesBothOfferOrders(GameTestHelper helper) {
        var left = pipe(helper, 1, MEDIUM, EAST, WEST);
        var right = pipe(helper, 3, MEDIUM, EAST, WEST);
        var source = drum(helper, left.getBlockPos().east());
        var stock = TankTestAccess.stock(source);
        var a = drum(helper, left.getBlockPos().west());
        var b = drum(helper, right.getBlockPos().east());
        helper.runAfterDelay(3, () -> {
            fill(helper, source, water(1000));
            FluidNetworkSources.offer(source, left, EAST, stock, 100, 40);
            FluidNetworkSources.offer(source, right, WEST, stock, 600, 600);
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(source) == 900 && amount(a) == 40 && amount(b) == 60,
                    "a later offer must not relax the reserve or the first port's smaller limit");
            FluidNetworkSources.offer(source, right, WEST, stock, 600, 600);
            FluidNetworkSources.offer(source, left, EAST, stock, 100, 40);
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(amount(source) == 800 && amount(a) + amount(b) == 200,
                    "two disconnected networks still share one withdrawal ceiling in either order");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void reactorEmptiesHotOutputBeforeConvertingCoolant(GameTestHelper helper) {
        var inlet = pipe(helper, 2, MEDIUM, WEST, EAST);
        var level = helper.getLevel();
        var pos = inlet.getBlockPos().west();
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "reactor_core"))
                .defaultBlockState().setValue(ReactorPorts.HOT, EAST));
        var reactor = (ReactorCoreBlockEntity) level.getBlockEntity(pos);
        var coolant = ReactorCoolants.DISTILLED;
        var steam = GTFluids.amount(coolant.output, 1);
        long capacity = reactor.output.capacity(steam);
        creativeTank(helper, inlet.getBlockPos().east(), steam);
        helper.runAfterDelay(3, () -> {
            reactor.output.setFluid(steam.withAmount(capacity));
            reactor.input.setFluid(GTFluids.amount(coolant.input, 1));
            reactor.storedHeat = coolant.heat;
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(reactor.storedHeat == 0 && reactor.input.isEmpty()
                            && reactor.output.getAmount() == capacity - 600 + coolant.expansion,
                    "the previously full hot tank must have room for this tick's conversion");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void residualHeatCoolsInMemoryOnly(GameTestHelper helper) {
        var pipe = pipe(helper, 2, MEDIUM, WEST, EAST);
        long ambient = pipe.temperatureK(null);
        var steam = GTFluids.amount("Steam", 300);
        var source = creativeTank(helper, pipe.getBlockPos().west(), steam);
        creativeTank(helper, pipe.getBlockPos().east(), steam);
        var lookup = helper.getLevel().registryAccess();
        var saved = new CompoundTag();
        helper.runAfterDelay(3, () -> {
            FluidNetworkSources.offerFrom(source, pipe, WEST, steam, null);
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(pipe.temperatureK(null) == 373, "flow establishes the steam temperature");
        });
        helper.runAfterDelay(5, () -> {
            saved.merge(NbtCompat.saveWithoutMetadata(pipe, lookup));
            helper.assertTrue(pipe.temperatureK(null) == 372 && pipe.isIdle() && pipe.progressValue(null) == 0,
                    "the first empty tick clears flow and sleeps even while the wall is hot");
            helper.assertTrue(!saved.contains("gt.temperature") && !saved.contains("gt.temperature_tick"),
                    "saving a hot pipe must not persist its thermal history");
            var update = NbtCompat.getUpdateTag(pipe, lookup);
            helper.assertTrue(!update.contains("gt.temperature") && !update.contains("gt.temperature_tick"),
                    "wall temperature is not part of the client update");
        });
        helper.runAfterDelay(12, () -> {
            var restored = new FluidPipeBlockEntity(pipe.getBlockPos(), pipe.getBlockState());
            NbtCompat.loadBlockEntity(restored, saved, lookup);
            restored.setLevel(helper.getLevel());
            helper.assertTrue(pipe.isIdle() && pipe.temperatureK(null) == 365,
                    "a sleeping pipe still cools for the eight elapsed world ticks");
            helper.assertTrue(restored.temperatureK(null) == ambient, "a reloaded pipe starts at ambient temperature");
            helper.succeed();
        });
    }

    private static CreativeFluidTankBlockEntity creativeTank(GameTestHelper helper, BlockPos pos, FluidAmount fluid) {
        var block = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "creative_fluid_tank"));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        var tank = (CreativeFluidTankBlockEntity) helper.getLevel().getBlockEntity(pos);
        tank.setLockedFluid(fluid);
        return tank;
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void hazardousTransitChargesTheSourceAndLeaksOnlyOncePerChannel(GameTestHelper helper) {
        var source = pipe(helper, 0, MEDIUM, EAST);
        var unsealed = pipe(helper, 1, "pipe_medium_wood", WEST, EAST);
        var sink = drum(helper, unsealed.getBlockPos().east());
        var gas = GTFluids.amount("Nitrogen", 100);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(source.fill(gas, SIMULATE) == 100 && amount(sink) == 0 && unsealed.progressValue(null) == 0,
                    "simulating a leak must not consume anything");
            helper.assertTrue(source.fill(gas, EXECUTE) == 100 && amount(unsealed) == 0
                            && sink.getFluidInTank(0).equals(gas.minus(8)),
                    "100 debited = 92 delivered + 8 leaked in the wood pipe");
            helper.assertTrue(source.fill(gas.withAmount(1), EXECUTE) == 1 && amount(sink) == 93
                            && unsealed.progressValue(null) == 101 && unsealed.drain(100, EXECUTE).isEmpty(),
                    "another slice of the same flow pays no second leak and leaves no extractable stock");
        });
        helper.runAfterDelay(4, () -> {
            for (int i=0; i<10; i++) fill(helper, source, gas.withAmount(1));
            helper.assertTrue(amount(sink) == 95, "splitting a ten-mB offer cannot evade the eight-mB leak");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void oldPipeInventoryIsIgnoredOnLoad(GameTestHelper helper) {
        var pipe = pipe(helper, 1, MEDIUM, EAST);
        long ambient = pipe.temperatureK(null);
        var lookup = helper.getLevel().registryAccess();
        helper.runAfterDelay(3, () -> {
            var saved = NbtCompat.saveWithoutMetadata(pipe, lookup);
            var tank = new FluidTankGT(1200);
            fill(helper, tank, water(1000));
            var content = new CompoundTag();
            NbtCompat.writeTank(tank, content, lookup);
            saved.put("gt.tank.0", content);
            saved.putByte("gt.last_received0", (byte) (1 << EAST.ordinal()));
            saved.putLong("gt.transferred", 1200);
            saved.putLong("gt.temperature", 4000);
            NbtCompat.loadBlockEntity(pipe, saved, lookup);
            helper.assertTrue(pipe.temperatureK(null) == ambient, "ignore legacy pipe temperature");
            saved.putLong("gt.temperature_tick", helper.getLevel().getGameTime());
            NbtCompat.loadBlockEntity(pipe, saved, lookup);
            helper.assertTrue(pipe.temperatureK(null) == ambient, "ignore timestamped pipe temperature too");

            helper.assertTrue(amount(pipe) == 0 && pipe.getTankCapacity(0) == 0 && pipe.progressValue(null) == 0
                            && pipe.gibblValue(null) == 0 && pipe.gibblMaximum(null) == 0
                            && pipe.drain(1000, EXECUTE).isEmpty() && pipe.drain(water(1000), EXECUTE).isEmpty(),
                    "a saved pipe tank must not become readable, drainable or visible to sensors");
            var rewritten = NbtCompat.saveWithoutMetadata(pipe, lookup);
            var update = NbtCompat.getUpdateTag(pipe, lookup);
            helper.assertTrue(!rewritten.contains("gt.temperature") && !rewritten.contains("gt.temperature_tick"),
                    "legacy wall temperature must not be written back");
            helper.assertTrue(!update.contains("gt.temperature") && !update.contains("gt.temperature_tick"),
                    "legacy wall temperature must not reach the client");
            helper.assertTrue(!rewritten.contains("gt.tank.0") && !rewritten.contains("gt.last_received0")
                            && !rewritten.contains("gt.transferred") && !update.contains("gt.tank.0"),
                    "neither saves nor client updates should retain old pipe inventory");
            helper.assertTrue(pipe.fill(water(100), EXECUTE) == 0, "a blocked pipe cannot buffer new fluid");
            drum(helper, pipe.getBlockPos().east());
        });
        helper.runAfterDelay(5, () -> {
            var sink = (TankBlockEntity) helper.getLevel().getBlockEntity(pipe.getBlockPos().east());
            helper.assertTrue(!pipe.isRemoved() && pipe.temperatureK(null) == ambient,
                    "discarded legacy heat must not reappear or destroy the empty pipe after it ticks");
            helper.assertTrue(amount(sink) == 0, "connecting a consumer must not resurrect discarded fluid");
            helper.assertTrue(pipe.fill(water(1000), EXECUTE) == 600 && amount(sink) == 600 && amount(pipe) == 0,
                    "only the new offer can reach the consumer, at the pipe's normal rate");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkFeedsRemotePressureValveOnlyAfterConsumersFill(GameTestHelper helper) {
        var source = pipe(helper, 0, MEDIUM, EAST);
        var fork = pipe(helper, 1, MEDIUM, WEST, NORTH, EAST);
        var consumer = drum(helper, fork.getBlockPos().north());
        var relief = pipe(helper, 2, MEDIUM, WEST);
        var valve = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", CoverUtilityBehaviors.PRESSURE_VALVE)));
        helper.assertTrue(relief.attachCover(UP, valve), "attach pressure valve");
        var front = relief.getBlockPos().above();
        helper.getLevel().setBlockAndUpdate(front, Blocks.STONE.defaultBlockState());
        var gas = GTFluids.amount("Nitrogen", 600);
        int capacity = consumer.getTankCapacity(0);
        fill(helper, consumer, gas.withAmount(capacity - 100));
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(source.fill(gas, EXECUTE) == 100 && amount(consumer) == capacity && amount(relief) == 0,
                    "blocked valve accepts no surplus");
            helper.getLevel().setBlockAndUpdate(front, Blocks.AIR.defaultBlockState());
            consumer.drain(50, EXECUTE);
            helper.assertTrue(source.fill(gas, EXECUTE) == 500 && amount(consumer) == capacity
                            && relief.progressValue(null) == 450 && amount(relief) == 0,
                    "the consumer gets 50 first, then 450 vents through the valve with no pressure tank");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkSharesAndRedistributesLimitedDemand(GameTestHelper helper) {
        var source = supplier(helper, 0, MEDIUM, EAST);
        var fork = pipe(helper, 1, TINY, WEST, NORTH, SOUTH);
        var north = drum(helper, fork.getBlockPos().north());
        var south = drum(helper, fork.getBlockPos().south());
        long rate = fork.spec().bandwidthPerTank();
        int capacity = north.getTankCapacity(0);
        helper.runAfterDelay(3, () -> fill(helper, source, water(3 * rate)));
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(north) == rate / 2 && amount(south) == rate / 2,
                    "equal branches must share the same bottleneck rather than each using its full rate");
            fill(helper, north, water(capacity - amount(north) - 7));
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(amount(north) == capacity && amount(south) == rate / 2 + rate - 7,
                    "unused capacity from the almost-full branch goes to the other branch in the same tick");
            helper.assertTrue(amount(source) == rate, "only accepted volume leaves the source");
        });
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(amount(north) == capacity && amount(south) == rate / 2 + 2 * rate - 7
                            && amount(source) == 0 && amount(fork) == 0,
                    "a completely full endpoint cannot consume its share or strand fluid");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkSharesByConsumerInsteadOfByFork(GameTestHelper helper) {
        var source = supplier(helper, 0, MEDIUM, NORTH, EAST);
        var middle = pipe(helper, 1, MEDIUM, NORTH, WEST, EAST);
        var last = pipe(helper, 2, MEDIUM, NORTH, WEST);
        var nearDrum = drum(helper, source.getBlockPos().below().north());
        var middleDrum = drum(helper, middle.getBlockPos().north());
        var farDrum = drum(helper, last.getBlockPos().north());
        helper.runAfterDelay(3, () -> fill(helper, source, water(1200)));
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(nearDrum) == 200 && amount(middleDrum) == 200 && amount(farDrum) == 200,
                    "three equal consumers share 600 mB equally, not 300/150/150 by distance");
            helper.assertTrue(amount(source) == 600 && amount(middle) == 0 && amount(last) == 0,
                    "the line spends one source allowance without staging water in transit");
            fill(helper, middleDrum, water(middleDrum.getTankCapacity(0) - amount(middleDrum) - 1));
        });
        helper.runAfterDelay(5, () -> {
            long near = amount(nearDrum) - 200;
            long far = amount(farDrum) - 200;
            helper.assertTrue(amount(middleDrum) == middleDrum.getTankCapacity(0)
                            && near + far == 599 && Math.abs(near - far) == 1,
                    "the middle drum takes 1 mB, leaving 299 and 300 for the two unconstrained consumers");
            helper.assertTrue(amount(source) == 0 && amount(middle) == 0 && amount(last) == 0,
                    "the second pass delivers exactly the remaining 600 mB");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkGathersThreeSuppliesWithoutStarvingTheFarDrum(GameTestHelper helper) {
        var a = supplier(helper, 0, MEDIUM, EAST);
        var b = supplier(helper, 1, MEDIUM, WEST, EAST);
        var c = supplier(helper, 2, MEDIUM, WEST, EAST);
        var fork = pipe(helper, 3, MEDIUM, WEST, NORTH, EAST);
        var last = pipe(helper, 4, MEDIUM, WEST, NORTH);
        var nearDrum = drum(helper, fork.getBlockPos().north());
        var farDrum = drum(helper, last.getBlockPos().north());
        helper.runAfterDelay(3, () -> {
            fill(helper, a, water(600));
            fill(helper, b, water(600));
            fill(helper, c, water(600));
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(nearDrum) == 300 && amount(farDrum) == 300,
                    "a shared trunk must serve both consumers even when more sources than outlets are active");
            helper.assertTrue(amount(a) == 400 && amount(b) == 400 && amount(c) == 400,
                    "all three suppliers contribute to the same 600 mB delivery");
            helper.assertTrue(fork.progressValue(null) == 600 && last.progressValue(null) == 300,
                    "the fork and final segment report only the flow crossing each one");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void twoOpeningsOnOneGasDrumShareOneStock(GameTestHelper helper) {
        var center = helper.absolutePos(new BlockPos(2, 2, 2));
        var tank = drum(helper, center);
        var upper = center.above();
        var lower = center.below();
        for (var pos : java.util.List.of(upper, lower)) {
            Direction inward = pos.equals(upper) ? Direction.DOWN : UP;
            var state = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", MEDIUM)).defaultBlockState()
                    .setValue(FluidPipeBlock.propFor(inward), true)
                    .setValue(FluidPipeBlock.NORTH, true)
                    .setValue(FluidPipeBlock.SOUTH, true);
            helper.getLevel().setBlockAndUpdate(pos, state);
            helper.getLevel().setBlockAndUpdate(pos.south(), state.setValue(FluidPipeBlock.SOUTH, false));
        }
        pipe(helper, 2, 3, MEDIUM, UP, Direction.DOWN);
        var a = drum(helper, upper.north());
        var b = drum(helper, lower.north());
        tank.toggleAutoOutput();
        helper.runAfterDelay(3, () -> fill(helper, tank, GTFluids.amount("Nitrogen", 600)));
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(tank) == 0 && amount(a) == 300 && amount(b) == 300,
                    "two faces of one source must not each advertise another 600 mB");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkRechecksDemandFiltersAndBothConnectionFaces(GameTestHelper helper) {
        var source = supplier(helper, 0, MEDIUM, EAST);
        var relay = pipe(helper, 1, TINY, WEST, EAST);
        var end = relay.getBlockPos().east();
        long rate = relay.spec().bandwidthPerTank();
        helper.runAfterDelay(3, () -> fill(helper, source, water(3 * rate)));
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(amount(source) == 3 * rate && amount(relay) == 0 && relay.progressValue(null) == 0,
                    "without demand all fluid must stay at its original location");
            drum(helper, end);
        });
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(amount(source) == 2 * rate, "a newly placed receiver starts drawing immediately");
            var filter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "fluid_filter")));
            helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(filter, FluidAmount.of(Fluids.LAVA, 1),
                                    helper.getLevel().registryAccess()) && relay.attachCover(WEST, filter),
                    "attach a lava-only filter to the incoming face of the relay");
        });
        helper.runAfterDelay(7, () -> {
            helper.assertTrue(amount(source) == 2 * rate && amount(relay) == 0,
                    "a filter on a previously used route must block water");
            relay.removeCover(WEST);
        });
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(amount(source) == rate, "removing the filter reopens the route");
            relay.setFaceManuallyDisconnected(WEST, true);
            helper.getLevel().setBlock(relay.getBlockPos(), relay.getBlockState().setValue(FluidPipeBlock.WEST, false),
                    Block.UPDATE_CLIENTS);
        });
        helper.runAfterDelay(9, () -> {
            helper.assertTrue(helper.getLevel().getBlockState(source.getBlockPos().below()).getValue(FluidPipeBlock.EAST) && amount(source) == rate,
                    "one open face does not make a traversable pipe edge");
            relay.setFaceManuallyDisconnected(WEST, false);
            helper.getLevel().setBlockAndUpdate(relay.getBlockPos(),
                    relay.getBlockState().setValue(FluidPipeBlock.WEST, true));
        });
        helper.runAfterDelay(10, () -> {
            var sink = (TankBlockEntity) helper.getLevel().getBlockEntity(end);
            helper.assertTrue(amount(source) == 0 && amount(relay) == 0 && amount(sink) == 3 * rate,
                    "reconnecting delivers the remainder without losing or duplicating fluid");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkCannotEchoToItsInputFace(GameTestHelper helper) {
        var pipe = pipe(helper, 0, MEDIUM, EAST);
        var sink = drum(helper, pipe.getBlockPos().east());
        helper.runAfterDelay(3, () -> {
            var input = BlockCapabilities.fluidHandler(pipe, EAST);
            helper.assertTrue(input.fill(water(50), SIMULATE) == 0 && input.fill(water(50), EXECUTE) == 0
                            && amount(pipe) == 0 && amount(sink) == 0,
                    "a sided fill cannot be pushed straight back into the supplying face");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkRoutesWaterToANonEntityCauldron(GameTestHelper helper) {
        var source = pipe(helper, 0, MEDIUM, EAST);
        var relay = pipe(helper, 1, MEDIUM, WEST, EAST);
        var pos = relay.getBlockPos().east();
        helper.getLevel().setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
        helper.runAfterDelay(3, () -> fill(helper, source, water(334)));
        helper.runAfterDelay(4, () -> {
            var state = helper.getLevel().getBlockState(pos);
            helper.assertTrue(state.is(Blocks.WATER_CAULDRON) && state.getValue(LayeredCauldronBlock.LEVEL) == 1
                            && amount(source) == 0 && amount(relay) == 0,
                    "one cauldron level costs exactly 334 mB across multiple pipes");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkReservesAWholeIngotForOneOfTwoMolds(GameTestHelper helper) {
        var source = pipe(helper, 1, MEDIUM, NORTH, SOUTH);
        var north = ingotMold(helper, source.getBlockPos().north());
        var south = ingotMold(helper, source.getBlockPos().south());
        var tin = GTFluids.amount("GenMolten_Tin", 200);
        helper.runAfterDelay(3, () -> {
            var face = BlockCapabilities.fluidHandler(north, SOUTH);
            int accepted = face.fill(tin, GTFluidHandler.FluidAction.SIMULATE);
            helper.assertTrue(accepted == 144 && face.minimumFillAmount(accepted) == 144,
                    "the covered face must expose one complete tin casting, simulated " + accepted);
            helper.assertTrue(source.fill(tin, EXECUTE) == 144, "unspent tin remains at the source");
        });
        helper.runAfterDelay(4, () -> {
            long a = north.getMoldContentAmount();
            long b = south.getMoldContentAmount();
            helper.assertTrue((a == GTValues.U && b == 0) || (a == 0 && b == GTValues.U),
                    "200 mB must fill one ingot mold rather than offering each an unusable 100 mB");
            helper.assertTrue(amount(source) == 0 && source.fill(tin.withAmount(88), EXECUTE) == 0,
                    "partial casts must never enter the line");
            fill(helper, source, tin.withAmount(144));
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(north.getMoldContentAmount() == GTValues.U && south.getMoldContentAmount() == GTValues.U
                            && amount(source) == 0,
                    "the second mold receives a new single offer of 144 mB");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkCannotCombineTwoPartialOffersForOneCauldron(GameTestHelper helper) {
        var left = supplier(helper, 1, MEDIUM, EAST, NORTH);
        var right = supplier(helper, 2, MEDIUM, WEST);
        var first = left.getBlockPos().below().north();
        var level = helper.getLevel();
        level.setBlockAndUpdate(first, Blocks.CAULDRON.defaultBlockState());
        helper.runAfterDelay(3, () -> {
            fill(helper, left, water(200));
            fill(helper, right, water(200));
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(level.getBlockState(first).is(Blocks.CAULDRON) && amount(left) == 200 && amount(right) == 200,
                    "a whole level cannot be assembled by spending two partial offers");
            fill(helper, right, water(134));
        });
        helper.runAfterDelay(5, () -> {
            var state = level.getBlockState(first);
            helper.assertTrue(state.is(Blocks.WATER_CAULDRON) && state.getValue(LayeredCauldronBlock.LEVEL) == 1
                            && amount(left) == 200 && amount(right) == 0, "only the single sufficient source pays");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkUsesWideBypassForCauldron(GameTestHelper helper) {
        // The shortest route crosses a 100 mB/t pipe; the longer southern path can pay a whole level.
        var source = pipe(helper, 1, MEDIUM, EAST, SOUTH);
        var narrow = pipe(helper, 2, TINY, WEST, EAST);
        var end = pipe(helper, 3, MEDIUM, WEST, SOUTH, EAST);
        var turn = pipe(helper, 1, 3, MEDIUM, NORTH, EAST);
        var wide = pipe(helper, 2, 3, MEDIUM, WEST, EAST);
        var back = pipe(helper, 3, 3, MEDIUM, WEST, NORTH);
        var target = end.getBlockPos().east();
        helper.getLevel().setBlockAndUpdate(target, Blocks.CAULDRON.defaultBlockState());
        helper.runAfterDelay(3, () -> {
            fill(helper, source, water(334));
            var state = helper.getLevel().getBlockState(target);
            helper.assertTrue(state.is(Blocks.WATER_CAULDRON) && state.getValue(LayeredCauldronBlock.LEVEL) == 1,
                    "a narrow shortcut cannot hide a wide route to the same cauldron");
            helper.assertTrue(narrow.progressValue(null) == 0 && turn.progressValue(null) == 334
                            && wide.progressValue(null) == 334 && back.progressValue(null) == 334
                            && end.progressValue(null) == 334,
                    "the full 334 mB must reach the outlet without overloading the shortcut");
            helper.assertTrue(amount(source) + amount(narrow) + amount(end)
                            + amount(turn) + amount(wide) + amount(back) == 0,
                    "neither branch may retain any of the delivered water");
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(wide.progressValue(null) == 0 && end.progressValue(null) == 0,
                    "the next idle pass clears the one-shot synchronous transfer");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkAlternatesIndivisibleCauldronFills(GameTestHelper helper) {
        var source = supplier(helper, 0, MEDIUM, NORTH, SOUTH);
        var north = source.getBlockPos().below().north();
        var south = source.getBlockPos().below().south();
        var empty = Blocks.CAULDRON.defaultBlockState();
        var oneLevel = Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 1);
        var level = helper.getLevel();
        level.setBlockAndUpdate(north, empty);
        level.setBlockAndUpdate(south, empty);
        helper.runAfterDelay(3, () -> fill(helper, source, water(1200)));
        helper.runAfterDelay(4, () -> {
            var first = level.getBlockState(north);
            var second = level.getBlockState(south);
            helper.assertTrue((first == oneLevel && second == empty) || (first == empty && second == oneLevel),
                    "one cauldron must receive a full level instead of both rejecting a 300 mB split");
            helper.assertTrue(amount(source) == 1200 - 334, "only one level was paid for on the first tick");
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(level.getBlockState(north) == oneLevel && level.getBlockState(south) == oneLevel,
                    "the other cauldron must receive the next indivisible share");
            helper.assertTrue(amount(source) == 1200 - 2 * 334, "each completed level costs exactly 334 mB");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkUsesIndependentChannelsForDistinctWaterVariants(GameTestHelper helper) {
        var source = pipe(helper, 0, QUAD, EAST);
        var fork = pipe(helper, 1, QUAD, WEST, NORTH, SOUTH);
        var north = drum(helper, fork.getBlockPos().north());
        var south = drum(helper, fork.getBlockPos().south());
        long rate = fork.spec().bandwidthPerTank();
        var marked = TransportSchedulingTests.markedWater(helper, 1);
        fill(helper, north, water(1));
        fill(helper, south, marked);
        helper.runAfterDelay(3, () -> {
            fill(helper, source, water(rate));
            fill(helper, source, marked.withAmount(rate));
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(north.getFluidInTank(0).equals(water(rate + 1))
                            && south.getFluidInTank(0).equals(marked.withAmount(rate + 1))
                            && source.gibblValue(null) == 0 && fork.gibblValue(null) == 0,
                    "each variant gets its own channel allowance and retains its full identity");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = "network_channel_budget", timeoutTicks = 20)
    public static void mixedBatchReusesEarlierFillsAndDuplicateInletChannels(GameTestHelper helper) {
        var fork = pipe(helper, 2, QUAD, UP, EAST, WEST, NORTH, SOUTH);
        var pos = fork.getBlockPos();
        var top = drum(helper, pos.above());
        var left = drum(helper, pos.west());
        var right = drum(helper, pos.east());
        var north = drum(helper, pos.north());
        var south = drum(helper, pos.south());
        long rate = fork.spec().bandwidthPerTank();
        var marked = TransportSchedulingTests.markedWater(helper, 1);
        helper.runAfterDelay(3, () -> {
            fill(helper, north, water(1));
            fill(helper, south, marked);
            fill(helper, top, water(rate));
            fill(helper, left, marked.withAmount(rate));
            fill(helper, right, marked.withAmount(rate));
            fill(helper, BlockCapabilities.fluidHandler(fork, UP), water(rate / 2));
            FluidNetworkSources.offer(top, fork, UP, TankTestAccess.stock(top), rate);
            FluidNetworkSources.offer(left, fork, WEST, TankTestAccess.stock(left), rate);
            FluidNetworkSources.offer(right, fork, EAST, TankTestAccess.stock(right), rate);
            // Finish in this game tick, before the synchronous fill's allowance renews.
            FluidPipeTickPhases.end(helper.getLevel());
            helper.assertTrue(amount(top) == rate / 2 && amount(north) == rate + 1,
                    "the first pass must find ordinary water already carried before the batch");
            helper.assertTrue(amount(left) + amount(right) == rate && amount(south) == rate + 1,
                    "both marked-water inlets must share the single new channel");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void blockedVariantDoesNotSpendItsTurnForOddUnits(GameTestHelper helper) {
        var source = supplier(helper, 0, QUAD, EAST);
        var second = supplier(helper, 2, QUAD, WEST);
        var fork = pipe(helper, 1, TINY, WEST, NORTH, SOUTH, EAST, Direction.DOWN);
        var north = drum(helper, fork.getBlockPos().north());
        var south = drum(helper, fork.getBlockPos().south());
        var east = drum(helper, fork.getBlockPos().below());
        long rate = fork.spec().bandwidthPerTank();
        var marked = TransportSchedulingTests.markedWater(helper, 1);
        fill(helper, north, water(1));
        fill(helper, south, water(1));
        fill(helper, east, marked);
        helper.runAfterDelay(3, () -> {
            fill(helper, source, water(1));
            fill(helper, second, marked.withAmount(2 * rate));
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(north) + amount(south) == 3 && amount(east) == 1,
                    "only one ordinary water outlet can receive the first mB");
            fill(helper, source, water(1));
        });
        helper.runAfterDelay(5, () -> helper.assertTrue(amount(east) == rate + 1 && amount(source) == 1,
                "marked water occupies the shared channel for the intervening tick"));
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(amount(north) == 2 && amount(south) == 2,
                    "the second mB must reach the other outlet despite the intervening variant");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void mixedBatchRefreshesSaturatedInteriorWithoutExternalFaces(GameTestHelper helper) {
        var first = supplier(helper, 0, QUAD, EAST);
        var second = supplier(helper, 1, QUAD, WEST, EAST);
        var throat = pipe(helper, 2, TINY, WEST, EAST);
        var fork = pipe(helper, 3, QUAD, WEST, NORTH, SOUTH);
        var north = drum(helper, fork.getBlockPos().north());
        var south = drum(helper, fork.getBlockPos().south());
        var oil = GTFluids.amount("Oil_Creosote", 1);
        long rate = throat.spec().bandwidthPerTank();
        fill(helper, north, water(1));
        fill(helper, south, oil);
        helper.runAfterDelay(3, () -> {
            fill(helper, first, water(3 * rate));
            fill(helper, second, oil.withAmount(3 * rate));
        });
        helper.runAfterDelay(4, () -> helper.assertTrue(
                amount(north) + amount(south) == rate + 2 && Math.min(amount(north), amount(south)) == 1,
                "a saturated internal channel cannot be reused by the next variant"));
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(amount(north) == rate + 1 && amount(south) == rate + 1,
                    "the next tick must reopen the throat for the other variant");
            var filter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "fluid_filter")));
            helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(filter, water(1), helper.getLevel().registryAccess())
                            && fork.attachCover(WEST, filter),
                    "attach an incoming water filter after warming the mixed network");
        });
        helper.runAfterDelay(7, () -> {
            helper.assertTrue(amount(north) == 3 * rate + 1 && amount(south) == rate + 1,
                    "rejecting oil must not leave the internal neighbor's exit closed to water");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void tankDemandTracksCanonicalFluidAndRetainedFilters(GameTestHelper helper) {
        var inlet = pipe(helper, 1, QUAD, EAST);
        var sink = drum(helper, inlet.getBlockPos().east());
        var marked = TransportSchedulingTests.markedWater(helper, 1);
        var flowing = FluidAmount.of(Fluids.FLOWING_WATER, 1);
        helper.runAfterDelay(3, () -> {
            var face = BlockCapabilities.fluidHandler(sink, WEST);
            fill(helper, sink, water(1));
            helper.assertTrue(sink.rejectsFluidIdentity(WEST, face, marked)
                            && !sink.rejectsFluidIdentity(WEST, TankTestAccess.stock(sink), marked),
                    "only the actual sided tank capability can use the identity shortcut");
            helper.assertTrue(inlet.fill(marked, SIMULATE) == 0 && inlet.fill(flowing, EXECUTE) == 1
                            && sink.getFluidInTank(0).equals(water(2)),
                    "world flow canonicalizes to water but marked water cannot mix");
            sink.drain(2, EXECUTE);
            fill(helper, inlet, marked);
            TankTestAccess.stock(sink).setKeepFilterOnEmpty(true);
            sink.drain(1, EXECUTE);
            helper.assertTrue(inlet.fill(water(1), SIMULATE) == 0 && inlet.fill(marked, EXECUTE) == 1,
                    "a cleared tank can change fluid, while a retained key survives the final drain");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void networkRotatesVariantsCompetingForOneChannel(GameTestHelper helper) {
        var source = supplier(helper, 0, QUAD, EAST);
        var second = supplier(helper, 2, QUAD, WEST);
        var fork = pipe(helper, 1, TINY, WEST, NORTH, SOUTH, EAST);
        var north = drum(helper, fork.getBlockPos().north());
        var south = drum(helper, fork.getBlockPos().south());
        long rate = fork.spec().bandwidthPerTank();
        var marked = TransportSchedulingTests.markedWater(helper, 1);
        fill(helper, north, water(1));
        fill(helper, south, marked);
        helper.runAfterDelay(3, () -> {
            fill(helper, source, water(2 * rate));
            fill(helper, second, marked.withAmount(2 * rate));
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(north) + amount(south) == rate + 2
                            && Math.min(amount(north), amount(south)) == 1,
                    "a single transit channel carries only one variant during a tick");
            helper.assertTrue(helper.getLevel().setBlockAndUpdate(
                                    fork.getBlockPos().above(), Blocks.STONE.defaultBlockState())
                            && !fork.getBlockState().getValue(FluidPipeBlock.UP),
                    "the neighboring stone changes an unconnected face only");
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(north.getFluidInTank(0).equals(water(rate + 1))
                            && south.getFluidInTank(0).equals(marked.withAmount(rate + 1))
                            && source.getFluidInTank(0).equals(water(rate))
                            && second.getFluidInTank(0).equals(marked.withAmount(rate)) && amount(fork) == 0,
                    "an unrelated neighbor update cannot reset priority while both variants still have supply");
            helper.succeed();
        });
    }

    private static TankBlockEntity supplier(GameTestHelper helper, int x, String id, Direction... faces) {
        Direction[] connected = java.util.Arrays.copyOf(faces, faces.length + 1);
        connected[faces.length] = UP;
        var pipe = pipe(helper, x, id, connected);
        var tank = drum(helper, pipe.getBlockPos().above());
        tank.toggleAutoOutput();
        return tank;
    }

    static FluidPipeBlockEntity pipe(GameTestHelper helper, int x, String id, Direction... faces) {
        return pipe(helper, x, 2, id, faces);
    }

    static FluidPipeBlockEntity pipe(GameTestHelper helper, int x, int z, String id, Direction... faces) {
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        var state = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", id)).defaultBlockState();
        for (Direction face : faces) state = state.setValue(FluidPipeBlock.propFor(face), true);
        helper.getLevel().setBlockAndUpdate(pos, state);
        return (FluidPipeBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    static MoldBlockEntity ingotMold(GameTestHelper helper, BlockPos pos) {
        var block = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "mold_ceramic"));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        var mold = (MoldBlockEntity) helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(mold.setDungeonShape(0b01110_01110_01110_01110_01110), "registered 3x5 ingot cavity");
        return mold;
    }

    static TankBlockEntity drum(GameTestHelper helper, BlockPos pos) {
        var drum = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "drum_bronze"));
        helper.getLevel().setBlockAndUpdate(pos, drum.defaultBlockState());
        return (TankBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    static FluidAmount water(long amount) {
        return FluidAmount.of(Fluids.WATER, amount);
    }

    private static void fill(GameTestHelper helper, GTFluidHandler handler, FluidAmount fluid) {
        helper.assertTrue(handler != null && !fluid.isEmpty() && handler.fill(fluid, EXECUTE) == fluid.amount(),
                "the native tank must accept the entire fixture amount");
    }

    static long amount(GTFluidHandler handler) {
        return handler.getFluidInTank(0).amount();
    }
}
