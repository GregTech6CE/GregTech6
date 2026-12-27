package gregtech.compat.common.dynamic.families;

import gregtech.bridge.platform.Mc;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Shared helpers for tool-crafting {@code DynamicRecipeFamily} implementations. */
final class ToolFamilySupport {
    private ToolFamilySupport() {}

    /**
     * Returns the focused item stack when {@code query} targets a single concrete item (rejecting
     * empty queries, fluid queries, and multi-item tag/ingredient focuses), or {@code null}.
     */
    static @Nullable ItemStack singleItemFocus(@Nullable FocusQuery query) {
        if (query == null || !query.isItem()) return null;
        ItemStack focus = query.item();
        for (var candidate : query.candidateItems()) {
            if (!candidate.isEmpty() && candidate.getItem() != focus.getItem()) return null;
        }
        return focus;
    }

    /** Builds a synthetic viewer recipe id with EMI's leading-slash convention. */
    static ResourceLocation syntheticId(String path) {
        return Mc.gregtechId(path.startsWith("/") ? path : "/" + path);
    }

    /** Copies all non-empty stacks from {@code stacks}. */
    static List<ItemStack> copyNonEmpty(List<ItemStack> stacks) {
        var copies = new ArrayList<ItemStack>(stacks.size());
        for (var stack : stacks) {
            if (!stack.isEmpty()) copies.add(stack.copy());
        }
        return copies;
    }

    /** Converts explicit item candidates into an empty, exact, or multi-candidate {@link SlotSpec}. */
    static SlotSpec slotOf(List<ItemStack> options, boolean returnsRemainder) {
        var copies = copyNonEmpty(options);
        if (copies.isEmpty()) return SlotSpec.EMPTY;
        return copies.size() == 1
                ? new SlotSpec.Exact(copies.get(0), returnsRemainder)
                : new SlotSpec.Candidates(copies, returnsRemainder);
    }

    /** Allocates a 9-cell row-major shaped grid pre-filled with {@link SlotSpec#EMPTY}. */
    static ArrayList<SlotSpec> nineGrid() {
        return GridShape.emptyNineGrid(SlotSpec.EMPTY);
    }

    /**
     * Narrows non-cycled multi-candidate slots containing {@code focusItem} (e.g. dyes, handle
     * sticks, or tool catalysts) to an exact slot so both JEI and EMI display the queried item
     * instead of cycling unrelated alternatives.
     */
    static CraftingDisplaySpec pinFocusedSlot(CraftingDisplaySpec spec, Item focusItem) {
        List<SlotSpec> inputs = spec.inputs();
        List<SlotSpec> pinned = null;
        for (int i = 0; i < inputs.size(); i++) {
            SlotSpec slot = inputs.get(i);
            if (!(slot instanceof SlotSpec.Candidates candidates)
                    || candidates.stacks().size() <= 1) {
                continue;
            }
            ItemStack match = null;
            for (ItemStack candidate : candidates.stacks()) {
                if (candidate.is(focusItem)) {
                    match = candidate;
                    break;
                }
            }
            if (match == null) continue;
            if (pinned == null) pinned = new ArrayList<>(inputs);
            pinned.set(i, new SlotSpec.Exact(match.copy(), candidates.returnsRemainder()));
        }
        if (pinned == null) return spec;
        return new CraftingDisplaySpec(
                spec.id(),
                spec.familyId(),
                spec.shape(),
                List.copyOf(pinned),
                spec.output(),
                spec.indexOutputs(),
                spec.transferPolicy(),
                spec.allowBomTree(),
                spec.exposeInOutputIndex(),
                spec.cycle(),
                spec.remainder());
    }
}
