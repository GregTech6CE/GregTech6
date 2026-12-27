package gregtech.compat.common.dynamic;

import java.util.List;
import java.util.Objects;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Viewer-neutral description of a single crafting input slot. */
public sealed interface SlotSpec
        permits SlotSpec.Empty, SlotSpec.Exact, SlotSpec.Tag, SlotSpec.Candidates, SlotSpec.Cycled {

    SlotSpec EMPTY = new Empty();

    /** Whether crafting this recipe may leave a remainder (such as a damaged tool or empty bucket) in this slot. */
    boolean returnsRemainder();

    default boolean isEmpty() {
        return false;
    }

    /** Unused grid cell. */
    record Empty() implements SlotSpec {
        @Override
        public boolean returnsRemainder() {
            return false;
        }

        @Override
        public boolean isEmpty() {
            return true;
        }
    }

    /** Fixed single item stack. */
    record Exact(ItemStack stack, boolean returnsRemainder) implements SlotSpec {
        public Exact {
            Objects.requireNonNull(stack, "stack");
        }

        public static Exact of(ItemStack stack) {
            return new Exact(stack, false);
        }

        public static Exact withRemainder(ItemStack stack) {
            return new Exact(stack, true);
        }
    }

    /** Item tag slot preserving tag identity for viewers and pattern encoders. */
    record Tag(TagKey<Item> tag, List<ItemStack> previewStacks, boolean returnsRemainder) implements SlotSpec {
        public Tag {
            Objects.requireNonNull(tag, "tag");
            previewStacks = previewStacks == null ? List.of() : List.copyOf(previewStacks);
        }
    }

    /** Uncorrelated set of equivalent candidate item stacks. */
    record Candidates(List<ItemStack> stacks, boolean returnsRemainder) implements SlotSpec {
        public Candidates {
            stacks = List.copyOf(Objects.requireNonNull(stacks, "stacks"));
        }
    }

    /**
     * Slot participating in synchronized {@link CycleSpec} playback. {@code indexStacks} provides
     * the static lookup/index representation when focus hooks are inactive.
     */
    record Cycled(int cycleSlotIndex, List<ItemStack> indexStacks, boolean returnsRemainder) implements SlotSpec {
        public Cycled {
            if (cycleSlotIndex < 0) {
                throw new IllegalArgumentException("cycleSlotIndex must be >= 0, got " + cycleSlotIndex);
            }
            indexStacks = indexStacks == null ? List.of() : List.copyOf(indexStacks);
        }
    }
}
