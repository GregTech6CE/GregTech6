package gregtech.engine.inventory.menu;

import gregtech.content.blockentity.tool.BumbliaryBlockEntity;
import gregtech.content.bumble.BumbleBeeType;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * GT6's bumbliary container ({@code MultiTileEntityBumbliary.MultiTileEntityGUICommonBumbliary},
 * the advanced one {@code MultiTileEntityBumbliaryAdvanced}): the machine's slots in GT6's own
 * grid plus the player inventory at GT6's offset.
 *
 * <p>GT6's {@code ContainerCommon.addSlots} returns 84 for both machines ({@code ContainerCommon}),
 * so the player rows start at y=84, the hotbar at y=142 and the GUI texture is 176x166 - which is
 * exactly the sheet GT6 ships ({@code textures/gui/machines/Bumbliary.png}, the advanced machine
 * {@code BumbliaryAdvanced.png}). The machine slots sit on GT6's 18-pixel grid: 9 columns from x=8 for
 * the standard machine and 5 columns from x=44 for the advanced one, rows at y=8, 26, 44 and 62
 * ({@code MultiTileEntityBumbliary}).</p>
 *
 * <h2>Slot rules</h2>
 * <p>GT6 builds its GUI from {@code Slot_Normal} with two flags, so the port does the same. The whole
 * table of the standard machine ({@code MultiTileEntityBumbliary}, the advanced one
 * {@code MultiTileEntityBumbliaryAdvanced} has the same shape with its own indices):</p>
 * <ul>
 *   <li>{@code setCanPut(F)} on the comb, spare-drone and dead slots: only the player's own two bee
 *       slots take items ({@code isItemValidForSlotGUI}).</li>
 *   <li>{@code setCanTake(F)} on the main drone slot and on the spare drone slots,
 *       so a survival player cannot pull those out, a creative one can
 *       ({@code Slot_Base.canTakeStack}). The comb slots and the dead slots keep GT6's default and
 *       stay open to a survival player.</li>
 *   <li>the royal slot is one item deep ({@code getInventoryStackLimitGUI}) and its contents only
 *       leave while no live queen sits there ({@code canTakeOutOfSlotGUI}). GT6 asks the
 *       machine first and then its own flag; the standard GUI marks the royal slot
 *       {@code setCanTake(F)} while GT6's scoop GUI leaves that slot unrestricted
 *       so a player can take the bees back out. The synced scoop mode
 *       unlocks all take flags, while a living queen remains protected by the inventory rule.</li>
 * </ul>
 *
 * <p>Port difference: GT6's validity check asks the tile entity ({@code isItemValidForSlotGUI});
 * the port answers from the stack itself ({@link BumbleBeeType}), which is the same test GT6 runs -
 * and it makes the client's copy of the menu agree with the server's without a synced flag. The royal
 * slot's take rule works the same way: the server asks the machine
 * ({@link BumbliaryBlockEntity#canTakeOutOfSlot(int)}), the client asks the synced stack
 * ({@link BumbliaryBlockEntity#canLeaveRoyalSlot(ItemStack)}), and both answer GT6's
 * {@code canTakeOutOfSlotGUI}.</p>
 */
public class BumbliaryContainerMenu extends AbstractContainerMenu {

    /** GT6's {@code ContainerCommon.addSlots} offset on both machines ({@code ContainerCommon}). */
    public static final int PLAYER_INVENTORY_Y = 84;
    /** GT6's GUI sheet is 176x166 ({@code GuiContainer} defaults, {@code ContainerClient}). */
    public static final int IMAGE_WIDTH = 176, IMAGE_HEIGHT = 166;

    private final BumbliaryBlockEntity machine;
    private final BumbliaryBlockEntity.Layout layout;
    private final int machineSlots;
    private boolean scoopMode;

    private void syncScoopMode() {
        addDataSlot(new net.minecraft.world.inventory.DataSlot() {
            @Override
            public int get() {
                return scoopMode ? 1 : 0;
            }

            @Override
            public void set(int value) {
                scoopMode = value != 0;
            }
        });
    }

    public boolean scoopMode() {
        return scoopMode;
    }

    /** Server-side constructor: the machine owns the slots. */
    public BumbliaryContainerMenu(int containerId, Inventory playerInventory, BumbliaryBlockEntity machine) {
        this(containerId, playerInventory, machine, false);
    }

    public BumbliaryContainerMenu(
            int containerId, Inventory playerInventory, BumbliaryBlockEntity machine, boolean scoopMode) {
        super(
                machine.layout().advanced() ? GTMenuTypes.ADVANCED_BUMBLIARY.get() : GTMenuTypes.BUMBLIARY.get(),
                containerId);
        this.machine = machine;
        this.scoopMode = scoopMode;
        this.layout = machine.layout();
        this.machineSlots = layout.slots();
        addMachineSlots(machine.inventory(), machine);
        addPlayerSlots(playerInventory);
        syncScoopMode();
    }

    /** Client-side constructor (Forge menu factory): the slots mirror the machine, the items arrive by sync. */
    public BumbliaryContainerMenu(int containerId, Inventory playerInventory, boolean advanced) {
        super(advanced ? GTMenuTypes.ADVANCED_BUMBLIARY.get() : GTMenuTypes.BUMBLIARY.get(), containerId);
        this.machine = null;
        this.layout = advanced ? BumbliaryBlockEntity.ADVANCED_LAYOUT : BumbliaryBlockEntity.LAYOUT;
        this.machineSlots = layout.slots();
        addMachineSlots(new GTItemStackHandler(machineSlots), null);
        addPlayerSlots(playerInventory);
        syncScoopMode();
    }

    /** Whether this menu drives GT6's advanced bumbliary, which picks the GUI texture. */
    public boolean advanced() {
        return layout.advanced();
    }

    /** The machine behind this menu, or null on the client. */
    public BumbliaryBlockEntity machine() {
        return machine;
    }

    private void addMachineSlots(GTItemHandler handler, BumbliaryBlockEntity machine) {
        int columns = layout.advanced() ? 5 : 9;
        int firstX = layout.advanced() ? 44 : 8;
        for (int index = 0; index < machineSlots; index++) {
            int column = index % columns, row = index / columns;
            addSlot(new BumbliarySlot(
                    handler, index, layout, machine, () -> scoopMode, firstX + column * 18, 8 + row * 18));
        }
    }

    private void addPlayerSlots(Inventory playerInventory) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(
                        playerInventory, column + row * 9 + 9, 8 + column * 18, PLAYER_INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(playerInventory, column, 8 + column * 18, PLAYER_INVENTORY_Y + 58));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY; // GT6 canTakeStack
        ItemStack stack = slot.getItem();
        ItemStack moved = stack.copy();
        if (index < machineSlots) {
            // GT6 transferStackInSlot, machine -> player.
            if (!moveItemStackTo(stack, machineSlots, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!MachineMenuTransfers.moveToMachine(stack, slots, machineSlots)) {
            // Player -> machine: only the princess and the drone slot accept anything.
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return moved;
    }

    @Override
    public boolean stillValid(Player player) {
        return machine == null
                || !machine.isRemoved()
                        && machine.getLevel() == player.level()
                        && player.distanceToSqr(machine.getBlockPos().getCenter()) <= 64
                        && player.level().hasChunkAt(machine.getBlockPos())
                        && player.level().getBlockEntity(machine.getBlockPos()) == machine;
    }

    /** GT6's {@code Slot_Normal} with its flags. */
    private static final class BumbliarySlot extends GTItemSlot {
        private final boolean canPut, canTake, royal, drone;
        private final java.util.function.BooleanSupplier scoopMode;
        /** The machine this slot belongs to, or null in the client copy of the menu. */
        private final BumbliaryBlockEntity machine;

        BumbliarySlot(
                GTItemHandler handler,
                int index,
                BumbliaryBlockEntity.Layout layout,
                BumbliaryBlockEntity machine,
                java.util.function.BooleanSupplier scoopMode,
                int x,
                int y) {
            super(handler, index, x, y);
            this.scoopMode = scoopMode;
            this.royal = index == layout.royal();
            this.drone = index == layout.drone();
            this.canPut = royal || drone;
            // GT6 marks both bee slots and every spare drone slot with setCanTake(F)
            // ({@code MultiTileEntityGUICommonBumbliary}, and the
            // spare ones), so a survival player empties the comb slots and the dead slots only -
            // plus the royal slot, which the machine's canTakeOutOfSlotGUI decides.
            this.canTake = !royal && index != layout.drone() && !contains(layout.drones(), index);
            this.machine = machine;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (machine != null && machine.getLevel() != null && !machine.getLevel().isClientSide) machine.setChanged();
        }

        private static boolean contains(int[] slots, int index) {
            for (int slot : slots) if (slot == index) return true;
            return false;
        }

        /** GT6's {@code isItemValidForSlotGUI}: a princess or a drone, nothing else. */
        @Override
        public boolean mayPlace(ItemStack stack) {
            if (!canPut || stack.isEmpty()) return false;
            BumbleBeeType type = BumbleBeeType.of(stack);
            if (type == null) return false;
            if (royal) return type.aliveVariant() == BumbleBeeType.PRINCESS;
            if (drone) return type.aliveVariant() == BumbleBeeType.DRONE;
            return false;
        }

        /**
         * GT6's {@code canTakeStack}: {@code canTakeOutOfSlotGUI} decides about the royal slot (only
         * a live queen is locked in), a slot with {@code setCanTake(F)} otherwise only
         * opens for a creative player.
         *
         * <p>The server asks the machine; the client copy of the menu has none, so it derives the same
         * answer from the synced stack - GT6's own rule only looks at the slot's contents.</p>
         */
        @Override
        public boolean mayPickup(Player player) {
            boolean inventoryAllows = !royal
                    || (machine != null
                            ? machine.canTakeOutOfSlot(getSlotIndex())
                            : BumbliaryBlockEntity.canLeaveRoyalSlot(getItem()));
            return inventoryAllows && (player.isCreative() || scoopMode.getAsBoolean() || canTake);
        }

        /** GT6's {@code getInventoryStackLimitGUI}: the royal slot holds one bee. */
        @Override
        public int getMaxStackSize() {
            return royal ? 1 : 64;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return Math.min(getMaxStackSize(), stack.getMaxStackSize());
        }
    }
}
