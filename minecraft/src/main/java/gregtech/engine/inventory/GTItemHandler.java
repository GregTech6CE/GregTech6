package gregtech.engine.inventory;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Version-neutral slot-based item inventory port.
 *
 * <p>Matches the simulate/execute contract used across GT machines and pipes; adapted at the
 * bridge boundary ({@code ItemHandlerAdapters}) to Forge/NeoForge {@code IItemHandler} and
 * future transactional {@code ResourceHandler<ItemResource>} implementations.</p>
 */
public interface GTItemHandler {
    /** A nonempty stack returned by getStackInSlot is already independent of storage. */
    interface Snapshot extends GTItemHandler {}

    static ItemStack snapshot(GTItemHandler handler, int slot) {
        ItemStack stack = handler.getStackInSlot(slot);
        return handler instanceof Snapshot ? stack : stack.copy();
    }

    int getSlots();

    @NotNull
    ItemStack getStackInSlot(int slot);

    @NotNull
    ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate);

    @NotNull
    ItemStack extractItem(int slot, int amount, boolean simulate);

    int getSlotLimit(int slot);

    boolean isItemValid(int slot, @NotNull ItemStack stack);
}
