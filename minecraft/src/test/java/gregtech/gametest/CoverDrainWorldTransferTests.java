package gregtech.gametest;

import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverAttachmentBehaviors;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.PendingFluidTransfers;
import gregtech.platform.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FlowingFluid;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CoverDrainWorldTransferTests {
    private CoverDrainWorldTransferTests() {}

    private static boolean drain(GameTestHelper helper, BlockPos machine, IFluidHandler target) {
        return CoverAttachmentBehaviors.tickDrain(helper.getLevel(), machine, Direction.EAST, target, CoverAttachmentBehaviors.DRAIN_PHASE);
    }

    @GameTest(template = "test_empty")
    public static void installedDrainConsumesOnlyWholeWorldUnits(GameTestHelper helper) {
        var level = helper.getLevel();
        var machine = helper.absolutePos(new BlockPos(1, 2, 1));
        var front = machine.east();
        level.setBlockAndUpdate(machine, BuiltInRegistries.BLOCK.get(Mc.gregtechId("drum_bronze")).defaultBlockState());
        var drum = (TankBlockEntity) level.getBlockEntity(machine);
        helper.assertTrue(drum.attachCover(Direction.EAST, new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("drain")))),
                "The test must use an installed drain cover");
        level.setBlockAndUpdate(front, Blocks.WATER.defaultBlockState());
        helper.assertTrue(!level.getBiome(front).is(net.minecraft.tags.BiomeTags.IS_RIVER)
                        || front.getY() < level.getSeaLevel() - 15 || front.getY() > level.getSeaLevel(),
                "The test needs finite water outside the river intake band");
        drum.getFluidTank().setCapacity(999);
        helper.assertTrue(!drain(helper, machine, drum) && level.getFluidState(front).isSource() && drum.getFluidTank().isEmpty(),
                "A 999 mB reservation cannot pay for a whole water source");
        drum.getFluidTank().setCapacity(1000);
        helper.assertTrue(drain(helper, machine, drum) && level.getBlockState(front).isAir() && drum.getFluidTank().getAmount() == 1000,
                "The installed cover must credit exactly one bucket after the successful world write");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void shortFillRecoversTheRemainingWorldQuantumAfterReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var machine = helper.absolutePos(new BlockPos(1, 2, 1));
        var front = machine.east();
        var sink = new FluidTank(1000) {
            @Override public int fill(FluidStack fluid, FluidAction action) {
                var accepted = action.execute() ? FluidCompat.copyWithAmount(fluid, Math.min(fluid.getAmount(), 100)) : fluid;
                return super.fill(accepted, action);
            }
        };
        var state = BuiltInRegistries.BLOCK.get(Mc.gregtechId("drum_bronze")).defaultBlockState();
        level.setBlockAndUpdate(machine, state);
        var host = new TankBlockEntity(machine, state) {
            @Override public IFluidHandler componentFluids(Direction side) { return side == Direction.EAST ? sink : null; }
        };
        level.removeBlockEntity(machine);
        level.setBlockEntity(host);
        helper.assertTrue(host.attachCover(Direction.EAST, new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("drain")))),
                "The drain cover is attached to the port that can short-fill");
        var oil = (FlowingFluid) GTFluids.still("Oil_Medium").get();
        level.setBlockAndUpdate(front, oil.getFlowing(3, false).createLegacyBlock());
        helper.assertTrue(drain(helper, machine, sink) && level.getFluidState(front).getAmount() == 2 && sink.getFluidAmount() == 100,
                "A short real fill must debit one 125 mB quantum from the three-quantum block");
        var saved = PendingFluidTransfers.get(level).write(new CompoundTag(), level.registryAccess());
        level.getDataStorage().set("gt6ce_pending_fluid_transfers", PendingFluidTransfers.load(saved, level.registryAccess()));
        helper.assertTrue(drain(helper, machine, sink) && level.getFluidState(front).getAmount() == 2 && sink.getFluidAmount() == 125,
                "Reloading must recover the 25 mB remainder without removing another quantum");
        helper.succeed();
    }
}
