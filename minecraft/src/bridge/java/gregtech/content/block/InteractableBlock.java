package gregtech.content.block;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Cross-version block right-click capability dispatched from {@code BlockBehaviourHooksMixin}
 * without duplicating {@code use}/{@code useItemOn}/{@code useWithoutItem} across block subclasses.
 */
public interface InteractableBlock {

    /**
     * Handles block right-click interaction across 1.20.1 / 1.21.1.
     *
     * <p>Returning {@code null} delegates back to vanilla {@code BlockBehaviour} defaults so
     * non-interactive paths preserve {@code PASS_TO_DEFAULT_BLOCK_INTERACTION} on 1.21.1.</p>
     */
    @Nullable
    InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit);
}
