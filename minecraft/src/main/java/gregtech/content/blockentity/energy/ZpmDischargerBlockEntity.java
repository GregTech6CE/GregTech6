package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.HandlerNbt;
import gregtech.bridge.stack.RegistryContext;
import gregtech.content.block.energy.ZpmDischargerBlock;
import gregtech.content.blockentity.GTEnergyBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.energy.ZpmEnergy;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 11170/11171: one artifact, QU buffer, one front packet per tick. */
public final class ZpmDischargerBlockEntity extends GTEnergyBlockEntity
        implements gregtech.api.platform.machine.MachineControl.Provider, gregtech.engine.inventory.BlockContents {
    public static final String INVENTORY_KEY = "gt.zpm.inventory";

    @Override
    public boolean keepsMachineItemField(String key) {
        return INVENTORY_KEY.equals(key);
    }

    private long buffer;
    private boolean stopped;
    private boolean emitted;
    private final gregtech.api.platform.machine.MachineControl switchControl =
            gregtech.engine.machine.MachineControls.switchable(
                    this,
                    () -> !this.stopped,
                    value -> {
                        this.stopped = !value;
                        setChanged();
                    },
                    () -> getBlockState().getValue(ZpmDischargerBlock.ACTIVE),
                    () -> emitted);
    private final gregtech.api.platform.machine.MachineControl control =
            new gregtech.api.platform.machine.MachineControl() {
                @Override
                public boolean available() {
                    return switchControl.available();
                }

                @Override
                public boolean enabled() {
                    return switchControl.enabled();
                }

                @Override
                public boolean setEnabled(boolean value) {
                    return switchControl.setEnabled(value);
                }

                @Override
                public boolean running() {
                    return switchControl.running();
                }

                @Override
                public boolean active() {
                    return switchControl.active();
                }

                @Override
                public long progress() {
                    return available() ? buffer : 0;
                }

                @Override
                public long progressMax() {
                    return available() ? ZpmEnergy.PACKET * 320 : 0;
                }
            };

    @Override
    public gregtech.api.platform.machine.MachineControl machineControl(Direction side) {
        return control;
    }

    private int tick;
    private final GTItemStackHandler inventory = new GTItemStackHandler(1) {
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isRemoved() ? stack : super.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return isRemoved() ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return ZpmEnergy.isModule(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    public ZpmDischargerBlockEntity(BlockPos p, BlockState s) {
        super(gregtech.content.registry.GTBlockEntities.ZPM_DISCHARGER.get(), p, s);
    }

    public GTItemHandler inventory() {
        return inventory;
    }

    @Override
    public void dropContents() {
        gregtech.engine.inventory.BlockContents.drop(this, inventory);
    }

    public static boolean hasPackedModule(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        var data = BlockEntityData.read(stack);
        if (data == null || !data.contains(INVENTORY_KEY, net.minecraft.nbt.Tag.TAG_COMPOUND)) return false;
        var inventory = new GTItemStackHandler(1);
        HandlerNbt.load(data, INVENTORY_KEY, inventory, RegistryContext.orCurrent(lookup));
        return isLoadedModule(inventory.getStackInSlot(0));
    }

    private static boolean isLoadedModule(ItemStack stack) {
        return ZpmEnergy.isModule(stack) && stack.getCount() == 1;
    }

    public boolean stopped() {
        return stopped;
    }

    public void toggleStopped() {
        stopped = !stopped;
        setChanged();
    }

    public EnergyType outputType() {
        return ((ZpmDischargerBlock) getBlockState().getBlock()).electric()
                ? GregTechTags.Energy.EU
                : GregTechTags.Energy.QU;
    }

    private Direction front() {
        return getBlockState().getValue(ZpmDischargerBlock.FACING);
    }

    public long totalEnergy() {
        return buffer + ZpmEnergy.stored(inventory.getStackInSlot(0));
    }

    public void tick() {
        if (level == null || level.isClientSide) return;
        emitted = false;
        var module = inventory.getStackInSlot(0);
        boolean loaded = isLoadedModule(module);
        if (tick++ % 20 == 0 && loaded && buffer < ZpmEnergy.PACKET * 80) {
            long taken = gregtech.engine.energy.ZpmWorkRules.refillAmount(buffer, ZpmEnergy.stored(module));
            if (taken > 0) {
                ZpmEnergy.set(module, ZpmEnergy.stored(module) - taken);
                buffer += taken;
                setChanged();
            }
        }
        boolean hadOutput = buffer >= ZpmEnergy.PACKET;
        if (!stopped && loaded && buffer >= ZpmEnergy.PACKET) {
            long used = EnergyTransfer.emitEnergyToSide(outputType(), front(), ZpmEnergy.PACKET, 1, this);
            if (used > 0) {
                emitted = true;
                buffer -= ZpmEnergy.PACKET;
                setChanged();
            }
        }
        boolean active = !stopped && loaded && buffer >= ZpmEnergy.PACKET;
        var state = getBlockState();
        if (state.getValue(ZpmDischargerBlock.ACTIVE) != active || state.getValue(ZpmDischargerBlock.LOADED) != loaded)
            level.setBlockAndUpdate(
                    worldPosition,
                    state.setValue(ZpmDischargerBlock.ACTIVE, active).setValue(ZpmDischargerBlock.LOADED, loaded));
        if (hadOutput) MachineEnvironmentalChecks.tick(this);
    }

    @Override
    public boolean isEnergyType(EnergyType t, Direction side, boolean emitting) {
        return emitting && t == outputType();
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return List.of(outputType());
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType t, Direction s, boolean theoretical) {
        return false;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType t, Direction s, boolean theoretical) {
        return t == outputType() && (s == null || s == front()) && (theoretical || !stopped);
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType t, Direction s) {
        return 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType t, Direction s) {
        return ZpmEnergy.PACKET;
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType t, Direction s) {
        return ZpmEnergy.PACKET;
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType t, Direction s) {
        return ZpmEnergy.PACKET;
    }

    @Override
    public long getEnergyDemanded(EnergyType t, Direction s, long size) {
        return 0;
    }

    @Override
    public long getEnergyOffered(EnergyType t, Direction s, long size) {
        return 0;
    }

    @Override
    public Collection<EnergyType> getEnergyCapacitorTypes(Direction side) {
        return List.of(GregTechTags.Energy.QU);
    }

    @Override
    public long getEnergyStored(EnergyType t, Direction s) {
        return t == GregTechTags.Energy.QU ? totalEnergy() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType t, Direction s) {
        return t == GregTechTags.Energy.QU ? ZpmEnergy.CAPACITY + ZpmEnergy.PACKET * 320 : 0;
    }

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return inventory;
    }

    @Override
    protected void saveData(CompoundTag t, @Nullable HolderLookup.Provider lookup) {
        super.saveData(t, lookup);
        t.put(INVENTORY_KEY, HandlerNbt.save(inventory, lookup));
        t.putLong("gt.zpm.buffer", buffer);
        t.putBoolean("gt.stopped", stopped);
    }

    @Override
    protected void loadData(CompoundTag t, @Nullable HolderLookup.Provider lookup) {
        super.loadData(t, lookup);
        if (t.contains(INVENTORY_KEY)) HandlerNbt.load(inventory, t.getCompound(INVENTORY_KEY), lookup);
        buffer = gregtech.engine.energy.ZpmWorkRules.savedBuffer(t.getLong("gt.zpm.buffer"));
        stopped = t.getBoolean("gt.stopped");
    }
}
