package gregtech.engine.machine;

import gregtech.api.machine.BlockFace;
import gregtech.api.sensor.CompressionSensorSource;
import gregtech.bridge.stack.NbtCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidPort;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.multiblock.StructureOutput;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** Long mB stores shared by machine operations, normal transfers and fluid attachments. */
public final class MachineTanks implements CompressionSensorSource {
    private enum Layout {
        RECIPE,
        PROCESS_PAIR,
        FIXED
    }

    private final Layout layout;
    private final FluidTankGT[] inputs;
    private final FluidTankGT[] outputs;
    private final long inputCapacity;
    private final long outputCapacity;
    private final Predicate<FluidAmount> accepts;
    private final Runnable onChanged;
    private final GTFluidHandler port, funnel, tap;
    private boolean transferring;
    // Part of the real input volume, not a second fluid store. Allocated only after a failed refund.
    private long[] held;
    private static final String HELD = "Held";

    // Recipe stores are internal to MachinePorts. Direct process views enforce the host guard here.
    @Nullable
    private final PartContext context;

    public static MachineTanks pair(
            PartContext context, long inputCapacity, long outputCapacity, Predicate<FluidAmount> accepts) {
        return pair(context, inputCapacity, new FluidTankGT(outputCapacity), accepts);
    }

    /** A boiler's physical steam tank also enforces its shared withdrawal budget. */
    public static MachineTanks pair(
            PartContext context, long inputCapacity, FluidTankGT output, Predicate<FluidAmount> accepts) {
        Runnable changed = () -> context.changed(Change.INVENTORY);
        return new MachineTanks(
                1,
                new FluidTankGT[] {output.setOnChanged(changed)},
                inputCapacity,
                output.baseCapacity(),
                accepts,
                changed,
                context,
                Layout.PROCESS_PAIR);
    }

    public static MachineTanks singleInput(
            PartContext context, long inputCapacity, int outputs, long outputCapacity, Predicate<FluidAmount> accepts) {
        Runnable changed = () -> context.changed(Change.INVENTORY);
        return new MachineTanks(
                1,
                create(outputs, outputCapacity, changed),
                inputCapacity,
                outputCapacity,
                accepts,
                changed,
                context,
                Layout.FIXED);
    }

    public MachineTanks(
            int inputCount,
            int outputCount,
            long inputCapacity,
            long outputCapacity,
            Predicate<FluidAmount> accepts,
            Runnable onChanged) {
        this(
                inputCount,
                create(outputCount, outputCapacity, onChanged),
                inputCapacity,
                outputCapacity,
                accepts,
                onChanged,
                null,
                Layout.RECIPE);
    }

    private MachineTanks(
            int inputCount,
            FluidTankGT[] outputs,
            long inputCapacity,
            long outputCapacity,
            Predicate<FluidAmount> accepts,
            Runnable onChanged,
            @Nullable PartContext context,
            Layout layout) {
        this.layout = layout;
        this.inputs = create(inputCount, inputCapacity, onChanged);
        this.outputs = outputs;
        this.inputCapacity = inputCapacity;
        this.outputCapacity = outputCapacity;
        this.accepts = accepts;
        this.onChanged = onChanged;
        this.context = context;
        port = new View(Access.MACHINE);
        funnel = layout == Layout.PROCESS_PAIR ? new FluidPort(port, true, false) : new View(Access.FILL_TOOL);
        tap = new View(layout == Layout.PROCESS_PAIR ? Access.FIRST_NONEMPTY : Access.DRAIN_TOOL);
    }

    private static FluidTankGT[] create(int count, long capacity, Runnable onChanged) {
        var tanks = new FluidTankGT[count];
        for (int i = 0; i < count; i++) tanks[i] = new FluidTankGT(capacity).setOnChanged(onChanged);
        return tanks;
    }

    public FluidTankGT[] inputs() {
        return inputs;
    }

