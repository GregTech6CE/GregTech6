package gregtech.compat.common.dynamic;

import gregtech.engine.fluid.FluidAmount;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Viewer-neutral focus query shared by EMI and JEI dynamic recipe lookups.
 *
 * <p>Represents either an output lookup (sources that produce a stack or fluid) or an input lookup
 * (uses that consume or catalyze one or more candidate stacks or a fluid).</p>
 */
public record FocusQuery(
        Role role, @Nullable ItemStack item, @Nullable FluidAmount fluid, List<ItemStack> candidateItems) {

    public enum Role {
        /** Lookup recipes that produce the focused stack or fluid. */
        OUTPUT,
        /** Lookup recipes that consume or catalyze the focused stack(s) or fluid. */
        INPUT
    }

    public FocusQuery {
        Objects.requireNonNull(role, "role");
        if (item != null && item.isEmpty()) {
            item = null;
        }
        if (fluid != null && fluid.isEmpty()) {
            fluid = null;
        }
        candidateItems = candidateItems == null ? List.of() : List.copyOf(candidateItems);
    }

    public static FocusQuery empty(Role role) {
        return new FocusQuery(role, null, null, List.of());
    }

    public static FocusQuery outputItem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return empty(Role.OUTPUT);
        }
        return new FocusQuery(Role.OUTPUT, stack, null, List.of(stack));
    }

    public static FocusQuery inputItem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return empty(Role.INPUT);
        }
        return new FocusQuery(Role.INPUT, stack, null, List.of(stack));
    }

    public static FocusQuery inputItems(@Nullable List<ItemStack> stacks) {
        if (stacks == null || stacks.isEmpty()) {
            return empty(Role.INPUT);
        }
        var filtered = new ArrayList<ItemStack>(stacks.size());
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                filtered.add(stack);
            }
        }
        if (filtered.isEmpty()) {
            return empty(Role.INPUT);
        }
        return new FocusQuery(Role.INPUT, filtered.get(0), null, filtered);
    }

    public static FocusQuery outputFluid(@Nullable FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) {
            return empty(Role.OUTPUT);
        }
        return new FocusQuery(Role.OUTPUT, null, fluid, List.of());
    }

    public static FocusQuery inputFluid(@Nullable FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) {
            return empty(Role.INPUT);
        }
        return new FocusQuery(Role.INPUT, null, fluid, List.of());
    }

    public boolean isOutput() {
        return role == Role.OUTPUT;
    }

    public boolean isInput() {
        return role == Role.INPUT;
    }

    public boolean isItem() {
        return item != null && !item.isEmpty();
    }

    public boolean isFluid() {
        return fluid != null && !fluid.isEmpty();
    }

    public boolean isEmpty() {
        return !isItem() && !isFluid() && candidateItems.isEmpty();
    }
}
