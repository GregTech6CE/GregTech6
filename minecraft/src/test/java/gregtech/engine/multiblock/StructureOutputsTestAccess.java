package gregtech.engine.multiblock;

import gregtech.api.energy.EnergyType;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Test bridge to package-private seams in {@code gregtech.engine.multiblock}. */
public final class StructureOutputsTestAccess {
    private StructureOutputsTestAccess() {}

    public interface Access {
        default @Nullable GTFluidHandler fluidHandler(Level level, BlockPos pos, Direction side) {
            return null;
        }

        default @Nullable GTItemHandler itemHandler(Level level, BlockPos pos, Direction side) {
            return null;
        }

        default boolean allowsFluid(PanelCoverHost host, Direction side, FluidAmount fluid) {
            return ComponentCoverAccess.allowsFluid(host, side, fluid, false);
        }

        default boolean allowsItem(PanelCoverHost host, Direction side, ItemStack stack) {
            return ComponentCoverAccess.allowsItem(host, side, stack, false);
        }

        default GTItemHandler wrapItems(PanelCoverHost host, Direction side, GTItemHandler source) {
            return ComponentCoverAccess.items(host, side, source);
        }
    }

    private static StructureOutputs.Access adapt(Access access) {
        return new StructureOutputs.Access() {
            @Override
            public @Nullable GTFluidHandler fluidHandler(Level level, BlockPos pos, Direction side) {
                return access.fluidHandler(level, pos, side);
            }

            @Override
            public @Nullable GTItemHandler itemHandler(Level level, BlockPos pos, Direction side) {
                return access.itemHandler(level, pos, side);
            }

            @Override
            public boolean allowsFluid(PanelCoverHost host, Direction side, FluidAmount fluid) {
                return access.allowsFluid(host, side, fluid);
            }

            @Override
            public boolean allowsItem(PanelCoverHost host, Direction side, ItemStack stack) {
                return access.allowsItem(host, side, stack);
            }

            @Override
            public GTItemHandler wrapItems(PanelCoverHost host, Direction side, GTItemHandler source) {
                return access.wrapItems(host, side, source);
            }
        };
    }

    public static int fluid(
            TrackedMultiblock machine,
            StructureOutput output,
            int tankIndex,
            GTFluidHandler tank,
            int maximum,
            Access access) {
        return StructureOutputs.fluid(machine, output, tankIndex, tank, maximum, adapt(access));
    }

    public static int items(
            TrackedMultiblock machine, StructureOutput output, GTItemHandler source, int firstSlot, Access access) {
        return StructureOutputs.items(machine, output, source, firstSlot, adapt(access));
    }

    public static long emitEnergy(
            TrackedMultiblock machine, List<BlockPos> outputs, EnergyType type, long size, long amount) {
        return StructurePortHandlers.emitEnergy(machine, outputs, type, size, amount, null);
    }
}
