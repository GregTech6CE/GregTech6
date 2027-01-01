package gregtech.compat.dynamic.crafting;

import gregtech.compat.dynamic.CycleSpec;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable viewer-neutral description of one dynamic crafting recipe display.
 *
 * <p>Consumed by both EMI and JEI thin adapters and convertible to transient vanilla
 * {@code ShapedRecipe}/{@code ShapelessRecipe} instances via {@link SyntheticRecipeFactory}.</p>
 */
public record CraftingDisplaySpec(
        ResourceLocation id,
        String familyId,
        GridShape shape,
        List<SlotSpec> inputs,
        ItemStack output,
        List<ItemStack> indexOutputs,
        TransferPolicy transferPolicy,
        boolean allowBomTree,
        boolean exposeInOutputIndex,
        @Nullable CycleSpec cycle,
        @Nullable RemainderSpec remainder,
        @Nullable ResourceLocation requiredStaticSummaryId) {

    public CraftingDisplaySpec(
            ResourceLocation id,
            String familyId,
            GridShape shape,
            List<SlotSpec> inputs,
            ItemStack output,
            List<ItemStack> indexOutputs,
            TransferPolicy transferPolicy,
            boolean allowBomTree,
            boolean exposeInOutputIndex,
            @Nullable CycleSpec cycle,
            @Nullable RemainderSpec remainder) {
        this(
                id,
                familyId,
                shape,
                inputs,
                output,
                indexOutputs,
                transferPolicy,
                allowBomTree,
                exposeInOutputIndex,
                cycle,
                remainder,
                null);
    }

    public CraftingDisplaySpec {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(familyId, "familyId");
        if (familyId.isBlank()) {
            throw new IllegalArgumentException("familyId must not be blank");
        }
        Objects.requireNonNull(shape, "shape");
        inputs = List.copyOf(Objects.requireNonNull(inputs, "inputs"));
        Objects.requireNonNull(output, "output");
        indexOutputs = List.copyOf(indexOutputs);
        Objects.requireNonNull(transferPolicy, "transferPolicy");

        if (shape instanceof GridShape.Shaped) {
            if (inputs.size() != 9) {
                throw new IllegalArgumentException(
                        "Shaped CraftingDisplaySpec requires exactly 9 row-major input slots, got " + inputs.size());
            }
        } else if (shape instanceof GridShape.Shapeless shapeless) {
            if (inputs.size() != shapeless.slotCount()) {
                throw new IllegalArgumentException("Shapeless CraftingDisplaySpec expected " + shapeless.slotCount()
                        + " input slots, got " + inputs.size());
            }
        }

        int cycleArity = cycle instanceof CycleSpec.CorrelatedFrames correlated ? correlated.slotCount() : -1;
        for (int i = 0; i < inputs.size(); i++) {
            SlotSpec slot = Objects.requireNonNull(inputs.get(i), "input slot");
            if (slot instanceof SlotSpec.Cycled cycled) {
                if (cycle == null) {
                    throw new IllegalArgumentException(
                            "Slot " + i + " is SlotSpec.Cycled but CraftingDisplaySpec.cycle is null");
                }
                if (transferPolicy == TransferPolicy.FULL_CRAFTING_AND_PATTERN) {
                    throw new IllegalArgumentException(
                            "FULL_CRAFTING_AND_PATTERN spec must not contain SlotSpec.Cycled at slot " + i);
                }
                if (cycleArity > 0 && cycled.cycleSlotIndex() >= cycleArity) {
                    throw new IllegalArgumentException("Slot " + i + " references cycleSlotIndex "
                            + cycled.cycleSlotIndex() + " out of bounds for cycle arity " + cycleArity);
                }
            }
        }
    }

    /**
     * Hard BoM invariant: {@link TransferPolicy#DISPLAY_ONLY} and specs hidden from output indexing
     * never enter the EMI recipe tree.
     */
    public boolean effectiveSupportsRecipeTree() {
        return allowBomTree && transferPolicy == TransferPolicy.FULL_CRAFTING_AND_PATTERN && exposeInOutputIndex;
    }

    /** True when at least one input slot declares a crafting remainder. */
    public boolean hasRemainderSlots() {
        for (SlotSpec slot : inputs) {
            if (slot.returnsRemainder()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Output stacks exposed to viewer output indexes. Returns an empty list when
     * {@link #exposeInOutputIndex()} is {@code false}.
     */
    public List<ItemStack> effectiveIndexOutputs() {
        if (!exposeInOutputIndex) {
            return List.of();
        }
        return indexOutputs.isEmpty() ? List.of(output) : indexOutputs;
    }

    /** Returns a copy of this spec with {@code inputs} replaced, preserving all other fields. */
    public CraftingDisplaySpec withInputs(List<SlotSpec> inputs) {
        return new CraftingDisplaySpec(
                id,
                familyId,
                shape,
                inputs,
                output,
                indexOutputs,
                transferPolicy,
                allowBomTree,
                exposeInOutputIndex,
                cycle,
                remainder,
                requiredStaticSummaryId);
    }

    /**
     * Returns a copy of this spec with {@code requiredStaticSummaryId} replaced, preserving all
     * other fields.
     */
    public CraftingDisplaySpec withRequiredStaticSummaryId(@Nullable ResourceLocation requiredStaticSummaryId) {
        if (Objects.equals(this.requiredStaticSummaryId, requiredStaticSummaryId)) {
            return this;
        }
        return new CraftingDisplaySpec(
                id,
                familyId,
                shape,
                inputs,
                output,
                indexOutputs,
                transferPolicy,
                allowBomTree,
                exposeInOutputIndex,
                cycle,
                remainder,
                requiredStaticSummaryId);
    }
}
