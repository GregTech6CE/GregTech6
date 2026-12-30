package gregtech.engine.inventory;

import java.util.function.BooleanSupplier;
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
    int getSlots();

    /** Borrowed, read-only stack. Copy before mutating it or retaining it across a callback. */
    @NotNull
    ItemStack getStackInSlot(int slot);

    @NotNull
    ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate);

    /** Views pass their live route check through to stores that run callbacks during admission. */
    default ItemStack insertItem(int slot, ItemStack stack, boolean simulate, BooleanSupplier canCommit) {
        return simulate || canCommit.getAsBoolean() ? insertItem(slot, stack, simulate) : stack;
    }

    @NotNull
    ItemStack extractItem(int slot, int amount, boolean simulate);

    int getSlotLimit(int slot);

    boolean isItemValid(int slot, @NotNull ItemStack stack);
}
