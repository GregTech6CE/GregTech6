package gregtech.engine.fluid;

import java.util.Map;
import java.util.function.ToLongFunction;
import org.jetbrains.annotations.Nullable;

/** Version-neutral fluid identity and persistence adapter over the shared long storage rules. */
public class FluidTankGT implements GTFluidHandler {
    private FluidKey fluid = FluidKey.EMPTY;
    private final LongFluidStorage storage;
    private long maxTemperature = Long.MAX_VALUE;
    private Runnable onChanged = () -> {};

    public FluidTankGT(long capacity) {
        storage = new LongFluidStorage(capacity);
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

    public FluidTankGT setAdjustableCapacity(Map<String, Long> v, long m) {
        storage.adjustableCapacity(v, m);
        return this;
    }

    public FluidTankGT setAdjustableCapacity(ToLongFunction<String> v, long m) {
        storage.adjustableCapacity(v, m);
        return this;
    }

    public FluidTankGT setMaxTemperature(long v) {
        maxTemperature = v;
        return this;
    }

    public long maxTemperature() {
        return maxTemperature;
    }

    // RecipeMap indexes capacities by fluid registry ID; several fluids may share one FluidType.
    private String key() {
        return fluidKey(fluid);
    }

    private static String fluidKey(@Nullable FluidKey value) {
        return value == null || value.isEmpty()
                ? null
                : value.fluid().builtInRegistryHolder().key().location().toString();
    }

    private static String fluidKey(@Nullable FluidAmount value) {
        return value == null || value.isEmpty() ? null : fluidKey(value.key());
    }

    public long add(long offered) {
        if (offered <= 0 || fluid.isEmpty()) return 0;
        long previous = getAmount();
        long accepted = storage.add(offered, key());
        if (getAmount() != previous) onChanged.run();
        return accepted;
    }

    public long add(long offered, @Nullable FluidAmount match) {
        return match == null
                        || match.isEmpty()
                        || fluid.isEmpty()
                        || ContainerFluidIdentity.source(match.fluid()) != fluid.fluid()
                ? 0
                : add(offered);
    }

    private void clearSpentIdentity() {
        if (getAmount() <= 0 && !storage.keepsFilterOnEmpty()) fluid = FluidKey.EMPTY;
    }

    public long remove(long requested) {
        if (storage.preventsDraining() || requested <= 0 || fluid.isEmpty()) return 0;
        long removed = storage.remove(requested);
        var previous = fluid;
        clearSpentIdentity();
        if (removed != 0 || previous != fluid) onChanged.run();
        return removed;
    }

    public boolean drainAll(long requested) {
        if (!storage.drainAll(requested)) return false;
        clearSpentIdentity();
        onChanged.run();
        return true;
    }

    public void setFluid(@Nullable FluidKey key, long amount) {
        FluidKey canonical = ContainerFluidIdentity.canonical(key);
        if (getAmount() == amount && fluid.equals(canonical)) return;
        fluid = canonical;
        storage.setAmount(amount);
        onChanged.run();
    }

    public void setFluid(@Nullable FluidAmount value, long amount) {
        setFluid(value == null ? FluidKey.EMPTY : value.key(), amount);
    }

    public void setFluid(@Nullable FluidAmount value) {
        if (value == null || value.isEmpty()) {
            setFluid(FluidKey.EMPTY, 0L);
        } else {
            setFluid(value.key(), value.amount());
        }
    }

    public void setEmpty() {
        if (fluid.isEmpty() && getAmount() == 0) return;
        fluid = FluidKey.EMPTY;
        storage.setAmount(0);
        onChanged.run();
    }

    private boolean sameIdentity(@Nullable FluidKey value) {
        return !fluid.isEmpty() && value != null && !value.isEmpty() && fluid.equals(value);
    }

    private boolean sameIdentity(@Nullable FluidAmount value) {
        return value != null && !value.isEmpty() && sameIdentity(value.key());
    }

    public long capacity() {
        return storage.capacity(key());
    }

    public long capacity(@Nullable FluidKey value) {
        return storage.capacity(fluidKey(value));
    }

    public long capacity(@Nullable FluidAmount value) {
        return storage.capacity(fluidKey(value));
    }

    public long capacity(String key) {
        return storage.capacity(key);
    }

    public long baseCapacity() {
        return storage.baseCapacity();
    }

    public void setCapacity(long value) {
        storage.setCapacity(value);
    }

    /** Reapply a machine's configured limit without discarding fluid from an older save. */
    public void setCapacityPreservingContents(long value) {
        storage.restore(storage.amount(), Math.max(0, value));
    }

    public long getAmount() {
        return storage.amount();
    }

    /** Stored fluid identity, which may remain non-empty at zero amount when {@code keepFilterOnEmpty} is set. */
    public FluidKey getFluidKey() {
        return fluid;
    }

    public FluidAmount getFluid() {
        return FluidAmount.of(fluid, getAmount());
    }

    /**
     * Preserves retained filter identity at zero amount (with amount clamped to at least 1)
     * while reporting full {@code long} amounts when non-empty.
     */
    public FluidAmount getFluidLong() {
        return fluid.isEmpty() ? FluidAmount.EMPTY : FluidAmount.of(fluid, Math.max(1L, getAmount()));
    }

    public boolean isEmpty() {
        return fluid.isEmpty() || getAmount() <= 0;
    }

    /** Whether this tank already holds the fluid, matching what {@link #fill} would accept. */
    public boolean contains(@Nullable FluidAmount stack) {
        return !fluid.isEmpty()
                && stack != null
                && !stack.isEmpty()
                && sameIdentity(ContainerFluidIdentity.canonical(stack.key()));
    }

    public int getCapacity() {
        return bindInt(capacity());
    }

    /** Hazard admission is the owning BE's responsibility, as in the original. */
    public boolean isFluidValid(FluidAmount stack) {
        return true;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return getFluid();
    }

    @Override
    public int getTankCapacity(int tank) {
        return getCapacity();
    }

    @Override
    public long getTankCapacityLong(int tank) {
        return capacity();
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return isFluidValid(stack);
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        resource = ContainerFluidIdentity.canonical(resource);
        if (resource.isEmpty()) return 0;
        if (fluid.isEmpty()) {
            int accepted = bindInt(Math.min(resource.amount(), capacity(resource)));
            if (accepted <= 0) return 0;
            if (action.execute()) {
                fluid = resource.key();
                storage.setAmount(accepted);
                onChanged.run();
            }
            return accepted;
        }
        if (!sameIdentity(resource)) return 0;
        int accepted = bindInt(Math.min(resource.amount(), capacity(resource) - getAmount()));
        if (accepted <= 0) return 0;
        if (action.execute()) {
            storage.setAmount(getAmount() + accepted);
            onChanged.run();
        }
        return accepted;
    }

    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        resource = ContainerFluidIdentity.canonical(resource);
        if (resource.isEmpty() || fluid.isEmpty() || storage.preventsDraining() || !sameIdentity(resource)) {
            return FluidAmount.EMPTY;
        }
        return drain(resource.amountInt(), action);
    }

