package gregtech.engine.fluid;

import gregtech.engine.stack.StackCompat;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}
import java.util.function.IntFunction;
import java.util.function.ToLongFunction;
import java.util.function.ToIntFunction;

/** Adapts native fluid identity, capability calls and persistence to one physical tank. */
public class FluidTankGT implements FluidTransferSource, FluidTransferReceiver {
    private final LongFluidStorage<FluidStack> storage;
    private long maxTemperature = Long.MAX_VALUE;
    private Runnable onChanged = () -> {};

    public FluidTankGT(long capacity) {
        storage = new LongFluidStorage<>(capacity, StackCompat::sameFluid, FluidTankGT::fluidKey);
    }

    public FluidTankGT() {
        this(Long.MAX_VALUE);
    }

    public FluidTankGT setOnChanged(Runnable v) {
        onChanged = v;
        return this;
    }

    public FluidTankGT setPreventDraining(boolean v) {
        storage.preventDraining(v);
        return this;
    }

    public FluidTankGT setKeepFilterOnEmpty(boolean v) {
        storage.keepFilterOnEmpty(v);
        return this;
    }

    public FluidTankGT setVoidExcess(boolean v) {
        storage.voidExcess(v);
        return this;
    }

    public boolean setAdjustableCapacity(ToLongFunction<String> indexedSizes, long multiplier) {
        return storage.adjustableCapacity(indexedSizes, multiplier);
    }

    public FluidTankGT setMaxTemperature(long v) {
        maxTemperature = v;
        return this;
    }

    public long maxTemperature() {
        return maxTemperature;
    }

    // Capacity policies use the source fluid's registry ID. Mixing also checks stack metadata.
    private static String fluidKey(FluidStack value) {
        if (value == null || value.isEmpty()) return null;
        var source = ContainerFluidIdentity.source(value.getFluid());
        return source.builtInRegistryHolder().key().location().toString();
    }

    private static FluidStack snapshot(FluidStack value) {
        return value.isEmpty() ? null : FluidCompat.copyWithAmount(value, 1);
    }

    public long add(long offered) {
        long previous = getAmount();
        long accepted = storage.add(offered);
        if (getAmount() != previous) onChanged.run();
        return accepted;
    }

    public long add(long offered, FluidStack match) {
        var current = storage.fluid();
        return match == null || match.isEmpty() || current == null
                || !StackCompat.sameFluid(current, ContainerFluidIdentity.canonical(match)) ? 0 : add(offered);
    }

    public long remove(long requested) {
        long removed = storage.remove(requested);
        if (removed > 0) onChanged.run();
        return removed;
    }

    public boolean drainAll(long requested) {
        if (!storage.drainAll(requested)) return false;
        onChanged.run();
        return true;
    }

    /** Replace the whole tank. A pending transfer takes precedence over this operation. */
    public boolean setFluid(FluidStack value, long amount) {
        FluidStack identity = snapshot(ContainerFluidIdentity.canonical(value));
        FluidStack previous = storage.fluid();
        long previousAmount = getAmount();
        if (!storage.replace(identity, amount)) return false;
        if (previousAmount != getAmount() || !sameIdentity(previous, identity)) onChanged.run();
        return true;
    }

    public boolean setFluid(FluidStack value) {
        return setFluid(value, value.getAmount());
    }

    public boolean setEmpty() {
        return setFluid(FluidStack.EMPTY, 0);
    }

    private static boolean sameIdentity(FluidStack first, FluidStack second) {
        return first == null || second == null ? first == second : StackCompat.sameFluid(first, second);
    }

    public long capacity() {
        return storage.capacity();
    }

    public long capacity(FluidStack value) {
        return storage.capacity(fluidKey(value));
    }

    /** Total capacity for a source fluid's registry ID. */
    public long capacity(String key) {
        return storage.capacity(key);
    }

    public long baseCapacity() {
        return storage.baseCapacity();
    }

    public boolean setCapacity(long value) {
        return storage.resize(value, false);
    }

