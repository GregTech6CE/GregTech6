package gregtech.content.blockentity.machine;

import gregtech.content.cover.CoverStore;
import gregtech.content.cover.CoverUtilityBehaviors.FilterAction;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.tool.PlungerTarget;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** Native cover storage and interaction used by both standard and timed recipe hosts. */
public interface RecipePanels extends PanelCoverHost.Controlled, CoverStore.Hooks, PlungerTarget {
    InteractionResult useMachineTool(Player player, InteractionHand hand, BlockHitResult hit);

    @Override
    default boolean canAdjustWith(ItemStack tool, boolean sneaking) {
        return !sneaking && MachineRecipeTools.action(this, tool) != null;
    }

    @Override
    default InteractionResult usePlunger(Player player, InteractionHand hand, BlockHitResult hit) {
        return useMachineTool(player, hand, hit);
    }

    @Override
    default boolean coverSupportsPossible() {
        return true;
    }

    @Override
    default boolean coverPossible(Direction side) {
        return coverState().possible();
    }

    boolean clickFilterCover(Direction side, ItemStack held);

    boolean configureFilterCover(Direction side, FilterAction action);
}
