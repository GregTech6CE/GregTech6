package gregtech.engine.inventory.menu;

import gregtech.content.block.misc.FilterBlockEntity;
import gregtech.content.logistics.FilterPolicy;
import gregtech.content.logistics.FilterRules;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.fluid.FluidAmount;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Ghost clicks edit the template or its match mode without transferring items. */
public class FilterMenu extends AbstractContainerMenu {
    private static final int BLACKLIST = 0;
    private static final int ITEM_MODES = 1;
    private static final int FLUIDS = 2;
    private static final int FIRST_MODE_ROW = 3;
    private static final int COLUMNS = 9;

    private final FilterBlockEntity filter;
    private final boolean prefixMode;
    private final int templateSlots;
    private final Container templates;
    private final ContainerData data;
    private final ContainerData fluidIds;

    public FilterMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public FilterMenu(int id, Inventory inventory, boolean prefixMode) {
        this(id, inventory, null, prefixMode);
    }

    public FilterMenu(int id, Inventory inventory, FilterBlockEntity filter) {
        this(id, inventory, filter, filter != null && filter.prefixMode());
    }

    private FilterMenu(int id, Inventory inventory, FilterBlockEntity filter, boolean prefixMode) {
        super(GTMenuTypes.FILTER.get(), id);
        this.filter = filter;
        this.prefixMode = prefixMode;
        this.templateSlots = prefixMode ? 1 : FilterPolicy.TEMPLATES;
        templates = filter == null ? new SimpleContainer(FilterPolicy.TEMPLATES) : filter.templates();
        int dataSize = FIRST_MODE_ROW + templateSlots / COLUMNS;
        data = filter == null
                ? new SimpleContainerData(dataSize)
                : new ContainerData() {

                    public int get(int key) {
                        return switch (key) {
                            case BLACKLIST -> filter.blacklist() ? 1 : 0;
                            case ITEM_MODES -> filter.supportsItemMatchModes() ? 1 : 0;
                            case FLUIDS -> filter.supportsFluids() ? 1 : 0;
                            default -> modeRow(key - FIRST_MODE_ROW);
                        };
                    }

                    // A row fits in one vanilla menu property instead of sending 54 properties on open.
                    private int modeRow(int row) {
                        int mask = 0;
                        for (int column = 0; column < COLUMNS; column++)
                            if (filter.ignoresItemData(row * COLUMNS + column)) mask |= 1 << column;
                        return mask;
                    }

                    public void set(int key, int value) {}

                    public int getCount() {
                        return dataSize;
                    }
                };
        addDataSlots(data);
        // Registry numbers are only for the live menu. Keep the ghost item slots free of display stacks.
        fluidIds = new SimpleContainerData(templateSlots) {
            @Override
            public int get(int slot) {
                if (filter == null) return super.get(slot);
                return BuiltInRegistries.FLUID.getId(filter.fluidTemplate(slot));
            }
        };
        if (!prefixMode && (filter == null || filter.supportsFluids())) addDataSlots(new IntContainerData(fluidIds));
        for (int slot = 0; slot < templateSlots; slot++)
            addSlot(new Slot(templates, slot, prefixMode ? 80 : 8 + slot % COLUMNS * 18, 18 + slot / COLUMNS * 18) {

                @Override
                public boolean mayPickup(Player player) {
                    return false;
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        for (int row = 0; row < 3; row++)
            for (int column = 0; column < 9; column++)
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, (prefixMode ? 50 : 140) + row * 18));
        for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, column, 8 + column * 18, prefixMode ? 108 : 198));
    }

    public boolean prefixMode() {
        return prefixMode;
    }

    public boolean blacklist() {
        return data.get(BLACKLIST) != 0;
    }

    public int templateSlots() {
        return templateSlots;
    }

    public boolean supportsItemMatchModes() {
        return data.get(ITEM_MODES) != 0;
    }

    public boolean supportsFluids() {
        return data.get(FLUIDS) != 0;
    }

    public FluidAmount fluidTemplate(int slot) {
        if (prefixMode || !supportsFluids()) return FluidAmount.EMPTY;
        return FluidAmount.of(BuiltInRegistries.FLUID.byId(fluidIds.get(slot)), 1);
    }

    public boolean ignoresItemData(int slot) {
        return supportsItemMatchModes() && (data.get(FIRST_MODE_ROW + slot / COLUMNS) & (1 << (slot % COLUMNS))) != 0;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (slot >= 0 && slot < templateSlots) {
            if (!stillValid(player)) return;
            if (type == ClickType.PICKUP) setGhost(slot, button == 1 ? ItemStack.EMPTY : getCarried());
            else if (type == ClickType.QUICK_MOVE && button == 1 && getCarried().isEmpty() && filter != null)
                filter.toggleItemMatchMode(slot);
            broadcastChanges();
            return;
        }
        super.clicked(slot, button, type, player);
    }

    private void setGhost(int slot, ItemStack stack) {
        if (prefixMode && !stack.isEmpty() && FilterRules.prefix(stack).isEmpty()) return;
        if (filter != null) filter.setTemplate(slot, stack);
        else if (prefixMode || supportsItemMatchModes()) templates.setItem(slot, stack.copyWithCount(1));
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != 0 || filter == null || !stillValid(player)) return false;
        filter.toggleMode();
        broadcastChanges();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return filter == null
                || !filter.isRemoved()
                        && filter.getLevel() == player.level()
                        && player.distanceToSqr(filter.getBlockPos().getCenter()) <= 64;
    }
}
