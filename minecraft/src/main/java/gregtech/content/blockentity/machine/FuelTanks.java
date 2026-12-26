package gregtech.content.blockentity.machine;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.PartContext;
import gregtech.bridge.stack.NbtCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidTank;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** Fuel and exhaust storage shared by the generator, its attachments and its structure ports. */
final class FuelTanks {
    private final PartContext context;
    private final Predicate<Direction> accepts;
    private final List<GTFluidTank> all;
    private final GTFluidHandler[] faces = new GTFluidHandler[6];
    final GTFluidTank fuel;
    final List<GTFluidTank> exhaust;
    final GTFluidHandler unsided, funnel, tap;

    FuelTanks(PartContext context, int capacity, @Nullable RecipeMap recipes, Predicate<Direction> accepts) {
        this.context = context;
        this.accepts = accepts;
        fuel = tank(capacity, stack -> recipes != null && recipes.containsInput(stack));
        var tanks = new ArrayList<GTFluidTank>();
        tanks.add(fuel);
        int outputs = recipes == null ? 0 : recipes.fluidOutputTanks;
        for (int i = 0; i < outputs; i++) tanks.add(tank(capacity, stack -> true));
        all = List.copyOf(tanks);
        exhaust = all.subList(1, all.size());
        unsided = new View(all, true, exhaust, () -> true);
        funnel = new View(List.of(fuel), true, List.of(), () -> true);
        // Taps and nozzles recover exhaust first, then fuel. Pipes may never drain the fuel tank.
        tanks.remove(0);
        tanks.add(fuel);
        var recoverable = List.copyOf(tanks);
        tap = new View(recoverable, false, recoverable, () -> true);
    }

    private GTFluidTank tank(int capacity, Predicate<FluidAmount> validator) {
        return new GTFluidTank(capacity, validator) {
            @Override
            protected void onContentsChanged() {
                context.changed(Change.INVENTORY);
            }
        };
    }

    @Nullable
    GTFluidHandler face(@Nullable Direction side) {
        if (!accepts.test(side)) return null;
        if (side == null) return unsided;
        int slot = side.ordinal();
        if (faces[slot] == null) faces[slot] = new View(all, true, exhaust, () -> accepts.test(side));
        return faces[slot];
    }

    @Nullable
    GTFluidHandler structureTank(int tank, boolean input, boolean output, BooleanSupplier formed) {
        if (tank < 0 || tank >= all.size()) return null;
        var single = List.of(all.get(tank));
        return new View(single, input && tank == 0, output && tank > 0 ? single : List.of(), formed);
    }

    GTFluidHandler structure(boolean input, boolean output, BooleanSupplier formed) {
        return new View(all, input, output ? exhaust : List.of(), formed);
    }

    // Keep the published per-tank keys and native fluid payload, including attached data.
    void write(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.put("gt.fuel", NbtCompat.writeTank(fuel, new CompoundTag(), lookup));
        for (int i = 0; i < exhaust.size(); i++)
            tag.put("gt.exhaust" + i, NbtCompat.writeTank(exhaust.get(i), new CompoundTag(), lookup));
    }

    void read(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag.contains("gt.fuel")) readTank(fuel, tag.getCompound("gt.fuel"), lookup);
        for (int i = 0; i < exhaust.size(); i++) {
            String key = "gt.exhaust" + i;
            if (tag.contains(key)) readTank(exhaust.get(i), tag.getCompound(key), lookup);
        }
    }

    private static void readTank(GTFluidTank tank, CompoundTag data, @Nullable HolderLookup.Provider lookup) {
        // Native decoders may clamp to capacity. A smaller new declaration must only limit future fills.
        var decoded = new GTFluidTank(Integer.MAX_VALUE);
        NbtCompat.readTank(decoded, data, lookup);
        tank.setFluid(decoded.getFluid());
    }

    /** These are views of the same tanks, not snapshots of the permissions at query time. */
    private final class View implements GTFluidHandler {
        private final List<GTFluidTank> visible, drainable;
        private final boolean input;
        private final BooleanSupplier allowed;

        private View(List<GTFluidTank> visible, boolean input, List<GTFluidTank> drainable, BooleanSupplier allowed) {
            this.visible = visible;
            this.input = input;
            this.drainable = drainable;
            this.allowed = allowed;
        }

        private boolean readable() {
            // Detached startup probes may inspect the configured tanks but may never transfer.
            if (context.owner().getLevel() == null) return !context.owner().isRemoved();
            return context.canRead() && allowed.getAsBoolean();
        }

        @Override
        public int getTanks() {
            return readable() ? visible.size() : 0;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return tank >= 0 && tank < getTanks() ? visible.get(tank).getFluid() : FluidAmount.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank >= 0 && tank < getTanks() ? visible.get(tank).getCapacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return input && tank == 0 && readable() && fuel.isFluidValid(stack);
        }

        @Override
        public int fill(FluidAmount stack, FluidAction action) {
            return input && context.canMutate() && allowed.getAsBoolean() ? fuel.fill(stack, action) : 0;
        }

        @Override
        public FluidAmount drain(FluidAmount stack, FluidAction action) {
            if (!context.canMutate() || !allowed.getAsBoolean()) return FluidAmount.EMPTY;
            for (var tank : drainable) {
                FluidAmount drained = tank.drain(stack, action);
                if (!drained.isEmpty()) return drained;
            }
            return FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int amount, FluidAction action) {
            if (!context.canMutate() || !allowed.getAsBoolean()) return FluidAmount.EMPTY;
            for (var tank : drainable) {
                FluidAmount drained = tank.drain(amount, action);
                if (!drained.isEmpty()) return drained;
            }
            return FluidAmount.EMPTY;
        }
    }
}
