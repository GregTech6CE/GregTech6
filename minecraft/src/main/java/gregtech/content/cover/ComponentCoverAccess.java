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

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/**
 * Live cover checks around a host capability: shutter, component direction and filters.
 * Retriever traffic blocking is handled separately by the machine/pipe wrappers,
 * not by this adapter. Native hosts must opt in; fallback hosts are wrapped at capability lookup.
 */
public final class ComponentCoverAccess {
    private ComponentCoverAccess() {}

    public static GTItemHandler items(PanelCoverHost host, Direction side, GTItemHandler inner) {
        return new GTItemHandler() {
            private boolean allowed(boolean insert) {
                return !host.coverOwner().isRemoved()
                        && !host.panels().shuttered(side)
                        && ComponentCoverRuntime.allowsItem(host.getCover(side), insert);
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
                return allowed(true)
                        && CoverUtilityBehaviors.itemFilterPermits(
                                host.getCover(side),
                                host.panels().stopped(),
                                stack,
                                host.coverOwner().getLevel().registryAccess())
                        && inner.isItemValid(slot, stack);
            }

            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return allowed(true)
                                && CoverUtilityBehaviors.itemFilterPermits(
                                        host.getCover(side),
                                        host.panels().stopped(),
                                        stack,
                                        host.coverOwner().getLevel().registryAccess())
                        ? inner.insertItem(slot, stack, simulate)
                        : stack;
            }

            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return allowed(false)
                                && CoverUtilityBehaviors.itemFilterPermits(
                                        host.getCover(side),
                                        host.panels().stopped(),
                                        inner.getStackInSlot(slot),
                                        host.coverOwner().getLevel().registryAccess())
                        ? inner.extractItem(slot, amount, simulate)
                        : ItemStack.EMPTY;
            }
        };
    }

    public static GTFluidHandler fluids(PanelCoverHost host, Direction side, GTFluidHandler inner) {
        return new GTFluidHandler() {
            private boolean allowed(boolean fill) {
                return !host.coverOwner().isRemoved()
                        && !host.panels().shuttered(side)
                        && ComponentCoverRuntime.allowsFluid(host.getCover(side), fill);
            }

            public int getTanks() {
                return inner.getTanks();
            }

            public FluidAmount getFluidInTank(int tank) {
                return inner.getFluidInTank(tank);
            }

            public int getTankCapacity(int tank) {
                return inner.getTankCapacity(tank);
            }

            public long getTankCapacityLong(int tank) {
                return inner.getTankCapacityLong(tank);
            }

            public gregtech.engine.fluid.FluidKey getFluidKeyInTank(int tank) {
                return inner.getFluidKeyInTank(tank);
            }

            public long getFluidAmountLong(int tank) {
                return inner.getFluidAmountLong(tank);
            }

            public boolean isFluidValid(int tank, FluidAmount stack) {
                return allowed(true)
                        && CoverUtilityBehaviors.fluidFilterPermits(
                                host.getCover(side),
                                host.panels().stopped(),
                                stack,
                                host.coverOwner().getLevel().registryAccess())
                        && inner.isFluidValid(tank, stack);
            }

            public int fill(FluidAmount stack, FluidAction action) {
                return allowed(true)
                                && CoverUtilityBehaviors.fluidFilterPermits(
                                        host.getCover(side),
                                        host.panels().stopped(),
                                        stack,
                                        host.coverOwner().getLevel().registryAccess())
                        ? inner.fill(stack, action)
                        : 0;
            }

            public FluidAmount drain(FluidAmount stack, FluidAction action) {
                return allowed(false)
                                && CoverUtilityBehaviors.fluidFilterPermits(
                                        host.getCover(side),
                                        host.panels().stopped(),
                                        stack,
                                        host.coverOwner().getLevel().registryAccess())
                        ? inner.drain(stack, action)
                        : FluidAmount.EMPTY;
            }

            public FluidAmount drain(int amount, FluidAction action) {
                if (!allowed(false)) return FluidAmount.EMPTY;
                var sample = inner.drain(amount, FluidAction.SIMULATE);
                return CoverUtilityBehaviors.fluidFilterPermits(
                                host.getCover(side),
                                host.panels().stopped(),
                                sample,
                                host.coverOwner().getLevel().registryAccess())
                        ? inner.drain(amount, action)
                        : FluidAmount.EMPTY;
            }
        };
    }
}
