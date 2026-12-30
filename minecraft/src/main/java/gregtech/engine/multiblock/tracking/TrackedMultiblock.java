package gregtech.engine.multiblock.tracking;

import gregtech.content.multiblock.LargeMachineLayouts;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A controller that can answer {@code isStructureOk} from a tracker instead of scanning. */
public interface TrackedMultiblock {
    /**
     * One full scan of the structure. Only families still on the scan path implement this; migrated
     * families claim through {@link #applyStructure(PatternMatch)} and never call it.
     */
    default boolean scanStructure() {
        throw new UnsupportedOperationException(getClass().getName() + " has no full structure scan");
    }

    default StructureDefinition structureDefinition() {
        return gregtech.content.registry.MultiblockRegistration.definition(this);
    }

    default BlockEntity trackedEntity() {
        return (BlockEntity) this;
    }

    /** Local work state only. Suspension can reach this callback while the chunk is being saved. */
    default void structureFormedChanged(boolean formed) {}

    /** Publish block state or client updates only for a live controller, never during suspension. */
    default void publishStructureState(boolean formed) {}

    /** The structure just became formed: build caches here instead of walking them every tick. */
    default void onStructureFormed() {}

    /** The formed bit just fell: drop the caches built in {@link #onStructureFormed()}. */
    default void onStructureBroken() {}

    /** Resolves a declared part design without rescanning or changing the structure's ports. */
    default int structureDesign(LargeMachineLayouts.Cell cell, net.minecraft.core.BlockPos pos) {
        return cell.design();
    }

    /** Part acceptance beyond block identity, as the full scan body applies it. */
    default boolean acceptsTrackedPart(LargeMachineLayouts.Cell cell, Block expected, Block actual) {
        return expected == actual;
    }

    /** Claim a complete incremental match. Controllers that do not override fall back to a full scan. */
    default boolean applyStructure(PatternMatch match) {
        return scanStructure();
    }

    /** A failed incremental match: release what the controller bound for the previous one. */
    default void releaseStructureClaims() {}

    /** An incomplete match. Families with partial tool bindings can retain the matched cells. */
    default void applyIncompleteStructure(PatternMatch match) {
        releaseStructureClaims();
    }

    /** Controller-specific checks that read the world once per evaluation, such as part counts. */
    default boolean structurePartsValid() {
        return true;
    }
}
