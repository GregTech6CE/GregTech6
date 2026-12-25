package gregtech.engine.inventory.menu;

import gregtech.engine.inventory.GTItemHandler;
import net.minecraft.world.item.ItemStack;

/** Output slot — items can be taken but not placed by the player. */
public class SlotOutput extends GTItemSlot {
    private final Runnable onChanged;

    public SlotOutput(GTItemHandler handler, int index, int x, int y) {
        this(handler, index, x, y, () -> {});
    }

    public SlotOutput(GTItemHandler handler, int index, int x, int y, Runnable onChanged) {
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
        return false;
    }

    @Override
    public boolean mayPickup(net.minecraft.world.entity.player.Player player) {
        return true;
    }
}