    /** Reapply a machine's configured limit without discarding fluid from an older save. */
    public boolean setCapacityPreservingContents(long value) {
        return storage.resize(value, true);
    }

    public long getAmount() {
        return storage.amount();
    }

    public boolean hasPendingTransfer() {
        return storage.hasPendingTransfer();
    }

    public static boolean anyPendingTransfer(FluidTankGT[] tanks) {
        for (var tank : tanks) if (tank.hasPendingTransfer()) return true;
        return false;
    }

    public boolean hasPendingOutput() {
        return storage.hasPendingOutput();
    }

    public FluidStack getFluid() {
        FluidStack fluid = storage.fluid();
        return fluid == null ? FluidStack.EMPTY : FluidCompat.copyWithAmount(fluid, bindInt(getAmount()));
    }

    public FluidStack availableFluid() {
        int amount = bindInt(storage.drainable(Integer.MAX_VALUE));
        return amount == 0 ? FluidStack.EMPTY : FluidCompat.copyWithAmount(storage.fluid(), amount);
    }

    /** Debits a validated plan without notifying observers until the owner has installed its result. */
    public static boolean consumeAvailable(FluidTankGT[] tanks, List<FluidStack> before,
            List<FluidStack> remaining, Runnable commit) {
        int[] consumed = new int[tanks.length];
        for (int i = 0; i < tanks.length; i++) {
            var expected = before.get(i);
            var storage = tanks[i].storage;
            if (expected.getAmount() != storage.drainable(Integer.MAX_VALUE)
                    || !expected.isEmpty() && !sameIdentity(expected, storage.fluid())) return false;
            consumed[i] = expected.getAmount() - remaining.get(i).getAmount();
        }
        for (int i = 0; i < tanks.length; i++) {
            if (consumed[i] > 0) tanks[i].storage.remove(consumed[i]);
        }
        commit.run();
        for (int i = 0; i < tanks.length; i++) {
            if (consumed[i] > 0) tanks[i].onChanged.run();
        }
        return true;
    }

    public FluidStack getFluidLong() {
        FluidStack fluid = storage.fluid();
        return fluid == null ? FluidStack.EMPTY : fluid.copy();
    }

    public boolean isEmpty() {
        return getAmount() == 0;
    }

    /** Whether this tank already holds or has reserved input for the fluid. */
    public boolean contains(FluidStack stack) {
        return stack != null && !stack.isEmpty() && storage.matches(ContainerFluidIdentity.canonical(stack));
    }

    public int getCapacity() {
        return bindInt(capacity());
    }

    /** Hazard admission is the owning BE's responsibility, as in the original. */
    public boolean isFluidValid(FluidStack stack) {
        return true;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return getFluid();
    }

