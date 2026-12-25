package gregtech.content.block;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.pathfinder.PathComputationType;

/**
 * Thin {@link LiquidBlock} adapter absorbing 1.20.1 / 1.21.1 constructor, fluid-lookup,
 * fluid-interaction, bucket-pickup, and pathfindability signature differences without holding
 * gameplay state.
 */
public abstract class GTLiquidBlock extends LiquidBlock {

//? if >=1.21.1 {
    /*protected GTLiquidBlock(Supplier<? extends FlowingFluid> fluid, Properties properties) {
        super(fluid.get(), properties);
    }

    @Override
    public com.mojang.serialization.MapCodec<LiquidBlock> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }
*///?} else {
    protected GTLiquidBlock(Supplier<? extends FlowingFluid> fluid, Properties properties) {
        super(fluid, properties);
    }
//?}

    protected final FlowingFluid sourceFluid() {
//? if >=1.21.1 {
        /*return this.fluid;
*///?} else {
        return getFluid();
//?}
    }

    protected static boolean canFluidInteract(Level level, BlockPos pos) {
//? if >=1.21.1 {
        /*return net.neoforged.neoforge.fluids.FluidInteractionRegistry.canInteract(level, pos);
*///?} else {
        return net.minecraftforge.fluids.FluidInteractionRegistry.canInteract(level, pos);
//?}
    }

//? if >=1.21.1 {
    /*@Override
    public ItemStack pickupBlock(
            @Nullable Player player, LevelAccessor level, BlockPos pos, BlockState state) {
        return onPickupBlock(player, level, pos, state);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        Boolean custom = onIsPathfindable(state, null, null, type);
        return custom != null ? custom : super.isPathfindable(state, type);
    }
*///?} else {
    @Override
    public ItemStack pickupBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        return onPickupBlock(null, level, pos, state);
    }

    @Override
    public boolean isPathfindable(
            BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        Boolean custom = onIsPathfindable(state, level, pos, type);
        return custom != null ? custom : super.isPathfindable(state, level, pos, type);
    }
//?}

    protected ItemStack onPickupBlock(
            @Nullable Player player, LevelAccessor level, BlockPos pos, BlockState state) {
//? if >=1.21.1 {
        /*return super.pickupBlock(player, level, pos, state);
*///?} else {
        return super.pickupBlock(level, pos, state);
//?}
    }

    /** Returning non-null overrides liquid pathfindability across 1.20.1 / 1.21.1. */
    @Nullable
    protected Boolean onIsPathfindable(
            BlockState state, @Nullable BlockGetter level, @Nullable BlockPos pos, PathComputationType type) {
        return null;
    }
}
