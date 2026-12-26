package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.platform.machine.PartKey;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.HandlerNbt;
import gregtech.bridge.stack.RegistryContext;
import gregtech.content.block.energy.ZpmDischargerBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechTags;
import gregtech.content.energy.ZpmEnergy;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.GeneratedEnergy;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 11170/11171: one artifact, QU buffer, one front packet per tick. */
public final class ZpmDischargerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                MachineControl.Provider,
                gregtech.engine.inventory.BlockContents {
    public static final String INVENTORY_KEY = "gt.zpm.inventory";

    @Override
    public boolean keepsMachineItemField(String key) {
        return INVENTORY_KEY.equals(key);
    }

    private static final PartKey<GeneratedEnergy> OUTPUT =
            new PartKey<>("gt6ce:generated_energy", GeneratedEnergy.class);
    private static final PartKey<ControlPanel> CONTROL = new PartKey<>("gt6ce:control", ControlPanel.class);
    private static final PartKey<GTItemStackHandler> MODULE = new PartKey<>("gt6ce:module", GTItemStackHandler.class);

    private final GeneratedEnergy output;
    private final ControlPanel panel;
    private boolean emitted;
    private final MachineControl control = new MachineControl() {
        @Override
        public boolean available() {
            return panel.view().available();
        }

        @Override
        public boolean enabled() {
            return panel.view().enabled();
        }

        @Override
        public boolean setEnabled(boolean value) {
            return panel.view().setEnabled(value);
        }

        @Override
        public boolean running() {
            return panel.view().running();
        }

        @Override
        public boolean active() {
            return panel.view().active();
        }

        @Override
        public long progress() {
            return available() ? output.stored() : 0;
        }

        @Override
        public long progressMax() {
            return available() ? ZpmEnergy.PACKET * 320 : 0;
        }
    };

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    private int tick;
    private final GTItemStackHandler inventory = parts.add(MODULE, c -> new GTItemStackHandler(1) {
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
    });

    public ZpmDischargerBlockEntity(BlockPos p, BlockState s) {
        super(gregtech.content.registry.GTBlockEntities.ZPM_DISCHARGER.get(), p, s, StateFormat.FLAT);
        output = parts.add(
                OUTPUT,
                c -> new GeneratedEnergy(
                        c,
                        ZpmEnergy.PACKET,
                        1,
                        80,
                        (size, packets) ->
                                EnergyTransfer.emitEnergyToSide(outputType(), front(), size, packets, this)));
        panel = parts.add(
                CONTROL,
                c -> new ControlPanel(c, () -> getBlockState().getValue(ZpmDischargerBlock.ACTIVE), () -> emitted));
        exposeItems(side -> inventory);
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
        return panel.stopped();
    }

    public void toggleStopped() {
        machineControl(null).setEnabled(panel.stopped());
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
        return output.stored() + ZpmEnergy.stored(inventory.getStackInSlot(0));
    }

    @Override
    protected void tickServer(ServerLevel level) {
        emitted = false;
        var module = inventory.getStackInSlot(0);
        boolean loaded = isLoadedModule(module);
        if (tick++ % 20 == 0 && loaded && output.needed() > 0) {
            long taken = gregtech.engine.energy.ZpmWorkRules.refillAmount(output.stored(), ZpmEnergy.stored(module));
            if (output.generate(taken)) {
                ZpmEnergy.set(module, ZpmEnergy.stored(module) - taken);
                setChanged();
            }
        }
        boolean hadOutput = output.hasPacket();
        if (panel.allows(loaded)) emitted = output.emit(level.getGameTime()) > 0;
        if (!canMutate()) return;
        boolean active = panel.allows(loaded) && output.hasPacket();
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
        return t == outputType() && (s == null || s == front()) && (theoretical || !panel.stopped());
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
    protected void writeMachine(CompoundTag t, @Nullable HolderLookup.Provider lookup) {
        t.put(INVENTORY_KEY, HandlerNbt.save(inventory, lookup));
        t.putLong("gt.zpm.buffer", output.stored());
        t.putBoolean("gt.stopped", panel.stopped());
    }

    @Override
    protected void readMachine(CompoundTag t, @Nullable HolderLookup.Provider lookup) {
        inventory.setSize(1);
        HandlerNbt.load(t, INVENTORY_KEY, inventory, lookup);
        output.restore(gregtech.engine.energy.ZpmWorkRules.savedBuffer(t.getLong("gt.zpm.buffer")));
        panel.restoreStopped(t.getBoolean("gt.stopped"));
    }
}
