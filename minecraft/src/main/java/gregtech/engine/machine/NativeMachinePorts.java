package gregtech.engine.machine;

import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.machine.runtime.SidedPort;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/**
 * Adapts a machine's internal handlers to retained, world-face-bound capabilities. A route must
 * return a stable handler while the binding is unchanged. Rotation can close and reopen a face;
 * replacing its storage must not give a retained handle access to a different inventory.
 */
public final class NativeMachinePorts {
    private NativeMachinePorts() {}

    private record Access<A>(
            BooleanSupplier readable,
            BooleanSupplier writable,
            SidedPort<A> route,
            @Nullable Direction face,
            A handler) {
        boolean read() {
            return readable.getAsBoolean() && route.view(face) == handler;
        }

        boolean transfer(boolean simulate) {
            // Resolve the current binding before the final commit check. Reads and simulations
            // only use the local lifecycle guard, even on a long-lived cached view.
            return read() && (simulate || writable.getAsBoolean());
        }

        @Nullable
        Object transferOwner() {
            return read() ? TransferSource.ownerOf(handler, this) : null;
        }
    }

    private static <A> SidedPort<A> guarded(
            BooleanSupplier read, BooleanSupplier write, SidedPort<A> route, Function<Access<A>, A> wrap) {
        return new SidedPort<>() {
            private final Object[] handlers = new Object[7];
            private final Object[] views = new Object[7];

            @Override
            @SuppressWarnings("unchecked")
            public @Nullable A view(@Nullable Direction face) {
                A handler = route.view(face);
                if (handler == null) return null;
                int slot = face == null ? 6 : face.ordinal();
                if (handlers[slot] != handler) {
                    views[slot] = wrap.apply(new Access<>(read, write, route, face, handler));
                    handlers[slot] = handler;
                }
                return (A) views[slot];
            }
        };
    }

    private static BooleanSupplier commitGuard(PartContext context) {
        return () -> context.canMutate() && context.revalidate();
    }

    public static SidedPort<GTItemHandler> items(PartContext context, SidedPort<GTItemHandler> route) {
        return items(context::canRead, commitGuard(context), route);
    }

    public static SidedPort<GTItemHandler> items(
            BooleanSupplier read, BooleanSupplier write, SidedPort<GTItemHandler> route) {
        return guarded(read, write, route, access -> new TransferSource.Items() {
            @Override
            public Object transferOwner() {
                return access.transferOwner();
            }

            @Override
            public int getSlots() {
                return access.read() ? access.handler.getSlots() : 0;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return access.read() ? access.handler.getStackInSlot(slot) : ItemStack.EMPTY;
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return insertItem(slot, stack, simulate, () -> true);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate, BooleanSupplier bound) {
                return access.read()
                        ? access.handler.insertItem(
                                slot, stack, simulate, () -> bound.getAsBoolean() && access.transfer(false))
                        : stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return access.transfer(simulate) ? access.handler.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return access.read() ? access.handler.getSlotLimit(slot) : 0;
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return access.read() && access.handler.isItemValid(slot, stack);
            }
        });
    }

    public static SidedPort<GTFluidHandler> fluids(PartContext context, SidedPort<GTFluidHandler> route) {
        return fluids(context::canRead, commitGuard(context), route);
    }

    public static SidedPort<GTFluidHandler> fluids(
            BooleanSupplier read, BooleanSupplier write, SidedPort<GTFluidHandler> route) {
        return guarded(read, write, route, NativeMachinePorts::fluidView);
    }

    /** A tool binds one fixed tank view, without a second set of per-face caches. */
    public static GTFluidHandler tool(PartContext context, GTFluidHandler handler) {
        return tool(context, context::canRead, handler);
    }

    static GTFluidHandler tool(PartContext context, BooleanSupplier available, GTFluidHandler handler) {
        return fluidView(new Access<>(available, commitGuard(context), side -> handler, null, handler));
    }

    private static GTFluidHandler fluidView(Access<GTFluidHandler> access) {
        return new TransferSource.Fluids() {
            @Override
            public Object transferOwner() {
                return access.transferOwner();
            }

            @Override
            public int getTanks() {
                return access.read() ? access.handler.getTanks() : 0;
            }

            @Override
            public FluidAmount getFluidInTank(int tank) {
                return access.read() ? access.handler.getFluidInTank(tank) : FluidAmount.EMPTY;
            }

            @Override
            public long getFluidAmountLong(int tank) {
                return access.read() ? access.handler.getFluidAmountLong(tank) : 0;
            }

            @Override
            public int getTankCapacity(int tank) {
                return access.read() ? access.handler.getTankCapacity(tank) : 0;
            }

            @Override
            public long getTankCapacityLong(int tank) {
                return access.read() ? access.handler.getTankCapacityLong(tank) : 0;
            }

            @Override
            public boolean isFluidValid(int tank, FluidAmount stack) {
                return access.read() && access.handler.isFluidValid(tank, stack);
            }

            @Override
            public int minimumFillAmount(int simulatedFill) {
                return access.read() ? access.handler.minimumFillAmount(simulatedFill) : 1;
            }

            @Override
            public int fill(FluidAmount stack, FluidAction action) {
                return fill(stack, action, () -> true);
            }

            @Override
            public int fill(FluidAmount stack, FluidAction action, BooleanSupplier bound) {
                return access.read()
                        ? access.handler.fill(stack, action, () -> bound.getAsBoolean() && access.transfer(false))
                        : 0;
            }

            @Override
            public FluidAmount drain(FluidAmount stack, FluidAction action) {
                return access.transfer(action.simulate()) ? access.handler.drain(stack, action) : FluidAmount.EMPTY;
            }

            @Override
            public FluidAmount drain(int amount, FluidAction action) {
                return access.transfer(action.simulate()) ? access.handler.drain(amount, action) : FluidAmount.EMPTY;
            }
        };
    }

    public static SidedPort<GTEnergyStorage> energy(PartContext context, SidedPort<GTEnergyStorage> route) {
        return energy(context::canRead, commitGuard(context), route);
    }

    public static SidedPort<GTEnergyStorage> energy(
            BooleanSupplier read, BooleanSupplier write, SidedPort<GTEnergyStorage> route) {
        return guarded(read, write, route, access -> new GTEnergyStorage() {
            @Override
            public int receiveEnergy(int amount, boolean simulate) {
                return access.transfer(simulate) ? access.handler.receiveEnergy(amount, simulate) : 0;
            }

            @Override
            public int extractEnergy(int amount, boolean simulate) {
                return access.transfer(simulate) ? access.handler.extractEnergy(amount, simulate) : 0;
            }

            @Override
            public int getEnergyStored() {
                return access.read() ? access.handler.getEnergyStored() : 0;
            }

            @Override
            public int getMaxEnergyStored() {
                return access.read() ? access.handler.getMaxEnergyStored() : 0;
            }

            @Override
            public boolean canExtract() {
                return access.read() && access.handler.canExtract();
            }

            @Override
            public boolean canReceive() {
                return access.read() && access.handler.canReceive();
            }
        });
    }
}
