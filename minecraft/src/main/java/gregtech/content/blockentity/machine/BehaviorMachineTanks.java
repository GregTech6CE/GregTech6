package gregtech.content.blockentity.machine;

import gregtech.api.addon.machine.BehaviorMachine;
import gregtech.api.addon.platform.FluidAccess;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.FluidTransferSource;
import gregtech.engine.fluid.LongFluidStorage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

import java.util.List;
import java.util.function.ToIntFunction;

final class BehaviorMachineTanks implements FluidAccess {
    private final Tank[] tanks;
    private final Runnable markChanged;

    BehaviorMachineTanks(List<BehaviorMachine.FluidSlot> slots, Runnable markChanged) {
        tanks = new Tank[slots.size()];
        for (int i = 0; i < tanks.length; i++) tanks[i] = new Tank(slots.get(i));
        this.markChanged = markChanged;
    }

    Tank[] entries() { return tanks; }

    boolean hasPendingTransfer() {
        for (Tank tank : tanks) {
            if (tank.storage.hasPendingTransfer()) return true;
        }
        return false;
    }

    @Override public int tanks() { return tanks.length; }
    @Override public FluidStack snapshot(int tank) { return tanks[tank].copy(); }
    @Override public int capacity(int tank) { return tanks[tank].capacity; }

    @Override
    public int fill(int tank, FluidStack stack, boolean simulate) {
        int taken = tanks[tank].fill(stack, simulate);
        if (!simulate && taken > 0) markChanged.run();
        return taken;
    }

    @Override
    public FluidStack drain(int tank, int amount, boolean simulate) {
        FluidStack drained = tanks[tank].drain(amount, simulate);
        if (!simulate && !drained.isEmpty()) markChanged.run();
        return drained;
    }

    int receiveCompressedGas(FluidStack stack) {
        if (stack == null || stack.isEmpty() || !FluidHazards.isGas(stack.getFluid())) return 0;
        FluidStack remaining = stack.copy();
        int stored = 0;
        for (Tank tank : tanks) {
            if (remaining.isEmpty()) break;
            int taken = tank.fill(remaining, true);
            if (taken <= 0) continue;
            tank.fill(remaining, false);
            stored += taken;
            remaining.setAmount(remaining.getAmount() - taken);
        }
        if (stored > 0) markChanged.run();
        return stored;
    }

    FluidStack extractCompressedGas(int amount, boolean execute) {
        if (amount <= 0) return FluidStack.EMPTY;
        for (Tank tank : tanks) {
            FluidStack preview = tank.drain(amount, true);
            if (preview.isEmpty() || !FluidHazards.isGas(preview.getFluid())) continue;
            if (!execute) return preview;
            FluidStack taken = tank.drain(amount, false);
            if (!taken.isEmpty()) markChanged.run();
            return taken;
        }
        return FluidStack.EMPTY;
    }

    void write(CompoundTag tag) {
        ListTag fluids = new ListTag();
        for (Tank tank : tanks) {
            CompoundTag row = new CompoundTag();
            ResourceLocation name = BuiltInRegistries.FLUID.getKey(tank.fluid());
            row.putString("Fluid", name == null ? "" : name.toString());
            row.putInt("Amount", tank.amount());
            fluids.add(row);
        }
        tag.put("gt.fluids", fluids);
    }

    boolean read(CompoundTag tag) {
        if (hasPendingTransfer()) return false;
        ListTag fluids = tag.getList("gt.fluids", Tag.TAG_COMPOUND);
        for (int i = 0; i < tanks.length; i++) {
            if (i >= fluids.size()) {
                tanks[i].restore(null, 0);
                continue;
            }
            CompoundTag row = fluids.getCompound(i);
            ResourceLocation name = ResourceLocation.tryParse(row.getString("Fluid"));
            Fluid fluid = name == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(name);
            int amount = row.getInt("Amount");
            tanks[i].restore(fluid, amount);
        }
        return true;
    }

    static final class Tank {
        final int capacity;
        private final LongFluidStorage<Fluid> storage;

        Tank(BehaviorMachine.FluidSlot slot) {
            capacity = slot.capacity();
            storage = new LongFluidStorage<>(capacity, (first, second) -> first == second, fluid -> null);
        }

        Fluid fluid() { return storage.fluid() == null ? Fluids.EMPTY : storage.fluid(); }
        int amount() { return (int) storage.amount(); }

        private void restore(Fluid fluid, int amount) {
            storage.replace(fluid == Fluids.EMPTY || amount <= 0 ? null : fluid, Math.min(capacity, amount));
        }

        FluidStack copy() {
            return amount() == 0 ? FluidStack.EMPTY : new FluidStack(fluid(), amount());
        }

        int fill(FluidStack stack, boolean simulate) {
            if (stack == null || stack.isEmpty()) return 0;
            return (int) (simulate ? storage.fillable(stack.getFluid(), stack.getAmount())
                    : storage.fill(stack.getFluid(), stack.getAmount()));
        }

        int transferOut(FluidStack resource, ToIntFunction<FluidStack> receive, Runnable changed) {
            if (resource.isEmpty()) return 0;
            var reservation = storage.reserveOutput(resource.getFluid(), resource.getAmount());
            if (reservation == null) return 0;
            return FluidTransferSource.settleOutput(storage, reservation,
                    new FluidStack(reservation.fluid(), (int) reservation.amount()), receive, changed);
        }

        FluidStack drain(int requested, boolean simulate) {
            Fluid fluid = storage.fluid();
            int taken = (int) (simulate ? storage.drainable(requested) : storage.remove(requested));
            return taken == 0 ? FluidStack.EMPTY : new FluidStack(fluid, taken);
        }
    }
}
