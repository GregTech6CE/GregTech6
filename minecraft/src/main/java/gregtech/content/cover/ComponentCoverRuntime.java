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

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlers;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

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
        return ComponentCoverRules.canAttach(
                kind,
                host.componentTicks(),
                fluid != null && fluid.getTanks() > 0,
                items != null && items.getSlots() > 0);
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
                || (insert
                        ? ComponentCoverRules.allowsInsert(visual(stack))
                        : ComponentCoverRules.allowsExtract(visual(stack)));
    }

    public static boolean allowsFluid(ItemStack stack, boolean fill) {
        return kind(stack) != ComponentCoverRules.Kind.PUMP
                || (fill
                        ? ComponentCoverRules.allowsInsert(visual(stack))
                        : ComponentCoverRules.allowsExtract(visual(stack)));
    }

    public static @Nullable BlockEntity neighbor(PanelCoverHost host, Direction side) {
        var owner = host.coverOwner();
        var level = owner.getLevel();
        var next = owner.getBlockPos().relative(side);
        if (level == null || level.isClientSide || owner.isRemoved() || !level.hasChunkAt(next)) return null;
        var neighbor = level.getBlockEntity(next);
        if (neighbor instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity part
                && part.isBoundTo(owner.getBlockPos())) return null;
        return neighbor;
    }

    public static void tick(PanelCoverHost host, Direction side, long serverTime) {
        var stack = CoverAdmission.activeCover(host, side);
        var kind = kind(stack);
        if (kind == null
                || !ComponentCoverRules.due(
                        kind,
                        CoverItems.tierIndex(stack),
                        serverTime,
                        host.panels().stopped())) return;
        var neighbor = neighbor(host, side);
        if (neighbor == null) return;
        boolean input = visual(stack) != 0;
        int selected = kind == ComponentCoverRules.Kind.ROBOT_ARM ? slot(stack) : 0;
        // Native component ports deliberately bypass face masks. Their cover may be
        // removed, stopped or reconfigured while the other inventory is answering.
        BooleanSupplier active = () -> CoverAdmission.activeCover(host, side) == stack
                && !host.isCoverStopped()
                && (kind != ComponentCoverRules.Kind.ROBOT_ARM || slot(stack) == selected)
                && neighbor(host, side) == neighbor;
        if (kind == ComponentCoverRules.Kind.PUMP) {
            var own = host.componentFluids(side);
            var adjacent = fluid(neighbor, side.getOpposite());
            if (own != null && adjacent != null)
                moveFluid(
                        input ? adjacent : own,
                        input ? own : adjacent,
                        CoverItems.pumpThroughput(stack),
                        fluid -> active.getAsBoolean() && ComponentCoverAccess.allowsFluid(host, side, fluid, input));
        } else {
            var own = host.componentItems(side);
            var adjacent = items(neighbor, side.getOpposite());
            if (own != null && adjacent != null) {
                int source = kind == ComponentCoverRules.Kind.ROBOT_ARM ? ComponentCoverRules.sourceSlot(selected) : -1;
                int target = kind == ComponentCoverRules.Kind.ROBOT_ARM ? ComponentCoverRules.targetSlot(selected) : -1;
                moveItem(
                        host.coverOwner(),
                        input ? adjacent : own,
                        input ? own : adjacent,
                        source,
                        target,
                        item -> active.getAsBoolean() && ComponentCoverAccess.allowsItem(host, side, item, input));
            }
        }
    }

    private static GTFluidHandler fluid(BlockEntity entity, Direction side) {
        return gregtech.bridge.capability.BlockCapabilities.fluidHandler(entity, side);
    }

    private static GTItemHandler items(BlockEntity entity, Direction side) {
        return gregtech.bridge.capability.BlockCapabilities.itemHandler(entity, side);
    }

    private static void moveFluid(GTFluidHandler from, GTFluidHandler to, int budget, Predicate<FluidAmount> open) {
        // Current pass visits each source tank once, sharing one throughput budget.
        // GT6 repeated FL.move while progress remained, including within a single tank.
        for (int tank = 0; tank < from.getTanks() && budget > 0; tank++) {
            var stored = from.getFluidInTank(tank);
            if (stored.isEmpty()) continue;
            var offer = stored.withAmount(Math.min(budget, stored.amountInt()));
            if (!open.test(offer)) return;
            var available = from.drain(offer, GTFluidHandler.FluidAction.SIMULATE);
            if (available.isEmpty() || !open.test(available)) continue;
            int accepted = to.fill(available, GTFluidHandler.FluidAction.SIMULATE);
            if (accepted <= 0) continue;
            if (!open.test(available)) return;
            var moved = from.drain(
                    available.withAmount(Math.min(accepted, available.amountInt())),
                    GTFluidHandler.FluidAction.EXECUTE);
            if (moved.isEmpty()) continue;
            int filled = to.fill(moved, GTFluidHandler.FluidAction.EXECUTE, () -> open.test(moved));
            if (filled < moved.amountInt()) {
                from.fill(moved.minus(filled), GTFluidHandler.FluidAction.EXECUTE);
            }
            budget -= filled;
        }
    }

    private static ItemStack insert(
            GTItemHandler to, ItemStack stack, int slot, boolean simulate, BooleanSupplier open) {
        if (slot < 0) return GTItemHandlers.insertItem(to, stack, simulate, open);
        if (slot >= to.getSlots() || !open.getAsBoolean()) return stack;
        return to.insertItem(slot, stack, simulate, open);
    }

    private static void moveItem(
            BlockEntity owner,
            GTItemHandler from,
            GTItemHandler to,
            int source,
            int target,
            Predicate<ItemStack> open) {
        if (source >= from.getSlots() || target >= to.getSlots()) return;
        int start = source < 0 ? 0 : source, end = source < 0 ? from.getSlots() : source + 1;
        for (int slot = start; slot < end; slot++) {
            var available = from.extractItem(slot, 64, true);
            if (available.isEmpty()) continue;
            var rest = insert(to, available.copy(), target, true, () -> open.test(available));
            int accepted = available.getCount() - rest.getCount();
            if (accepted <= 0) continue;
            if (!open.test(available)) return;
            var extracted = from.extractItem(slot, accepted, false);
            if (extracted.isEmpty()) continue;
            rest = insert(to, extracted, target, false, () -> open.test(extracted));
            if (!rest.isEmpty()) {
                rest = insert(from, rest, slot, false, () -> true);
                if (!rest.isEmpty()) gregtech.engine.inventory.BlockContents.drop(owner, rest);
            }
            return; // Original conveyor/arm moves one group per operation.
        }
    }
}
