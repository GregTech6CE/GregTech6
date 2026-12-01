package gregtech.engine.fluid;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** A selected world endpoint. Its capability may change while the original block and owner survive. */
public record FluidEndpoint(Level level, BlockPos pos, @Nullable Direction side, Block block, @Nullable BlockEntity owner) {
    public static @Nullable FluidEndpoint capture(Level level, BlockPos pos, @Nullable Direction side) {
        if (!level.hasChunkAt(pos)) return null;
        return new FluidEndpoint(level, pos.immutable(), side, level.getBlockState(pos).getBlock(), level.getBlockEntity(pos));
    }

    public boolean isCurrent() {
        return level.hasChunkAt(pos) && level.getBlockState(pos).getBlock() == block
                && (owner == null || !owner.isRemoved()) && level.getBlockEntity(pos) == owner;
    }

    public @Nullable IFluidHandler resolve() {
        if (!isCurrent()) return null;
//? if >=1.21.1 {
        /*var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
*///?} else {
        var handler = owner == null ? null : owner.getCapability(ForgeCapabilities.FLUID_HANDLER, side).orElse(null);
//?}
        return handler != null && isCurrent() ? handler : null;
    }
}
