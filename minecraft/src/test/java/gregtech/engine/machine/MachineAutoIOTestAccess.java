package gregtech.engine.machine;

import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.machine.runtime.PartContext;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Test bridge to package-private seams in {@code gregtech.engine.machine}. */
public final class MachineAutoIOTestAccess {
    private MachineAutoIOTestAccess() {}

    public interface Peers {
        @Nullable
        GTItemHandler adjacentItems(BlockEntity entity, Direction face);

        @Nullable
        GTItemHandler liveItems(BlockEntity entity, Direction face);

        @Nullable
        GTFluidHandler adjacentFluids(BlockEntity entity, Direction face);

        @Nullable
        GTFluidHandler liveFluids(BlockEntity entity, Direction face);

        void popResource(BlockEntity owner, ItemStack remainder);

        void dropContents(BlockEntity owner, MachineItemStore items);
    }

    public static MachineAutoIO create(MachinePorts ports, Predicate<Transfer> enabled, Peers peers) {
        return new MachineAutoIO(ports, enabled, new MachineAutoIO.Peers() {
            @Override
            public @Nullable GTItemHandler adjacentItems(BlockEntity entity, Direction face) {
                return peers.adjacentItems(entity, face);
            }

            @Override
            public @Nullable GTItemHandler liveItems(BlockEntity entity, Direction face) {
                return peers.liveItems(entity, face);
            }

            @Override
            public @Nullable GTFluidHandler adjacentFluids(BlockEntity entity, Direction face) {
                return peers.adjacentFluids(entity, face);
            }

            @Override
            public @Nullable GTFluidHandler liveFluids(BlockEntity entity, Direction face) {
                return peers.liveFluids(entity, face);
            }

            @Override
            public void popResource(BlockEntity owner, ItemStack remainder) {
                peers.popResource(owner, remainder);
            }

            @Override
            public void dropContents(BlockEntity owner, MachineItemStore items) {
                peers.dropContents(owner, items);
            }
        });
    }

    public static MachinePorts ports(
            PartContext context,
            MachineInventory inventory,
            FaceConfig faces,
            Supplier<Direction> facing,
            Predicate<ItemStack> accepts,
            BooleanSupplier formed,
            @Nullable PanelCoverHost covers,
            MachinePorts.Access access,
            BiPredicate<Direction, ItemStack> itemFilter,
            BiPredicate<Direction, FluidAmount> fluidFilter) {
        return new MachinePorts(
                context, inventory, faces, facing, accepts, formed, covers, access, new MachinePorts.CoverFilter() {
                    @Override
                    public boolean allowsItem(PanelCoverHost host, Direction side, ItemStack stack, boolean inserting) {
                        return itemFilter.test(side, stack);
                    }

                    @Override
                    public boolean allowsFluid(
                            PanelCoverHost host, Direction side, FluidAmount stack, boolean filling) {
                        return fluidFilter.test(side, stack);
                    }
                });
    }

    public static int pushStructure(MachineTanks tanks, int limit, IntSupplier transfer) {
        return tanks.pushStructure(limit, transfer);
    }
}
