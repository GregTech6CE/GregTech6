package gregtech.gametest;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.ComponentCoverFallback;
import gregtech.content.cover.CoverAdmission;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Real host reloads, retained capabilities and cover admission. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineRuntimeTests {
    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void liveEngineReloadRebindsTheNativeFace(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = Mc.block(Mc.gregtechId("engine_steam_bronze")).defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, state);
        var engine = level.getBlockEntity(pos);
        var input = BlockCapabilities.fluidHandler(engine, Direction.SOUTH);
        helper.assertTrue(input != null && input.getTanks() == 1, "Rear steam input missing");
        var saved = NbtCompat.saveWithoutMetadata(engine, level.registryAccess());
        saved.putInt("fc_fluidOut", saved.getInt("fc_fluidIn"));
        saved.putInt("fc_fluidIn", 0);
        NbtCompat.loadBlockEntity(engine, saved, level.registryAccess());
        helper.assertTrue(input.getTanks() == 0, "A retained input must not switch to the water tank");
        var output = BlockCapabilities.fluidHandler(engine, Direction.SOUTH);
        helper.assertTrue(output != null && output.getTanks() == 1, "A fresh query must see the water outlet");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void craftingTableHostsRespectCoverAdmission(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        for (String id : List.of("advanced_crafting_table", "charging_crafting_table")) {
            level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId(id)).defaultBlockState());
            var table = level.getBlockEntity(pos);
            helper.assertTrue(ComponentCoverFallback.eligible(table) && ComponentCoverFallback.uses(table)
                            && CoverAdmission.allowCovers(table, Direction.DOWN) && !CoverAdmission.allowCovers(table, Direction.UP),
                    "Wrong cover ownership or vertical faces: " + id);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void retainedDrumPortFollowsFaceUnloadAndReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = Mc.block(Mc.gregtechId("drum_steel")).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var drum = (TankBlockEntity) level.getBlockEntity(pos);
        var bottom = BlockCapabilities.fluidHandler(drum, Direction.DOWN);
        var tap = drum.fluidToolHandler(Direction.DOWN, false);
        var funnel = drum.fluidToolHandler(Direction.UP, true);
        var water = FluidAmount.of(Fluids.WATER, 250);
        helper.assertTrue(bottom != null && bottom.fill(water, FluidAction.SIMULATE) == 250 && drum.getFluidTank().isEmpty()
                        && bottom.fill(water, FluidAction.EXECUTE) == 250, "The drum must fill once");
        var saved = NbtCompat.saveWithoutMetadata(drum, level.registryAccess());
        helper.assertTrue(!saved.contains("gt.machine") && saved.contains("gt.tank"), "Duplicated drum save");
        drum.toggleAutoOutput();
        helper.assertTrue(bottom.drain(250, FluidAction.EXECUTE).isEmpty(), "The automatic outlet must close a retained face");
        drum.toggleAutoOutput();
        helper.assertTrue(bottom.drain(250, FluidAction.SIMULATE).amount() == 250, "Opening the face must restore access");
        drum.onChunkUnloaded();
        helper.assertTrue(bottom.getTanks() == 0 && bottom.fill(water, FluidAction.EXECUTE) == 0, "Suspended drum still accessible");
        helper.assertTrue(tap.drain(250, FluidAction.SIMULATE).isEmpty() && tap.drain(250, FluidAction.EXECUTE).isEmpty()
                        && funnel.fill(water, FluidAction.EXECUTE) == 0 && drum.fluidToolHandler(Direction.UP, true) == null,
                "Suspended drum still accessible through a tool");
        drum.onLoad();
        helper.assertTrue(bottom.getFluidInTank(0).amount() == 250, "Unloading lost the stored water");
        helper.assertTrue(tap.drain(250, FluidAction.SIMULATE).amount() == 250 && funnel.fill(water, FluidAction.SIMULATE) == 250,
                "A retained tool did not resume on reload");
        NbtCompat.loadBlockEntity(drum, new CompoundTag(), level.registryAccess());
        helper.assertTrue(bottom.getFluidInTank(0).isEmpty(), "A missing tank on full reload retained old fluid");
        saved.getCompound("gt.tank").putLong("Capacity", Long.MAX_VALUE);
        NbtCompat.loadBlockEntity(drum, saved, level.registryAccess());
        helper.assertTrue(drum.getFluidTank().baseCapacity() == drum.spec().capacity()
                        && bottom.drain(250, FluidAction.EXECUTE).amount() == 250, "Reload must restore only the contents");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, state);
        helper.assertTrue(bottom.fill(water, FluidAction.EXECUTE) == 0 && funnel.fill(water, FluidAction.EXECUTE) == 0
                        && drum.getFluidTank().isEmpty()
                        && ((TankBlockEntity) level.getBlockEntity(pos)).getFluidTank().isEmpty(),
                "A retired port must not address a replacement");
        helper.succeed();
    }
}
