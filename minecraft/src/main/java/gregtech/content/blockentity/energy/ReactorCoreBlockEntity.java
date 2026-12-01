package gregtech.content.blockentity.energy;

import gregtech.content.blockentity.GTBlockEntity;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidEndpoint;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.FluidTransferAccess;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.stack.NbtCompat;
import gregtech.engine.stack.StackCompat;
import gregtech.content.nuclear.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.capabilities.*;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
*///?} else {
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
//?}
import java.util.*;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

import javax.annotation.Nullable;

/** Original one/four-rod cores. Heat is converted into hot coolant, never emitted as free HU. */
public class ReactorCoreBlockEntity extends GTBlockEntity implements BlockContents, gregtech.engine.fluid.FluidToolTarget, gregtech.api.platform.machine.MachineControl.Provider {
    private static final long COOLANT_TANK_CAPACITY = 64_000;

    public final ItemStack[] rods;
    public final int[] neutrons;
    private final List<ItemStack> legacyOverflow = new ArrayList<>();
    public final FluidTankGT input = new FluidTankGT(COOLANT_TANK_CAPACITY).setOnChanged(this::coolantChanged);
    public final FluidTankGT output = new FluidTankGT(COOLANT_TANK_CAPACITY).setOnChanged(this::setChanged);
    public long storedHeat, lastHeat;
    public boolean stopped = true, failed;
    private FluidStack displayedCoolant = FluidStack.EMPTY;
//? if >=1.21.1 {
//?} else {
    private LazyOptional<IFluidHandler> fluidCap;
    private LazyOptional<net.minecraftforge.items.IItemHandler> itemCap;
//?}
    private int disabledSlots;
    private final gregtech.api.platform.machine.MachineControl control = gregtech.engine.machine.MachineControls.switchable(this,
            () -> !this.stopped, value -> setStopped(!value), () -> this.lastHeat > 0, () -> this.lastHeat > 0,
            this::disabledSlots, this::setDisabledSlots);

    @Override
    public gregtech.api.platform.machine.MachineControl machineControl(Direction side) {
        return control;
    }

    public ReactorCoreBlockEntity(BlockPos pos, BlockState state) {
        this(gregtech.content.registry.GTBlockEntities.REACTOR_CORE.get(), pos, state, 1);
    }

