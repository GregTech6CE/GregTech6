package gregtech.engine.stack;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
//?}

/**
 * Item/fluid stack identity across the two nodes.
 *
 * <p>1.20.1 keeps data in an item tag and compares it with {@code isSameItemSameTags} /
 * {@code isFluidEqual}; 1.21.1 keeps it in data components and compares whole stacks. Call sites in
 * the shared machine component read as one predicate instead of a Stonecutter branch.</p>
 */
public final class StackCompat {
    private StackCompat() {}

    /** Same item and same data: the pair a recipe output may merge into. */
    public static boolean sameItem(ItemStack first, ItemStack second) {
//? if >=1.21.1 {
        /*return ItemStack.isSameItemSameComponents(first, second);
*///?} else {
        return ItemStack.isSameItemSameTags(first, second);
//?}
    }

    /**
     * Whether {@code into} may absorb {@code from} in an item handler. 1.20.1 asks the item-handler
     * helper (item, share tags and stackability); 1.21.1 compares whole component stacks.
     */
    public static boolean mergeable(ItemStack into, ItemStack from) {
//? if >=1.21.1 {
        /*return ItemStack.isSameItemSameComponents(into, from);
*///?} else {
        return net.minecraftforge.items.ItemHandlerHelper.canItemStacksStack(into, from);
//?}
    }

    /** Same fluid and same data: the pair two tanks may share. */
    public static boolean sameFluid(FluidStack first, FluidStack second) {
//? if >=1.21.1 {
        /*return FluidStack.isSameFluidSameComponents(first, second);
*///?} else {
        return first.isFluidEqual(second);
//?}
    }

    /** The fluid a container item holds, or an empty stack. */
    public static FluidStack fluidContained(ItemStack stack) {
        return FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
    }

    /** The stack's fluid handler, or null when it carries none. */
    public static IFluidHandlerItem fluidHandler(ItemStack stack) {
//? if >=1.21.1 {
/*        return FluidUtil.getFluidHandler(stack).orElse(null);
*///?} else {
        return FluidUtil.getFluidHandler(stack).resolve().orElse(null);
//?}
    }

    /** The stack's fluid handler; throws when the stack carries none. */
    public static IFluidHandlerItem fluidHandlerOrThrow(ItemStack stack) {
        var handler = fluidHandler(stack);
        if (handler == null) throw new java.util.NoSuchElementException();
        return handler;
    }

    /** Capacity of the stack's first fluid tank, or 1 when the stack carries no fluid handler. */
    public static int fluidCapacity(ItemStack stack) {
        var handler = fluidHandler(stack);
        return handler == null ? 1 : handler.getTankCapacity(0);
    }

    /** Copies {@code stack} onto {@code target} with {@code count}, preserving components / NBT data. */
    public static ItemStack transmuteCopy(ItemStack stack, ItemLike target, int count) {
//? if >=1.21.1 {
        /*return stack.transmuteCopy(target, count);
*///?} else {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack next = new ItemStack(target, count);
        StackData.copyAll(stack, next);
        return next;
//?}
    }

    /** Copies {@code stack} onto {@code target} keeping the same count and components / NBT data. */
    public static ItemStack transmuteCopy(ItemStack stack, ItemLike target) {
        return transmuteCopy(stack, target, stack.getCount());
    }
}
