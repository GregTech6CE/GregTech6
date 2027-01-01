package gregtech.engine.multiblock.tracking;

import gregtech.content.multiblock.LargeMachineLayouts;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.BlockPos;

/** Read-only projection of the runtime pattern. Preview and tools never own another geometry. */
public final class StructurePlan {
    private StructurePlan() {}

    public record Cell(BlockPos offset, LargeMachineLayouts.Cell specification, CompiledPattern.Matcher matcher) {}

    public enum Location {
        UNFORMED,
        INSIDE,
        OUTSIDE
    }

    /** Include the controller and required air, but never the unbuilt repeat layer watched for expansion. */
    public static Location locate(TrackedMultiblock machine, BlockPos pos) {
        var entity = machine.trackedEntity();
        if (entity.getLevel() != null && entity.getLevel().isClientSide) return ClientFormedSync.locate(machine, pos);
        var tracker = StructureTracking.tracker(entity);
        if (tracker == null || !tracker.formed()) return Location.UNFORMED;
        return tracker.containsFormedCell(pos) ? Location.INSIDE : Location.OUTSIDE;
    }

    /** Reuse the live controller's compiled definition without evaluating or forming a structure. */
    public static CompiledPattern compile(TrackedMultiblock machine) {
        var entity = machine.trackedEntity();
        var front = LayoutStructures.facing(entity);
        var tracker = StructureTracking.tracker(entity);
        if (tracker != null
                && tracker.pattern() != null
                && tracker.patternFront() == front
                && tracker.patternEpoch() == StructureEpoch.get()) return tracker.pattern();
        return machine.structureDefinition() instanceof StructureDefinition.Declarative definition
                ? definition.compile(front)
                : null;
    }

    /** Minimum valid repeat counts; optional extensions are left to the player. */
    public static List<Cell> minimum(CompiledPattern pattern) {
        return expand(pattern, group -> pattern.groupMinimum(group));
    }

    /** Include one example of optional extensions, such as a lightning rod, in the viewer and bill of materials. */
    public static List<Cell> preview(CompiledPattern pattern) {
        return expand(pattern, group -> Math.max(1, pattern.groupMinimum(group)));
    }

    static List<Cell> matched(CompiledPattern pattern, int[] layers) {
        return expand(pattern, group -> group < layers.length ? layers[group] : pattern.groupMinimum(group));
    }

    private static List<Cell> expand(CompiledPattern pattern, IntUnaryOperator copiesForGroup) {
        if (pattern == null) return List.of();
        var cells = new ArrayList<Cell>();
        for (int i = 0; i < pattern.fixedCount(); i++)
            cells.add(new Cell(
                    new BlockPos(pattern.dx(i), pattern.dy(i), pattern.dz(i)),
                    pattern.declaredCell(i),
                    pattern.air(i) ? null : pattern.matcher(i)));
        for (int group = 0; group < pattern.groupCount(); group++) {
            int first = pattern.groupFirstCell(group);
            int copies = copiesForGroup.applyAsInt(group);
            for (int copy = 0; copy < copies; copy++)
                for (int i = first; i < first + pattern.groupCellCount(group); i++)
                    cells.add(new Cell(
                            new BlockPos(pattern.repeatDx(i), pattern.repeatDy(i, copy), pattern.repeatDz(i)),
                            pattern.declaredRepeatCell(i),
                            pattern.repeatAir(i) ? null : pattern.repeatMatcher(i)));
        }
        return List.copyOf(cells);
    }
}