    @Override
    public int getTankCapacity(int tank) {
        return getCapacity();
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return isFluidValid(stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        resource = ContainerFluidIdentity.canonical(resource);
        if (resource.isEmpty()) return 0;
        if (!action.execute()) return bindInt(storage.fillable(resource, resource.getAmount()));
        long accepted = storage.fill(snapshot(resource), resource.getAmount());
        if (accepted > 0) onChanged.run();
        return bindInt(accepted);
    }

    /** Reserve admission before calling an external source, which may be unable to take fluid back. */
    @Override
    public int receiveTransfer(FluidStack resource, IntFunction<FluidStack> supply) {
        resource = ContainerFluidIdentity.canonical(resource);
        if (resource.isEmpty()) return 0;
        var reservation = storage.reserveInput(snapshot(resource), resource.getAmount());
        if (reservation == null) return 0;
        int delivered = 0;
        try {
            FluidStack received = ContainerFluidIdentity.canonical(supply.apply(bindInt(reservation.amount())));
            if (!received.isEmpty()) {
                if (!StackCompat.sameFluid(reservation.fluid(), received) || received.getAmount() > reservation.amount())
                    throw new IllegalStateException("Fluid source returned a different fluid or too much fluid");
                delivered = received.getAmount();
            }
        } finally {
            storage.settle(reservation, delivered);
        }
        if (delivered > 0) FluidTransferNotifications.afterSettlement(supply, onChanged);
        return delivered;
    }

    /** Negotiate the receiving port's limit while the whole offered quantity is reserved. */
    public int pushUpTo(BlockEntity owner, Direction output, FluidEndpoint target, int maximum) {
        return pushUpTo(owner, output, target, maximum, () -> true);
    }

    public int pushUpTo(BlockEntity owner, Direction output, FluidEndpoint target, int maximum,
            BooleanSupplier outletOpen) {
        var origin = FluidEndpoint.capture(target.level(), owner.getBlockPos(), output);
        if (origin == null || origin.owner() != owner || !outletOpen.getAsBoolean()) return 0;
        var delivery = new FluidTransferSource.Delivery();
        return delivery.complete(owner, output, target,
                () -> transferOut(drain(maximum, FluidAction.SIMULATE), reserved -> delivery.prepare(() -> {
            var receiver = target.resolve();
            if (receiver == null) return 0;
            int allowed = Math.min(reserved.getAmount(), receiver.fill(reserved.copy(), FluidAction.SIMULATE));
            if (allowed <= 0) return 0;
            var current = target.resolve();
            if (current == null || !outletOpen.getAsBoolean() || !origin.isCurrent() || !target.isCurrent()) return 0;
            return delivery.execute(FluidCompat.copyWithAmount(reserved, allowed), current);
        })));
    }

    /** Move between two owned physical tanks, settling both long amounts before notifying either owner. */
    public long transferTo(FluidTankGT target, long maximum) {
        if (this == target) return 0;
        var identity = storage.fluid();
        long moved = target.storage.fillable(identity, storage.drainable(maximum));
        if (moved > 0) {
            storage.remove(moved);
            target.storage.fill(identity, moved);
            onChanged.run();
            target.onChanged.run();
        }
        return moved;
    }

    @Override
    public int transferOut(FluidStack resource, ToIntFunction<FluidStack> receive) {
        resource = ContainerFluidIdentity.canonical(resource);
        if (resource.isEmpty()) return 0;
        var reservation = storage.reserveOutput(resource, resource.getAmount());
        if (reservation == null) return 0;
        return FluidTransferSource.settleOutput(storage, reservation,
                FluidCompat.copyWithAmount(reservation.fluid(), bindInt(reservation.amount())), receive, onChanged);
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        resource = ContainerFluidIdentity.canonical(resource);
        if (resource.isEmpty() || !sameIdentity(storage.fluid(), resource)) return FluidStack.EMPTY;
        return drain(resource.getAmount(), action);
    }

    @Override
    public FluidStack drain(int requested, FluidAction action) {
        FluidStack fluid = storage.fluid();
        int removed = bindInt(action.execute() ? storage.remove(requested) : storage.drainable(requested));
        if (removed == 0) return FluidStack.EMPTY;
        if (action.execute()) onChanged.run();
        return FluidCompat.copyWithAmount(fluid, removed);
    }

    public static int bindInt(long value) {
        return LongFluidStorage.bindInt(value);
    }

    public void writeToNBT(net.minecraft.nbt.CompoundTag tag,
            @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        tag.putLong("Amount", getAmount());
        tag.putLong("Capacity", baseCapacity());
        FluidStack fluid = storage.fluid();
        if (fluid != null) tag.put("Fluid", gregtech.engine.stack.NbtCompat.saveFluid(fluid, lookup));
    }

    public boolean readFromNBT(net.minecraft.nbt.CompoundTag tag,
            @org.jetbrains.annotations.Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        if (hasPendingTransfer()) return false;
        FluidStack fluid = tag.contains("Fluid")
                ? gregtech.engine.stack.NbtCompat.readFluid(tag.getCompound("Fluid"), lookup) : FluidStack.EMPTY;
        return storage.restore(snapshot(ContainerFluidIdentity.canonical(fluid)), tag.getLong("Amount"),
                tag.contains("Capacity") ? tag.getLong("Capacity") : null);
    }
}
