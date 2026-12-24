package gregtech.content.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Thin {@link Block} adapter that absorbs 1.20.1 / 1.21.1 interaction and tooltip signature
 * differences without holding gameplay fields or state.
 */
public class GTBlock extends Block {

    public GTBlock(Properties properties) {
        super(properties);
    }

//? if >=1.21.1 {
    /*static net.minecraft.world.ItemInteractionResult toItemResult(InteractionResult result) {
        return switch (result) {
            case SUCCESS, SUCCESS_NO_ITEM_USED -> net.minecraft.world.ItemInteractionResult.SUCCESS;
            case CONSUME -> net.minecraft.world.ItemInteractionResult.CONSUME;
            case CONSUME_PARTIAL -> net.minecraft.world.ItemInteractionResult.CONSUME_PARTIAL;
            case FAIL -> net.minecraft.world.ItemInteractionResult.FAIL;
            case PASS -> net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        };
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult result = useBlock(state, level, pos, player, hand, hit);
        return result == null ? super.useItemOn(stack, state, level, pos, player, hand, hit)
                : GTBlock.toItemResult(result);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        InteractionResult result = useBlock(state, level, pos, player, InteractionHand.MAIN_HAND, hit);
        return result == null ? super.useWithoutItem(state, level, pos, player, hit) : result;
    }
*///?} else {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult result = useBlock(state, level, pos, player, hand, hit);
        return result == null ? super.use(state, level, pos, player, hand, hit) : result;
    }
//?}

    /**
     * Handles block right-click interaction across 1.20.1 / 1.21.1.
     *
     * <p>Returning {@code null} delegates back to vanilla {@code BlockBehaviour} defaults so
     * non-interactive subclasses preserve {@code PASS_TO_DEFAULT_BLOCK_INTERACTION} on 1.21.1.</p>
     */
    @Nullable
    protected InteractionResult useBlock(BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        return null;
    }

//? if >=1.21.1 {
    /*@Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
            List<Component> tooltip, TooltipFlag flag) {
        appendTooltip(stack, context.level(), context.registries(), tooltip, flag);
    }
*///?} else {
    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level,
            List<Component> tooltip, TooltipFlag flag) {
        appendTooltip(stack, level, null, tooltip, flag);
    }
//?}

    /** Appends block tooltip lines when registry lookup access may also be required on 1.21.1. */
    protected void appendTooltip(ItemStack stack, @Nullable BlockGetter level,
            @Nullable HolderLookup.Provider registries, List<Component> tooltip, TooltipFlag flag) {
        appendTooltip(stack, level, tooltip, flag);
    }

    /** Appends block tooltip lines across 1.20.1 / 1.21.1. */
    protected void appendTooltip(ItemStack stack, @Nullable BlockGetter level,
            List<Component> tooltip, TooltipFlag flag) {
    }

//? if >=1.21.1 {
    /*@Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        onPlayerWillDestroy(level, pos, state, player);
        return super.playerWillDestroy(level, pos, state, player);
    }
*///?} else {
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        onPlayerWillDestroy(level, pos, state, player);
        super.playerWillDestroy(level, pos, state, player);
    }
//?}

    /** Runs before vanilla {@code playerWillDestroy} handling across 1.20.1 / 1.21.1. */
    protected void onPlayerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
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
        gregtech.content.worldgen.OreHarvest harvest = gregtech.content.worldgen.OreHarvest.from(level, tool);
        return onGetExpDrop(state, level, level.getRandom(), pos, harvest.fortune(), harvest.silkTouch() ? 1 : 0);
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
    protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
        Boolean custom = onIsPathfindable(state, null, null, type);
        return custom != null ? custom : super.isPathfindable(state, type);
    }
*///?} else {
    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos,
            net.minecraft.world.level.pathfinder.PathComputationType type) {
        Boolean custom = onIsPathfindable(state, level, pos, type);
        return custom != null ? custom : super.isPathfindable(state, level, pos, type);
    }
//?}

    /** Returning non-null overrides vanilla pathfindability across 1.20.1 / 1.21.1. */
    @Nullable
    protected Boolean onIsPathfindable(BlockState state, @Nullable BlockGetter level,
            @Nullable BlockPos pos, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return null;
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
}
