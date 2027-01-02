package gregtech.content.cover;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** Test bridge to package-private cover-filter seams in {@link ComponentCoverAccess}. */
public final class ComponentCoverAccessTestAccess {
    private ComponentCoverAccessTestAccess() {}

    private static ComponentCoverAccess.CoverFilter filter(
            Predicate<ItemStack> permitsItem, Predicate<FluidAmount> permitsFluid) {
        return new ComponentCoverAccess.CoverFilter() {
            @Override
            public boolean permitsItem(PanelCoverHost host, Direction side, ItemStack stack) {
                return permitsItem.test(stack);
            }

            @Override
            public boolean permitsFluid(PanelCoverHost host, Direction side, FluidAmount stack) {
                return permitsFluid.test(stack);
            }
        };
    }

    public static boolean allowsFluid(
            PanelCoverHost host,
            Direction side,
            FluidAmount stack,
            boolean filling,
            Predicate<FluidAmount> permitsFluid) {
        return ComponentCoverAccess.allowsFluid(host, side, stack, filling, filter(item -> true, permitsFluid));
    }

    public static boolean allowsItem(
            PanelCoverHost host, Direction side, ItemStack stack, boolean inserting, Predicate<ItemStack> permitsItem) {
        return ComponentCoverAccess.allowsItem(host, side, stack, inserting, filter(permitsItem, fluid -> true));
    }

    public static GTFluidHandler fluids(
            PanelCoverHost host, Direction side, GTFluidHandler inner, Predicate<FluidAmount> permitsFluid) {
        return ComponentCoverAccess.fluids(host, side, inner, filter(item -> true, permitsFluid));
    }

    public static GTItemHandler items(
            PanelCoverHost host, Direction side, GTItemHandler inner, Predicate<ItemStack> permitsItem) {
        return ComponentCoverAccess.items(host, side, inner, filter(permitsItem, fluid -> true));
    }
}
