package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.gametest.FluidNetworkTests.BATCH;
import static gregtech.gametest.FluidNetworkTests.amount;
import static gregtech.gametest.FluidNetworkTests.drum;
import static gregtech.gametest.FluidNetworkTests.pipe;
import static gregtech.gametest.FluidNetworkTests.water;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.UP;
import static net.minecraft.core.Direction.WEST;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.blockentity.inventory.EnderGarbageDumpBlockEntity;
import gregtech.content.blockentity.inventory.IsolatedGarbageDump;
import gregtech.content.registry.GTFluids;
import gregtech.content.storage.GarbageStorageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.DirectionalBlock;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FluidProducerTests {
    private static final String MEDIUM = "pipe_medium_steel";

    private FluidProducerTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void condensateSharesDemandAndExpiresAfterItsConversion(GameTestHelper helper) {
        var inlet = pipe(helper, 1, MEDIUM, WEST, EAST);
        var turbine = turbine(helper, inlet.getBlockPos().west());
        var trunk = pipe(helper, 2, MEDIUM, WEST, UP, EAST);
        var source = drum(helper, trunk.getBlockPos().above());
        var sink = drum(helper, trunk.getBlockPos().east());
        var distilled = GTFluids.amount("DistW", 2);
        int capacity = sink.getTankCapacity(0);
        helper.assertTrue(sink.fill(distilled.withAmount(capacity - 2), EXECUTE) == capacity - 2,
                "only two mB of demand remain");
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(source.fill(distilled, EXECUTE) == 2, "the drum offers two mB");
            source.toggleAutoOutput();
            feed(helper, turbine, 400);
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(turbine.turbineSteamAmount() == 0 && amount(sink) == capacity
                            && inlet.progressValue(null) == 1 && amount(source) == 1,
                    "the turbine and the stock drum must contribute one mB each");
            sink.drain(capacity, EXECUTE);
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(amount(source) == 0 && sink.getFluidInTank(0).equals(distilled.withAmount(1)),
                    "the next tick must send only the drum's remaining water, not unused condensate");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void turbineOutletsShareOnlyTheRemainingCondensate(GameTestHelper helper) {
        var left = pipe(helper, 1, MEDIUM, EAST, WEST);
        var right = pipe(helper, 3, MEDIUM, EAST, WEST);
        var turbine = turbine(helper, left.getBlockPos().east());
        var direct = drum(helper, turbine.getBlockPos().above());
        var a = drum(helper, left.getBlockPos().west());
        var b = drum(helper, right.getBlockPos().east());
        int capacity = direct.getTankCapacity(0);
        helper.assertTrue(direct.fill(GTFluids.amount("DistW", capacity - 1), EXECUTE) == capacity - 1,
                "the adjacent drum accepts just one mB");
        var reserve = GTFluids.amount("DistW", capacity - 2);
        helper.assertTrue(a.fill(reserve, EXECUTE) == capacity - 2 && b.fill(reserve, EXECUTE) == capacity - 2,
                "each network has room for two mB");
        helper.runAfterDelay(3, () -> {
            feed(helper, turbine, 800);
            EnergyNodeBlockEntity.serverTick(helper.getLevel(), turbine.getBlockPos(), turbine.getBlockState(), turbine);
            helper.assertTrue(turbine.turbineSteamAmount() == 0 && amount(direct) == capacity
                            && amount(a) == capacity - 2 && amount(b) == capacity - 2,
                    "the adjacent drum fills now but neither network may deliver during the turbine tick");
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(a) + amount(b) == 2 * capacity - 1,
                    "both networks must contribute, but together may only spend the three remaining mB");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 30)
    public static void dumpWaitsForRoutingAndPaysOnlyItsShare(GameTestHelper helper) {
        var level = helper.getLevel();
        var inlet = pipe(helper, 1, MEDIUM, UP, EAST);
        var trunk = pipe(helper, 2, MEDIUM, WEST, UP, EAST);
        var source = drum(helper, trunk.getBlockPos().above());
        var sink = drum(helper, trunk.getBlockPos().east());
        var pos = inlet.getBlockPos().above();
        var dump = new IsolatedGarbageDump(pos);
        level.setBlockAndUpdate(pos, dump.getBlockState());
        var chunk = level.getChunkAt(pos);
        chunk.removeBlockEntity(pos);
        // Register the isolated view without an automatic ticker: sample immediately after each explicit tick.
        chunk.setBlockEntity(dump);
        helper.startSequence()
                .thenIdle(3)
                .thenWaitUntil(() -> helper.assertTrue(GarbageStorageRules.dumpDue(level.getGameTime()), "dump period"))
                .thenExecute(() -> {
                    dump.garbage().trash(water(600));
                    source.fill(water(600), EXECUTE);
                    source.toggleAutoOutput();
                    EnderGarbageDumpBlockEntity.serverTick(level, pos, dump.getBlockState(), dump);
                    helper.assertTrue(amount(dump) == 600 && amount(sink) == 0,
                            "an offer must neither pre-drain the pile nor bypass routing");
                })
                .thenWaitUntil(1, () -> helper.assertTrue(amount(dump) == 300 && amount(source) == 300
                                && amount(sink) == 600,
                        "both sources must share the 600 mB/t pipe"))
                .thenExecute(() -> EnderGarbageDumpBlockEntity.serverTick(level, pos, dump.getBlockState(), dump))
                .thenWaitUntil(1, () -> helper.assertTrue(amount(dump) == 300 && amount(source) == 0
                                && amount(sink) == 900,
                        "between dump periods only the ordinary drum may send its remaining water"))
                .thenSucceed();
    }

    private static EnergyNodeBlockEntity turbine(GameTestHelper helper, BlockPos pos) {
        var state = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "steam_turbine_ironwood")).defaultBlockState()
                .setValue(DirectionalBlock.FACING, NORTH);
        helper.getLevel().setBlockAndUpdate(pos, state);
        return (EnergyNodeBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static void feed(GameTestHelper helper, EnergyNodeBlockEntity turbine, int steam) {
        var rear = BlockCapabilities.fluidHandler(turbine, SOUTH);
        helper.assertTrue(rear != null && rear.fill(GTFluids.amount("Steam", steam), EXECUTE) == steam,
                "the rear inlet accepts one steam conversion");
    }
}
