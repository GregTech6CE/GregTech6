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
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.FluidDelivery;
import gregtech.engine.machine.ItemDelivery;
import gregtech.engine.multiblock.tracking.*;
import java.util.function.LongConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Active transfers use the same per-cell filters as passive capabilities, without caching neighbors. */
public final class StructureOutputs {
    interface Access {
        Access DEFAULT = new Access() {};

        default @Nullable GTFluidHandler fluidHandler(Level level, BlockPos pos, Direction side) {
            return gregtech.bridge.capability.BlockCapabilities.fluidHandler(level, pos, side);
        }

        default @Nullable GTItemHandler itemHandler(Level level, BlockPos pos, Direction side) {
            return gregtech.bridge.capability.BlockCapabilities.itemHandler(level, pos, side);
        }

        default boolean allowsFluid(PanelCoverHost host, Direction side, FluidAmount fluid) {
            return ComponentCoverAccess.allowsFluid(host, side, fluid, false);
        }

        default boolean allowsItem(PanelCoverHost host, Direction side, ItemStack stack) {
            return ComponentCoverAccess.allowsItem(host, side, stack, false);
        }

        default GTItemHandler wrapItems(PanelCoverHost host, Direction side, GTItemHandler source) {
            return ComponentCoverAccess.items(host, side, source);
        }
    }

    private StructureOutputs() {}

    public record Outlet(BlockPos target, Direction receiver, PortRule rule, PortRule cellRule) {
        BlockPos source() {
            return target.relative(receiver);
        }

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
        var binding = bind(machine, output);
        return binding == null ? null : binding.outlet();
    }

    /** A new casing or receiver at the same coordinates does not inherit the previous quote. */
    private record Binding(
            Outlet outlet,
            @Nullable BlockEntity source,
            @Nullable BlockEntity receiver) {
        boolean open(TrackedMultiblock machine, StructureOutput output) {
            if (!current(machine.trackedEntity())) return false;
            var fresh = bind(machine, output);
            return fresh != null && source == fresh.source && receiver == fresh.receiver && outlet.equals(fresh.outlet);
        }
    }

    private static @Nullable Binding bind(TrackedMultiblock machine, StructureOutput output) {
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
        if (neighbor == entity
                || neighbor != null && neighbor.isRemoved()
                || neighbor instanceof BoundMachinePort part && part.isBoundTo(entity.getBlockPos())) return null;
        var sourceEntity = level.getBlockEntity(source);
        if (sourceEntity != null && sourceEntity.isRemoved()) return null;
        if (output.channel() == PortChannel.ITEM_OUTPUT || output.channel() == PortChannel.FLUID_OUTPUT) {
            Direction side = receiver.getOpposite();
            if (sourceEntity instanceof PanelCoverHost host && host.panels().shuttered(side)) return null;
        }
        var cell = cellAt(machine, source);
        if (output.requiresPort() && !source.equals(entity.getBlockPos())) {
            if (cell == null
                    || !cell.role().allows(output.channel())
                    || !(sourceEntity instanceof MultiblockPortBlockEntity part)
                    || !part.isBoundTo(entity.getBlockPos())) return null;
        }
        var rule = cell == null ? PortRule.ALL : cell.ports().rule(output.channel());
        MachineFace from = face(front, receiver.getOpposite());
        if (!output.rule().allowsFace(from) || !rule.allowsFace(from)) return null;
        return new Binding(new Outlet(target, receiver, output.rule(), rule), sourceEntity, neighbor);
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

    private static GTFluidHandler fluids(TrackedMultiblock machine, Outlet outlet, Access access) {
        var level = machine.trackedEntity().getLevel();
        return access.fluidHandler(level, outlet.target(), outlet.receiver());
    }

    public static GTFluidHandler fluidTarget(TrackedMultiblock machine, StructureOutput output) {
        Outlet outlet = resolve(machine, output);
        return outlet == null ? null : fluids(machine, outlet, Access.DEFAULT);
    }

    static boolean current(BlockEntity controller) {
        if (controller instanceof MachineBlockEntity host) return host.revalidateAfterCallback();
        var level = controller.getLevel();
        var pos = controller.getBlockPos();
        return level != null
                && !controller.isRemoved()
                && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) == controller;
    }