    @Override
    public FluidAmount drain(int requested, FluidAction action) {
        if (requested <= 0 || fluid.isEmpty() || storage.preventsDraining()) return FluidAmount.EMPTY;
        int removed = bindInt(Math.min(requested, getAmount()));
        if (removed <= 0) return FluidAmount.EMPTY;
        FluidAmount result = FluidAmount.of(fluid, removed);
        if (action.execute()) {
            storage.remove(removed);
            clearSpentIdentity();
            onChanged.run();
        }
        return result;
    }

    public static int bindInt(long value) {
        return LongFluidStorage.bindInt(value);
    }

    public void writeToNBT(
            net.minecraft.nbt.CompoundTag tag, @Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        tag.putLong("Amount", getAmount());
        tag.putLong("Capacity", baseCapacity());
        if (!fluid.isEmpty())
            tag.put("Fluid", gregtech.engine.stack.NbtCompat.saveFluid(FluidAmount.of(fluid, 1L), lookup));
    }

    public void readFromNBT(
            net.minecraft.nbt.CompoundTag tag, @Nullable net.minecraft.core.HolderLookup.Provider lookup) {
        storage.restore(tag.getLong("Amount"), tag.contains("Capacity") ? tag.getLong("Capacity") : null);
        if (tag.contains("Fluid")) {
            fluid = gregtech.engine.stack.NbtCompat.readFluidAmount(tag.getCompound("Fluid"), lookup)
                    .key();
        } else {
            fluid = FluidKey.EMPTY;
        }
        // A removed or unknown fluid must not leave an amount without a fluid behind.
        if (fluid.isEmpty()) storage.setAmount(0);
        fluid = ContainerFluidIdentity.canonical(fluid);
    }
}