    public FluidTankGT[] outputs() {
        return outputs;
    }

    @Override
    public long gibblValue(BlockFace side) {
        long amount = 0;
        for (var tank : inputs) amount += tank.getAmount();
        return amount;
    }

    @Override
    public long gibblMaximum(BlockFace side) {
        long capacity = 0;
        for (var tank : inputs) capacity += tank.capacity();
        return capacity;
    }

    public GTFluidHandler port() {
        return port;
    }

    /** Structural roles restrict transfers, but do not own or copy tank contents. */
    public GTFluidHandler port(int selected, boolean input, boolean output, BooleanSupplier open) {
        if (selected < -1 || selected >= inputs.length + outputs.length) return null;
        return new FluidPort(new View(Access.MACHINE, selected, open), input, output);
    }

    public GTFluidHandler inputPort() {
        return new View(Access.FILL_TOOL);
    }

    public GTFluidHandler outputPort() {
        return new View(Access.MACHINE, inputs.length, () -> true);
    }

    public GTFluidHandler tool(boolean filling) {
        return filling ? funnel : tap;
    }

    public boolean hasInputSpace() {
        for (var tank : inputs) if (tank.isEmpty() || tank.getAmount() < tank.capacity()) return true;
        return false;
    }

    public boolean hasOutput() {
        for (var tank : outputs) if (!tank.isEmpty()) return true;
        return false;
    }

    public void save(CompoundTag tag, String inputPrefix, String outputPrefix, @Nullable HolderLookup.Provider lookup) {
        saveTanks(tag, inputPrefix, inputs, lookup);
        if (held != null) {
            for (int i = 0; i < inputs.length; i++)
                if (held[i] > 0) tag.getCompound(inputPrefix + i).putLong(HELD, held[i]);
        }
        saveTanks(tag, outputPrefix, outputs, lookup);
    }

    public void load(CompoundTag tag, String inputPrefix, String outputPrefix, @Nullable HolderLookup.Provider lookup) {
        loadTanks(tag, inputPrefix, inputs, lookup);
        held = null;
        for (int i = 0; i < inputs.length; i++) {
            long amount = Math.min(
                    inputs[i].getAmount(), tag.getCompound(inputPrefix + i).getLong(HELD));
            if (amount > 0) hold(i, amount);
        }
        loadTanks(tag, outputPrefix, outputs, lookup);
        restoreConfiguredCapacities();
    }

    /** Native-sized fuel and exhaust keys are independent of the long tank layout. */
    public void saveNative(
            CompoundTag tag, String inputKey, IntFunction<String> outputKey, @Nullable HolderLookup.Provider lookup) {
        tag.put(inputKey, NbtCompat.writeTankContents(inputs[0].getFluid(), new CompoundTag(), lookup));
        for (int i = 0; i < outputs.length; i++)
            tag.put(outputKey.apply(i), NbtCompat.writeTankContents(outputs[i].getFluid(), new CompoundTag(), lookup));
    }

    public void loadNative(
            CompoundTag tag,
            String inputKey,
            IntFunction<String> outputKey,
            boolean preserveExcess,
            @Nullable HolderLookup.Provider lookup) {
        loadNative(inputs[0], tag.getCompound(inputKey), preserveExcess, lookup);
        for (int i = 0; i < outputs.length; i++)
            loadNative(outputs[i], tag.getCompound(outputKey.apply(i)), preserveExcess, lookup);
    }

    private static void loadNative(
            FluidTankGT tank, CompoundTag tag, boolean preserveExcess, @Nullable HolderLookup.Provider lookup) {
        tank.setFluid(
                preserveExcess
                        ? NbtCompat.readTankContents(tag, lookup)
                        : NbtCompat.readTankContents(tag, FluidTankGT.bindInt(tank.baseCapacity()), lookup));
    }

