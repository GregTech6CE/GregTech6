package gregtech.engine.multiblock;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.PortChannel;
import gregtech.api.multiblock.PortRule;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.transport.ItemPipeTransferAdapter;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.multiblock.tracking.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Active transfers use the same per-cell filters as passive capabilities, without caching neighbors. */
public final class StructureOutputs {
    private StructureOutputs() {}

    public record Outlet(BlockPos target, Direction receiver, PortRule rule, PortRule cellRule) {
        boolean slot(int slot) {
            return rule.allowsSlot(slot) && cellRule.allowsSlot(slot);
        }
    }

    /** Adapts an existing machine IO declaration to an absolute outlet without another coordinate convention. */
    public static StructureOutput at(
            TrackedMultiblock machine, PortChannel channel, BlockPos target, Direction receiver, boolean buffered) {
        Direction front = LayoutStructures.facing(machine.trackedEntity());
        Direction horizontal = front.getAxis().isHorizontal() ? front : Direction.NORTH;
        var delta = target.subtract(machine.trackedEntity().getBlockPos());
        var right = horizontal.getClockWise();
        var back = horizontal.getOpposite();
        var io = front.getAxis().isHorizontal()
                ? gregtech.api.machine.IoTarget.at(
                        delta.getX() * right.getStepX() + delta.getZ() * right.getStepZ(),
                        delta.getY(),
                        delta.getX() * back.getStepX() + delta.getZ() * back.getStepZ(),
                        face(horizontal, receiver))
                : gregtech.api.machine.IoTarget.at(
                        delta.getX(), -delta.getZ(), -delta.getY() * front.getStepY(), face(horizontal, receiver));
        return buffered ? StructureOutput.buffered(channel, io) : StructureOutput.port(channel, io);
    }

    public static Direction direction(Direction front, MachineFace side) {
        return switch (side) {
            case BOTTOM -> Direction.DOWN;
            case TOP -> Direction.UP;
            case FRONT -> front;
            case BACK -> front.getOpposite();
            case LEFT -> front.getAxis().isHorizontal() ? front.getClockWise() : Direction.EAST;
            case RIGHT -> front.getAxis().isHorizontal() ? front.getCounterClockWise() : Direction.WEST;
        };
    }

    public static MachineFace face(Direction front, Direction side) {
        if (side == Direction.DOWN) return MachineFace.BOTTOM;
        if (side == Direction.UP) return MachineFace.TOP;
        if (!front.getAxis().isHorizontal()) front = Direction.NORTH;
        if (side == front) return MachineFace.FRONT;
        if (side == front.getOpposite()) return MachineFace.BACK;
        return side == front.getClockWise() ? MachineFace.LEFT : MachineFace.RIGHT;
    }

    /** A buffered outlet is explicitly declared by GT6; it does not make the wall a passive port. */
    public static Outlet resolve(TrackedMultiblock machine, StructureOutput output) {
        var entity = machine.trackedEntity();
        var level = entity.getLevel();
        if (entity.isRemoved() || level == null || level.isClientSide || !level.hasChunkAt(entity.getBlockPos()))
            return null;
        var tracker = StructureTracking.tracker(entity);
        if (output.requiresFormed() && (tracker == null || !tracker.formed())) return null;
        Direction front = LayoutStructures.facing(entity);
        var t = output.target();
        BlockPos target = gregtech.content.multiblock.AxialStructureTransform.at(
                entity.getBlockPos(), front, t.right(), t.up(), t.back());
        Direction receiver = direction(front, t.receiver());
        BlockPos source = target.relative(receiver);
        if (!level.hasChunkAt(source) || !level.hasChunkAt(target)) return null;
        BlockEntity neighbor = level.getBlockEntity(target);
        if (neighbor == entity || neighbor instanceof BoundMachinePort part && part.isBoundTo(entity.getBlockPos()))
            return null;
        var sourceEntity = level.getBlockEntity(source);
        if (output.channel() == PortChannel.ITEM_OUTPUT || output.channel() == PortChannel.FLUID_OUTPUT) {
            Direction side = receiver.getOpposite();
            if (sourceEntity instanceof PanelCoverHost host && host.panels().shuttered(side)) return null;
        }
        var cell = cellAt(machine, source);
        if (output.requiresPort() && !source.equals(entity.getBlockPos())) {
            if (cell == null
                    || !cell.role().allows(output.channel())
                    || !(level.getBlockEntity(source) instanceof MultiblockPortBlockEntity part)
                    || !part.isBoundTo(entity.getBlockPos())) return null;
        }
        var rule = cell == null ? PortRule.ALL : cell.ports().rule(output.channel());
        MachineFace from = face(front, receiver.getOpposite());
        if (!output.rule().allowsFace(from) || !rule.allowsFace(from)) return null;
        return new Outlet(target, receiver, output.rule(), rule);
    }

