package gregtech.content.cover;

import gregtech.content.cover.CoverUtilityBehaviors.FilterAction;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** Native pipe host rules for cover admission, connections and player interaction. */
public interface PipeCoverHost extends CoverStore.Hooks {
    enum Family {
        ITEM(CoverUtilityBehaviors.FILTER_ITEM),
        FLUID(CoverUtilityBehaviors.PRESSURE_VALVE);

        private final String connectionBlockingCover;

        Family(String connectionBlockingCover) {
            this.connectionBlockingCover = connectionBlockingCover;
        }
    }

    Family pipeFamily();

    default boolean supportsPressureValve() {
        return false;
    }

    default boolean supportsItemRetriever() {
        return pipeFamily() == Family.ITEM && componentTicks();
    }

    /** A filter or valve on this face separates two pipes of its own family. */
    default boolean blocksPipeConnection(Direction side, String behavior) {
        Family family = pipeFamily();
        if (!family.connectionBlockingCover.equals(behavior)) return false;
        var owner = coverOwner();
        var level = owner.getLevel();
        if (level == null) return false;
        var neighbor = owner.getBlockPos().relative(side);
        return level.getBlockEntity(neighbor) instanceof PipeCoverHost pipe && pipe.pipeFamily() == family;
    }

    boolean supportsFilterCover(String behavior);

    default void wakeAfterFilterChange() {}

    @Override
    default boolean consumesTool(ItemStack tool) {
        return PanelCoverHost.blockConsumesTool(this, tool)
                || GTToolHelper.matchesTool(tool, GTToolType.CROWBAR)
                || GTToolHelper.isScrewdriver(tool)
                || GTToolHelper.isSoftHammer(tool)
                || GTToolHelper.isMagnifyingGlass(tool);
    }

    default void syncCovers() {
        var owner = coverOwner();
        owner.setChanged();
        var level = owner.getLevel();
        if (level != null) level.sendBlockUpdated(owner.getBlockPos(), owner.getBlockState(), owner.getBlockState(), 3);
    }

    default boolean clickFilterCover(Direction side, ItemStack held) {
        var level = coverOwner().getLevel();
        if (level == null || held == null || held.isEmpty()) return false;
        ItemStack cover = getCover(side);
        String behavior = CoverItems.behavior(cover);
        if (behavior == null || !supportsFilterCover(behavior)) return false;

        if (!CoverUtilityBehaviors.FILTER_FLUID.equals(behavior))
            return CoverUtilityBehaviors.clickItemFilter(cover, held, level, this::syncCovers);

        return CoverUtilityBehaviors.clickFluidFilter(
                cover, UtilityCoverInteraction.sample(held), level, this::syncCovers);
    }

    default boolean configureFilterCover(Direction side, FilterAction action) {
        ItemStack cover = getCover(side);
        String behavior = CoverItems.behavior(cover);
        if (behavior == null || !supportsFilterCover(behavior)) return false;
        var level = coverOwner().getLevel();
        if (level != null && level.isClientSide) return true;
        action.apply(cover);
        syncCovers();
        wakeAfterFilterChange();
        return true;
    }

    default InteractionResult usePipeCover(Player player, InteractionHand hand, BlockHitResult hit) {
        // Direct pipe removal historically returns the cover without the event's tool charge.
        if (!GTToolHelper.matchesTool(player.getItemInHand(hand), GTToolType.CROWBAR))
            return useCovers(player, hand, hit);
        var owner = coverOwner();
        var level = owner.getLevel();
        if (level == null) return InteractionResult.PASS;
        if (!player.mayBuild() || !level.mayInteract(player, owner.getBlockPos())) return InteractionResult.FAIL;
        var side = CoverPlacement.coverHit(player, hand, hit).getDirection();
        if (getCover(side).isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide) {
            var removed = removeCover(side);
            if (!removed.isEmpty() && !player.addItem(removed)) player.drop(removed, false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
