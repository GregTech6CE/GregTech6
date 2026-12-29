package gregtech.engine.multiblock.tracking;

import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.PartBindings;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/** One controller's transient bindings. Only the tracker decides when the shell is formed. */
public final class StructureLink {
    /** The part owns and pays for its condition. The controller only samples it. */
    public interface Condition {
        boolean satisfied();
    }

    private final TrackedMultiblock machine;
    private final PartBindings<BlockPos, MultiblockLayout.Role> bindings = new PartBindings<>();
    private List<Condition> conditions = List.of();

    public StructureLink(TrackedMultiblock machine) {
        this.machine = machine;
    }

    public boolean attach() {
        // Only a native onLoad may resume a still-current controller, never a query during unload.
        var tracker = StructureTracking.attach(machine);
        if (tracker != null && tracker.unloading()) {
            StructureWatchIndex.remove(tracker);
            tracker = StructureTracking.attach(machine);
        }
        return tracker != null;
    }

    public boolean formed() {
        return StructureTracking.query(machine);
    }

    /**
     * A complete match can still lose a claim. Per-cell controllers keep the other parts for tools
     * in that case, but neither policy permits formation until all claims succeed.
     */
    public boolean bind(PatternMatch match, ClaimPolicy policy) {
        return bind(match, policy, false);
    }

    /** Tank walls match by block ID, but each still needs a working port for formation. */
    public boolean bindIncludingPlain(PatternMatch match, ClaimPolicy policy) {
        return bind(match, policy, true);
    }

    private boolean bind(PatternMatch match, ClaimPolicy policy, boolean plainCells) {
        conditions = List.of();
        var controller = machine.trackedEntity();
        var level = controller.getLevel();
        if (level == null || level.isClientSide || controller.isRemoved()) return false;
        var owner = controller.getBlockPos();
        var parts = StructureClaims.matchedParts(match, plainCells);
        boolean missing = policy == ClaimPolicy.PER_CELL
                && parts.keySet().removeIf(pos -> StructureClaims.available(level, pos, owner) == null);
        // A replacement can have exactly the same role and binding, without a formed-bit edge.
        // Collect current instances during validation, even when the delta is UNCHANGED.
        var found = new ArrayList<Condition>();
        var result = StructureClaims.update(
                controller,
                bindings,
                parts,
                pos -> {
                    var port = StructureClaims.available(level, pos, owner);
                    if (port instanceof Condition condition) found.add(condition);
                    return port != null;
                },
                (pos, role) -> ((MultiblockPortBlockEntity) level.getBlockEntity(pos)).bind(owner, role),
                this::release);
        if (missing || result == StructureClaims.Result.FAILED) return false;
        conditions = List.copyOf(found);
        return true;
    }

    public void bindForTools(PatternMatch match) {
        bindForTools(match, false);
    }

    /** Tank walls and lightning rods may have ports even though their cells match by block ID. */
    public void bindForToolsIncludingPlain(PatternMatch match) {
        bindForTools(match, true);
    }

    private void bindForTools(PatternMatch match, boolean plainCells) {
        conditions = List.of();
        var controller = machine.trackedEntity();
        var level = controller.getLevel();
        if (level == null || level.isClientSide || controller.isRemoved()) return;
        StructureClaims.bindMatched(controller, bindings, match, plainCells, this::release);
    }

    public boolean conditionsMet() {
        for (var condition : conditions) if (!condition.satisfied()) return false;
        return true;
    }

    /** Invalidation and suspension close access without releasing ownership of the shell. */
    public void broken() {
        conditions = List.of();
    }

    public void releaseClaims() {
        broken();
        bindings.clear(this::release);
        StructureClaims.cleared(machine.trackedEntity());
    }

    private void release(BlockPos pos) {
        var controller = machine.trackedEntity();
        var level = controller.getLevel();
        if (level != null
                && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) instanceof MultiblockPortBlockEntity port)
            port.release(controller.getBlockPos());
    }

    public void unload() {
        broken();
        StructureTracking.onChunkUnloaded(machine);
    }

    public void remove() {
        broken();
        // Repeated removal of an old BE must not release a replacement's claims at the same position.
        if (machine.trackedEntity().isRemoved()) return;
        if (!StructureTracking.unloading(machine)) bindings.clear(this::release);
        StructureTracking.onRemoved(machine);
    }
}