    /** A process pair uses two complete keys, not the indexed recipe-machine prefixes. */
    public void savePair(CompoundTag tag, String inputKey, String outputKey, @Nullable HolderLookup.Provider lookup) {
        inputs[0].writeToNBT(tagFor(tag, inputKey), lookup);
        outputs[0].writeToNBT(tagFor(tag, outputKey), lookup);
    }

    private static CompoundTag tagFor(CompoundTag tag, String key) {
        var data = new CompoundTag();
        tag.put(key, data);
        return data;
    }

    public void loadPair(CompoundTag tag, String inputKey, String outputKey, @Nullable HolderLookup.Provider lookup) {
        inputs[0].readFromNBT(tag.getCompound(inputKey), lookup);
        outputs[0].readFromNBT(tag.getCompound(outputKey), lookup);
        restoreConfiguredCapacities();
    }

    private static void saveTanks(
            CompoundTag tag, String prefix, FluidTankGT[] tanks, @Nullable HolderLookup.Provider lookup) {
        for (int i = 0; i < tanks.length; i++) {
            tanks[i].writeToNBT(tagFor(tag, prefix + i), lookup);
        }
    }

    private static void loadTanks(
            CompoundTag tag, String prefix, FluidTankGT[] tanks, @Nullable HolderLookup.Provider lookup) {
        for (int i = 0; i < tanks.length; i++) {
            CompoundTag data = tag.getCompound(prefix + i);
            NbtCompat.readTank(tanks[i], data.getLong("Amount") < 0 ? new CompoundTag() : data, lookup);
        }
    }

    /** A saved capacity is not a setting. Excess contents remain recoverable but cannot grow. */
    public void restoreConfiguredCapacities() {
        for (var tank : inputs) tank.setCapacityPreservingContents(inputCapacity);
        for (var tank : outputs) tank.setCapacityPreservingContents(outputCapacity);
    }

    boolean transferring() {
        return transferring;
    }

    boolean beginTransfer() {
        if (transferring) return false;
        transferring = true;
        return true;
    }

    void endTransfer() {
        transferring = false;
    }

    /** All views of the same output must be closed until its receipt has been settled. */
    public boolean allowed(FluidAction action) {
        if (transferring) return false;
        if (context == null) return true;
        return action.simulate() ? readable() : context.canMutate() && context.revalidate();
    }

    private boolean readable() {
        return context == null
                || context.canRead()
                || context.owner().getLevel() == null && !context.owner().isRemoved();
    }

    private boolean beginPush(int limit) {
        return layout == Layout.PROCESS_PAIR
                && limit > 0
                && !outputs[0].isEmpty()
                && context.canMutate()
                && beginTransfer();
    }

    /** Continuous exhaust skips the probe. */
    public void pushOutput(GTFluidHandler target) {
        if (!beginPush(Integer.MAX_VALUE)) return;
        try {
            if (!context.revalidate()) return;
            var offer = outputs[0].drain(Integer.MAX_VALUE, FluidAction.SIMULATE);
            if (!offer.isEmpty()) FluidDelivery.send(outputs[0], target, offer, context::revalidate);
        } finally {
            endTransfer();
        }
    }

    public void pushUpTo(BlockPos pos, int limit, Supplier<GTFluidHandler> lookup, BooleanSupplier routeOpen) {
        if (!beginPush(limit)) return;
        try {
            FluidDelivery.pushUpTo(context, outputs[0], limit, pos, lookup, routeOpen);
        } finally {
            endTransfer();
        }
    }

    public int pushStructure(TrackedMultiblock machine, StructureOutput outlet, int index, int limit) {
        if (!beginPush(limit)) return 0;
        try {
            return StructureOutputs.fluid(machine, outlet, index, outputs[0], limit);
        } finally {
            endTransfer();
        }
    }

