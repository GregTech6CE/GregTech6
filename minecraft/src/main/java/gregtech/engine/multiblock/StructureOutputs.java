package gregtech.engine.multiblock;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.PortChannel;
import gregtech.api.multiblock.PortRule;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.transport.ItemPipeTransferAdapter;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.multiblock.tracking.*;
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
            if (sourceEntity instanceof MachineAutoIO.Host host && host.autoIOShutters(side)) return null;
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

    private static GTFluidHandler coveredTank(TrackedMultiblock machine, Outlet outlet, GTFluidHandler tank) {
        var source = machine.trackedEntity()
                .getLevel()
                .getBlockEntity(outlet.target().relative(outlet.receiver()));
        return source instanceof PanelCoverHost host
                ? ComponentCoverAccess.fluids(host, outlet.receiver().getOpposite(), tank)
                : tank;
    }

    private static FluidAmount permitted(Outlet outlet, int tankIndex, GTFluidHandler tank, int maximum) {
        if (maximum <= 0 || !outlet.slot(tankIndex)) return FluidAmount.EMPTY;
        FluidAmount offered = tank.drain(maximum, GTFluidHandler.FluidAction.SIMULATE);
        return StructurePortHandlers.matches(outlet.rule(), offered)
                        && StructurePortHandlers.matches(outlet.cellRule(), offered)
                ? offered
                : FluidAmount.EMPTY;
    }

    /** Multiple outlets can offer the same tank, but only its remaining shared allowance. */
    public static boolean offerNetwork(
            TrackedMultiblock machine, Outlet outlet, int tankIndex, FluidTankGT tank, int maximum) {
        var offered = permitted(outlet, tankIndex, coveredTank(machine, outlet, tank), maximum);
        if (offered.isEmpty()) return false;
        var owner = machine.trackedEntity();
        return FluidNetworkSources.offer(
                owner, owner.getLevel().getBlockEntity(outlet.target()), outlet.receiver(), tank, offered.amountInt());
    }

    /** Returns the amount already delivered; a network offer is not a transfer yet. */
    public static int fluid(
            TrackedMultiblock machine, StructureOutput output, int tankIndex, GTFluidHandler tank, int maximum) {
        if (output.channel() != PortChannel.FLUID_OUTPUT) throw new IllegalArgumentException("Not a fluid outlet");
        Outlet outlet = resolve(machine, output);
        if (outlet == null) return 0;
        if (tank instanceof FluidTankGT physical
                && FluidNetworkSources.isTarget(
                        machine.trackedEntity().getLevel().getBlockEntity(outlet.target()))) {
            offerNetwork(machine, outlet, tankIndex, physical, maximum);
            return 0;
        }
        tank = coveredTank(machine, outlet, tank);
        FluidAmount offered = permitted(outlet, tankIndex, tank, maximum);
        if (offered.isEmpty()) return 0;
        var target = fluids(machine, outlet);
        if (target == null) return 0;
        int capacity = target.fill(offered, GTFluidHandler.FluidAction.SIMULATE);
        if (capacity <= 0) return 0;
        FluidAmount transfer = offered.withAmount(Math.min(capacity, offered.amountInt()));
        int accepted = target.fill(transfer, GTFluidHandler.FluidAction.EXECUTE);
        if (accepted < 0 || accepted > transfer.amountInt())
            throw new IllegalStateException("Invalid fluid receiver amount: " + accepted);
        if (accepted > 0) {
            tank.drain(transfer.withAmount(accepted), GTFluidHandler.FluidAction.EXECUTE);
            machine.trackedEntity().setChanged();
        }
        return accepted;
    }

    public static int items(TrackedMultiblock machine, StructureOutput output, GTItemHandler source, int firstSlot) {
        if (output.channel() != PortChannel.ITEM_OUTPUT) throw new IllegalArgumentException("Not an item outlet");
        Outlet outlet = resolve(machine, output);
        if (outlet == null) return 0;
        var level = machine.trackedEntity().getLevel();
        var sourceEntity = level.getBlockEntity(outlet.target().relative(outlet.receiver()));
        Direction side = outlet.receiver().getOpposite();
        if (sourceEntity instanceof PanelCoverHost host) source = ComponentCoverAccess.items(host, side, source);
        int moved = 0;
        for (int slot = firstSlot; slot < source.getSlots(); slot++) {
            if (!outlet.slot(slot)) continue;
            var offer = source.extractItem(slot, Integer.MAX_VALUE, true);
            if (!StructurePortHandlers.matches(outlet.rule(), offer)
                    || !StructurePortHandlers.matches(outlet.cellRule(), offer)) continue;
            if (sourceEntity instanceof MachineAutoIO.Host host && !host.autoIOAllowsItemTraffic(side, offer, false))
                continue;
            if (output.dropIntoAir() && level.isEmptyBlock(outlet.target())) {
                var extracted = source.extractItem(slot, offer.getCount(), false);
                if (!extracted.isEmpty()) {
                    MachineAutoIO.dropOutput(level, outlet.target(), side, extracted);
                    moved += extracted.getCount();
                }
                continue;
            }
            var result = ItemPipeTransferAdapter.transfer(offer, () -> {
                if (resolve(machine, output) == null) return null;
                return gregtech.bridge.capability.BlockCapabilities.itemHandler(
                        level, outlet.target(), outlet.receiver());
            });
            if (result.accepted() > 0) {
                source.extractItem(slot, result.accepted(), false);
                moved += result.accepted();
            }
        }
        if (moved > 0) machine.trackedEntity().setChanged();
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
        if (output.requiresPort() && !source.equals(entity.getBlockPos()))
            return StructurePortHandlers.emitEnergy(
                    machine, source, outlet.receiver().getOpposite(), type, size, packets);
        return Math.max(
                0,
                Math.min(
                        packets,
                        gregtech.engine.energy.EnergyTransfer.insertEnergyInto(
                                type, outlet.receiver(), size, packets, receiver)));
    }
}
