package gregtech.engine.inventory;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Version-neutral modifiable slot-based item inventory port. */
public interface GTItemHandlerModifiable extends GTItemHandler {
    void setStackInSlot(int slot, @NotNull ItemStack stack);
}
