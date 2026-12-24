package gregtech.content.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * Thin {@link RotatedPillarBlock} adapter that absorbs 1.20.1 / 1.21.1 interaction signatures
 * without holding gameplay fields or state.
 */
public abstract class GTRotatedPillarBlock extends RotatedPillarBlock {

    protected GTRotatedPillarBlock(Properties properties) {
        super(properties);
    }

//? if >=1.21.1 {
    /*@Override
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

    // Direct interaction entrypoint matching 1.20.1 BlockBehaviour#use for cross-version callers.
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult result = useBlock(state, level, pos, player, hand, hit);
        return result == null ? InteractionResult.PASS : result;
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
}
