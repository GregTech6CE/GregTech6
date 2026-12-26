package gregtech.content.transport;

import gregtech.bridge.stack.StackCompat;
import gregtech.engine.inventory.GTItemHandler;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;

/** Stack identity/capability boundary for shared destination probing and delivery accounting. */
public final class ItemPipeTransferAdapter {
    private ItemPipeTransferAdapter() {}

    private static final java.util.Set<GTItemHandler> REPORTED =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    public static ItemPipeTransfer.Result transfer(ItemStack offered, Supplier<GTItemHandler> lookup) {
        return transfer(offered, lookup, () -> true);
    }

    /** One insertion can remove the source before the remainder reaches the next slot. */
    public static ItemPipeTransfer.Result transfer(
            ItemStack offered, Supplier<GTItemHandler> lookup, BooleanSupplier open) {
        return run(offered, lookup, false, open);
    }

    public static boolean canAccept(ItemStack offered, Supplier<GTItemHandler> lookup) {
        var result = run(offered, lookup, true, () -> true);
        return !result.handlerFailed() && result.planned() > 0;
    }

    private static ItemPipeTransfer.Result run(
            ItemStack offered, Supplier<GTItemHandler> lookup, boolean probe, BooleanSupplier open) {
        GTItemHandler[] current = new GTItemHandler[1];
        var port = new ItemPipeTransfer.Port<ItemStack>() {
            public boolean begin(boolean simulate) {
                current[0] = lookup.get();
                return current[0] != null;
            }

            public int slots() {
                return current[0].getSlots();
            }

            public ItemStack stack(int slot) {
                return current[0].getStackInSlot(slot);
            }

            public int count(ItemStack stack) {
                return stack.getCount();
            }

            public ItemStack copyWithCount(ItemStack stack, int count) {
                return stack.copyWithCount(count);
            }

            public boolean same(ItemStack first, ItemStack second) {
                return StackCompat.sameItem(first, second);
            }

            public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
                return open.getAsBoolean() ? current[0].insertItem(slot, stack, simulate) : stack;
            }
        };
        var result = probe ? ItemPipeTransfer.simulate(offered, port) : ItemPipeTransfer.transfer(offered, port);
        if (result.handlerFailed()) {
            var handler = current[0];
            if (handler != null && REPORTED.add(handler))
                com.mojang.logging.LogUtils.getLogger()
                        .warn(
                                "Item handler {} returned an invalid remainder or threw; unconfirmed pipe source retained",
                                handler.getClass().getName());
        }
        return result;
    }
}
