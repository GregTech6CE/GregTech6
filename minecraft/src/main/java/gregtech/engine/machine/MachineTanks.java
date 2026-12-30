package gregtech.engine.machine;

import gregtech.api.machine.BlockFace;
import gregtech.api.sensor.CompressionSensorSource;
import gregtech.bridge.stack.NbtCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** Long mB stores shared by machine operations, normal transfers and fluid attachments. */
public final class MachineTanks implements CompressionSensorSource {
    private final FluidTankGT[] inputs;
    private final FluidTankGT[] outputs;
    private final long inputCapacity;
    private final long outputCapacity;
    private final Predicate<FluidAmount> accepts;
    private final GTFluidHandler port = new View(Access.MACHINE);
    private final GTFluidHandler funnel = new View(Access.FILL_TOOL);
    private final GTFluidHandler tap = new View(Access.DRAIN_TOOL);

    public MachineTanks(
            int inputCount,
            int outputCount,
            long inputCapacity,
            long outputCapacity,
            Predicate<FluidAmount> accepts,
            Runnable onChanged) {
        this.inputs = create(inputCount, inputCapacity, onChanged);
        this.outputs = create(outputCount, outputCapacity, onChanged);
        this.inputCapacity = inputCapacity;
        this.outputCapacity = outputCapacity;
        this.accepts = accepts;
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

    public GTFluidHandler toolFillHandler() {
        return funnel;
    }

    public GTFluidHandler toolDrainHandler() {
        return tap;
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
        saveTanks(tag, outputPrefix, outputs, lookup);
    }

    public void load(CompoundTag tag, String inputPrefix, String outputPrefix, @Nullable HolderLookup.Provider lookup) {
        loadTanks(tag, inputPrefix, inputs, lookup);
        loadTanks(tag, outputPrefix, outputs, lookup);
        restoreConfiguredCapacities();
    }

    private static void saveTanks(
            CompoundTag tag, String prefix, FluidTankGT[] tanks, @Nullable HolderLookup.Provider lookup) {
        for (int i = 0; i < tanks.length; i++) {
            CompoundTag data = new CompoundTag();
            NbtCompat.writeTank(tanks[i], data, lookup);
            tag.put(prefix + i, data);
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

    /**
     * GT6 {@code MultiTileEntityBasicMachine.getFluidTankFillable2}: an existing fluid keeps its
     * own tank even when full, so surplus fluid cannot claim an unrelated empty input.
     */
    private FluidTankGT inputTankFor(FluidAmount resource) {
        if (resource == null || resource.isEmpty()) return null;
        for (var tank : inputs) if (tank.contains(resource)) return tank;
        if (!accepts.test(resource)) return null;
        for (var tank : inputs) if (tank.isEmpty()) return tank;
        return null;
    }

    private enum Access {
        MACHINE,
        FILL_TOOL,
        DRAIN_TOOL
    }

    /** Only taps and nozzles can recover inputs, and only after searching the outputs. */
    private final class View implements GTFluidHandler {
        private final Access access;

        View(Access access) {
            this.access = access;
        }

        @Override
        public int getTanks() {
            return access == Access.FILL_TOOL ? inputs.length : inputs.length + outputs.length;
        }

        private FluidTankGT tank(int index) {
            if (index < 0 || index >= getTanks()) return null;
            if (access == Access.DRAIN_TOOL)
                return index < outputs.length ? outputs[index] : inputs[index - outputs.length];
            return index < inputs.length ? inputs[index] : outputs[index - inputs.length];
        }

        @Override
        public FluidAmount getFluidInTank(int index) {
            var tank = tank(index);
            return tank == null ? FluidAmount.EMPTY : tank.getFluid();
        }

        @Override
        public int getTankCapacity(int index) {
            return FluidTankGT.bindInt(getTankCapacityLong(index));
        }

        @Override
        public long getTankCapacityLong(int index) {
            var tank = tank(index);
            return tank == null ? 0L : tank.capacity();
        }

        @Override
        public boolean isFluidValid(int index, FluidAmount stack) {
            if (access == Access.DRAIN_TOOL || index < 0 || index >= inputs.length) return false;
            if (stack == null || stack.isEmpty()) return false;
            return inputs[index].contains(stack) || (inputs[index].isEmpty() && accepts.test(stack));
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return fill(resource, action, () -> true);
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action, BooleanSupplier canCommit) {
            if (access == Access.DRAIN_TOOL) return 0;
            var target = inputTankFor(resource);
            return target == null ? 0 : target.fill(resource, action, canCommit);
        }

        private int firstDrainable() {
            return access == Access.DRAIN_TOOL ? 0 : inputs.length;
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            for (int i = firstDrainable(); i < getTanks(); i++) {
                var drained = tank(i).drain(resource, action);
                if (!drained.isEmpty()) return drained;
            }
            return FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            for (int i = firstDrainable(); i < getTanks(); i++) {
                var drained = tank(i).drain(maxDrain, action);
                if (!drained.isEmpty()) return drained;
            }
            return FluidAmount.EMPTY;
        }
    }
}
