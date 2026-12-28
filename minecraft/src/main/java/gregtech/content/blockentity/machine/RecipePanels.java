package gregtech.content.blockentity.machine;

import gregtech.content.cover.CoverStore;
import gregtech.content.cover.CoverUtilityBehaviors.FilterAction;
import gregtech.content.cover.PanelCoverHost;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** Native cover storage and interaction used by both standard and timed recipe hosts. */
public interface RecipePanels extends PanelCoverHost.Controlled, CoverStore.Hooks {
    InteractionResult useMachineTool(Player player, InteractionHand hand, BlockHitResult hit);

    @Override
    default boolean coverSupportsPossible() {
        return true;
    }

    @Override
    default boolean coverPossible(Direction side) {
        return coverState().possible();
    }

    boolean configureControlCover(Direction side, boolean cutter);

    boolean clickFilterCover(Direction side, ItemStack held);

    boolean configureFilterCover(Direction side, FilterAction action);
}
