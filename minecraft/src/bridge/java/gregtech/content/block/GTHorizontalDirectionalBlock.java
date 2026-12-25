package gregtech.content.block;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

/**
 * Thin {@link HorizontalDirectionalBlock} adapter that centralizes the 1.21.1 {@code MapCodec}
 * stub as well as cross-version destroy, pick-block cloning, and plant-sustain signatures without
 * holding gameplay fields or state.
 */
public abstract class GTHorizontalDirectionalBlock extends HorizontalDirectionalBlock {

    protected GTHorizontalDirectionalBlock(Properties properties) {
        super(properties);
    }

//? if >=1.21.1 {
    /*// Satisfies 1.21.1 abstract codec() redeclaration; runtime registration uses block instances.
    @Override
    protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level,
            BlockPos pos, Player player) {
        ItemStack stack = onGetCloneItemStack(state, target, level, pos, player);
        return stack != null ? stack : super.getCloneItemStack(state, target, level, pos, player);
    }

    @Override
    public net.neoforged.neoforge.common.util.TriState canSustainPlant(
            BlockState state, BlockGetter level, BlockPos pos, Direction facing, BlockState plant) {
        PlantSustain.Result result = onCanSustainPlant(state, level, pos, facing, PlantSustain.query(plant));
        return result == null ? super.canSustainPlant(state, level, pos, facing, plant)
                : PlantSustain.toTriState(result);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        onPlayerWillDestroy(level, pos, state, player);
        return super.playerWillDestroy(level, pos, state, player);
    }
*///?} else {
    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        ItemStack stack = onGetCloneItemStack(state, null, level, pos, null);
        return stack != null ? stack : super.getCloneItemStack(level, pos, state);
    }

    @Override
    public boolean canSustainPlant(
            BlockState state, BlockGetter level, BlockPos pos, Direction facing,
            net.minecraftforge.common.IPlantable plant) {
        PlantSustain.Result result = onCanSustainPlant(
                state, level, pos, facing, PlantSustain.query(level, pos, facing, plant));
        if (result == null) {
            return super.canSustainPlant(state, level, pos, facing, plant);
        }
        return result == PlantSustain.Result.ALLOW
                || (result == PlantSustain.Result.DEFAULT
                        && super.canSustainPlant(state, level, pos, facing, plant));
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        onPlayerWillDestroy(level, pos, state, player);
        super.playerWillDestroy(level, pos, state, player);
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

    /** Returning non-null overrides plant sustain checks across 1.20.1 / 1.21.1. */
    @Nullable
    protected PlantSustain.Result onCanSustainPlant(
            BlockState state, BlockGetter level, BlockPos pos, Direction facing, PlantSustain.Query plant) {
        return null;
    }

    /** Hook invoked before {@code super.playerWillDestroy} across 1.20.1 / 1.21.1. */
    protected void onPlayerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {}
}
