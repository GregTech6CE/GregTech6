package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.PartKey;
import gregtech.bridge.stack.HandlerNbt;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.machine.GTFacingMachineBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechConstants;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.MachineSpec;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Burning boxes share a front hatch, fuel/ash slots and an upward, lossy HU outlet. */
abstract class BurningBoxBaseBlockEntity extends MachineBlockEntity implements WithMachineEnergy, CoverDrops.Machine {
    private static final PartKey<GTItemStackHandler> INVENTORY =
            new PartKey<>("gt6ce:inventory", GTItemStackHandler.class);
    protected final MachineSpec spec;
    protected final GTItemStackHandler inventory;
    protected long energy;
    protected boolean burning;

    @Nullable
    protected ItemStack pendingAsh;

    protected BurningBoxBaseBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int slots) {
        super(type, pos, state, StateFormat.FLAT);
        spec = ((GTFacingMachineBlock) state.getBlock()).spec();
        inventory = parts.add(INVENTORY, c -> new GTItemStackHandler(slots) {
            @Override
            protected void onContentsChanged(int slot) {
                BurningBoxBaseBlockEntity.this.setChanged();
            }
        });
        exposeItems(side -> side == getFrontFacing() ? null : automation);
    }

    protected abstract boolean acceptsFuel(ItemStack stack);

    private final GTItemHandler automation = new GTItemHandler() {
        public int getSlots() {
            return inventory.getSlots();
        }

        public ItemStack getStackInSlot(int slot) {
            return inventory.getStackInSlot(slot);
        }

        public int getSlotLimit(int slot) {
            return inventory.getSlotLimit(slot);
        }

        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && getSlots() > 0 && acceptsFuel(stack);
        }

        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? inventory.insertItem(slot, stack, simulate) : stack;
        }

        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == 1 && getSlots() > 1 ? inventory.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }
    };

    @Override
    public void setBlockState(BlockState state) {
        Direction oldFacing = getFrontFacing();
        super.setBlockState(state);
        if (getFrontFacing() != oldFacing) invalidateBlockCapabilities();
    }

    public boolean isBurning() {
        return burning;
    }

    protected final void emitHeat(long rate) {
        if (energy >= rate) {
            EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.HU, Direction.UP, 1, rate, this);
            energy -= rate;
        }
    }

    protected final void flushPendingAsh() {
        if (pendingAsh == null || pendingAsh.isEmpty() || inventory.getSlots() < 2) return;
        ItemStack leftover = inventory.insertItem(1, pendingAsh, false);
        pendingAsh = leftover.isEmpty() ? null : leftover;
    }

    public MachineSpec spec() {
        return spec;
    }

    public Direction getFrontFacing() {
        if (getBlockState().getBlock() instanceof GTFacingMachineBlock facingBlock) {
            return facingBlock.getFrontFacing(getBlockState());
        }
        return Direction.NORTH;
    }

    protected BlockPos frontPos() {
        return worldPosition.relative(getFrontFacing());
    }

    protected boolean isFrontAir() {
        if (level == null) {
            return false;
        }
        BlockState front = level.getBlockState(frontPos());
        return front.isAir() || front.canBeReplaced();
    }

    protected void setMachineLit(boolean lit) {
        if (level == null
                || level.isClientSide
                || !(getBlockState().getBlock() instanceof GTFacingMachineBlock machineBlock)) {
            return;
        }
        BlockState state = getBlockState();
        if (state.getValue(GTFacingMachineBlock.LIT) != lit) {
            level.setBlock(worldPosition, state.setValue(GTFacingMachineBlock.LIT, lit), 3);
        }
    }

    /** Drops fuel, ash, and pending ash when the block is removed (GT6 inventory spill). */
    public void dropContents() {
        if (level == null || level.isClientSide) {
            return;
        }
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                gregtech.util.GTItemDrops.dropItemStack(
                        level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
                inventory.setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
        if (pendingAsh != null && !pendingAsh.isEmpty()) {
            gregtech.util.GTItemDrops.dropItemStack(
                    level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), pendingAsh);
            pendingAsh = null;
        }
    }

    @Override
    public boolean isEnergyType(EnergyType energyType, @Nullable Direction side, boolean emitting) {
        return emitting && energyType == GregTechTags.Energy.HU;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return side == Direction.UP && WithMachineEnergy.super.isEnergyEmittingTo(energyType, side, theoretical);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return List.of(GregTechTags.Energy.HU);
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType energyType, @Nullable Direction side) {
        return 0;
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long getEnergyDemanded(EnergyType energyType, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        // The fuel type, not the old inventory tag, determines whether this box has slots.
        if (tag.contains("gt.inv")) HandlerNbt.load(tag, "gt.inv", inventory, lookup);
        else inventory.setSize(inventory.getSlots());
        energy = tag.getLong(GregTechConstants.NBT_ENERGY);
        burning = tag.getBoolean(GregTechConstants.NBT_ACTIVE);
        pendingAsh =
                tag.contains("gt.pending_ash") ? NbtCompat.readItem(tag.getCompound("gt.pending_ash"), lookup) : null;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        HandlerNbt.save(tag, "gt.inv", inventory, lookup);
        tag.putLong(GregTechConstants.NBT_ENERGY, energy);
        tag.putBoolean(GregTechConstants.NBT_ACTIVE, burning);
        if (pendingAsh != null && !pendingAsh.isEmpty())
            tag.put("gt.pending_ash", NbtCompat.saveItem(pendingAsh, lookup));
    }
}
