package gregtech.gametest;

import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverAttachmentBehaviors;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.PendingFluidTransfers;
import gregtech.engine.fluid.WorldFluidTransfer;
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
import net.minecraft.world.level.material.Fluids;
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
    public static void coverAdmissionTakesOneCurrentFluidPortPerCheck(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = BuiltInRegistries.BLOCK.get(Mc.gregtechId("drum_bronze")).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        class DynamicTank extends TankBlockEntity {
            private final FluidTank port = new FluidTank(1_000);
            private int queries;
            private boolean ticking = true;

            DynamicTank() { super(pos, state); }

            @Override public boolean componentTicks() { return ticking; }
            @Override public IFluidHandler componentFluids(Direction side) {
                return ++queries == 1 ? port : null;
            }
        }
        var host = new DynamicTank();
        level.removeBlockEntity(pos);
        level.setBlockEntity(host);

        for (String id : java.util.List.of("drain", "air_vent", "fluid_filter")) {
            var cover = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId(id)));
            helper.assertTrue(CoverPlacement.canPlace(level, pos, Direction.NORTH, cover) && host.queries == 1,
                    id + " preview should query the side once");
            helper.assertTrue(!host.attachCover(Direction.NORTH, cover) && host.getCover(Direction.NORTH).isEmpty(),
                    id + " installation checks the port again and rejects its absence");
            host.queries = 0;
            helper.assertTrue(host.attachCover(Direction.NORTH, cover) && !host.getCover(Direction.NORTH).isEmpty()
                            && host.queries == 1,
                    id + " installs when its current port has a tank");
            host.removeCover(Direction.NORTH);
            host.queries = 0;
        }
        host.ticking = false;
        for (String id : java.util.List.of("drain", "air_vent")) {
            var cover = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId(id)));
            helper.assertTrue(!CoverPlacement.canPlace(level, pos, Direction.NORTH, cover) && host.queries == 0,
                    id + " requires a ticking host");
        }
        var filter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("fluid_filter")));
        helper.assertTrue(CoverPlacement.canPlace(level, pos, Direction.NORTH, filter) && host.queries == 1,
                "The fluid filter only requires a tank on that side");
        helper.succeed();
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
    public static void shortFillPersistsOneQuantumAndPreservesReplacements(GameTestHelper helper) {
        var level = helper.getLevel();
        var machine = helper.absolutePos(new BlockPos(1, 2, 1));
        var front = machine.east();
        level.setBlockAndUpdate(machine, Blocks.BARREL.defaultBlockState());
        var oil = (FlowingFluid) GTFluids.still("Oil_Medium").get();
        level.setBlockAndUpdate(front, oil.getFlowing(3, false).createLegacyBlock());
        int[] maximum = {100};
        boolean[] replace = {false};
        var sink = new FluidTank(1000) {
            @Override public int fill(FluidStack fluid, FluidAction action) {
                if (action.execute() && replace[0]) level.setBlockAndUpdate(front, Blocks.STONE.defaultBlockState());
                return super.fill(action.execute() ? FluidCompat.copyWithAmount(fluid, Math.min(fluid.getAmount(), maximum[0])) : fluid, action);
            }
        };
        helper.assertTrue(drain(helper, machine, sink) && level.getFluidState(front).getAmount() == 2 && sink.getFluidAmount() == 100,
                "A short real fill must debit one 125 mB quantum from the three-quantum block");
        var saved = PendingFluidTransfers.get(level).write(new CompoundTag(), level.registryAccess());
        level.getDataStorage().set("gt6ce_pending_fluid_transfers", PendingFluidTransfers.load(saved, level.registryAccess()));
        maximum[0] = 125;
        helper.assertTrue(drain(helper, machine, sink) && level.getFluidState(front).getAmount() == 2 && sink.getFluidAmount() == 125,
                "Reloading must recover the 25 mB remainder without removing another quantum");
        replace[0] = true;
        helper.assertTrue(drain(helper, machine, sink) && level.getBlockState(front).is(Blocks.STONE) && sink.getFluidAmount() == 250,
                "A receiver replacing the world block may collect the paid quantum, but the cover must leave the replacement in place");
        helper.assertTrue(!drain(helper, machine, sink) && sink.getFluidAmount() == 250,
                "Previously settled fluid must not be delivered again");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void changedSourceAndFailedWorldWritePayNothing(GameTestHelper helper) {
        var level = helper.getLevel();
        var machine = helper.absolutePos(new BlockPos(1, 2, 1));
        var front = machine.east();
        level.setBlockAndUpdate(machine, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(front, Blocks.LAVA.defaultBlockState());
        var sink = new FluidTank(1000) {
            @Override public int fill(FluidStack fluid, FluidAction action) {
                if (action.simulate()) level.setBlockAndUpdate(front, Blocks.STONE.defaultBlockState());
                return super.fill(fluid, action);
            }
        };
        helper.assertTrue(!drain(helper, machine, sink) && sink.isEmpty() && level.getBlockState(front).is(Blocks.STONE),
                "A replacement during admission must survive and prevent any executed fill");
        var nativeTank = new FluidTankGT(1000);
        var offer = new FluidStack(Fluids.LAVA, 1000);
        var transfer = new WorldFluidTransfer(level, machine, Direction.EAST, () -> nativeTank);
        helper.assertTrue(!transfer.take(offer, () -> false) && nativeTank.isEmpty()
                        && nativeTank.fill(offer, IFluidHandler.FluidAction.SIMULATE) == 1000 && transfer.retry() < 0,
                "A rejected world write must release all input space and leave no debt");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void replacedReceiverDoesNotOwnTheDebitedWorldFluid(GameTestHelper helper) {
        var level = helper.getLevel();
        var machine = helper.absolutePos(new BlockPos(1, 2, 1));
        var front = machine.east();
        level.setBlockAndUpdate(machine, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(front, Blocks.LAVA.defaultBlockState());
        var original = level.getBlockEntity(machine);
        var detached = new FluidTankGT(1000);
        var transfer = new WorldFluidTransfer(level, machine, Direction.EAST,
                () -> level.getBlockEntity(machine) == original ? detached : null);
        var unit = new FluidStack(Fluids.LAVA, 1000);
        helper.assertTrue(transfer.take(unit, () -> {
            boolean removed = level.setBlockAndUpdate(front, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(machine, Blocks.STONE.defaultBlockState());
            return removed;
        }) && detached.isEmpty() && level.getBlockState(front).isAir(),
                "A receiver detached by the world-write callback must not receive the debited bucket");
        level.setBlockAndUpdate(machine, Blocks.BARREL.defaultBlockState());
        var replacement = new FluidTankGT(1000);
        helper.assertTrue(drain(helper, machine, replacement) && replacement.getAmount() == 1000
                        && !drain(helper, machine, replacement),
                "An active drain at this harvesting face must recover the one saved bucket, even with air in front");
        helper.succeed();
    }
}