    private static boolean permits(Binding binding, int slot, FluidAmount fluid, Access access) {
        var outlet = binding.outlet();
        return outlet.slot(slot)
                && StructurePortHandlers.matches(outlet.rule(), fluid)
                && StructurePortHandlers.matches(outlet.cellRule(), fluid)
                && (!(binding.source() instanceof PanelCoverHost host)
                        || access.allowsFluid(host, outlet.receiver().getOpposite(), fluid));
    }

    /** Multiple outlets can offer one tank. Only the routed amount spends its shared allowance. */
    public static boolean offerNetwork(
            TrackedMultiblock machine, StructureOutput output, int slot, FluidTankGT tank, int maximum) {
        var binding = bind(machine, output);
        return binding != null
                && FluidNetworkSources.isTarget(binding.receiver())
                && offerNetwork(machine, output, binding, slot, tank, maximum, Access.DEFAULT);
    }

    private static boolean offerNetwork(
            TrackedMultiblock machine,
            StructureOutput output,
            Binding binding,
            int slot,
            FluidTankGT tank,
            int maximum,
            Access access) {
        var offer = tank.drain(maximum, GTFluidHandler.FluidAction.SIMULATE);
        if (offer.isEmpty() || !permits(binding, slot, offer, access)) return false;
        return FluidNetworkSources.offer(
                machine.trackedEntity(),
                binding.receiver(),
                binding.outlet().receiver(),
                tank,
                offer.amountInt(),
                offer.amountInt(),
                () -> binding.open(machine, output) && permits(binding, slot, offer, access));
    }

    /**
     * Supply the physical tank and its index in the port view. The caller must block reentrant writes
     * through all ports and tools for this entire call and defer removal drops until settlement.
     */
    public static int fluid(
            TrackedMultiblock machine, StructureOutput output, int tankIndex, GTFluidHandler tank, int maximum) {
        return fluid(machine, output, tankIndex, tank, maximum, Access.DEFAULT);
    }

    static int fluid(
            TrackedMultiblock machine,
            StructureOutput output,
            int tankIndex,
            GTFluidHandler tank,
            int maximum,
            Access access) {
        return firstFluid(machine, output, tankIndex, new GTFluidHandler[] {tank}, maximum, access);
    }

    public static int firstFluid(
            TrackedMultiblock machine, StructureOutput output, int firstSlot, GTFluidHandler[] tanks, int maximum) {
        return firstFluid(machine, output, firstSlot, tanks, maximum, Access.DEFAULT);
    }

    static int firstFluid(
            TrackedMultiblock machine,
            StructureOutput output,
            int firstSlot,
            GTFluidHandler[] tanks,
            int maximum,
            Access access) {
        if (output.channel() != PortChannel.FLUID_OUTPUT) throw new IllegalArgumentException("Not a fluid outlet");
        var binding = bind(machine, output);
        if (binding == null || maximum <= 0) return 0;
        var outlet = binding.outlet();
        var controller = machine.trackedEntity();
        if (FluidNetworkSources.isTarget(binding.receiver())) {
            // Queue at most one physical tank per face. External handlers still deliver synchronously.
            for (int index = 0; index < tanks.length; index++) {
                if (!(tanks[index] instanceof FluidTankGT tank)) break;
                if (offerNetwork(machine, output, binding, firstSlot + index, tank, maximum, access)) return 0;
            }
        }
        int accepted = FluidDelivery.pushFirst(
                tanks,
                maximum,
                () -> fluids(machine, outlet, access),
                () -> binding.open(machine, output),
                (index, offered) -> permits(binding, firstSlot + index, offered, access));
        if (accepted > 0 && current(controller)) controller.setChanged();
        return accepted;
    }

