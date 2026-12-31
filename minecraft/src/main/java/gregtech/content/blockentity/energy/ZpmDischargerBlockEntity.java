package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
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
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.EnergyView;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 11170/11171: one artifact, QU buffer, one front packet per tick. */
public final class ZpmDischargerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy.Output,
                CoverDrops.Machine,
                MachineControl.Provider,
                gregtech.engine.inventory.BlockContents {
    public static final String INVENTORY_KEY = "gt.zpm.inventory";

    @Override
    public boolean keepsMachineItemField(String key) {
        return INVENTORY_KEY.equals(key);
    }

    private final EnergyBuffer output;
    private final ControlPanel panel;
    private boolean emitted;

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return panel.view();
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
        super(gregtech.content.registry.GTBlockEntities.ZPM_DISCHARGER.get(), p, s, StateFormat.FLAT);
        output = EnergyBuffer.generator(
                context,
                ZpmEnergy.PACKET,
                1,
                80,
                (size, packets, receipt) ->
                        EnergyTransfer.emitEnergyToSide(outputType(), front(), size, packets, this, receipt));
        panel = new ControlPanel(
                context,
                () -> getBlockState().getValue(ZpmDischargerBlock.ACTIVE),
                () -> emitted,
                new ControlPanel.Meters(output::stored, () -> ZpmEnergy.PACKET * 320));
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
        if (state.getValue(ZpmDischargerBlock.ACTIVE) != active
                || state.getValue(ZpmDischargerBlock.LOADED) != loaded) {
            level.setBlockAndUpdate(
                    worldPosition,
                    state.setValue(ZpmDischargerBlock.ACTIVE, active).setValue(ZpmDischargerBlock.LOADED, loaded));
            if (!context.revalidate()) return;
        }
        if (hadOutput) MachineEnvironmentalChecks.tick(this);
    }

    @Override
    public EnergyType energyType() {
        return outputType();
    }

    @Override
    public EnergyView.Output energyStore() {
        return output;
    }

    @Override
    public boolean outputSide(@Nullable Direction side) {
        return side == null || side == front();
    }

    @Override
    public boolean outputEnabled() {
        return !panel.stopped();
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
        output.save(t, "gt.zpm.buffer");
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