    protected ReactorCoreBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int count) {
        super(type, pos, state);
        rods = new ItemStack[count];
        Arrays.fill(rods, ItemStack.EMPTY);
        neutrons = new int[count];
        var distilled = ReactorCoolantRules.DISTILLED;
        var steam = GTFluids.still(distilled.output);
        if (steam != null) {
            String steamId = steam.getId().toString();
            output.setAdjustableCapacity(key -> steamId.equals(key) ? COOLANT_TANK_CAPACITY : 0, distilled.expansion);
        }
    }

    public static boolean isFuelRod(ItemStack stack) {
        return RodPhysics.definition(stack) != null;
    }

    public int rodCount() {
        return (int) Arrays.stream(rods).filter(s -> !s.isEmpty()).count();
    }

    public int overflowCount() {
        return legacyOverflow.size();
    }

    public boolean insertRod(ItemStack stack) {
        for (int i = 0; i < rods.length; i++)
            if (insertRod(i, stack)) return true;
        return false;
    }

    public boolean insertRod(int slot, ItemStack stack) {
        if (slot < 0 || slot >= rods.length || !isFuelRod(stack) || !rods[slot].isEmpty()) return false;
        rods[slot] = stack.copyWithCount(1);
        changed();
        return true;
    }

    public boolean insertHandRod(int slot, ItemStack stack) {
        if (!insertRod(slot, stack)) return false;
        setStopped(true);
        return true;
    }

    public ItemStack removeRod() {
        if (!legacyOverflow.isEmpty()) {
            var stack = legacyOverflow.remove(legacyOverflow.size() - 1);
            changed();
            return stack;
        }
        for (int i = rods.length - 1; i >= 0; i--)
            if (!rods[i].isEmpty()) return removeRod(i);
        return ItemStack.EMPTY;
    }

    public ItemStack removeRod(int slot) {
        if (slot < 0 || slot >= rods.length) return ItemStack.EMPTY;
        var stack = rods[slot];
        rods[slot] = ItemStack.EMPTY;
        neutrons[slot] = 0;
        changed();
        return stack;
    }

    public void setStopped(boolean value) {
        stopped = value;
        if (value) Arrays.fill(neutrons, 0);
        if (!value) failed = false;
        changed();
    }

    public int disabledSlots() {
        return disabledSlots;
    }

    public void setDisabledSlots(int mask) {
        disabledSlots = mask & ((1 << rods.length) - 1);
        changed();
    }

    public boolean slotActive(int slot) {
        return !stopped && (rods.length == 1 || (disabledSlots & (1 << slot)) == 0);
    }

    public long neutronTotal() {
        long total = 0;
        for (int n : neutrons) total += n;
        return total;
    }

    /** Source GeigerCounter sums the installed nuclear rods, including coolant modifiers. */
    public long neutronMaximum() {
        long total = 0;
        var coolant = coolant();
        for (var stack : rods) {
            var rod = RodPhysics.definition(stack);
            if (rod != null && rod.kind() == gregtech.content.nuclear.ReactorRodCatalog.Kind.NUCLEAR)
                total += coolant == null ? rod.maximum() : coolant.maximum(rod);
        }
        return Math.min(Integer.MAX_VALUE, total);
    }

    public ReactorCoolants coolant() {
        return ReactorCoolants.of(input.getFluid());
    }

    /** The original coolant surface has a fixed height: only identity/empty transitions need a visual update. */
    private void coolantChanged() {
        setChanged();
        var current = input.getFluid();
        boolean same = StackCompat.sameFluid(current, displayedCoolant);
        if (current.isEmpty() && displayedCoolant.isEmpty() || !current.isEmpty() && !displayedCoolant.isEmpty() && same) return;
        displayedCoolant = current.copy();
        if (!displayedCoolant.isEmpty()) displayedCoolant.setAmount(1);
        changed();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ReactorCoreBlockEntity be) {
        // Source ordinary tick exports old contents before the world-end reaction/cooling phases.
        be.pushFluids();
        ReactorNetwork.enqueue(be);
    }

    public void react() {
        var coolant = coolant();
        lastHeat = 0;
        for (int i = 0; i < rods.length; i++)
            if (slotActive(i)) {
                var reaction = RodPhysics.react(rods[i], neutrons[i], coolant);
                rods[i] = reaction.stack();
                lastHeat += reaction.heat();
            }
        if (coolant != null) lastHeat = RodPhysics.ceil(lastHeat, coolant.heatDivider);
        storedHeat = Math.min(Long.MAX_VALUE - lastHeat, storedHeat) + lastHeat;
        if (!coolHeat() && rodCount() > 0) fail();
        if (level.getGameTime() % 20 == 10 && neutronTotal() > 0) irradiate(1);
        setChanged();
        if (level.getGameTime() % 20 == 0) changed();
    }

    /** Whole-batch simulation before mutation: blocked output never consumes coolant. */
    public boolean coolHeat() {
        // A nested cooling request during a port callback can wait for the normal reaction phase.
        if (storedHeat <= 0 || hasPendingFluidTransfer()) return true;
        var coolant = coolant();
        if (coolant == null) return lastHeat == 0;
        long units = storedHeat / coolant.heat;
        if (units == 0) return true;
        if (coolant.outputFluid() == null || units > input.getAmount() || units>Integer.MAX_VALUE / coolant.expansion) return false;
        var result = new FluidStack(coolant.outputFluid(), (int)(units * coolant.expansion));
        int made = output.receiveTransfer(result, room -> {
            if (room != result.getAmount() || !input.drainAll(units)) return FluidStack.EMPTY;
            storedHeat -= units * coolant.heat;
            return result;
        });
        return made == result.getAmount();
    }

    private void fail() {
        failed = true;
        stopped = true;
        irradiate(2);
        Arrays.fill(rods, ItemStack.EMPTY);
        Arrays.fill(neutrons, 0);
//? if >=1.21.1 {
        /*level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
*///?} else {
        level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
//?}
        // GT6 source deliberately leaves terrain explosions disabled; only installed rods are destroyed.
        changed();
    }

    private void irradiate(int multiplier) {
        long exposure = RodPhysics.ceil(neutronTotal(), 256) * multiplier;
        if (exposure <= 0) return;
        int range = multiplier == 1 ? 200 : 500;
        var bounds = new net.minecraft.world.phys.AABB(
                worldPosition.getX() - range, level.getMinBuildHeight(), worldPosition.getZ() - range,
                worldPosition.getX() + range + 1, level.getMaxBuildHeight(), worldPosition.getZ() + range + 1);
        for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, bounds)) {
            int strength = RodPhysics.bound((long)(exposure - entity.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition))));
            if (strength > 0) ReactorRadiation.apply(entity, (int) RodPhysics.ceil(strength, 10), strength);
        }
    }

    public Direction outputSide() {
        return getBlockState().getValue(ReactorPorts.HOT);
    }

    public Direction coldOutputSide() {
        return getBlockState().getValue(ReactorPorts.COLD);
    }

    public void pushFluids() {
        if (level == null || level.isClientSide) return;
        if (coldOutputSide() != outputSide()) pushTank(input, coldOutputSide(), Math.max(0, input.getAmount() - input.capacity() / 2));
        pushTank(output, outputSide(), output.getAmount());
    }

    private void pushTank(FluidTankGT tank, Direction side, long limit) {
        if (tank.isEmpty() || limit <= 0) return;
        var target = FluidEndpoint.capture(level, worldPosition.relative(side), side.getOpposite());
        if (target != null) tank.pushUpTo(this, side, target, FluidTankGT.bindInt(limit));
    }

    /** Automation may only touch stopped slots; direct player insertion stops the whole core. */
    public final IItemHandler items = new IItemHandler() {
        public int getSlots() {
            return rods.length;
        }

        public ItemStack getStackInSlot(int slot) {
            return slot >= 0 && slot < rods.length ? rods[slot].copy() : ItemStack.EMPTY;
        }

        public int getSlotLimit(int slot) {
            return 1;
        }

        public boolean isItemValid(int slot, ItemStack stack) {
            return !isRemoved() && slot >= 0 && slot < rods.length && !slotActive(slot) && isFuelRod(stack);
        }

        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack) || !rods[slot].isEmpty()) return stack;
            if (!simulate) insertRod(slot, stack);
            return stack.getCount() == 1 ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - 1);
        }

        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (isRemoved() || slot < 0 || slot >= rods.length || amount <= 0 || slotActive(slot)) return ItemStack.EMPTY;
            return simulate ? rods[slot].copy() : removeRod(slot);
        }
    };
    public final IFluidHandler fluids = new IFluidHandler() {

        public int getTanks() {
            return 2;
        }

        public FluidStack getFluidInTank(int n) {
            return (n == 0 ? input : output).getFluid().copy();
        }

        public int getTankCapacity(int n) {
            return (int)(n == 0 ? input : output).capacity();
        }

        public boolean isFluidValid(int n, FluidStack s) {
            return n == 0 && ReactorCoolants.of(s) != null;
        }

        public int fill(FluidStack s, FluidAction a) {
            return !isRemoved() && isFluidValid(0, s) ? input.fill(s, a) : 0;
        }

        public FluidStack drain(FluidStack s, FluidAction a) {
            return output.drain(s, a);
        }

        public FluidStack drain(int n, FluidAction a) {
            return output.drain(n, a);
        }
    };

    /** Hand containers can also recover unused coolant; automation drains output only. */
    public final IFluidHandler handFluids = new FluidTransferAccess() {

        private FluidTankGT drainTank() {
            return output.isEmpty() ? input : output;
        }

        @Override
        public Integer receiveReserved(FluidStack stack, IntFunction<FluidStack> supply) {
            return !isRemoved() && isFluidValid(0, stack) ? input.receiveTransfer(stack, supply) : 0;
        }

        @Override
        public Integer offerReserved(FluidStack stack, ToIntFunction<FluidStack> accept) {
            return permitsReservedOutput(stack) ? drainTank().transferOut(stack, accept) : 0;
        }

        @Override
        public boolean permitsReservedOutput(FluidStack stack) {
            return !isRemoved();
        }

        public int getTanks() {
            return 2;
        }

        public FluidStack getFluidInTank(int n) {
            return fluids.getFluidInTank(n);
        }

        public int getTankCapacity(int n) {
            return fluids.getTankCapacity(n);
        }

        public boolean isFluidValid(int n, FluidStack s) {
            return fluids.isFluidValid(n, s);
        }

        public int fill(FluidStack s, FluidAction a) {
            return fluids.fill(s, a);
        }

        public FluidStack drain(int n, FluidAction a) {
            return drainTank().drain(n, a);
        }

        public FluidStack drain(FluidStack s, FluidAction a) {
            return drainTank().drain(s, a);
        }
    };

    /** Funnels fill coolant into the input tank; taps and nozzles drain output first, then input. */
    @Override
    public IFluidHandler fluidToolHandler(Direction side, boolean filling) {
        return isRemoved() ? null
                : filling ? new gregtech.engine.fluid.FluidPort(fluids, true, false) : handFluids;
    }
