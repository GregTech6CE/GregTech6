package gregtech.content.blockentity.machine;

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
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** One long input and one long output. The process chooses when to convert, push or discard. */
final class ProcessTanks {
    private final PartContext context;
    final FluidTankGT input, output;
    private final long inputCapacity, outputCapacity;
    private boolean pushing;

    ProcessTanks(PartContext context, long inputCapacity, long outputCapacity) {
        this.context = context;
        this.inputCapacity = inputCapacity;
        this.outputCapacity = outputCapacity;
        input = new FluidTankGT(inputCapacity).setOnChanged(() -> context.changed(Change.INVENTORY));
        output = new FluidTankGT(outputCapacity).setOnChanged(() -> context.changed(Change.INVENTORY));
    }

    void write(CompoundTag tag, String inputKey, String outputKey, @Nullable HolderLookup.Provider lookup) {
        var in = new CompoundTag();
        var out = new CompoundTag();
        input.writeToNBT(in, lookup);
        output.writeToNBT(out, lookup);
        tag.put(inputKey, in);
        tag.put(outputKey, out);
    }

    void read(CompoundTag tag, String inputKey, String outputKey, @Nullable HolderLookup.Provider lookup) {
        input.readFromNBT(tag.getCompound(inputKey), lookup);
        output.readFromNBT(tag.getCompound(outputKey), lookup);
        input.setCapacityPreservingContents(inputCapacity);
        output.setCapacityPreservingContents(outputCapacity);
    }

    /** No probe for continuous exhaust. A callback may attempt to pull the same fluid a second time. */
    void pushOutput(GTFluidHandler target) {
        if (pushing || !context.canMutate() || output.isEmpty()) return;
        pushing = true;
        try {
            send(target, output.getFluid());
        } finally {
            pushing = false;
        }
    }

    void pushUpTo(GTFluidHandler target, int limit) {
        if (pushing || !context.canMutate() || output.isEmpty() || limit <= 0) return;
        pushing = true;
        try {
            var offer = output.drain(limit, FluidAction.SIMULATE);
            int accepted = target.fill(offer, FluidAction.SIMULATE);
            if (accepted > 0 && context.canMutate())
                send(target, offer.withAmount(Math.min(accepted, offer.amountInt())));
        } finally {
            pushing = false;
        }
    }

    /** The physical output settles the receipt; all pipe and tool views stay closed until then. */
    int pushStructure(TrackedMultiblock machine, StructureOutput outlet, int index, int limit) {
        if (pushing || !context.canMutate() || output.isEmpty() || limit <= 0) return 0;
        pushing = true;
        try {
            return StructureOutputs.fluid(machine, outlet, index, output, limit);
        } finally {
            pushing = false;
        }
    }

    private void send(GTFluidHandler target, FluidAmount offer) {
        int accepted = target.fill(offer, FluidAction.EXECUTE);
        output.remove(Math.max(0, Math.min(accepted, offer.amountInt())));
    }

    Ports ports(Predicate<FluidAmount> accepts) {
        return new Ports(accepts);
    }

    /** Combined pipe port and independent tools. A tap may fall back to the input, never a pipe. */
    final class Ports implements GTFluidHandler {
        private final Predicate<FluidAmount> accepts;
        private final GTFluidHandler funnel = new FluidPort(this, true, false);
        private final GTFluidHandler tap = new Tap(false);

        private Ports(Predicate<FluidAmount> accepts) {
            this.accepts = accepts;
        }

        GTFluidHandler tool(boolean filling) {
            return filling ? funnel : tap;
        }

        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return tank == 0 ? input.getFluid() : tank == 1 ? output.getFluid() : FluidAmount.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return FluidTankGT.bindInt(getTankCapacityLong(tank));
        }

        @Override
        public long getTankCapacityLong(int tank) {
            return tank == 0 ? input.capacity() : tank == 1 ? output.capacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount fluid) {
            return tank == 0 && accepts.test(fluid);
        }

        @Override
        public int fill(FluidAmount fluid, FluidAction action) {
            return allowed(action) && isFluidValid(0, fluid) ? input.fill(fluid, action) : 0;
        }

        @Override
        public FluidAmount drain(FluidAmount fluid, FluidAction action) {
            return allowed(action) ? output.drain(fluid, action) : FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int amount, FluidAction action) {
            return allowed(action) ? output.drain(amount, action) : FluidAmount.EMPTY;
        }
    }

    boolean allowed(FluidAction action) {
        return !pushing && (action.simulate() ? context.canRead() : context.canMutate());
    }

    GTFluidHandler outputPort() {
        return new Tap(true);
    }

    private final class Tap implements GTFluidHandler {
        private final boolean outputOnly;

        Tap(boolean outputOnly) {
            this.outputOnly = outputOnly;
        }

        private FluidTankGT tank() {
            return outputOnly || !output.isEmpty() ? output : input;
        }

        public int getTanks() {
            return 1;
        }

        public FluidAmount getFluidInTank(int slot) {
            return slot == 0 ? tank().getFluid() : FluidAmount.EMPTY;
        }

        public int getTankCapacity(int slot) {
            return slot == 0 ? tank().getCapacity() : 0;
        }

        public long getTankCapacityLong(int slot) {
            return slot == 0 ? tank().capacity() : 0;
        }

        public boolean isFluidValid(int slot, FluidAmount fluid) {
            return false;
        }

        public int fill(FluidAmount fluid, FluidAction action) {
            return 0;
        }

        public FluidAmount drain(FluidAmount fluid, FluidAction action) {
            return allowed(action) ? tank().drain(fluid, action) : FluidAmount.EMPTY;
        }

        public FluidAmount drain(int amount, FluidAction action) {
            return allowed(action) ? tank().drain(amount, action) : FluidAmount.EMPTY;
        }
    }
}
