package gregtech.content.cover;

import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.content.blockentity.machine.LargeCrucibleControllerBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.engine.multiblock.tracking.StructurePlan;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Host admission for covers: the port of GT6 {@code TileEntityBase04Covers.allowCovers(aSide)} and
 * {@code allowCover(aSide, aCover)}.
 *
 * <p>Host-intrinsic face and cover-type rules live on {@link CoveredBlockEntity} subclasses via
 * {@link CoveredBlockEntity#supportsCovers()}, {@link CoveredBlockEntity#allowCovers(Direction)},
 * and {@link CoveredBlockEntity#allowCover(Direction, ItemStack)}. This class composes those rules
 * with dynamic multiblock shell visibility and global cover-item restrictions (such as item
 * retrievers requiring ticking item pipes).</p>
 */
public final class CoverAdmission {
    private CoverAdmission() {}

    /** Physical slots survive formation. Only their effects, not pickup or persistence, depend on the shell. */
    public static ItemStack activeCover(PanelCoverHost host, Direction side) {
        var stack = host.getCover(side);
        return stack.isEmpty() || activeSide(host.coverOwner(), side) ? stack : ItemStack.EMPTY;
    }

    public static boolean activeSide(BlockEntity owner, Direction side) {
        return allowsStructureSide(owner, side, false);
    }

    private static boolean allowsStructureSide(BlockEntity owner, Direction side, boolean placing) {
        TrackedMultiblock machine;
        if (owner instanceof MultiblockPortBlockEntity part) machine = part.coverController();
        else if (owner instanceof TrackedMultiblock controller) machine = controller;
        else return true;

        if (machine == null) return !placing;
        return switch (StructurePlan.locate(machine, owner.getBlockPos().relative(side))) {
            // Loose parts and the large crucible already require formation for new attachments.
            case UNFORMED ->
                !placing
                        || !(owner instanceof MultiblockPortBlockEntity
                                || owner instanceof LargeCrucibleControllerBlockEntity);
            case INSIDE -> false;
            // Even the outer rim of the open crucible must stay clear at the top.
            // Note: CE intentionally allows outer-face covers (the bottom face) on the formed
            // large crucible controller; see docs/decisions/parity/large-crucible.md.
            case OUTSIDE -> !(machine instanceof LargeCrucibleControllerBlockEntity && side == Direction.UP);
        };
    }

    /** GT6 {@code allowCovers(aSide)} for one host face. */
    public static boolean allowCovers(BlockEntity owner, Direction side) {
        if (side == null || !(owner instanceof CoveredBlockEntity host) || !host.supportsCovers()) return false;
        if (!allowsStructureSide(owner, side, true)) return false;
        return host.allowCovers(side);
    }

    /** GT6 {@code allowCover(aSide, aCover)}: the host may additionally restrict the cover type. */
    public static boolean allowCover(BlockEntity owner, Direction side, ItemStack stack) {
        if (!allowCovers(owner, side)) return false;
        // CoverRetrieverItem: ticking item pipes only.
        if (CoverUtilityBehaviors.RETRIEVER_ITEM.equals(CoverItems.behavior(stack)))
            return owner instanceof PipeCoverHost pipe && pipe.supportsItemRetriever();
        return ((CoveredBlockEntity) owner).allowCover(side, stack);
    }

    /** GT6 {@code ICover.isDecorative}: texture, blank, warning, canvas and crafting covers. */
    public static boolean isDecorative(ItemStack stack) {
        String id = CoverItems.behavior(stack);
        return "material_plate_cover".equals(id)
                || "decorative_panel".equals(id)
                || "canvas_cover".equals(id)
                || CoverUtilityBehaviors.BLANK_COVER.equals(id)
                || CoverUtilityBehaviors.WARNING_COVER.equals(id)
                || CoverUtilityBehaviors.ASPHALT_PANEL.equals(id)
                || CoverUtilityBehaviors.CRAFTING_TABLE.equals(id);
    }

    /** True when at least one face accepts covers, e.g. for the targeting grid. */
    public static boolean allowAnyCover(BlockEntity owner) {
        if (owner == null) return false;
        for (Direction side : Direction.values()) if (allowCovers(owner, side)) return true;
        return false;
    }
}
