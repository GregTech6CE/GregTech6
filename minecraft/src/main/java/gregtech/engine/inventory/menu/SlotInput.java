package gregtech.engine.inventory.menu;

import gregtech.engine.inventory.GTItemHandler;

/** Manual placement follows the input range, not the automation recipe filter. */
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
}
