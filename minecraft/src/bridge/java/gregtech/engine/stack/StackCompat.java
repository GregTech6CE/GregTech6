package gregtech.engine.stack;

import gregtech.engine.fluid.FluidAdapters;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.GTFluidHandlerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;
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

    /** Stable hash matching {@link ItemStack#matches(ItemStack, ItemStack)} across 1.20.1 / 1.21.1. */
    public static int hashItem(ItemStack stack) {
//? if >=1.21.1 {
        /*int hash = ItemStack.hashItemAndComponents(stack);
        return 31 * hash + stack.getCount();
*///?} else {
        return java.util.Objects.hash(stack.getItem(), stack.getCount(), stack.getTag());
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

    /** Default per-slot item limit matching the active node's {@code ItemStackHandler} default. */
    public static int defaultSlotLimit() {
//? if >=1.21.1 {
        /*return net.minecraft.world.item.Item.ABSOLUTE_MAX_STACK_SIZE;
*///?} else {
        return 64;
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

    /** Same fluid and same data: the pair two tanks may share. */
    public static boolean sameFluid(@Nullable FluidAmount first, @Nullable FluidAmount second) {
        return first != null && first.sameFluid(second);
    }

    /** The fluid a container item holds as a {@link FluidAmount}, or {@link FluidAmount#EMPTY}. */
    public static FluidAmount fluidAmountContained(ItemStack stack) {
        return FluidCompat.fromNative(fluidContained(stack));
    }

    /** The stack's version-neutral fluid handler, or {@code null} when it carries none. */
    public static @Nullable GTFluidHandlerItem gtFluidHandler(ItemStack stack) {
        return FluidAdapters.fromNativeItem(fluidHandler(stack));
    }

    /** The stack's version-neutral fluid handler; throws when the stack carries none. */
    public static GTFluidHandlerItem gtFluidHandlerOrThrow(ItemStack stack) {
        var handler = gtFluidHandler(stack);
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

//? if >=1.21.1 {
    /*public static int mapId(ItemStack stack) {
        if (!stack.is(net.minecraft.world.item.Items.FILLED_MAP)) return -1;
        var id = stack.get(net.minecraft.core.component.DataComponents.MAP_ID);
        return id == null ? -1 : id.id();
    }

    public static ItemStack filledMap(int id) {
        if (id < 0) return ItemStack.EMPTY;
        var map = new ItemStack(net.minecraft.world.item.Items.FILLED_MAP);
        map.set(net.minecraft.core.component.DataComponents.MAP_ID,
                new net.minecraft.world.level.saveddata.maps.MapId(id));
        return map;
    }

    public static void setMaxStackSize(ItemStack stack, int size) {
        stack.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, size);
    }

    public static int maxStackSizeOr(ItemStack stack, int fallback) {
        return Math.min(fallback, stack.getOrDefault(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, fallback));
    }

    public static boolean hasAttachedVanillaContents(ItemStack stack) {
        var container = stack.get(net.minecraft.core.component.DataComponents.CONTAINER);
        return stack.has(net.minecraft.core.component.DataComponents.ENTITY_DATA)
                || stack.has(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA)
                || stack.has(net.minecraft.core.component.DataComponents.CONTAINER_LOOT)
                || stack.has(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES)
                || (container != null && !container.equals(net.minecraft.world.item.component.ItemContainerContents.EMPTY));
    }

    public static boolean hasCustomToolData(ItemStack stack) {
        return !java.util.Objects.equals(
                stack.get(net.minecraft.core.component.DataComponents.TOOL),
                stack.getItem().components().get(net.minecraft.core.component.DataComponents.TOOL));
    }
*///?} else {
    public static int mapId(ItemStack stack) {
        if (!stack.is(net.minecraft.world.item.Items.FILLED_MAP)) return -1;
        Integer id = net.minecraft.world.item.MapItem.getMapId(stack);
        return id == null ? -1 : id;
    }

    public static ItemStack filledMap(int id) {
        if (id < 0) return ItemStack.EMPTY;
        var map = new ItemStack(net.minecraft.world.item.Items.FILLED_MAP);
        StackData.putInt(map, "map", id);
        return map;
    }

    public static void setMaxStackSize(ItemStack stack, int size) {}

    public static int maxStackSizeOr(ItemStack stack, int fallback) {
        return fallback;
    }

    public static boolean hasAttachedVanillaContents(ItemStack stack) {
        return false;
    }

    public static boolean hasCustomToolData(ItemStack stack) {
        return false;
    }
//?}
}
