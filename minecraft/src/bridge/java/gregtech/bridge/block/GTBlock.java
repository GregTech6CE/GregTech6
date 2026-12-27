package gregtech.bridge.block;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.HitResult;

/**
 * Thin {@link Block} adapter that absorbs 1.20.1 / 1.21.1 destroy, pathfindability,
 * loader-extension clone-item, experience drop, and plant-sustain signature differences without
 * holding gameplay fields or state.
 */
public class GTBlock extends Block {

    public GTBlock(Properties properties) {
        super(properties);
    }

//? if >=1.21.1 {
    /*@Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level,
            BlockPos pos, Player player) {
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

//? if >=1.21.1 {
    /*@Override
    public int getExpDrop(BlockState state, net.minecraft.world.level.LevelAccessor level, BlockPos pos,
            @Nullable net.minecraft.world.level.block.entity.BlockEntity blockEntity,
            @Nullable net.minecraft.world.entity.Entity breaker, ItemStack tool) {
        int fortune = 0;
        int silk = 0;
        if (tool != null && !tool.isEmpty()) {
            fortune = gregtech.bridge.stack.EnchantmentCompat.fortune(tool, level);
            silk = gregtech.bridge.stack.EnchantmentCompat.silkTouch(tool, level) > 0 ? 1 : 0;
        }
        return onGetExpDrop(state, level, level.getRandom(), pos, fortune, silk);
    }
*///?} else {
    @Override
    public int getExpDrop(BlockState state, LevelReader level, RandomSource random, BlockPos pos,
            int fortuneLevel, int silkTouchLevel) {
        return onGetExpDrop(state, level, random, pos, fortuneLevel, silkTouchLevel);
    }
//?}

    /** Returns experience dropped when this block is mined across 1.20.1 / 1.21.1. */
    protected int onGetExpDrop(BlockState state, LevelReader level, RandomSource random, BlockPos pos,
            int fortuneLevel, int silkTouchLevel) {
        return 0;
    }

//? if >=1.21.1 {
    /*@Override
    public net.neoforged.neoforge.common.util.TriState canSustainPlant(
            BlockState state, BlockGetter level, BlockPos pos, Direction facing, BlockState plant) {
        PlantSustain.Result result = onCanSustainPlant(state, level, pos, facing, PlantSustain.query(plant));
        return result == null ? super.canSustainPlant(state, level, pos, facing, plant)
                : PlantSustain.toTriState(result);
    }
*///?} else {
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
//?}

    /** Returning non-null overrides plant sustain checks across 1.20.1 / 1.21.1. */
    @Nullable
    protected PlantSustain.Result onCanSustainPlant(
            BlockState state, BlockGetter level, BlockPos pos, Direction facing, PlantSustain.Query plant) {
        return null;
    }

//? if >=1.21.1 {
    /*@Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        onPlayerWillDestroy(level, pos, state, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        Boolean custom = onIsPathfindable(state, null, null, type);
        return custom != null ? custom : super.isPathfindable(state, type);
    }
*///?} else {
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        onPlayerWillDestroy(level, pos, state, player);
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public boolean isPathfindable(
            BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        Boolean custom = onIsPathfindable(state, level, pos, type);
        return custom != null ? custom : super.isPathfindable(state, level, pos, type);
    }
//?}

    /** Hook invoked before {@code super.playerWillDestroy} across 1.20.1 / 1.21.1. */
    protected void onPlayerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {}

    /** Returning non-null overrides vanilla pathfindability across 1.20.1 / 1.21.1. */
    @Nullable
    protected Boolean onIsPathfindable(
            BlockState state, @Nullable BlockGetter level, @Nullable BlockPos pos, PathComputationType type) {
        return null;
    }
}
