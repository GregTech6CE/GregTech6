package gregtech.gametest;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.energy.CreativeEnergyBlock;
import gregtech.content.blockentity.energy.CreativeEnergyBlockEntity;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTCreativeEnergy;
import gregtech.engine.energy.CreativeEnergyData;
import gregtech.engine.energy.CreativeEnergySpec;
import gregtech.engine.inventory.menu.CreativeEnergyMenu;
import gregtech.testcompat.TestGameCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CreativeEnergyTests {
    private CreativeEnergyTests() {}

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void allNineCreativeProducersRegisterAndExposeNativeEnergy(GameTestHelper helper) {
        BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 1));
        ServerLevel level = helper.getLevel();
        for (CreativeEnergySpec spec : CreativeEnergySpec.values()) {
            CreativeEnergyBlock block = GTCreativeEnergy.get(spec).get();
            level.setBlockAndUpdate(origin, block.defaultBlockState());
            var be = level.getBlockEntity(origin);
            helper.assertTrue(be instanceof CreativeEnergyBlockEntity, spec.id() + " creates CreativeEnergyBlockEntity");
            var creative = (CreativeEnergyBlockEntity) be;
            Direction front = creative.facing();
            helper.assertTrue(
                    creative.isEnergyEmittingTo(spec.energyType(), front, true),
                    spec.id() + " emits " + spec.energyType() + " on front " + front);
            if (spec.isBipolar()) {
                helper.assertTrue(
                        creative.isEnergyEmittingTo(spec.energyType(), front.getOpposite(), true),
                        "MU emits on opposite pole");
            }
            if (spec.defaultFacingUp()) {
                helper.assertTrue(front == Direction.UP, "HU defaults to facing UP");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void creativeEuAndRfProducersDeliverAndHonorToggle(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos srcPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos dstPos = srcPos.relative(Direction.NORTH);

        // EU creative dynamo -> LV electric motor (accepts 32 EU/p on non-front sides)
        CreativeEnergyBlock euBlock = GTCreativeEnergy.get(CreativeEnergySpec.EU).get();
        level.setBlockAndUpdate(srcPos, euBlock.defaultBlockState().setValue(CreativeEnergyBlock.FACING, Direction.NORTH));
        var motorBlock = BuiltInRegistries.BLOCK.get(Mc.gregtechId("electric_motor_lv"));
        level.setBlockAndUpdate(dstPos, motorBlock.defaultBlockState().setValue(net.minecraft.world.level.block.DirectionalBlock.FACING, Direction.UP));

        var eu = (CreativeEnergyBlockEntity) level.getBlockEntity(srcPos);
        var motor = (EnergyNodeBlockEntity) level.getBlockEntity(dstPos);
        eu.applyConfig(32L, 2, true);
        tick(eu);
        helper.assertTrue(level.getBlockState(srcPos).getValue(CreativeEnergyBlock.ACTIVE), "EU becomes ACTIVE when enabled");
        helper.assertTrue(motor.stored() >= 32L, "EU creative dynamo delivered EU to adjacent motor");

        // Disabling pauses emission and clears ACTIVE
        eu.setEnabled(false);
        tick(eu);
        helper.assertFalse(level.getBlockState(srcPos).getValue(CreativeEnergyBlock.ACTIVE), "EU clears ACTIVE when paused");

        // RF creative engine -> FE capability extraction + GT flux heater delivery
        BlockPos rfPos = helper.absolutePos(new BlockPos(3, 1, 1));
        BlockPos fluxDstPos = rfPos.relative(Direction.NORTH);
        CreativeEnergyBlock rfBlock = GTCreativeEnergy.get(CreativeEnergySpec.RF).get();
        level.setBlockAndUpdate(rfPos, rfBlock.defaultBlockState().setValue(CreativeEnergyBlock.FACING, Direction.NORTH));
        var fluxHeater = BuiltInRegistries.BLOCK.get(Mc.gregtechId("flux_heater_lv"));
        level.setBlockAndUpdate(fluxDstPos, fluxHeater.defaultBlockState().setValue(net.minecraft.world.level.block.DirectionalBlock.FACING, Direction.UP));

        var rf = (CreativeEnergyBlockEntity) level.getBlockEntity(rfPos);
        var heater = (EnergyNodeBlockEntity) level.getBlockEntity(fluxDstPos);
        rf.applyConfig(128L, 1, true);
        var feCap = BlockCapabilities.energyStorage(rf, Direction.NORTH);
        helper.assertTrue(feCap != null && feCap.canExtract(), "RF exposes extractable FE capability on front");
        helper.assertTrue(feCap.extractEnergy(100, false) == 100, "RF FE capability extracts up to configured rate");
        tick(rf);
        helper.assertTrue(heater.stored() >= 128L, "RF creative engine pushed RF into adjacent flux heater");

        helper.succeed();
    }

    private static void tick(CreativeEnergyBlockEntity producer) {
        var level = producer.getLevel();
        var state = producer.getBlockState();
        var block = (CreativeEnergyBlock) state.getBlock();
        block.getTicker(level, state, GTBlockEntities.CREATIVE_ENERGY.get())
                .tick(level, producer.getBlockPos(), state, producer);
    }

    @GameTest(template = "test_empty", batch = "creative_energy")
    public static void creativeMenuEnforcesCreativeOnlyAndClampingAndPersistence(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        CreativeEnergyBlock euBlock = GTCreativeEnergy.get(CreativeEnergySpec.EU).get();
        level.setBlockAndUpdate(pos, euBlock.defaultBlockState());
        var eu = (CreativeEnergyBlockEntity) level.getBlockEntity(pos);

        var survival = TestGameCompat.mockPlayer(helper, GameType.SURVIVAL);
        survival.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        var survivalMenu = new CreativeEnergyMenu(1, survival.getInventory(), eu);
        // Survival player may toggle enabled state, but rate and packets remain strictly read-only.
        helper.assertFalse(
                survivalMenu.tryUpdate(survival, 2048L, 8, true),
                "Survival player cannot edit rate/packets when enabled is unchanged");
        helper.assertTrue(eu.rate() == CreativeEnergySpec.EU.defaultRate(), "Rate unchanged after rejected survival update");
        helper.assertTrue(survivalMenu.tryUpdate(survival, 2048L, 8, false), "Survival player can toggle enabled state");
        helper.assertFalse(eu.isEnabled(), "Survival toggle disabled output");
        helper.assertTrue(
                eu.rate() == CreativeEnergySpec.EU.defaultRate() && eu.packets() == CreativeEnergySpec.EU.defaultPackets(),
                "Rate and packets stayed locked during survival toggle");

        var creative = TestGameCompat.mockPlayer(helper, GameType.CREATIVE);
        creative.getAbilities().instabuild = true;
        creative.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        var creativeMenu = new CreativeEnergyMenu(2, creative.getInventory(), eu);
        helper.assertTrue(creativeMenu.tryUpdate(creative, 9_999_999L, 99, true), "Creative player can update config");
        helper.assertTrue(eu.rate() == CreativeEnergySpec.EU.maxRate(), "Rate clamped to maxRate");
        helper.assertTrue(eu.packets() == 16, "Packets strictly clamped to 16");

        // Persistence round-trip via CreativeEnergyData
        ItemStack configured = CreativeEnergyData.createStack(euBlock, CreativeEnergySpec.EU, eu.config());
        CreativeEnergyData.Config restored = CreativeEnergyData.read(configured, CreativeEnergySpec.EU);
        helper.assertTrue(restored.rate() == CreativeEnergySpec.EU.maxRate() && restored.packets() == 16 && restored.enabled(),
                "Saved item preserves configured rate, packets, and enabled state");

        // Default stack remains tag-free
        ItemStack defaults = CreativeEnergyData.createStack(
                euBlock, CreativeEnergySpec.EU, CreativeEnergyData.Config.defaults(CreativeEnergySpec.EU));
        helper.assertTrue(CreativeEnergyData.read(defaults, CreativeEnergySpec.EU).isDefault(CreativeEnergySpec.EU),
                "Default stack round-trips cleanly");

        helper.succeed();
    }
}
