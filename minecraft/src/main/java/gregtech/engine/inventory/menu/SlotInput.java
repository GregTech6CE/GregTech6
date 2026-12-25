package gregtech.engine.inventory.menu;

import gregtech.engine.inventory.GTItemHandler;
import net.minecraft.world.item.ItemStack;

/** Input slot — items can be freely inserted and extracted by the player. */
public class SlotInput extends GTItemSlot {
    private final Runnable onChanged;

    public SlotInput(GTItemHandler handler, int index, int x, int y) {
        this(handler, index, x, y, () -> {});
    }

    public SlotInput(GTItemHandler handler, int index, int x, int y, Runnable onChanged) {
        super(handler, index, x, y);
        this.onChanged = onChanged;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        onChanged.run();
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return true;
    }
}
