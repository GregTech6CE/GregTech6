package gregtech.content.blockentity.inventory;

import gregtech.api.platform.machine.MachineControl;
import gregtech.content.block.inventory.UsbSwitchBlock;
import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.content.cover.PanelCover;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.data.UsbDataMedia;
import gregtech.content.recipe.GTMaterialDataRecipes;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.data.UsbDataPort;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.inventory.menu.DataSwitchMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** GT6's 19000 USB switch (16 sticks) and 19001 HDD switch (one drive, 16 files). */
public class UsbSwitchBlockEntity extends CoveredBlockEntity
        implements UsbDataPort, PanelCoverHost, MachineControl.Provider, MenuProvider {
    public static final int USB_SLOTS = gregtech.content.data.UsbDataRules.FILES;
    public static final int HDD_SLOTS = 1;

    private final UsbSwitchBlock.Kind kind;
    private int mode;
    private final GTItemStackHandler items;
    private final ItemStack[] covers = new ItemStack[] {
        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
    };
    private final PanelCoverRuntime panels = new PanelCoverRuntime(this);
    private final MachineControl control = new MachineControl() {

        @Override
        public boolean available() {
            return !isRemoved();
        }

        @Override
        public boolean supportsSwitch() {
            return false;
        }

        @Override
        public boolean supportsProgress() {
            return false;
        }

        @Override
        public boolean supportsMode() {
            return true;
        }

        @Override
        public int mode() {
            return UsbSwitchBlockEntity.this.mode;
        }

        @Override
        public int setMode(int value) {
            return UsbSwitchBlockEntity.this.setMode(value);
        }

        @Override
        public boolean enabled() {
            return available();
        }

        @Override
        public boolean setEnabled(boolean value) {
            return enabled();
        }

        @Override
        public boolean running() {
            return false;
        }

        @Override
        public boolean active() {
            return false;
        }

        @Override
        public long progress() {
            return 0;
        }

        @Override
        public long progressMax() {
            return 0;
        }
    };

    public UsbSwitchBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.USB_SWITCH.get(), pos, state);
        this.kind = ((UsbSwitchBlock) state.getBlock()).kind();
        this.items = new GTItemStackHandler(kind == UsbSwitchBlock.Kind.USB ? USB_SLOTS : HDD_SLOTS) {

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                sync();
            }

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return kind == UsbSwitchBlock.Kind.USB ? UsbDataMedia.isStick(stack) : UsbDataMedia.isDrive(stack);
            }
        };
    }

    @Override
    public GTItemHandler componentItems(Direction side) {
        return items;
    }

    public UsbSwitchBlock.Kind kind() {
        return kind;
    }

    public GTItemStackHandler items() {
        return items;
    }

    public int mode() {
        return mode;
    }

    /** Selector cover modes are 0..15; changing mode affects the next adjacent USB read. */
    public int setMode(int value) {
        int next = gregtech.content.data.UsbDataRules.mode(value);
        if (mode != next && !isRemoved() && (level == null || !level.isClientSide)) {
            mode = next;
            setChanged();
            sync();
            if (level != null)
                for (Direction side : Direction.values()) {
                    BlockPos neighbor = worldPosition.relative(side);
                    if (level.hasChunkAt(neighbor))
                        level.neighborChanged(neighbor, getBlockState().getBlock(), worldPosition);
                }
        }
        return mode;
    }

    @Override
    @Nullable
    public CompoundTag readUsbData(Direction side, int requestedTier) {
        ItemStack medium = items.getStackInSlot(kind == UsbSwitchBlock.Kind.USB ? mode : 0);
        return kind == UsbSwitchBlock.Kind.USB
                ? UsbDataMedia.readStick(medium, requestedTier)
                : UsbDataMedia.readDrive(medium, mode, requestedTier);
    }

    @Override
    public boolean writeUsbData(Direction side, int requestedTier, @Nullable CompoundTag data) {
        if (level != null && level.isClientSide) return false;
        int slot = kind == UsbSwitchBlock.Kind.USB ? mode : 0;
        ItemStack medium = items.getStackInSlot(slot).copy();
        boolean success = kind == UsbSwitchBlock.Kind.USB
                ? UsbDataMedia.writeStick(medium, requestedTier, data)
                : UsbDataMedia.writeDrive(medium, mode, requestedTier, data);
        if (success) items.setStackInSlot(slot, medium);
        return success;
    }

    /** GT6's bare-hand switch opens a GUI; holding any USB stick copies or clears its file. */
    public boolean writeFromHeldStick(ItemStack held, Direction side) {
        if (!UsbDataMedia.isStick(held)) return false;
        CompoundTag file = GTMaterialDataRecipes.usbData(held);
        int tier = file == null ? 0 : UsbDataMedia.stickFileTier(held);
        return writeUsbData(side, tier, file);
    }

    @Override
    public ItemStack getCover(Direction side) {
        return covers[side.ordinal()];
    }

    @Override
    public PanelCoverRuntime panels() {
        return panels;
    }

    @Override
    public MachineControl machineControl(Direction side) {
        return control;
    }

    @Override
    public boolean attachCover(Direction side, ItemStack stack) {
        PanelCover panel = PanelCover.of(stack);
        if (!gregtech.content.cover.CoverItems.isCover(stack)
                || !covers[side.ordinal()].isEmpty()
                || !panels.canAttach(side, stack)
                || !gregtech.content.cover.CoverAdmission.allowCover(this, side, stack)) return false;
        covers[side.ordinal()] = stack.copyWithCount(1);
        panels.attached(side);
        sync();
        return true;
    }

    @Override
    public ItemStack removeCover(Direction side) {
        ItemStack cover = covers[side.ordinal()];
        if (cover.isEmpty()) return ItemStack.EMPTY;
        covers[side.ordinal()] = ItemStack.EMPTY;
        // The shared runtime resets selector covers only, not unrelated panels.
        setChanged();
        sync();
        return panels.removed(side, cover);
    }

    @Override
    public void clearCoversOnRemoval(boolean emitDrops) {
        for (int i = 0; i < covers.length; i++) {
            ItemStack cover = covers[i];
            covers[i] = ItemStack.EMPTY;
            if (emitDrops && !cover.isEmpty()) {
                gregtech.content.cover.CoverDrops.dropCover(
                        this, gregtech.content.cover.CoverStackData.detached(cover));
            }
        }
    }

    public void serverTick() {
        panels.beforeTick();
        for (var side : Direction.values())
            gregtech.content.cover.ComponentCoverRuntime.tick(this, side, level.getGameTime());
        panels.afterTick();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(
                kind == UsbSwitchBlock.Kind.USB ? "block.gt6ce.usb_switch" : "block.gt6ce.hdd_switch");
    }

    @Override
    @Nullable
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new DataSwitchMenu(id, playerInventory, this);
    }

    private void sync() {
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeWithoutMetadata(tag, lookup);
    }

    @Override
    @Nullable
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putInt("gt.mode", mode);
        tag.put("gt_switch", gregtech.bridge.stack.HandlerNbt.save(items, lookup));
        for (Direction side : Direction.values()) {
            ItemStack cover = covers[side.ordinal()];
            if (!cover.isEmpty())
                tag.put("gt_cover_" + side.ordinal(), gregtech.bridge.stack.NbtCompat.saveItem(cover, lookup));
        }
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        mode = gregtech.content.data.UsbDataRules.mode(tag.getInt("gt.mode"));
        CompoundTag inventory = tag.getCompound("gt_switch").copy();
        inventory.putInt("Size", items.getSlots());
        gregtech.bridge.stack.HandlerNbt.load(items, inventory, lookup);
        for (Direction side : Direction.values()) {
            String key = "gt_cover_" + side.ordinal();
            covers[side.ordinal()] = tag.contains(key)
                    ? gregtech.bridge.stack.NbtCompat.readItem(tag.getCompound(key), lookup)
                    : ItemStack.EMPTY;
        }
        panels.loaded();
    }

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return side == null ? items : gregtech.content.cover.ComponentCoverAccess.items(this, side, items);
    }
}
