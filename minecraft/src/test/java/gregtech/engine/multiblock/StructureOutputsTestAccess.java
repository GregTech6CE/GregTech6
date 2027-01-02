package gregtech.engine.multiblock;

import gregtech.api.energy.EnergyType;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Test bridge to package-private seams in {@code gregtech.engine.multiblock}. */
public final class StructureOutputsTestAccess {
    private StructureOutputsTestAccess() {}

    public interface Access extends StructureOutputs.Access {
        @Override
        default @Nullable GTFluidHandler fluidHandler(Level level, BlockPos pos, Direction side) {
            return null;
        }

        @Override
        default @Nullable GTItemHandler itemHandler(Level level, BlockPos pos, Direction side) {
            return null;
        }
    }

    public static int fluid(
            TrackedMultiblock machine,
            StructureOutput output,
            int tankIndex,
            GTFluidHandler tank,
            int maximum,
            Access access) {
        return StructureOutputs.fluid(machine, output, tankIndex, tank, maximum, access);
    }

    public static int items(
            TrackedMultiblock machine, StructureOutput output, GTItemHandler source, int firstSlot, Access access) {
        return StructureOutputs.items(machine, output, source, firstSlot, access);
    }

    public static long emitEnergy(
            TrackedMultiblock machine, List<BlockPos> outputs, EnergyType type, long size, long amount) {
        return StructurePortHandlers.emitEnergy(machine, outputs, type, size, amount, null);
    }
}
