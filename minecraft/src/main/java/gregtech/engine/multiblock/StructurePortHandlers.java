package gregtech.engine.multiblock;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.MachineFace;
import gregtech.api.multiblock.*;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.TransferSource;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;

/** Stable capability views resolve the current owner/rules on every call, including after reload. */
public final class StructurePortHandlers {
    private StructurePortHandlers() {}

    /** Returns accepted packets; the controller retains responsibility for its energy accounting. */
    public static long emitEnergy(TrackedMultiblock machine, EnergyType type, long size, long amount) {
        return emitEnergy(machine, type, size, amount, null);
    }

    public static long emitEnergy(
            TrackedMultiblock machine,
            EnergyType type,
            long size,
            long amount,
            @javax.annotation.Nullable LongConsumer receipt) {
        var entity = machine.trackedEntity();
        var tracker = gregtech.engine.multiblock.tracking.StructureTracking.tracker(entity);
        if (tracker == null || entity.isRemoved() || amount <= 0) return 0;
        return emitEnergy(machine, tracker.energyOutputs(), type, size, amount, receipt);
    }

    static long emitEnergy(
            TrackedMultiblock machine,
            java.util.List<net.minecraft.core.BlockPos> outputs,
            EnergyType type,
            long size,
            long amount,
            @javax.annotation.Nullable LongConsumer receipt) {
        var entity = machine.trackedEntity();
        if (entity.isRemoved() || amount <= 0) return 0;
        long sent = 0;
        for (var position : outputs) {
            for (var side : net.minecraft.core.Direction.values()) {
                long accepted = emitEnergy(machine, position, side, type, size, amount - sent);
                if (accepted > 0 && receipt != null) receipt.accept(accepted);
                sent += accepted;
                if (sent == amount || !StructureOutputs.current(entity)) return sent;
            }
        }
        return sent;
    }

    /** Explicit face variant lets native machines retain their GT6 output ordering. */
    public static long emitEnergy(
            TrackedMultiblock machine,
            net.minecraft.core.BlockPos position,
            net.minecraft.core.Direction side,
            EnergyType type,
            long size,
            long amount) {
        var entity = machine.trackedEntity();
        var level = entity.getLevel();
        if (entity.isRemoved() || level == null || level.isClientSide || !level.hasChunkAt(position) || amount <= 0)
            return 0;
        if (!(level.getBlockEntity(position)
                        instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity part)
                || !part.isBoundTo(entity.getBlockPos())
                || !part.isEnergyEmittingTo(type, side, false)) return 0;
        var target = position.relative(side);
        if (!level.hasChunkAt(target)) return 0;
        var receiver = level.getBlockEntity(target);
        if (receiver == null
                || receiver == entity
                || receiver instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity other
                        && other.isBoundTo(entity.getBlockPos())) return 0;
        // A passive casing does not acquire an independent generator's environmental checks.
        return Math.max(
                0,
                Math.min(
                        amount,
                        gregtech.engine.energy.EnergyTransfer.insertEnergyInto(
                                type, side.getOpposite(), size, amount, receiver)));
    }

    public record View(MultiblockPortOwner owner, MultiblockLayout.Role role, StructurePorts ports, MachineFace face) {
        /** A preview or the previous tank's change listener may have rebound this casing. */
        boolean stillBound(Supplier<View> binding) {
            var live = binding.get();
            return live != null && owner == live.owner && equals(live);
        }

        boolean face(PortChannel channel) {
            return role.allows(channel) && ports.rule(channel).allowsFace(face);
        }

        boolean slot(PortChannel channel, int slot) {
            return face(channel) && ports.rule(channel).allowsSlot(slot);
        }

        GTItemHandler items() {
            return owner.portItems(role, face);
        }

        GTFluidHandler fluids() {
            return owner.portFluids(role, face);
        }
    }

