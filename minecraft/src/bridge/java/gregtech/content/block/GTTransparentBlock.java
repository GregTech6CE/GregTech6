package gregtech.content.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

import javax.annotation.Nullable;

/**
 * Thin transparent-block adapter bridging 1.20.1 {@code GlassBlock} and 1.21.1
 * {@code TransparentBlock} along with cross-version pick-block cloning without holding gameplay
 * fields or state.
 */
//? if >=1.21.1 {
/*public abstract class GTTransparentBlock extends net.minecraft.world.level.block.TransparentBlock {

    protected GTTransparentBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.TransparentBlock> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }
*///?} else {
public abstract class GTTransparentBlock extends net.minecraft.world.level.block.GlassBlock {

    protected GTTransparentBlock(Properties properties) {
        super(properties);
    }
//?}

//? if >=1.21.1 {
    /*@Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target,
            net.minecraft.world.level.LevelReader level, BlockPos pos, Player player) {
        ItemStack stack = onGetCloneItemStack(state, target, level, pos, player);
        return stack != null ? stack : super.getCloneItemStack(state, target, level, pos, player);
    }
*///?} else {
    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        ItemStack stack = onGetCloneItemStack(state, null, level, pos, null);
        return stack != null ? stack : super.getCloneItemStack(level, pos, state);
    }
//?}

    /**
     * Handles block pick-block cloning across 1.20.1 / 1.21.1.
     *
     * <p>Returning {@code null} delegates back to vanilla {@code getCloneItemStack} defaults.
     * On 1.20.1, {@code target} and {@code player} are {@code null}.</p>
     */
    @Nullable
    protected ItemStack onGetCloneItemStack(BlockState state, @Nullable HitResult target,
            BlockGetter level, BlockPos pos, @Nullable Player player) {
        return null;
    }
}
