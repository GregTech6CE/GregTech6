package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.content.blockentity.machine.BoilerTankBlockEntity;
import gregtech.content.blockentity.machine.HeatExchangerBlockEntity;
import gregtech.content.blockentity.machine.KineticDieselEngineBlockEntity;
import gregtech.content.blockentity.machine.LargeTurbineControllerBlockEntity;
import gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTMultiblocks;
import gregtech.content.world.GarbageData;
import gregtech.engine.energy.BoilerRules;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.multiblock.tracking.StructurePlan;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestGameCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class PlungerInteractionTests {
    private static final String BATCH = "plunger";

    private PlungerInteractionTests() {}

    private static BlockEntity place(GameTestHelper helper, String id) {
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlockAndUpdate(pos, Mc.block(Mc.gregtechId(id)).defaultBlockState());
        return helper.getLevel().getBlockEntity(pos);
    }

    private static void form(GameTestHelper helper, BlockPos pos, TrackedMultiblock host) {
        for (var cell : StructurePlan.minimum(StructurePlan.compile(host)))
            helper.getLevel().setBlockAndUpdate(pos.offset(cell.offset()), cell.specification().block().defaultBlockState());
    }

    private static long stored(GarbageData pool, FluidAmount fluid) {
        long amount = 0;
        for (int i = 0; i < pool.fluidCount(); i++) {
            var pile = pool.viewFluid(i);
            if (pile.sameFluid(fluid)) amount += pile.amount();
        }
        return amount;
    }

    private static void click(GameTestHelper helper, BlockPos pos, Direction side, int wear, FluidAmount expected) {
        var level = helper.getLevel();
        var player = TestGameCompat.serverPlayer(level, "Plunger", GameType.SURVIVAL);
        try {
            player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
            var tool = GTToolItem.create(GTToolType.PLUNGER, Materials.Steel, GTMaterialRegistry.get("Wood"));
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(side, 0.5), side, pos, false);
            var pool = GarbageData.get(level);
            long before = stored(pool, expected);
            var result = player.gameMode.useItemOn(player, level, tool, InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(result.consumesAction() && tool.getDamageValue() == wear,
                    "plunger on " + level.getBlockState(pos) + " expected " + wear + " wear, got " + tool.getDamageValue());
            long recovered = stored(pool, expected) - before;
            helper.assertTrue(recovered == expected.amount(), "expected recovery of " + expected + ", got " + recovered);
        } finally {
            player.discard();
        }
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 140)
    public static void steamPressureNeverChangesTheLargeBoilerServiceOrder(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(3, 1, 2));
        var controller = GTMultiblocks.findPart(17202).get().defaultBlockState();
        level.setBlockAndUpdate(pos, controller.setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        var boiler = (OriginalLargeBoilerControllerBlockEntity) level.getBlockEntity(pos);
        form(helper, pos, boiler);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(boiler.isStructureOk(), "titanium boiler must form"))
                .thenExecute(() -> {
                    var port = BlockCapabilities.fluidHandler(boiler, Direction.EAST);
                    var water = GTFluids.amount("DistW", 120000);
                    long heat = BoilerRules.HU_PER_WATER * 550000L;
                    helper.assertTrue(boiler.insertHeat(heat, false) == heat, "prime nine boiling cycles");
                    for (int i = 0; i < 9; i++) {
                        port.fill(water, EXECUTE);
                        boiler.tick();
                        if (i != 0 && i != 8) continue;
                        long steam = boiler.steamAmount();
                        long feed = boiler.waterAmount();
                        helper.assertTrue(steam > 0 && feed > 1000 && port.drain(1000, SIMULATE).isEmpty() == (i == 0),
                                "only the high-pressure outlet exposes steam");
                        click(helper, pos, Direction.EAST, 1, water.withAmount(feed));
                        helper.assertTrue(boiler.waterAmount() == 0 && boiler.steamAmount() == steam,
                                "both low and high pressure must empty the water tank first");
                    }
                    click(helper, pos, Direction.EAST, 1, GTFluids.amount("Steam", boiler.steamAmount()));
                    helper.assertTrue(boiler.steamAmount() == 0, "maintenance is not a metered steam withdrawal");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void smallBoilerEmptiesWaterThenSteamAndChargesOnlyForWork(GameTestHelper helper) {
        var boiler = (BoilerTankBlockEntity) place(helper, "steam_boiler_bronze");
        var pos = boiler.getBlockPos();
        var port = BlockCapabilities.fluidHandler(boiler, Direction.NORTH);
        var water = GTFluids.amount("DistW", 250);
        helper.assertTrue(port.fill(water, EXECUTE) == 250, "prime small boiler");
        boiler.insertHeat(BoilerRules.HU_PER_WATER, false);
        boiler.tick();
        var steam = boiler.steamTank().getFluid();
        helper.assertTrue(!steam.isEmpty(), "steam produced");
        click(helper, pos, Direction.NORTH, 1, water.minus(1));
        helper.assertTrue(boiler.waterTank().isEmpty() && boiler.steamTank().getFluid().equals(steam), "water first");
        click(helper, pos, Direction.NORTH, 1, steam);
        helper.assertTrue(boiler.steamTank().isEmpty(), "steam second");
        click(helper, pos, Direction.NORTH, 0, FluidAmount.EMPTY);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void heatExchangerRecoversProductThenFeedAtTheSamePrice(GameTestHelper helper) {
        var machine = (HeatExchangerBlockEntity) place(helper, "heat_exchanger_invar");
        var port = BlockCapabilities.fluidHandler(machine, Direction.NORTH);
        port.fill(FluidAmount.of(Fluids.LAVA, 5000), EXECUTE);
        machine.tick();
        var hot = port.getFluidInTank(0);
        var cold = port.getFluidInTank(1);
        helper.assertTrue(!hot.isEmpty() && cold.amount() == 1 && port.drain(1000, SIMULATE).equals(cold),
                "one externally drainable mB, with unprocessed lava still present");
        click(helper, machine.getBlockPos(), Direction.NORTH, 1, cold);
        helper.assertTrue(port.getFluidInTank(1).isEmpty() && port.getFluidInTank(0).equals(hot), "only product removed");
        click(helper, machine.getBlockPos(), Direction.NORTH, 1, hot);
        helper.assertTrue(port.getFluidInTank(0).isEmpty(), "service can reach the input");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void dieselEngineRecoversExhaustThenFuel(GameTestHelper helper) {
        var engine = (KineticDieselEngineBlockEntity) place(helper, "engine_diesel_invar");
        var fuel = GTFluids.amount("Diesel", 100);
        var exhaust = GTFluids.amount("Steam", 5);
        engine.fuelTank().setFluid(fuel);
        engine.exhaustTank().setFluid(exhaust);
        click(helper, engine.getBlockPos(), Direction.NORTH, 1, exhaust);
        helper.assertTrue(engine.exhaustTank().isEmpty() && engine.fuelTank().getFluid().equals(fuel), "exhaust first");
        click(helper, engine.getBlockPos(), Direction.NORTH, 1, fuel);
        helper.assertTrue(engine.fuelTank().isEmpty(), "fuel second");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 140)
    public static void largeSteamTurbineUsesItsVolumeCost(GameTestHelper helper) {
        var pos = helper.absolutePos(new BlockPos(1, 2, 0));
        var controller = GTMultiblocks.findPart(17211).get().defaultBlockState();
        helper.getLevel().setBlockAndUpdate(pos, controller.setValue(BlockStateProperties.FACING, Direction.NORTH));
        var turbine = (LargeTurbineControllerBlockEntity) helper.getLevel().getBlockEntity(pos);
        form(helper, pos, turbine);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(turbine.isStructureOk(), "steam turbine must form"))
                .thenExecute(() -> {
                    var port = BlockCapabilities.fluidHandler(turbine, Direction.NORTH);
                    var steam = GTFluids.amount("Steam", 250);
                    helper.assertTrue(port.fill(steam, EXECUTE) == 250, "fill steam");
                    click(helper, pos, Direction.NORTH, 3, steam);
                    helper.assertTrue(port.getFluidInTank(0).isEmpty(), "steam recovered");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void mixingBowlLimitsRecoveryToOneBucket(GameTestHelper helper) {
        var bowl = (ProcessingToolBlockEntity) place(helper, "mixing_bowl");
        var product = bowl.outputTanksForInspection()[0];
        var water = FluidAmount.of(Fluids.WATER, 1250);
        product.setFluid(water);
        click(helper, bowl.getBlockPos(), Direction.NORTH, 1, water.withAmount(1000));
        helper.assertTrue(product.getAmount() == 250, "only one bucket recovered");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void ordinaryFluidHandlerKeepsTheGenericOneBucketAction(GameTestHelper helper) {
        var drum = (TankBlockEntity) place(helper, "drum_steel");
        helper.assertTrue(drum.fill(FluidAmount.of(Fluids.WATER, 1250), EXECUTE) == 1250, "fill drum");
        click(helper, drum.getBlockPos(), Direction.NORTH, 100, FluidAmount.EMPTY);
        helper.assertTrue(drum.getFluidInTank(0).amount() == 250, "generic fallback drains at most one bucket");
        helper.succeed();
    }
}
