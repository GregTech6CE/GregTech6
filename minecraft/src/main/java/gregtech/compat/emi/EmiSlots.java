package gregtech.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.ViewerCycleClock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * Single factory for EMI multi-candidate ingredients and interactive slot widgets across GT6CE.
 *
 * <p>Routing all EMI recipe slots through this entry point guarantees consistent 1-second wall-clock
 * cycling, live-stack {@code A}/{@code R}/{@code U} interaction, accurate corner badges, accepts-list
 * tooltips, material-unit source navigation, and layout-fit scaling.</p>
 */
final class EmiSlots {
    private EmiSlots() {}

    /**
     * Wraps {@code stacks} into an {@link EmiIngredient} without allowing EMI to silently fold
     * multi-item lists into a static {@code TagEmiIngredient} or drop live {@code U} resolution.
     */
    static EmiIngredient candidates(List<EmiStack> stacks, long amount) {
        if (stacks == null || stacks.isEmpty()) {
            return EmiStack.EMPTY;
        }
        var nonEmpty = distinct(stacks);
        if (nonEmpty.isEmpty()) {
            return EmiStack.EMPTY;
        }
        if (nonEmpty.size() == 1) return counted(nonEmpty.get(0), amount);
        return new MachineEmiIngredient(nonEmpty, amount);
    }

    static List<EmiStack> distinct(List<EmiStack> stacks) {
        return EmiDynamicSupport.distinctNonEmpty(stacks, EmiStack::isEmpty, EmiSlots::visualKey);
    }

    /** EMI lookup comparisons can ignore data, and a fluid may expose a cheat-mode tank as its item. */
    static Object visualKey(EmiIngredient ingredient) {
        if (!(ingredient instanceof EmiStack stack)) return ingredient;
        if (stack.getKey() instanceof Fluid fluid) {
            var data = EmiBridge.isPlainFluid(stack)
                    ? null
                    : EmiBridge.toFluidAmount(fluid, 1, stack).dataKey();
            return new EmiDynamicSupport.VisualStackKey(fluid, data, stack.getAmount());
        }
        var item = stack.getItemStack();
        return item.isEmpty()
                ? new EmiDynamicSupport.VisualStackKey(stack.getKey(), stack, stack.getAmount())
                : EmiDynamicSupport.itemVisualKey(item, stack.getAmount());
    }

    static EmiStack counted(EmiStack stack, long amount) {
        return stack.copy().setAmount(stack.getAmount() * amount);
    }

    /** Converts non-empty {@link ItemStack}s into a single {@link EmiStack} or {@link MachineEmiIngredient}. */
    static EmiIngredient ofItemStacks(List<ItemStack> stacks) {
        if (stacks == null || stacks.isEmpty()) {
            return EmiStack.EMPTY;
        }
        var emiStacks = new ArrayList<EmiStack>(stacks.size());
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                emiStacks.add(EmiStack.of(stack));
            }
        }
        return candidates(emiStacks, 1);
    }

    /** Creates an interactive {@link SlotWidget} that preserves live-stack {@code A}/{@code R}/{@code U}. */
    static SlotWidget of(EmiIngredient ingredient, int x, int y) {
        if (ingredient instanceof MachineEmiIngredient || ingredient instanceof MaterialUnitEmiIngredient) {
            return new CyclingIngredientSlotWidget(ingredient, x, y);
        }
        return new SlotWidget(ingredient, x, y);
    }

    /** Creates a layout-fitted interactive slot for scaled machine recipe canvases. */
    static BaseEmiSlotWidget fitted(EmiIngredient ingredient, int x, int y, float scale, float offsetX) {
        return new CyclingIngredientSlotWidget(ingredient, x, y).fitted(scale, offsetX);
    }

    /** Creates a synchronized correlated-cycle slot driven by {@link CycleSpec}. */
    static SyncedCycleSlotWidget correlated(
            CycleSpec cycle, int recipeSeed, List<EmiIngredient> frames, boolean showAcceptsTooltip, int x, int y) {
        return new SyncedCycleSlotWidget(cycle, recipeSeed, frames, showAcceptsTooltip, x, y);
    }

    /** Creates a layout-fitted synchronized correlated-cycle slot for scaled machine canvases. */
    static SyncedCycleSlotWidget fittedCorrelated(
            CycleSpec cycle,
            int recipeSeed,
            List<EmiIngredient> frames,
            boolean showAcceptsTooltip,
            int x,
            int y,
            float scale,
            float offsetX) {
        return fittedCorrelated(
                cycle,
                recipeSeed,
                frames,
                showAcceptsTooltip,
                x,
                y,
                scale,
                offsetX,
                ViewerCycleClock.WALL_CLOCK_SECONDS);
    }

    /** Testable overload allowing deterministic clock injection for correlated machine slots. */
    static SyncedCycleSlotWidget fittedCorrelated(
            CycleSpec cycle,
            int recipeSeed,
            List<EmiIngredient> frames,
            boolean showAcceptsTooltip,
            int x,
            int y,
            float scale,
            float offsetX,
            LongSupplier clock) {
        var widget = new SyncedCycleSlotWidget(cycle, recipeSeed, frames, showAcceptsTooltip, x, y, clock);
        widget.fitted(scale, offsetX);
        return widget;
    }
}