    /**
     * Supply an inventory that can still debit physical slots after removal. The caller must block
     * reentrant writes through all ports and tools and defer dropping stock until this call returns.
     */
    public static int items(TrackedMultiblock machine, StructureOutput output, GTItemHandler source, int firstSlot) {
        return items(machine, output, source, firstSlot, Access.DEFAULT);
    }

    static int items(
            TrackedMultiblock machine, StructureOutput output, GTItemHandler source, int firstSlot, Access access) {
        if (output.channel() != PortChannel.ITEM_OUTPUT) throw new IllegalArgumentException("Not an item outlet");
        var binding = bind(machine, output);
        if (binding == null) return 0;
        var outlet = binding.outlet();
        var controller = machine.trackedEntity();
        var level = controller.getLevel();
        Direction side = outlet.receiver().getOpposite();
        var gated = binding.source() instanceof PanelCoverHost host ? access.wrapItems(host, side, source) : source;
        ItemDelivery.Peer target = null;
        int moved = 0;
        for (int slot = firstSlot; slot < source.getSlots(); slot++) {
            if (!outlet.slot(slot)) continue;
            var offer = gated.extractItem(slot, Integer.MAX_VALUE, true);
            if (!StructurePortHandlers.matches(outlet.rule(), offer)
                    || !StructurePortHandlers.matches(outlet.cellRule(), offer)) continue;
            if (!binding.open(machine, output)) break;
            int accepted;
            if (output.dropIntoAir() && level.isEmptyBlock(outlet.target())) {
                accepted = ItemDelivery.spawn(level, outlet.target(), offer, side);
            } else {
                if (target == null) {
                    target = ItemDelivery.Peer.bind(
                            () -> level.hasChunkAt(outlet.target())
                                    && level.getBlockEntity(outlet.target()) == binding.receiver(),
                            () -> access.itemHandler(level, outlet.target(), outlet.receiver()));
                    if (!current(controller) || target == null) break;
                }
                accepted = target.insertStacked(
                        offer,
                        () -> binding.open(machine, output)
                                && (!(binding.source() instanceof PanelCoverHost host)
                                        || access.allowsItem(host, side, offer)));
            }
            if (accepted > 0) {
                // Removal may have closed the cover, but the receiver already owns these items.
                source.extractItem(slot, accepted, false);
                moved += accepted;
            }
            if (!current(controller)) break;
        }
        if (moved > 0 && current(controller)) controller.setChanged();
        return moved;
    }

    /** Energy accounting (including deliberate GT6 dissipation) remains with the converter. */
    public static long energy(
            TrackedMultiblock machine, StructureOutput output, EnergyType type, long size, long packets) {
        return energy(machine, output, type, size, packets, null);
    }

    public static long energy(
            TrackedMultiblock machine,
            StructureOutput output,
            EnergyType type,
            long size,
            long packets,
            @Nullable LongConsumer receipt) {
        if (output.channel() != PortChannel.ENERGY_OUTPUT) throw new IllegalArgumentException("Not an energy outlet");
        var binding = bind(machine, output);
        if (binding == null || packets <= 0 || binding.receiver() == null) return 0;
        var outlet = binding.outlet();
        var entity = machine.trackedEntity();
        var source = outlet.source();
        long accepted = output.requiresPort() && !source.equals(entity.getBlockPos())
                ? StructurePortHandlers.emitEnergy(
                        machine, source, outlet.receiver().getOpposite(), type, size, packets)
                : Math.max(
                        0,
                        Math.min(
                                packets,
                                gregtech.engine.energy.EnergyTransfer.insertEnergyInto(
                                        type, outlet.receiver(), size, packets, binding.receiver())));
        if (accepted > 0 && receipt != null) receipt.accept(accepted);
        if (entity instanceof MachineBlockEntity host) host.revalidateAfterCallback();
        return accepted;
    }
}
