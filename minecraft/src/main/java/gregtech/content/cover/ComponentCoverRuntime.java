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

/* Adapted from Gregorius Techneticies' component covers, LGPL-3.0-or-later. */
package gregtech.content.cover;

import gregtech.engine.fluid.FluidEndpoint;
import gregtech.engine.fluid.FluidTransfers;
import gregtech.engine.fluid.PendingFluidTransfers.Port;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
*///?} else {
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
//?}

/** Native storage/capability boundary for the shared original component-cover rules. */
public final class ComponentCoverRuntime {
    public static final String VISUAL = "gt.cover.visual", SLOT = "gt.cover.slot";
    private ComponentCoverRuntime() {}

    public static ComponentCoverRules.Kind kind(ItemStack stack) {
        return ComponentCoverRules.kind(CoverItems.behavior(stack));
    }

    public static int visual(ItemStack stack) {
        return CoverStackData.readOrEmpty(stack).getInt(VISUAL);
    }

    public static int slot(ItemStack stack) {
        return CoverStackData.readOrEmpty(stack).getInt(SLOT);
    }

    public static boolean pipe(PanelCoverHost host) {
        return host instanceof PipeCoverHost;
    }

    public static boolean canAttach(PanelCoverHost host, Direction side, ItemStack stack) {
        var kind = kind(stack);
        if (kind == null) return true;
        var fluid = host.componentFluids(side);
        var items = host.componentItems(side);
        return ComponentCoverRules.canAttach(kind, host.componentTicks(),
                fluid != null && fluid.getTanks() > 0, items != null && items.getSlots() > 0);
    }

    public static void attached(PanelCoverHost host, Direction side) {
        var stack = host.getCover(side);
        var kind = kind(stack);
        if (kind != null && pipe(host)) {
            CoverStackData.putInt(stack, VISUAL, 1);
            if (kind == ComponentCoverRules.Kind.ROBOT_ARM && slot(stack) >= 0)
                CoverStackData.putInt(stack, SLOT, -1 - slot(stack));
        }
    }

    public static boolean allowsItem(ItemStack stack, boolean insert) {
        var kind = kind(stack);
        return kind != ComponentCoverRules.Kind.CONVEYOR && kind != ComponentCoverRules.Kind.ROBOT_ARM
                || (insert ? ComponentCoverRules.allowsInsert(visual(stack)) : ComponentCoverRules.allowsExtract(visual(stack)));
    }

    public static boolean allowsFluid(ItemStack stack, boolean fill) {
        return kind(stack) != ComponentCoverRules.Kind.PUMP
                || (fill ? ComponentCoverRules.allowsInsert(visual(stack)) : ComponentCoverRules.allowsExtract(visual(stack)));
    }

    public static void tick(PanelCoverHost host, Direction side, long serverTime) {
        var stack = host.getCover(side);
        var kind = kind(stack);
        if (kind == null || !ComponentCoverRules.due(kind, CoverItems.tierIndex(stack), serverTime, host.panels().stopped())) return;
        var owner = host.coverOwner();
        var level = owner.getLevel();
        var next = owner.getBlockPos().relative(side);
        if (level == null || level.isClientSide || owner.isRemoved() || !level.hasChunkAt(next)) return;
        var neighbor = level.getBlockEntity(next);
        if (neighbor instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity part
                && part.isBoundTo(owner.getBlockPos())) return;
        boolean input = visual(stack) != 0;
        if (kind == ComponentCoverRules.Kind.PUMP) {
            var endpoint = FluidEndpoint.capture(level, next, side.getOpposite());
            if (endpoint == null) return;
            // The installed pump may be stopped, reversed or removed by either endpoint's callback.
            BooleanSupplier running = () -> !owner.isRemoved() && level.getBlockEntity(owner.getBlockPos()) == owner
                    && host.getCover(side) == stack && !host.panels().stopped() && (visual(stack) != 0) == input;
            Supplier<IFluidHandler> own = () -> running.getAsBoolean() ? host.componentFluids(side) : null;
            Supplier<IFluidHandler> adjacent = () -> neighbor == null || own.get() == null ? null : endpoint.resolve();
            var hostPort = new Port(owner.getBlockPos(), side);
            var neighborPort = new Port(next, side.getOpposite());
            int budget = CoverItems.pumpThroughput(stack);
            FluidTransfers.move(level, input ? neighborPort : hostPort, input ? adjacent : own,
                    input ? hostPort : neighborPort, input ? own : adjacent, fluid -> true,
                    fluid -> budget, budget, true, running);
        } else {
            var own = host.componentItems(side);
            var adjacent = items(neighbor, side.getOpposite());
            if (own != null && adjacent != null) {
                int source = kind == ComponentCoverRules.Kind.ROBOT_ARM ? ComponentCoverRules.sourceSlot(slot(stack)) : -1;
                int target = kind == ComponentCoverRules.Kind.ROBOT_ARM ? ComponentCoverRules.targetSlot(slot(stack)) : -1;
                moveItem(owner, input ? adjacent : own, input ? own : adjacent, source, target);
            }
        }
    }

    private static IItemHandler items(BlockEntity entity, Direction side) {
//? if >=1.21.1 {
        /*return entity == null ? null : entity.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, entity.getBlockPos(), side);
*///?} else {
        return entity == null ? null : entity.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, side).orElse(null);
//?}
    }

    private static ItemStack insert(IItemHandler to, ItemStack stack, int slot, boolean simulate) {
        if (slot >= 0) return slot < to.getSlots() ? to.insertItem(slot, stack, simulate) : stack;
        for (int i = 0; i < to.getSlots() && !stack.isEmpty(); i++) stack = to.insertItem(i, stack, simulate);
        return stack;
    }

    private static void moveItem(BlockEntity owner, IItemHandler from, IItemHandler to, int source, int target) {
        if (source >= from.getSlots() || target >= to.getSlots()) return;
        int start = source < 0 ? 0 : source, end = source < 0 ? from.getSlots() : source + 1;
        for (int slot = start; slot < end; slot++) {
            var available = from.extractItem(slot, 64, true);
            if (available.isEmpty()) continue;
            var rest = insert(to, available.copy(), target, true);
            int accepted = available.getCount() - rest.getCount();
            if (accepted <= 0) continue;
            var extracted = from.extractItem(slot, accepted, false);
            if (extracted.isEmpty()) continue;
            rest = insert(to, extracted, target, false);
            if (!rest.isEmpty()) {
                rest = insert(from, rest, slot, false);
                if (!rest.isEmpty()) gregtech.engine.inventory.BlockContents.drop(owner, rest);
            }
            return; // Original conveyor/arm moves one group per operation.
        }
    }
}
