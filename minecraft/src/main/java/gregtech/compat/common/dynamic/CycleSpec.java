package gregtech.compat.common.dynamic;

import java.util.List;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;

/**
 * Declarative synchronized cycling specification shared by EMI and JEI display widgets.
 *
 * <p>All correlated input slots and the output slot derive their current frame from the same
 * deterministic frame index so multi-slot previews never drift out of sync.</p>
 */
public sealed interface CycleSpec permits CycleSpec.CorrelatedFrames {
    enum Mode {
        /** Advances strictly in frame order (0, 1, 2, ...) from step 0. */
        SEQUENTIAL,
        /** Advances deterministically from an unsigned offset derived from {@code recipeSeed}. */
        ROTATING
    }

    int frameCount();

    Mode mode();

    /**
     * Computes the synchronized frame index for a fixed {@code recipeSeed} and monotonic time step.
     * Handles negative seeds and arbitrary {@code long} steps without signed overflow.
     */
    default int frameIndex(int recipeSeed, long step) {
        int count = frameCount();
        if (count <= 1) {
            return 0;
        }
        long stepMod = Math.floorMod(step, (long) count);
        if (mode() == Mode.SEQUENTIAL) {
            return (int) stepMod;
        }
        long seedMod = Math.floorMod(Integer.toUnsignedLong(recipeSeed), (long) count);
        return (int) ((seedMod + stepMod) % count);
    }

    /**
     * Sequence of synchronized frames pairing each cycled input column with the matching output
     * stack. All frames in a sequence share the same input column arity.
     */
    record CorrelatedFrames(Mode mode, List<Frame> frames) implements CycleSpec {
        public record Frame(List<ItemStack> inputs, ItemStack output) {
            public Frame {
                inputs = List.copyOf(Objects.requireNonNull(inputs, "inputs"));
                Objects.requireNonNull(output, "output");
            }

            public ItemStack inputAt(int cycleSlotIndex) {
                return inputs.get(cycleSlotIndex);
            }
        }

        public CorrelatedFrames {
            Objects.requireNonNull(mode, "mode");
            frames = List.copyOf(Objects.requireNonNull(frames, "frames"));
            if (!frames.isEmpty()) {
                int arity = frames.get(0).inputs().size();
                for (int i = 1; i < frames.size(); i++) {
                    int current = frames.get(i).inputs().size();
                    if (current != arity) {
                        throw new IllegalArgumentException("Inconsistent CycleSpec frame input size at index " + i
                                + ": expected " + arity + ", got " + current);
                    }
                }
            }
        }

        @Override
        public int frameCount() {
            return frames.size();
        }

        public int slotCount() {
            return frames.isEmpty() ? 0 : frames.get(0).inputs().size();
        }

        public Frame frame(int recipeSeed, long step) {
            if (frames.isEmpty()) {
                throw new IllegalStateException("CycleSpec contains no frames");
            }
            return frames.get(frameIndex(recipeSeed, step));
        }
    }
}
