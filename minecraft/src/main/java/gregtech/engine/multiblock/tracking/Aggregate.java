package gregtech.engine.multiblock.tracking;

import gregtech.api.multiblock.StructureConstraint;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import java.util.Objects;
import net.minecraft.world.level.block.Block;

/**
 * A constraint over the cells of one compiled pattern. Implementations only read the cached choices,
 * so checking an aggregate never reads the world.
 */
public sealed interface Aggregate permits Aggregate.Count, Aggregate.SameBlock {
    CellSelector selector();

    StructureConstraint.Selection selection();

    /** Canonical selection syntax derived directly from {@link #selection()} for detached diagnostic records. */
    default String description() {
        return StructureConstraints.describeSelection(selection());
    }

    boolean satisfied(Cells cells);

    /** Committed, matched cells of a pattern in layout order. Fixed cells come first, then repeat copies. */
    interface Cells {
        int size();

        int choice(int index);

        int part(int index);

        String plain(int index);

        Role role(int index);

        Block block(int index);
    }

    @FunctionalInterface
    interface CellSelector {
        boolean selects(int part, String plain, Role role);
    }

    static CellSelector plain(String plain) {
        return (candidate, candidatePlain, role) -> plain.equals(candidatePlain);
    }

    static CellSelector all() {
        return (candidate, plain, role) -> true;
    }

    /** A count of selected matched cells, bounded inclusively. {@code max < 0} means no upper bound. */
    record Count(CellSelector selector, int min, int max, StructureConstraint.Selection selection)
            implements Aggregate {
        public Count {
            if (selector == null) selector = all();
            Objects.requireNonNull(selection, "Aggregate selection must not be null");
            if (min < 0) throw new IllegalArgumentException("Aggregate minimum must be zero or positive");
            if (max >= 0 && max < min) throw new IllegalArgumentException("Aggregate maximum is below its minimum");
        }

        @Override
        public boolean satisfied(Cells cells) {
            int count = 0;
            for (int index = 0; index < cells.size(); index++) {
                if (cells.choice(index) < 0) continue;
                if (selector.selects(cells.part(index), cells.plain(index), cells.role(index))) count++;
            }
            return count >= min && (max < 0 || count <= max);
        }
    }

    /** Every selected matched cell must agree on one block identity. */
    record SameBlock(CellSelector selector, StructureConstraint.Selection selection) implements Aggregate {
        public SameBlock {
            if (selector == null) selector = all();
            Objects.requireNonNull(selection, "Aggregate selection must not be null");
        }

        @Override
        public boolean satisfied(Cells cells) {
            Block first = null;
            for (int index = 0; index < cells.size(); index++) {
                if (cells.choice(index) < 0) continue;
                if (!selector.selects(cells.part(index), cells.plain(index), cells.role(index))) continue;
                Block block = cells.block(index);
                if (block == null) return false;
                if (first == null) first = block;
                else if (first != block) return false;
            }
            return true;
        }
    }
}