//? if >=1.21.1 {
    /*public net.neoforged.neoforge.items.IItemHandler itemCapability(Direction side) {
        return isRemoved() ? null : items;
    }

    public IFluidHandler fluidCapability(Direction side) {
        return isRemoved() ? null : fluids;
    }

    public void restorePersistentState(CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
        if (!hasPendingFluidTransfer()) loadData(tag, lookup);
    }
*///?} else {
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @javax.annotation.Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            if (itemCap == null) itemCap = LazyOptional.of(() -> items);
            return itemCap.cast();
        }
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            if (fluidCap == null) fluidCap = LazyOptional.of(() -> fluids);
            return fluidCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        if (itemCap != null) {
            itemCap.invalidate();
            itemCap = null;
        }
        if (fluidCap != null) {
            fluidCap.invalidate();
            fluidCap = null;
        }
    }
//?}

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putInt("gt.disabled_slots", disabledSlots);
        tag.putInt("gt.reactor_version", 1);
        tag.putBoolean("gt.stopped", stopped);
        tag.putBoolean("gt.failed", failed);
        tag.putLong("gt.heat", storedHeat);
        tag.putLong("gt.last_heat", lastHeat);
        tag.putIntArray("gt.neutrons", neutrons);
        var list = new ListTag();
        for (var rod : rods) list.add(NbtCompat.saveItem(rod, lookup));
        tag.put("gt.rods", list);
        var excess = new ListTag();
        for (var rod : legacyOverflow) excess.add(NbtCompat.saveItem(rod, lookup));
        tag.put("gt.overflow", excess);
        var in = new CompoundTag();
        NbtCompat.writeTank(input, in, lookup);
        tag.put("gt.input", in);
        var out = new CompoundTag();
        NbtCompat.writeTank(output, out, lookup);
        tag.put("gt.output", out);
    }

    @Override
    public boolean hasPendingFluidTransfer() {
        return input.hasPendingTransfer() || output.hasPendingTransfer();
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        Arrays.fill(rods, ItemStack.EMPTY);
        Arrays.fill(neutrons, 0);
        legacyOverflow.clear();
        input.setEmpty();
        output.setEmpty();
        disabledSlots = tag.getInt("gt.disabled_slots") & ((1 << rods.length) - 1);
        boolean current = tag.contains("gt.reactor_version");
        stopped = !current || tag.getBoolean("gt.stopped");
        failed = tag.getBoolean("gt.failed");
        storedHeat = Math.max(0, tag.getLong("gt.heat"));
        lastHeat = Math.max(0, tag.getLong("gt.last_heat"));
        if (current) {
            var counts = tag.getIntArray("gt.neutrons");
            for (int i = 0; i < Math.min(counts.length, neutrons.length); i++) neutrons[i] = Math.max(0, counts[i]);
        }
        var list = tag.getList("gt.rods", 10);
        for (int i = 0; i < list.size(); i++) {
            var entry = list.getCompound(i);
            var rod = NbtCompat.readItem(entry.contains("rod") ? entry.getCompound("rod") : entry, lookup);
            if (i < rods.length) rods[i] = rod;
            else if (!rod.isEmpty()) legacyOverflow.add(rod);
        }
        for (var raw : tag.getList("gt.overflow", 10)) {
            var rod = NbtCompat.readItem((CompoundTag) raw, lookup);
            if (!rod.isEmpty()) legacyOverflow.add(rod);
        }
        if (tag.contains("gt.input")) NbtCompat.readTank(input, tag.getCompound("gt.input"), lookup);
        else if (tag.contains("gt.coolant")) NbtCompat.readTank(input, tag.getCompound("gt.coolant"), lookup);
        else if (tag.contains("gt.water")) NbtCompat.readTank(input, tag.getCompound("gt.water"), lookup);
        if (tag.contains("gt.output")) NbtCompat.readTank(output, tag.getCompound("gt.output"), lookup);
        if (!current) input.setCapacity(Math.max(COOLANT_TANK_CAPACITY, input.getAmount()));
    }
    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeWithoutMetadata(tag, lookup);
    }
    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        for (int i = 0; i < rods.length; i++) {
            BlockContents.drop(this, rods[i]);
            rods[i] = ItemStack.EMPTY;
        }
        for (var rod : legacyOverflow) BlockContents.drop(this, rod);
        legacyOverflow.clear();
        setChanged();
    }
}
