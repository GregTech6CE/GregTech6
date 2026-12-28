package gregtech.content.blockentity.energy;

import gregtech.api.machine.BlockFace;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.signal.GtSignalCarrier;
import gregtech.bridge.platform.ModelValues;
import gregtech.content.block.energy.*;
import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.content.blockentity.machine.ProtocolSlot;
import gregtech.content.registry.GTSignalWires;
import gregtech.engine.transport.PipeConnections;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 fractional redstone attenuation. Rebuild from sources so disconnected loops cannot latch.
 * Members cache their solved tick; mode changes invalidate that member. No world cache or chunk loading.
 */
public final class SignalWireBlockEntity extends CoveredBlockEntity
        implements MachineControl.Provider, GtSignalCarrier {
    public static final long UNIT = GtSignalCarrier.UNIT;

    /** Addon blocks that accept signal power and are not sources. Vanilla receivers stay on the instanceof list. */
    public static final TagKey<Block> RECEIVERS =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("gt6ce", "signal_wire_receivers"));

    private static final ThreadLocal<Boolean> SAMPLING = ThreadLocal.withInitial(() -> false);
    private long signal, solvedTick = Long.MIN_VALUE;
    private int mode;
    private Direction received;
    private boolean chunkUnloading;

    public SignalWireBlockEntity(BlockPos pos, BlockState state) {
        super(GTSignalWires.SIGNAL_WIRE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            gregtech.engine.machine.PipeModelData.refreshOnLoad(
                    level, worldPosition, PipeConnections.activeFaces(getBlockState(), ElectricWireBlock::propFor));
        }
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        chunkUnloading = false;
    }

    @Override
    public void setRemoved() {
        if (!isRemoved() && !chunkUnloading && level != null && level.isClientSide) {
            gregtech.engine.machine.PipeModelData.refreshNeighbors(
                    level, worldPosition, PipeConnections.activeFaces(getBlockState(), ElectricWireBlock::propFor));
        }
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        chunkUnloading = true;
        super.onChunkUnloaded();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState state) {
        BlockState previous = getBlockState();
        int changed = PipeConnections.activeFaces(previous, ElectricWireBlock::propFor)
                ^ PipeConnections.activeFaces(state, ElectricWireBlock::propFor);
        super.setBlockState(state);
        if (level != null && level.isClientSide && state != previous) {
            requestModelDataUpdate();
            gregtech.engine.machine.PipeModelData.refreshNeighbors(level, worldPosition, changed);
        }
    }

    @Override
    protected ModelValues buildModelData() {
        float[] halves = new float[6];
        java.util.Arrays.fill(halves, (float) gregtech.engine.machine.PipeGeometry.NONE);
        if (level != null)
            for (var side : Direction.values()) {
                var pos = worldPosition.relative(side);
                if (level.hasChunkAt(pos)) {
                    halves[side.ordinal()] = (float)
                            gregtech.engine.machine.PipeGeometry.connectedWireHalfOf(level.getBlockState(pos), side);
                }
            }
        return ModelValues.builder()
                .with(gregtech.engine.machine.PipeModelData.NEIGHBOR_HALVES, halves)
                .build();
    }

    public int mode() {
        return mode;
    }

    public void setMode(int value) {
        if (isRemoved() || level != null && level.isClientSide) return;
        mode = Math.max(0, Math.min(15, value));
        setChanged();
        solvedTick = Long.MIN_VALUE;
    }

    public long signal() {
        return signal;
    }

    public long loss() {
        return gregtech.content.energy.SignalWireRules.loss(
                ((SignalWireBlock) getBlockState().getBlock()).range());
    }

    public boolean connected(Direction side) {
        return getBlockState().getValue(ElectricWireBlock.propFor(side));
    }

    public int comparator() {
        return gregtech.content.energy.SignalWireRules.comparator(signal);
    }

    public int output(Direction side) {
        if (level == null || isRemoved()) return 0;
        // GT6 attachment outputs are stored post-tick cover signals, not the wire's
        // transient network value. Keep torch/repeater outputs visible through
        // vanilla conductors while sampling, without relaxing other feedback guards.
        var stack = getCover(side);
        if (!stack.isEmpty()) {
            var cover = gregtech.content.cover.CoverItems.behavior(stack);
            boolean attachment = gregtech.content.cover.CoverItems.REDSTONE_TORCH.equals(cover)
                    || gregtech.content.cover.CoverItems.REDSTONE_REPEATER.equals(cover);
            return !SAMPLING.get() || attachment ? panels().signal(side) : 0;
        }
        if (SAMPLING.get()) return 0;
        if (signal <= 0 || side == received || !connected(side)) return 0;
        var pos = worldPosition.relative(side);
        if (!level.hasChunkAt(pos)) return 0;
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof SignalWireBlock) return 0;
        return gregtech.content.energy.SignalWireRules.vanillaOutput(
                signal, state.getBlock() instanceof RedStoneWireBlock || state.isRedstoneConductor(level, pos));
    }

    private SignalWireBlockEntity neighbor(Direction side) {
        var pos = worldPosition.relative(side);
        return connected(side)
                        && level.hasChunkAt(pos)
                        && level.getBlockEntity(pos) instanceof SignalWireBlockEntity other
                        && !other.isRemoved()
                        && other.connected(side.getOpposite())
                ? other
                : null;
    }

    private record Link(SignalWireBlockEntity wire, Direction outgoing, Direction incoming, boolean conductor) {}

    private static boolean receiver(BlockState state) {
        return state.getBlock() instanceof DispenserBlock
                || state.getBlock() instanceof HopperBlock
                || state.getBlock() instanceof PistonBaseBlock
                || state.getBlock() instanceof TntBlock
                || state.getBlock() instanceof NoteBlock
                || state.getBlock() instanceof TrapDoorBlock
                || state.getBlock() instanceof DoorBlock
                || state.getBlock() instanceof PoweredRailBlock
                || state.getBlock() instanceof RedstoneLampBlock
                || state.is(RECEIVERS);
    }

    private List<Link> links() {
        var links = new ArrayList<Link>();
        for (var side : Direction.values()) {
            if (!connected(side)) continue;
            var other = neighbor(side);
            if (other != null) {
                links.add(new Link(other, side, side.getOpposite(), false));
                continue;
            }
            var pos = worldPosition.relative(side);
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (receiver(state) || !state.isRedstoneConductor(level, pos)) continue;
            if (ProtocolSlot.SIGNAL_RECEIVER.find(level.getBlockEntity(pos), side.getOpposite()) != null) continue;
            // Solve wires on both sides of one vanilla conductor together. Sampling the old
            // wire output here either loses strong power or feeds a disconnected loop back into itself.
            for (var face : Direction.values()) {
                var adjacent = pos.relative(face);
                if (!level.hasChunkAt(adjacent)) continue;
                if (level.getBlockEntity(adjacent) instanceof SignalWireBlockEntity target
                        && target != this
                        && !target.isRemoved()
                        && target.connected(face.getOpposite()))
                    links.add(new Link(target, side, face.getOpposite(), true));
            }
        }
        return links;
    }

    private record Wave(SignalWireBlockEntity wire, long value) {}

    public void tickNetwork() {
        if (level == null || level.isClientSide || isRemoved() || solvedTick == level.getGameTime()) return;
        var component = new LinkedHashSet<SignalWireBlockEntity>();
        var links = new HashMap<SignalWireBlockEntity, List<Link>>();
        var queuedWires = new ArrayDeque<SignalWireBlockEntity>();
        component.add(this);
        queuedWires.add(this);
        while (!queuedWires.isEmpty()) {
            var wire = queuedWires.remove();
            var neighbors = wire.links();
            links.put(wire, neighbors);
            for (var link : neighbors) if (component.add(link.wire())) queuedWires.add(link.wire());
        }
        var values = new HashMap<SignalWireBlockEntity, Long>();
        var inputSides = new HashMap<SignalWireBlockEntity, Direction>();
        var propagationQueue =
                new PriorityQueue<Wave>(Comparator.comparingLong(Wave::value).reversed());
        SAMPLING.set(true);
        try {
            for (var wire : component) {
                long value = Math.max(0, wire.mode * UNIT - wire.loss());
                for (var side : Direction.values())
                    if (wire.connected(side)) {
                        var pos = wire.worldPosition.relative(side);
                        if (!level.hasChunkAt(pos)) continue;
                        var state = level.getBlockState(pos);
                        // Vanilla consumers are not sources, even when strongly powered through their solid body.
                        if (state.getBlock() instanceof SignalWireBlock || receiver(state)) continue;
                        long emitted;
                        if (state.hasBlockEntity()) {
                            var entity = level.getBlockEntity(pos);
                            if (ProtocolSlot.SIGNAL_RECEIVER.find(entity, side.getOpposite()) != null) continue;
                            var source = ProtocolSlot.SIGNAL_SOURCE.find(entity, side.getOpposite());
                            if (source != null)
                                emitted = GtSignalCarrier.clamp(source.gtSignal(BlockFace.of(side.ordinal())));
                            else emitted = level.getSignal(pos, side) * UNIT;
                        } else emitted = level.getSignal(pos, side) * UNIT;
                        long candidate = emitted - wire.loss();
                        if (candidate > value) {
                            value = candidate;
                            inputSides.put(wire, side);
                        }
                    }
                values.put(wire, value);
                if (value > 0) propagationQueue.add(new Wave(wire, value));
            }
        } finally {
            SAMPLING.remove();
        }
        while (!propagationQueue.isEmpty()) {
            var wave = propagationQueue.remove();
            if (wave.value() != values.get(wave.wire())) continue;
            for (var link : links.get(wave.wire())) {
                if (link.conductor() && link.outgoing() == inputSides.get(wave.wire())) continue;
                var other = link.wire();
                // GT6 rounds up to vanilla power, loses one level in a solid block, then
                // applies the receiving wire's loss (MultiTileEntityWireRedstoneInsulated).
                long next = link.conductor()
                        ? gregtech.content.energy.SignalWireRules.vanillaOutput(wave.value(), true) * UNIT
                                - other.loss()
                        : wave.value() - wave.wire().loss();
                if (next > values.get(other)) {
                    values.put(other, next);
                    inputSides.put(other, link.incoming());
                    propagationQueue.add(new Wave(other, next));
                }
            }
        }
        var changedWires = new ArrayList<SignalWireBlockEntity>();
        for (var wire : component) {
            long next = values.get(wire);
            var input = inputSides.get(wire);
            if (wire.signal != next
                    || wire.received != input
                    || wire.getBlockState().getValue(SignalWireBlock.POWER) != (next + UNIT - 1) / UNIT)
                changedWires.add(wire);
            wire.signal = next;
            wire.received = input;
            wire.solvedTick = level.getGameTime();
        }
        // Publish the entire solution before notifying consumers; observers never see half an update.
        for (var wire : changedWires) {
            int power = (int) ((wire.signal + UNIT - 1) / UNIT);
            var state = wire.getBlockState();
            if (state.getValue(SignalWireBlock.POWER) != power)
                level.setBlock(wire.worldPosition, state.setValue(SignalWireBlock.POWER, power), 2);
            level.updateNeighborsAt(wire.worldPosition, state.getBlock());
            for (var side : Direction.values())
                if (wire.connected(side) && level.hasChunkAt(wire.worldPosition.relative(side)))
                    level.updateNeighborsAt(wire.worldPosition.relative(side), state.getBlock());
            level.updateNeighbourForOutputSignal(wire.worldPosition, state.getBlock());
        }
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        super.saveData(tag, registries);
        tag.putInt("mode", mode);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider registries) {
        super.loadData(tag, registries);
        mode = Math.max(0, Math.min(15, tag.getInt("mode")));
        signal = 0;
        received = null;
        solvedTick = Long.MIN_VALUE;
    }

    @Override
    public MachineControl machineControl(Direction side) {
        return new MachineControl() {

            public boolean available() {
                return !isRemoved();
            }

            public boolean supportsSwitch() {
                return false;
            }

            public boolean supportsMode() {
                return true;
            }

            public int mode() {
                return available() ? SignalWireBlockEntity.this.mode : 0;
            }

            public int setMode(int value) {
                SignalWireBlockEntity.this.setMode(value);
                return mode();
            }

            public boolean enabled() {
                return available();
            }

            public boolean setEnabled(boolean value) {
                return enabled();
            }

            public boolean running() {
                return available() && signal > 0;
            }

            public boolean active() {
                return running();
            }

            public long progress() {
                return available() ? 1000 * signal / UNIT : 0;
            }

            public long progressMax() {
                return 16000;
            }
        };
    }
}