    public static GTItemHandler items(Supplier<View> current) {
        return new TransferSource.Items() {
            public Object transferOwner() {
                var view = current.get();
                return view == null ? null : view.owner();
            }

            public int getSlots() {
                var v = current.get();
                var h = v == null ? null : v.items();
                return h == null || !v.face(PortChannel.ITEM_INPUT) && !v.face(PortChannel.ITEM_OUTPUT)
                        ? 0
                        : h.getSlots();
            }

            public ItemStack getStackInSlot(int slot) {
                var v = current.get();
                var h = v == null ? null : v.items();
                return valid(h, slot) && (v.slot(PortChannel.ITEM_INPUT, slot) || v.slot(PortChannel.ITEM_OUTPUT, slot))
                        ? h.getStackInSlot(slot).copy()
                        : ItemStack.EMPTY;
            }

            public int getSlotLimit(int slot) {
                var v = current.get();
                var h = v == null ? null : v.items();
                return valid(h, slot) && (v.slot(PortChannel.ITEM_INPUT, slot) || v.slot(PortChannel.ITEM_OUTPUT, slot))
                        ? h.getSlotLimit(slot)
                        : 0;
            }

            public boolean isItemValid(int slot, ItemStack stack) {
                var v = current.get();
                var h = v == null ? null : v.items();
                return valid(h, slot)
                        && v.slot(PortChannel.ITEM_INPUT, slot)
                        && matches(v.ports.rule(PortChannel.ITEM_INPUT), stack)
                        && h.isItemValid(slot, stack);
            }

            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return insertItem(slot, stack, simulate, () -> true);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate, BooleanSupplier bound) {
                var v = current.get();
                var h = v == null ? null : v.items();
                if (!valid(h, slot)
                        || !v.slot(PortChannel.ITEM_INPUT, slot)
                        || !matches(v.ports.rule(PortChannel.ITEM_INPUT), stack)) return stack;
                if (simulate) return h.insertItem(slot, stack, true);
                return h.insertItem(slot, stack, false, () -> bound.getAsBoolean() && v.stillBound(current));
            }

            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                var v = current.get();
                var h = v == null ? null : v.items();
                if (amount <= 0 || !valid(h, slot) || !v.slot(PortChannel.ITEM_OUTPUT, slot)) return ItemStack.EMPTY;
                var preview = h.extractItem(slot, amount, true);
                if (!matches(v.ports.rule(PortChannel.ITEM_OUTPUT), preview)) return ItemStack.EMPTY;
                if (simulate) return preview;
                return v.stillBound(current) ? h.extractItem(slot, amount, false) : ItemStack.EMPTY;
            }
        };
    }

    public static GTFluidHandler fluids(Supplier<View> current) {
        return new TransferSource.Fluids() {
            @Override
            public Object transferOwner() {
                var view = current.get();
                return view == null ? null : view.owner();
            }

            @Override
            public int getTanks() {
                var v = current.get();
                var h = v == null ? null : v.fluids();
                return h == null || !v.face(PortChannel.FLUID_INPUT) && !v.face(PortChannel.FLUID_OUTPUT)
                        ? 0
                        : h.getTanks();
            }

            @Override
            public FluidAmount getFluidInTank(int tank) {
                var v = current.get();
                var h = v == null ? null : v.fluids();
                return visible(v, h, tank) ? h.getFluidInTank(tank) : FluidAmount.EMPTY;
            }

            @Override
            public int getTankCapacity(int tank) {
                var v = current.get();
                var h = v == null ? null : v.fluids();
                return visible(v, h, tank) ? h.getTankCapacity(tank) : 0;
            }

            @Override
            public long getTankCapacityLong(int tank) {
                var v = current.get();
                var h = v == null ? null : v.fluids();
                return visible(v, h, tank) ? h.getTankCapacityLong(tank) : 0L;
            }

            @Override
            public boolean isFluidValid(int tank, FluidAmount stack) {
                var v = current.get();
                var h = v == null ? null : v.fluids();
                return valid(h, tank)
                        && v.slot(PortChannel.FLUID_INPUT, tank)
                        && matches(v.ports.rule(PortChannel.FLUID_INPUT), stack)
                        && h.isFluidValid(tank, stack);
            }

            @Override
            public int fill(FluidAmount stack, FluidAction action) {
                return fill(stack, action, () -> true);
            }

            @Override
            public int fill(FluidAmount stack, FluidAction action, BooleanSupplier bound) {
                var v = current.get();
                var h = v == null ? null : v.fluids();
                if (h == null
                        || stack == null
                        || stack.isEmpty()
                        || !v.face(PortChannel.FLUID_INPUT)
                        || !matches(v.ports.rule(PortChannel.FLUID_INPUT), stack)) return 0;
                var rule = v.ports.rule(PortChannel.FLUID_INPUT);
                BooleanSupplier open = () -> bound.getAsBoolean() && v.stillBound(current);
                if (rule.slots().isEmpty())
                    return action.simulate() ? h.fill(stack, action) : h.fill(stack, action, open);
                int filled = 0;
                int total = stack.amountInt();
                for (int tank : rule.slots()) {
                    if (!valid(h, tank)) continue;
                    var single = v.owner.portFluidTank(v.role, tank, v.face);
                    if (single == null) continue;
                    var offer = stack.withAmount(total - filled);
                    if (!h.isFluidValid(tank, offer)) continue;
                    if (action.execute() && !open.getAsBoolean()) break;
                    filled += action.simulate() ? single.fill(offer, action) : single.fill(offer, action, open);
                    if (filled == total) break;
                }
                return filled;
            }

            @Override
            public FluidAmount drain(FluidAmount stack, FluidAction action) {
                if (stack == null || stack.isEmpty()) return FluidAmount.EMPTY;
                return drainSelected(stack, stack.amountInt(), action);
            }

            @Override
            public FluidAmount drain(int amount, FluidAction action) {
                return drainSelected(null, amount, action);
            }

            private FluidAmount drainSelected(FluidAmount requested, int amount, FluidAction action) {
                var v = current.get();
                var h = v == null ? null : v.fluids();
                if (h == null || amount <= 0 || !v.face(PortChannel.FLUID_OUTPUT)) return FluidAmount.EMPTY;
                var rule = v.ports.rule(PortChannel.FLUID_OUTPUT);
                if (requested != null && !matches(rule, requested)) return FluidAmount.EMPTY;
                if (rule.slots().isEmpty() && rule.filters().isEmpty()) {
                    if (action.execute() && !v.stillBound(current)) return FluidAmount.EMPTY;
                    return requested == null ? h.drain(amount, action) : h.drain(requested, action);
                }
                FluidAmount result = FluidAmount.EMPTY;
                for (int tank = 0; tank < h.getTanks(); tank++) {
                    if (!rule.allowsSlot(tank)) continue;
                    var content = h.getFluidInTank(tank);
                    if (content.isEmpty() || !matches(rule, content)) continue;
                    var match = requested != null ? requested : result;
                    if (!match.isEmpty() && !sameFluid(match, content)) continue;
                    var single = v.owner.portFluidTank(v.role, tank, v.face);
                    if (single == null) continue;
                    var offer = (requested == null ? content : requested).withAmount(amount - result.amountInt());
                    if (action.execute() && !v.stillBound(current)) break;
                    var drained = single.drain(offer, action);
                    if (drained.isEmpty()) continue;
                    result = result.isEmpty() ? drained : result.plus(drained.amount());
                    if (result.amountInt() == amount) break;
                }
                return result;
            }
        };
    }

    private static boolean valid(GTItemHandler h, int slot) {
        return h != null && slot >= 0 && slot < h.getSlots();
    }

    private static boolean sameFluid(FluidAmount first, FluidAmount second) {
        return StackCompat.sameFluid(first, second);
    }

    private static boolean valid(GTFluidHandler h, int tank) {
        return h != null && tank >= 0 && tank < h.getTanks();
    }

    private static boolean visible(View v, GTFluidHandler h, int tank) {
        return valid(h, tank) && (v.slot(PortChannel.FLUID_INPUT, tank) || v.slot(PortChannel.FLUID_OUTPUT, tank));
    }

    static boolean matches(PortRule rule, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (rule.filters().isEmpty()) return true;
        for (String filter : rule.filters()) {
            if (filter.startsWith("#")) {
                if (stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(filter.substring(1))))) return true;
            } else if (BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ResourceLocation.parse(filter)))
                return true;
        }
        return false;
    }

    static boolean matches(PortRule rule, FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (rule.filters().isEmpty()) return true;
        for (String filter : rule.filters()) {
            if (filter.startsWith("#")) {
                if (stack.fluid()
                        .defaultFluidState()
                        .is(TagKey.create(Registries.FLUID, ResourceLocation.parse(filter.substring(1))))) return true;
            } else if (BuiltInRegistries.FLUID.getKey(stack.fluid()).equals(ResourceLocation.parse(filter)))
                return true;
        }
        return false;
    }

    /** Rejected during declaration compilation/reload, not silently ignored by a pipe at runtime. */
    public static void validate(TrackedMultiblock machine, LargeMachineLayouts.Cell cell) {
        if (cell.ports().rules().isEmpty()) return;
        cell.ports()
                .validate(gregtech.api.multiblock.StructureRole.valueOf(
                        cell.role().name()));
        if (!(machine instanceof MultiblockPortOwner owner))
            throw new IllegalArgumentException("Controller has no transport ports");
        var part = cell.block();
        var entity = part instanceof net.minecraft.world.level.block.EntityBlock source
                ? source.newBlockEntity(net.minecraft.core.BlockPos.ZERO, part.defaultBlockState())
                : null;
        if (entity instanceof gregtech.content.blockentity.machine.AddonEnergyPartBlockEntity)
            throw new IllegalArgumentException(
                    "Per-cell ports address controller storage, not a condition part's energy buffer");
        if (!(entity instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity)
                || cell.plain() != null && cell.plain().startsWith("#"))
            throw new IllegalArgumentException("Per-cell ports require an explicit controller-proxy part: " + cell);
        for (var entry : cell.ports().rules().entrySet()) {
            var channel = entry.getKey();
            var rule = entry.getValue();
            if (channel.energy()) {
                if (!rule.faces().isEmpty()
                        && owner.portEnergyTypes(cell.role()).stream()
                                .noneMatch(type -> channel == PortChannel.ENERGY_OUTPUT
                                        ? owner.emitsPortEnergy(cell.role(), type)
                                        : owner.acceptsPortEnergy(cell.role(), type)))
                    throw new IllegalArgumentException("Controller has no transport for " + channel);
                continue;
            }
            boolean fluid = channel == PortChannel.FLUID_INPUT || channel == PortChannel.FLUID_OUTPUT;
            var f = fluid ? owner.portFluids(cell.role()) : null;
            var i = fluid ? null : owner.portItems(cell.role());
            int count = fluid ? f == null ? 0 : f.declaredTanks() : i == null ? 0 : i.getSlots();
            if (count == 0 && !rule.faces().isEmpty())
                throw new IllegalArgumentException("Controller has no storage for " + channel);
            for (int slot : rule.slots())
                if (slot >= count)
                    throw new IllegalArgumentException(channel + " slot " + slot + " outside handler size " + count);
            if (fluid
                    && (!rule.slots().isEmpty()
                            || channel == PortChannel.FLUID_OUTPUT
                                    && !rule.filters().isEmpty()))
                for (int tank = 0; tank < count; tank++)
                    if (rule.allowsSlot(tank) && owner.portFluidTank(cell.role(), tank) == null)
                        throw new IllegalArgumentException(
                                "Controller cannot address tank " + tank + " separately for " + channel);
            for (String filter : rule.filters()) {
                if (filter.startsWith("#")) continue; // Tags are populated by the subsequent data reload.
                var id = ResourceLocation.parse(filter);
                if (!(fluid ? BuiltInRegistries.FLUID.containsKey(id) : BuiltInRegistries.ITEM.containsKey(id)))
                    throw new IllegalArgumentException("Unknown " + channel + " filter " + id);
            }
        }
    }
}
