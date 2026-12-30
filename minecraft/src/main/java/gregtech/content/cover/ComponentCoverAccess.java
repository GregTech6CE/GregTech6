/**
 * Copyright (c) 2021 GregTech-6 Team
 *
 * This file is part of GregTech.
 *
 * GregTech is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * GregTech is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with GregTech. If not, see <http://www.gnu.org/licenses/>.
 */
package gregtech.content.cover;

import gregtech.bridge.fluid.FluidAdapters;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.TransferSource;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/**
 * Live cover checks around a host capability: shutter, component direction and filters.
 * Retriever traffic blocking is handled separately by the machine/pipe wrappers,
 * not by this adapter. Native hosts must opt in; fallback hosts are wrapped at capability lookup.
 */
public final class ComponentCoverAccess {
    private ComponentCoverAccess() {}

    public static boolean allowsItem(PanelCoverHost host, Direction side, ItemStack stack, boolean inserting) {
        return itemOpen(host, side, inserting) && itemFilter(host, side, stack);
    }

    private static boolean itemOpen(PanelCoverHost host, Direction side, boolean inserting) {
        return !host.coverOwner().isRemoved()
                && !host.panels().shuttered(side)
                && ComponentCoverRuntime.allowsItem(host.getCover(side), inserting);
    }

    private static boolean itemFilter(PanelCoverHost host, Direction side, ItemStack stack) {
        return CoverUtilityBehaviors.itemFilterPermits(
                host.getCover(side),
                host.panels().stopped(),
                stack,
                host.coverOwner().getLevel().registryAccess());
    }

    public static boolean allowsFluid(PanelCoverHost host, Direction side, FluidAmount stack, boolean filling) {
        return fluidOpen(host, side, filling) && fluidFilter(host, side, stack);
    }

    private static boolean fluidOpen(PanelCoverHost host, Direction side, boolean filling) {
        return !host.coverOwner().isRemoved()
                && !host.panels().shuttered(side)
                && ComponentCoverRuntime.allowsFluid(host.getCover(side), filling);
    }

    private static boolean fluidFilter(PanelCoverHost host, Direction side, FluidAmount stack) {
        return CoverUtilityBehaviors.fluidFilterPermits(
                host.getCover(side),
                host.panels().stopped(),
                stack,
                host.coverOwner().getLevel().registryAccess());
    }

    public static GTItemHandler items(PanelCoverHost host, Direction side, GTItemHandler inner) {
        return new TransferSource.Items() {
            public Object transferOwner() {
                return TransferSource.ownerOf(inner, host.coverOwner());
            }

            public int getSlots() {
                return inner.getSlots();
            }

            public ItemStack getStackInSlot(int slot) {
                return inner.getStackInSlot(slot);
            }

            public int getSlotLimit(int slot) {
                return inner.getSlotLimit(slot);
            }

            public boolean isItemValid(int slot, ItemStack stack) {
                return allowsItem(host, side, stack, true) && inner.isItemValid(slot, stack);
            }

            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return insertItem(slot, stack, simulate, () -> true);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate, BooleanSupplier bound) {
                return allowsItem(host, side, stack, true)
                        ? inner.insertItem(
                                slot,
                                stack,
                                simulate,
                                () -> bound.getAsBoolean() && allowsItem(host, side, stack, true))
                        : stack;
            }

            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (!itemOpen(host, side, false)) return ItemStack.EMPTY;
                var owner = transferOwner();
                return owner != null
                                && allowsItem(host, side, inner.getStackInSlot(slot), false)
                                && transferOwner() == owner
                        ? inner.extractItem(slot, amount, simulate)
                        : ItemStack.EMPTY;
            }
        };
    }

    /** A capability supplied by another mod need not expose the host's own storage. */
    public static boolean wrapsFluidHandler(GTFluidHandler face, GTFluidHandler storage) {
        return face instanceof CoveredFluids wrapper && wrapper.inner == storage;
    }

    public static GTFluidHandler fluids(PanelCoverHost host, Direction side, GTFluidHandler inner) {
        return new CoveredFluids(host, side, inner);
    }

    /** NeoForge may recreate the cover on a fresh lookup of the same sided capability. */
    public static boolean sameFluidPort(GTFluidHandler original, GTFluidHandler current) {
        if (original instanceof CoveredFluids a && current instanceof CoveredFluids b)
            return a.host == b.host && a.side == b.side && FluidAdapters.sameHandler(a.inner, b.inner);
        return FluidAdapters.sameHandler(original, current);
    }

    private record CoveredFluids(PanelCoverHost host, Direction side, GTFluidHandler inner)
            implements TransferSource.Fluids {
        public Object transferOwner() {
            return TransferSource.ownerOf(inner, host.coverOwner());
        }

        public int getTanks() {
            return inner.getTanks();
        }

        public FluidAmount getFluidInTank(int tank) {
            return inner.getFluidInTank(tank);
        }

        public gregtech.engine.fluid.FluidKey getFluidKeyInTank(int tank) {
            return inner.getFluidKeyInTank(tank);
        }

        public long getFluidAmountLong(int tank) {
            return inner.getFluidAmountLong(tank);
        }

        public int getTankCapacity(int tank) {
            return inner.getTankCapacity(tank);
        }

        public long getTankCapacityLong(int tank) {
            return inner.getTankCapacityLong(tank);
        }

        public boolean isFluidValid(int tank, FluidAmount stack) {
            return allowsFluid(host, side, stack, true) && inner.isFluidValid(tank, stack);
        }

        @Override
        public int minimumFillAmount(int simulatedFill) {
            return inner.minimumFillAmount(simulatedFill);
        }

        public int fill(FluidAmount stack, FluidAction action) {
            return fill(stack, action, () -> true);
        }

        @Override
        public int fill(FluidAmount stack, FluidAction action, BooleanSupplier bound) {
            return allowsFluid(host, side, stack, true)
                    ? inner.fill(stack, action, () -> bound.getAsBoolean() && allowsFluid(host, side, stack, true))
                    : 0;
        }

        public FluidAmount drain(FluidAmount stack, FluidAction action) {
            return allowsFluid(host, side, stack, false) ? inner.drain(stack, action) : FluidAmount.EMPTY;
        }

        public FluidAmount drain(int amount, FluidAction action) {
            if (!fluidOpen(host, side, false)) return FluidAmount.EMPTY;
            // A retained casing can resolve a different controller between preview and commit.
            var owner = transferOwner();
            if (owner == null) return FluidAmount.EMPTY;
            var sample = GTFluidHandler.previewDrain(inner, amount, fluid -> allowsFluid(host, side, fluid, false));
            if (transferOwner() != owner) return FluidAmount.EMPTY;
            return sample.isEmpty() || action.simulate() ? sample : inner.drain(sample, action);
        }
    }
}
