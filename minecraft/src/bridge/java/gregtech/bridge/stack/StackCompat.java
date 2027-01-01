package gregtech.bridge.stack;

import gregtech.bridge.fluid.FluidAdapters;
import gregtech.engine.fluid.FluidAmount;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.engine.fluid.GTFluidHandlerItem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidUtil;
*///?} else {
import net.minecraftforge.fluids.FluidUtil;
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

    /** Ordered item and NBT/component identity. The native set ignores stack count. */
    public static Set<ItemStack> createTypeAndDataSet() {
//? if >=1.21.1 {
        /*return ItemStackLinkedSet.createTypeAndComponentsSet();
*///?} else {
        return ItemStackLinkedSet.createTypeAndTagSet();
//?}
    }

    /** Keeps the first non-empty stack of each type, data and count in encounter order. */
    public static List<ItemStack> distinctNonEmpty(List<ItemStack> stacks) {
        if (stacks.isEmpty()) return List.of();
        if (stacks.size() == 1) {
            var stack = stacks.get(0);
            return stack == null || stack.isEmpty() ? List.of() : List.of(stack);
        }
        var byCount = new HashMap<Integer, Set<ItemStack>>();
        var result = new ArrayList<ItemStack>(stacks.size());
        for (var stack : stacks) {
            if (stack == null || stack.isEmpty()) continue;
            if (byCount.computeIfAbsent(stack.getCount(), ignored -> createTypeAndDataSet()).add(stack)) {
                result.add(stack);
            }
        }
        return List.copyOf(result);
    }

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
    public static boolean sameFluid(@Nullable FluidAmount first, @Nullable FluidAmount second) {
        return first != null && first.sameFluid(second);
    }

    /** The fluid a container item holds as a {@link FluidAmount}, or {@link FluidAmount#EMPTY}. */
    public static FluidAmount fluidContained(ItemStack stack) {
        return FluidCompat.fromNative(FluidUtil.getFluidContained(stack).orElse(null));
    }

    /** The stack's version-neutral fluid handler, or {@code null} when it carries none. */
    public static @Nullable GTFluidHandlerItem fluidHandler(ItemStack stack) {
//? if >=1.21.1 {
/*        return FluidAdapters.fromNativeItem(FluidUtil.getFluidHandler(stack).orElse(null));
*///?} else {
        return FluidAdapters.fromNativeItem(FluidUtil.getFluidHandler(stack).resolve().orElse(null));
//?}
    }

    /** The stack's version-neutral fluid handler; throws when the stack carries none. */
    public static GTFluidHandlerItem fluidHandlerOrThrow(ItemStack stack) {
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
        var bundle = stack.get(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS);
        var bees = stack.get(net.minecraft.core.component.DataComponents.BEES);
        return stack.has(net.minecraft.core.component.DataComponents.ENTITY_DATA)
                || stack.has(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA)
                || stack.has(net.minecraft.core.component.DataComponents.CONTAINER_LOOT)
                || stack.has(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES)
                || (bundle != null && !bundle.isEmpty())
                || (bees != null && !bees.isEmpty())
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