    private static LargeMachineLayouts.Cell cellAt(TrackedMultiblock machine, BlockPos source) {
        var pattern = StructurePlan.compile(machine);
        if (pattern == null) return null;
        var offset = source.subtract(machine.trackedEntity().getBlockPos());
        LargeMachineLayouts.Cell[] found = {null};
        pattern.locate(offset.getX(), offset.getY(), offset.getZ(), (repeat, index, copy) -> {
            if (!repeat
                    || copy
                            < pattern.groupLimit(
                                    pattern.repeatGroup(index),
                                    machine.trackedEntity().getLevel().getHeight()))
                found[0] = repeat ? pattern.declaredRepeatCell(index) : pattern.declaredCell(index);
        });
        return found[0];
    }

    public static GTFluidHandler fluidTarget(TrackedMultiblock machine, StructureOutput output) {
        Outlet outlet = resolve(machine, output);
        return outlet == null ? null : fluids(machine, outlet);
    }

    private static GTFluidHandler fluids(TrackedMultiblock machine, Outlet outlet) {
        var level = machine.trackedEntity().getLevel();
        return gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, outlet.target(), outlet.receiver());
    }

    /**
     * Supply the physical tank and its index in the port view. The caller must block reentrant writes
     * through all ports and tools for this entire call and defer removal drops until settlement.
     */
    public static int fluid(
            TrackedMultiblock machine, StructureOutput output, int tankIndex, GTFluidHandler tank, int maximum) {
        if (output.channel() != PortChannel.FLUID_OUTPUT) throw new IllegalArgumentException("Not a fluid outlet");
        Outlet outlet = resolve(machine, output);
        if (outlet == null || maximum <= 0 || !outlet.slot(tankIndex)) return 0;
        var source = machine.trackedEntity()
                .getLevel()
                .getBlockEntity(outlet.target().relative(outlet.receiver()));
        var gated = source instanceof PanelCoverHost host
                ? ComponentCoverAccess.fluids(host, outlet.receiver().getOpposite(), tank)
                : tank;
        FluidAmount offered = gated.drain(maximum, GTFluidHandler.FluidAction.SIMULATE);
        if (!StructurePortHandlers.matches(outlet.rule(), offered)
                || !StructurePortHandlers.matches(outlet.cellRule(), offered)) return 0;
        var target = fluids(machine, outlet);
        if (target == null) return 0;
        int capacity = target.fill(offered, GTFluidHandler.FluidAction.SIMULATE);
        if (capacity <= 0 || !outlet.equals(resolve(machine, output))) return 0;
        FluidAmount transfer = offered.withAmount(Math.min(capacity, offered.amountInt()));
        target = fluids(machine, outlet);
        if (target == null) return 0;
        int accepted = target.fill(transfer, GTFluidHandler.FluidAction.EXECUTE);
        if (machine.trackedEntity() instanceof MachineBlockEntity host) host.revalidateAfterCallback();
        if (accepted < 0 || accepted > transfer.amountInt())
            throw new IllegalStateException("Invalid fluid receiver amount: " + accepted);
        if (accepted > 0) {
            // The cover may have closed during fill. The physical tank still owes the receipt.
            tank.drain(transfer.withAmount(accepted), GTFluidHandler.FluidAction.EXECUTE);
            machine.trackedEntity().setChanged();
        }
        return accepted;
    }

    /**
     * Supply an inventory that can still debit physical slots after removal. The caller must block
     * reentrant writes through all ports and tools and defer dropping stock until this call returns.
     */
    public static int items(TrackedMultiblock machine, StructureOutput output, GTItemHandler source, int firstSlot) {
        if (output.channel() != PortChannel.ITEM_OUTPUT) throw new IllegalArgumentException("Not an item outlet");
        Outlet outlet = resolve(machine, output);
        if (outlet == null) return 0;
        var controller = machine.trackedEntity();
        var level = controller.getLevel();
        var pos = controller.getBlockPos();
        BooleanSupplier current = controller instanceof MachineBlockEntity host
                ? host::revalidateAfterCallback
                : () -> !controller.isRemoved() && level.hasChunkAt(pos) && level.getBlockEntity(pos) == controller;
        var sourceEntity = level.getBlockEntity(outlet.target().relative(outlet.receiver()));
        Direction side = outlet.receiver().getOpposite();
        var gated =
                sourceEntity instanceof PanelCoverHost host ? ComponentCoverAccess.items(host, side, source) : source;
        int moved = 0;
        for (int slot = firstSlot; slot < source.getSlots(); slot++) {
            if (!outlet.slot(slot)) continue;
            var offer = gated.extractItem(slot, Integer.MAX_VALUE, true);
            if (!StructurePortHandlers.matches(outlet.rule(), offer)
                    || !StructurePortHandlers.matches(outlet.cellRule(), offer)) continue;
            if (!current.getAsBoolean()) break;
            if (output.dropIntoAir() && level.isEmptyBlock(outlet.target())) {
                var extracted = gated.extractItem(slot, offer.getCount(), false);
                if (!extracted.isEmpty()) {
                    MachineAutoIO.dropOutput(level, outlet.target(), side, extracted);
                    moved += extracted.getCount();
                }
                continue;
            }
            var result = ItemPipeTransferAdapter.transfer(
                    offer,
                    () -> {
                        if (resolve(machine, output) == null) return null;
                        return gregtech.bridge.capability.BlockCapabilities.itemHandler(
                                level, outlet.target(), outlet.receiver());
                    },
                    current);
            if (result.accepted() == 0 && !current.getAsBoolean()) break;
            if (result.accepted() > 0) {
                // Removal may have closed the cover, but the receiver already owns these items.
                source.extractItem(slot, result.accepted(), false);
                moved += result.accepted();
            }
        }
        if (moved > 0 && current.getAsBoolean()) controller.setChanged();
        return moved;
    }

    /** Energy accounting (including deliberate GT6 dissipation) remains with the converter. */
    public static long energy(
            TrackedMultiblock machine, StructureOutput output, EnergyType type, long size, long packets) {
        if (output.channel() != PortChannel.ENERGY_OUTPUT) throw new IllegalArgumentException("Not an energy outlet");
        Outlet outlet = resolve(machine, output);
        if (outlet == null || packets <= 0) return 0;
        var entity = machine.trackedEntity();
        var receiver = entity.getLevel().getBlockEntity(outlet.target());
        if (receiver == null) return 0;
        var source = outlet.target().relative(outlet.receiver());
        long accepted = output.requiresPort() && !source.equals(entity.getBlockPos())
                ? StructurePortHandlers.emitEnergy(
                        machine, source, outlet.receiver().getOpposite(), type, size, packets)
                : Math.max(
                        0,
                        Math.min(
                                packets,
                                gregtech.engine.energy.EnergyTransfer.insertEnergyInto(
                                        type, outlet.receiver(), size, packets, receiver)));
        if (entity instanceof MachineBlockEntity host) host.revalidateAfterCallback();
        return accepted;
    }
}
