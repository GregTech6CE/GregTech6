package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static gregtech.gametest.FluidNetworkTests.BATCH;
import static gregtech.gametest.FluidNetworkTests.amount;
import static gregtech.gametest.FluidNetworkTests.drum;
import static gregtech.gametest.FluidNetworkTests.pipe;
import static gregtech.gametest.FluidNetworkTests.water;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.WEST;

import gregtech.bridge.platform.Mc;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.registry.GTFluids;
import gregtech.engine.machine.MachineDirections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineFluidOutputTests {
    private MachineFluidOutputTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void blockedFirstTankDoesNotHideOtherNetworkOffers(GameTestHelper helper) {
        var machine = electrolyzer(helper);
        var inlet = pipe(helper, 2, "pipe_quadruple_bronze", WEST, EAST, NORTH);
        var plainSink = drum(helper, inlet.getBlockPos().east());
        var markedSink = drum(helper, inlet.getBlockPos().north());
        var marked = TransportSchedulingTests.markedWater(helper, 1);
        long rate = inlet.spec().bandwidthPerTank();
        var outputs = machine.getTanksOutput();
        var blocked = GTFluids.amount("Nitrogen", 100);
        helper.assertTrue(plainSink.fill(water(1), EXECUTE) == 1 && markedSink.fill(marked, EXECUTE) == 1,
                "both outlets start locked to their own water variant");
        helper.runAfterDelay(3, () -> {
            outputs[0].setFluid(blocked);
            outputs[1].setFluid(water(rate + 1));
            outputs[5].setFluid(marked.withAmount(rate));
            powerOnce(helper, machine);
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(machine.drain(Integer.MAX_VALUE, SIMULATE).equals(blocked),
                    "ordinary drain still selects the undelivered first tank");
            helper.assertTrue(plainSink.getFluidInTank(0).equals(water(rate + 1))
                            && markedSink.getFluidInTank(0).equals(marked.withAmount(rate + 1))
                            && outputs[1].getFluid().equals(water(1)) && outputs[5].isEmpty(),
                    "both later tanks must use separate channels in one tick and pay only their own deliveries");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void directOutputChecksTheMachineFilterForEachTank(GameTestHelper helper) {
        var machine = electrolyzer(helper);
        var sink = drum(helper, machine.getBlockPos().east());
        var filter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "fluid_filter")));
        helper.assertTrue(machine.attachCover(EAST, filter)
                        && machine.clickFilterCover(EAST, new ItemStack(Items.WATER_BUCKET)),
                "the automatic outlet must accept only water");
        var outputs = machine.getTanksOutput();
        var blocked = GTFluids.amount("Nitrogen", 100);
        helper.assertTrue(sink.fill(blocked, SIMULATE) == 100, "the empty drum itself would take nitrogen");
        int capacity = sink.getTankCapacity(0);
        outputs[0].setFluid(blocked);
        outputs[1].setFluid(water(capacity + 1));
        powerOnce(helper, machine);
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(outputs[0].getFluid().equals(blocked) && outputs[1].getFluid().equals(water(1))
                            && sink.getFluidInTank(0).equals(water(capacity)),
                    "a filtered first tank must not prevent a partial delivery from the second");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 45)
    public static void onePumpAllowanceIsSharedByAllDrainableVariants(GameTestHelper helper) {
        var machine = electrolyzer(helper); // Unpowered: only the adjacent pump can move these fluids.
        var inlet = pipe(helper, 2, "pipe_quadruple_bronze", WEST, EAST, NORTH);
        var plainSink = drum(helper, inlet.getBlockPos().east());
        var markedSink = drum(helper, inlet.getBlockPos().north());
        var marked = TransportSchedulingTests.markedWater(helper, 1);
        plainSink.fill(water(1), EXECUTE);
        markedSink.fill(marked, EXECUTE);
        var outputs = machine.getTanksOutput();
        var blocked = GTFluids.amount("Nitrogen", 100);
        outputs[0].setFluid(blocked);
        outputs[1].setFluid(water(650));
        outputs[5].setFluid(marked.withAmount(650));
        var pump = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "compact_electric_pump_lv")));
        helper.assertTrue(inlet.attachCover(WEST, pump), "the pump faces the machine output");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(amount(plainSink) + amount(markedSink) >= 1002,
                        "both later tanks can supply the pump despite the blocked first tank"))
                .thenIdle(1)
                .thenExecute(() -> helper.assertTrue(outputs[0].getFluid().equals(blocked)
                                && amount(plainSink) + amount(markedSink) == 1002
                                && outputs[1].getAmount() + outputs[5].getAmount() == 300,
                        "two variants together cannot exceed one LV allowance"))
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 30)
    public static void singleChannelPumpRotatesPastABlockedVariant(GameTestHelper helper) {
        var machine = electrolyzer(helper);
        var outputs = machine.getTanksOutput();
        var input = machine.getTanksInput()[0];
        input.setFluid(GTFluids.amount("DistW", 200));
        var inlet = pipe(helper, 2, "pipe_medium_steel", WEST, EAST);
        var sink = drum(helper, inlet.getBlockPos().east());
        sink.fill(water(1), EXECUTE);
        outputs[0].setFluid(GTFluids.amount("Nitrogen", 100));
        outputs[5].setFluid(water(1000));
        var pump = new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "compact_electric_pump_lv")));
        helper.assertTrue(inlet.attachCover(WEST, pump), "the pump faces the machine output");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(amount(sink) == 601, "the last tank gets a turn"))
                .thenWaitUntil(2, () -> helper.assertTrue(amount(sink) == 1001
                                && input.getAmount() == 200 && outputs[0].getAmount() == 100 && outputs[5].isEmpty(),
                        "input-only tanks cost no turn and blocked outputs cannot monopolize the channel"))
                .thenSucceed();
    }

    private static BasicMachineBlockEntity electrolyzer(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(1, 2, 2));
        var block = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "electrolyzer_galvanized_steel"));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        var machine = (BasicMachineBlockEntity) helper.getLevel().getBlockEntity(pos);
        var facing = machine.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        helper.assertTrue(MachineDirections.absolute(facing, machine.faceConfig().fluidAutoOutput()) == EAST,
                "the electrolyzer must output toward the fixture");
        return machine;
    }

    private static void powerOnce(GameTestHelper helper, BasicMachineBlockEntity machine) {
        helper.assertTrue(machine.doInject(machine.spec().energyTag(), null, machine.spec().energyInMax(), 1, true) == 1,
                "the electrolyzer must accept one rated packet");
    }
}