    /**
     * GT6 {@code MultiTileEntityBasicMachine.getFluidTankFillable2}: an existing fluid keeps its
     * own tank even when full, so surplus fluid cannot claim an unrelated empty input.
     */
    private FluidTankGT inputTankFor(FluidAmount resource) {
        if (resource == null || resource.isEmpty()) return null;
        if (layout != Layout.RECIPE) return accepts.test(resource) ? inputs[0] : null;
        for (var tank : inputs) if (tank.contains(resource)) return tank;
        if (!accepts.test(resource)) return null;
        for (var tank : inputs) if (tank.isEmpty()) return tank;
        return null;
    }

    /** One physical input is pinned under the same lock used by pipes, tools and automatic output. */
    record Input(int slot, FluidTankGT.Fill plan) {}

    @Nullable
    Input reserveInput(FluidAmount candidate) {
        if (!transferring) throw new IllegalStateException("Input reservation outside transfer");
        var tank = inputTankFor(candidate);
        if (tank == null) return null;
        for (int slot = 0; slot < inputs.length; slot++) {
            if (inputs[slot] != tank) continue;
            if (held != null && held[slot] > 0) return null;
            var plan = tank.planFill(candidate);
            return plan == null ? null : new Input(slot, plan);
        }
        return null;
    }

    boolean acceptsReceipt(Input input, FluidAmount fluid) {
        return (inputs[input.slot].contains(fluid) || accepts.test(fluid)) && input.plan.valid();
    }

    private void hold(int slot, long amount) {
        if (held == null) held = new long[inputs.length];
        held[slot] = amount;
    }

    void settle(Input input, int amount, boolean authorized) {
        if (!authorized) hold(input.slot, amount);
        if (input.plan.commit(amount) != amount) {
            if (!authorized) held[input.slot] = 0;
            throw new IllegalStateException("Reserved machine tank changed during delivery");
        }
    }

    public FluidAmount heldInput(int slot) {
        return held == null || held[slot] == 0
                ? FluidAmount.EMPTY
                : inputs[slot].getFluid().withAmount(held[slot]);
    }

    FluidAmount availableInput(int slot) {
        var fluid = inputs[slot].getFluid();
        return held == null ? fluid : fluid.minus(held[slot]);
    }

    boolean releaseInput(Predicate<FluidAmount> permitted) {
        if (held == null) return false;
        for (int slot = 0; slot < inputs.length; slot++) {
            var receipt = heldInput(slot);
            if (!receipt.isEmpty() && accepts.test(receipt) && permitted.test(receipt)) {
                held[slot] = 0;
                onChanged.run();
                return true;
            }
        }
        return false;
    }

    /** A trapped input can be cleared without first destroying unrelated products. */
    public FluidAmount purge(int limit) {
        if (limit <= 0 || !allowed(FluidAction.EXECUTE)) return FluidAmount.EMPTY;
        if (held != null) {
            for (int slot = 0; slot < inputs.length; slot++) {
                if (held[slot] <= 0) continue;
                int amount = (int) Math.min(limit, held[slot]);
                return drainInput(slot, amount);
            }
        }
        return tap.drain(limit, FluidAction.EXECUTE);
    }

    // Debit the restricted portion before onChanged can observe or refill an emptied input.
    private FluidAmount drainInput(int slot, int limit) {
        var tank = inputs[slot];
        var quote = tank.drain(limit, FluidAction.SIMULATE);
        if (quote.isEmpty()) return FluidAmount.EMPTY;
        held[slot] = Math.max(0, held[slot] - quote.amount());
        return tank.drain(quote, FluidAction.EXECUTE);
    }

    private enum Access {
        MACHINE,
        FILL_TOOL,
        DRAIN_TOOL,
        FIRST_NONEMPTY
    }

    /** Only taps and nozzles can recover inputs, and only after searching the outputs. */
    private final class View implements GTFluidHandler {
        private final Access access;
        private final int selected;
        private final BooleanSupplier open;

        View(Access access) {
            this(access, -1, () -> true);
        }

