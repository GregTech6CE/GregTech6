package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.energy.BatteryBoxEnergy;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.energy.EnergyNodeSpec;
import gregtech.engine.energy.item.IItemEnergy;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.menu.HopperContainerMenu;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The menu, automation and energy transfer all see the same fixed battery slots. */
final class BatteryBoxInventory implements GTItemHandlerModifiable {
    private final EnergyNodeBlockEntity host;
    private final EnergyType energyType;
    final NonNullList<ItemStack> batteries;
    private boolean detached;

    BatteryBoxInventory(EnergyNodeBlockEntity host, EnergyNodeSpec spec) {
        this.host = host;
        energyType = spec.inType();
        batteries = NonNullList.withSize(spec.batterySlots(), ItemStack.EMPTY);
    }

    static long capacityOf(ItemStack stack, EnergyType type) {
        if (!BatteryBoxEnergy.accepts(stack, type)) return 0;
        return ((IItemEnergy) stack.getItem()).getEnergyCapacity(stack, type);
    }

    long installedCapacity() {
        long capacity = 0;
        for (var stack : batteries) {
            if (stack.getItem() instanceof IItemEnergy item) {
                capacity += item.getEnergyCapacity(stack, energyType);
            }
        }
        return capacity;
    }

    boolean install(ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (int slot = 0; slot < batteries.size(); slot++) {
            if (insertItem(slot, stack.copyWithCount(1), false).isEmpty()) return true;
        }
        return false;
    }

    ItemStack remove() {
        for (int slot = batteries.size() - 1; slot >= 0; slot--) {
            if (!batteries.get(slot).isEmpty()) return extractItem(slot, 1, false);
        }
        return ItemStack.EMPTY;
    }

    private void checkSlot(int slot) {
        if (slot < 0 || slot >= batteries.size()) throw new IndexOutOfBoundsException("Battery slot " + slot);
    }

    private boolean available() {
        return !detached && host.permitsTransfer(false);
    }

    private boolean writable() {
        return !detached && host.permitsTransfer(true);
    }

    @Override
    public int getSlots() {
        return batteries.size();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        checkSlot(slot);
        return available() ? batteries.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        checkSlot(slot);
        if (stack.isEmpty() || !isItemValid(slot, stack) || !batteries.get(slot).isEmpty()) return stack;
        if (!simulate) {
            if (!writable()) return stack;
            batteries.set(slot, stack.copyWithCount(1));
            host.setChanged();
        }
        return stack.copyWithCount(stack.getCount() - 1);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        checkSlot(slot);
        if (amount <= 0 || batteries.get(slot).isEmpty() || !(simulate ? available() : writable()))
            return ItemStack.EMPTY;
        var result = batteries.get(slot).copy();
        if (!simulate) {
            batteries.set(slot, ItemStack.EMPTY);
            host.setChanged();
        }
        return result;
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        checkSlot(slot);
        if (!writable()) return;
        if (!stack.isEmpty() && !isItemValid(slot, stack)) throw new IllegalArgumentException("Not an energy item");
        batteries.set(slot, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        host.setChanged();
    }

    @Override
    public int getSlotLimit(int slot) {
        checkSlot(slot);
        return 1;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        checkSlot(slot);
        return available() && BatteryBoxEnergy.accepts(stack, energyType);
    }

    MenuProvider menu() {
        return new SimpleMenuProvider(
                (id, playerInventory, player) -> !available()
                        ? null
                        : new HopperContainerMenu(GTMenuTypes.forSlotCount(getSlots()), id, playerInventory, this) {
                            @Override
                            protected void inventorySlotChanged(int index) {
                                if (writable()) host.setChanged();
                            }

                            @Override
                            public boolean stillValid(Player viewer) {
                                var level = host.getLevel();
                                var pos = host.getBlockPos();
                                return available()
                                        && level != null
                                        && viewer.level() == level
                                        && viewer.distanceToSqr(pos.getCenter()) <= 64
                                        && level.hasChunkAt(pos)
                                        && level.getBlockEntity(pos) == host;
                            }
                        },
                Component.translatable(host.getBlockState().getBlock().getDescriptionId()));
    }

    private final GTItemHandler[] sidedHandlers = new GTItemHandler[Direction.values().length];

    private GTItemHandler sided(Direction side) {
        return ComponentCoverAccess.items(host, side, this);
    }

    @Nullable
    GTItemHandler capability(@Nullable Direction side) {
        if (!available()) return null;
        if (side == null) return this;
        int index = side.ordinal();
        GTItemHandler handler = sidedHandlers[index];
        if (handler == null) {
            handler = sided(side);
            sidedHandlers[index] = handler;
        }
        return handler;
    }

    void detach() {
        detached = true;
    }

    void save(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (batteries.isEmpty()) return;
        ListTag list = new ListTag();
        for (var stack : batteries) list.add(NbtCompat.saveItem(stack, lookup));
        tag.put("gt.batteries", list);
    }

    void load(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        batteries.clear();
        ListTag list = tag.getList("gt.batteries", Tag.TAG_COMPOUND);
        for (int slot = 0; slot < Math.min(batteries.size(), list.size()); slot++) {
            batteries.set(
                    slot, NbtCompat.readItem(list.getCompound(slot), lookup).copyWithCount(1));
        }
    }

    void dropContents() {
        var drops = batteries.toArray(ItemStack[]::new);
        batteries.clear();
        for (var stack : drops) BlockContents.drop(host, stack);
    }
}