        View(Access access, int selected, BooleanSupplier open) {
            this.access = access;
            this.selected = selected;
            this.open = open;
        }

        @Override
        public int getTanks() {
            return readable() ? declaredTanks() : 0;
        }

        @Override
        public int declaredTanks() {
            if (selected >= 0 || access == Access.FIRST_NONEMPTY) return 1;
            return access == Access.FILL_TOOL ? inputs.length : inputs.length + outputs.length;
        }

        private FluidTankGT tank(int index) {
            if (index < 0 || index >= getTanks()) return null;
            if (access == Access.FIRST_NONEMPTY) return outputs[0].isEmpty() ? inputs[0] : outputs[0];
            if (access == Access.DRAIN_TOOL)
                return index < outputs.length ? outputs[index] : inputs[index - outputs.length];
            if (selected >= 0) index = selected;
            return index < inputs.length ? inputs[index] : outputs[index - inputs.length];
        }

        @Override
        public FluidAmount getFluidInTank(int index) {
            var tank = tank(index);
            return tank == null || !open.getAsBoolean() ? FluidAmount.EMPTY : tank.getFluid();
        }

        @Override
        public int getTankCapacity(int index) {
            return FluidTankGT.bindInt(getTankCapacityLong(index));
        }

        @Override
        public long getTankCapacityLong(int index) {
            var tank = tank(index);
            if (tank == null) return 0;
            // A smaller fixed tank still reports its rating while excess from an older save drains.
            return layout == Layout.FIXED ? tank.baseCapacity() : tank.capacity();
        }

        private boolean inlet() {
            return (access == Access.MACHINE || access == Access.FILL_TOOL) && selected < inputs.length;
        }

        @Override
        public boolean isFluidValid(int index, FluidAmount stack) {
            if (!inlet() || index < 0 || index >= inputs.length || index >= getTanks()) return false;
            if (stack == null || stack.isEmpty() || !open.getAsBoolean()) return false;
            if (layout != Layout.RECIPE) return accepts.test(stack);
            var input = inputs[selected < 0 ? index : selected];
            return input.contains(stack) || input.isEmpty() && accepts.test(stack);
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return fill(resource, action, () -> true);
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action, BooleanSupplier canCommit) {
            if (!inlet() || !readable() || !open.getAsBoolean()) return 0;
            var target = inputTankFor(resource);
            if (target == null || selected >= 0 && target != inputs[selected]) return 0;
            if (action.simulate() && !allowed(action)) return 0;
            return target.fill(
                    resource, action, () -> canCommit.getAsBoolean() && open.getAsBoolean() && allowed(action));
        }

        private int firstDrainable() {
            if (access == Access.FILL_TOOL) return inputs.length;
            if (access != Access.MACHINE) return 0;
            if (selected >= 0) return selected < inputs.length ? 1 : 0;
            return inputs.length;
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            if (resource == null || resource.isEmpty()) return FluidAmount.EMPTY;
            return drainMatching(resource, resource.amountInt(), action);
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return drainMatching(null, maxDrain, action);
        }

        private FluidAmount drainMatching(@Nullable FluidAmount resource, int maximum, FluidAction action) {
            if (maximum <= 0 || !readable() || !open.getAsBoolean() || !allowed(action)) return FluidAmount.EMPTY;
            for (int i = firstDrainable(), end = getTanks(); i < end; i++) {
                var source = tank(i);
                if (source == null) break;
                if (held != null
                        && action.execute()
                        && access == Access.DRAIN_TOOL
                        && i >= outputs.length
                        && held[i - outputs.length] > 0) {
                    if (resource != null && !source.contains(resource)) continue;
                    return drainInput(i - outputs.length, maximum);
                }
                var drained = resource == null ? source.drain(maximum, action) : source.drain(resource, action);
                if (!drained.isEmpty()) return drained;
            }
            return FluidAmount.EMPTY;
        }
    }
}
