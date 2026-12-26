package gregtech.content.blockentity.machine;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineParts;
import gregtech.api.platform.machine.MachineRuntime;
import gregtech.api.platform.machine.MachineStates;
import gregtech.api.platform.machine.Machines;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.ServerStep;
import gregtech.api.platform.machine.SidedPort;
import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.NativeMachinePorts;
import gregtech.engine.multiblock.tracking.ClientFormedSync;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Native lifecycle only. The concrete machine owns its protocols, work order and drop policy. */
public abstract class MachineBlockEntity extends GTBlockEntity {
    protected static final PortKey<GTItemHandler> ITEMS = new PortKey<>("gt6ce:items", GTItemHandler.class);
    protected static final PortKey<GTFluidHandler> FLUIDS = new PortKey<>("gt6ce:fluids", GTFluidHandler.class);

    private static final PortKey<GTEnergyStorage> ENERGY = new PortKey<>("gt6ce:flux", GTEnergyStorage.class);
    private static final PartKey<StructureLink> STRUCTURE = new PartKey<>("gt6ce:structure", StructureLink.class);

    /** Flat saves keep published keys. FLAT mirrors them to clients; FLAT_LOCAL has no implicit update. */
    protected enum StateFormat {
        COMPONENTS,
        FLAT,
        FLAT_LOCAL
    }

    private final StateFormat format;

    @Nullable
    private StructureLink shell;

    private final MachineRuntime runtime = Machines.open(this, new MachineEffects() {
        @Override
        public void flushChanges(Set<Change> changes) {
            // Flat decoders may restore a component through a setter that normally notifies its context.
            if (loading) return;
            if (changes.contains(Change.INVENTORY)) MachineBlockEntity.super.setChanged();
            else if (changes.contains(Change.SAVE)) level.blockEntityChanged(worldPosition);
            if (changes.contains(Change.TRACKING) && canMutate()) {
                BlockState state = getBlockState();
                level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            }
            if (changes.contains(Change.SIGNAL) && canMutate())
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            // Open menus already poll their own slot and progress deltas.
        }

        @Override
        public void invalidatePorts() {
            invalidateBlockCapabilities();
        }
    });
    protected final MachineParts parts = runtime.parts();
    private final ServerStep step = this::tickServer;
    private boolean suspended;
    private boolean loading;

    protected MachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        this(type, pos, state, StateFormat.COMPONENTS);
    }

    protected MachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, StateFormat format) {
        super(type, pos, state);
        this.format = format;
    }

    /** Structure tracking distinguishes a chunk suspension from the subsequent native removal. */
    protected final StructureLink installStructure(TrackedMultiblock controller) {
        if (controller != this) throw new IllegalArgumentException("Structure must belong to its host");
        shell = parts.add(STRUCTURE, context -> new StructureLink(controller));
        return shell;
    }

    protected final void exposeItems(SidedPort<GTItemHandler> route) {
        parts.expose(ITEMS, NativeMachinePorts.items(this::canRead, this::canMutate, route));
    }

    protected final void exposeFluids(SidedPort<GTFluidHandler> route) {
        parts.expose(FLUIDS, NativeMachinePorts.fluids(this::canRead, this::canMutate, route));
    }

    protected final void exposeEnergy(SidedPort<GTEnergyStorage> route) {
        parts.expose(ENERGY, NativeMachinePorts.energy(this::canRead, this::canMutate, route));
    }

    /** Called by the outer factory, never by a superclass constructor. */
    public final void seal() {
        runtime.seal();
    }

    // Placement can trigger a query before onLoad. Only onLoad may reverse a suspension.
    protected final void connect() {
        if (!suspended && !loading) runtime.attach();
    }

    protected final boolean canRead() {
        return !loading && runtime.context().canRead();
    }

    protected final boolean canMutate() {
        return !loading && runtime.context().canMutate();
    }

    /** Worldless GT probes keep their per-device rules, but never expose a native capability. */
    public final boolean permitsTransfer(boolean execute) {
        if (loading || suspended || isRemoved()) return false;
        if (level == null) return true;
        connect();
        return execute ? canMutate() : canRead();
    }

    protected final void changed(Change change) {
        if (loading || level == null || level.isClientSide) return;
        connect();
        runtime.context().changed(change);
    }

    @Override
    public final void setChanged() {
        onInventoryChanged();
        changed(Change.INVENTORY);
    }

    /** Local cache invalidation cannot wait for the batched save/comparator notification. */
    protected void onInventoryChanged() {}

    @Override
    public void onLoad() {
        super.onLoad();
        suspended = false;
        connect();
        if (shell != null) shell.attach();
    }

    @Override
    public void onChunkUnloaded() {
        suspended = true;
        runtime.detach(DetachReason.UNLOAD);
        if (shell != null) shell.unload();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        suspended = true;
        runtime.detach(DetachReason.UNLOAD);
        if (shell != null) shell.remove();
        super.setRemoved();
    }

    /** Only the block replacement path proves removal, not a chunk lifecycle callback. */
    public final void replaced() {
        suspended = true;
        runtime.detach(DetachReason.REMOVE);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MachineBlockEntity machine) {
        if (level instanceof ServerLevel server && machine.level == server) machine.tick();
    }

    public final void tick() {
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        connect();
        runtime.serverTick(server, step);
    }

    /** Passive hosts register no ticker. Active hosts choose the order of their own steps. */
    protected void tickServer(ServerLevel level) {}

    @Override
    protected final @Nullable GTEnergyStorage getEnergyCapability(@Nullable Direction side) {
        connect();
        return loading ? null : runtime.port(ENERGY, side);
    }

    @Override
    protected final @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        connect();
        return loading ? null : runtime.port(ITEMS, side);
    }

    @Override
    protected final @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        connect();
        return loading ? null : runtime.port(FLUIDS, side);
    }

    // Existing machines override both hooks to keep their published flat keys, never dual-write.
    @Override
    protected final void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeMachine(tag, lookup);
    }

    @Override
    protected final void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (format == StateFormat.COMPONENTS) {
            // Runtime state I/O already isolates readers and invalidates ports after a successful reload.
            readMachine(tag, lookup);
            return;
        }
        if (loading) throw new IllegalStateException("Reentrant machine load at " + worldPosition);
        loading = true;
        try {
            readMachine(tag, lookup);
        } finally {
            loading = false;
        }
        // A full live reload can reassign a face. Re-entrant listeners must see the new route, not null.
        if (canMutate()) runtime.context().invalidatePorts();
    }

    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (format == StateFormat.COMPONENTS) runtime.save(MachineStates.writer(tag, lookup));
    }

    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (format == StateFormat.COMPONENTS) runtime.load(MachineStates.reader(tag, lookup));
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (format == StateFormat.FLAT) {
            saveEntityAdditional(tag, lookup);
            ClientFormedSync.write(this, tag);
        } else if (format == StateFormat.COMPONENTS) runtime.writeTracking(MachineStates.writer(tag, lookup));
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (format == StateFormat.FLAT) {
            super.readUpdateTag(tag, lookup);
            ClientFormedSync.read(this, tag);
        } else if (format == StateFormat.COMPONENTS) runtime.readTracking(MachineStates.reader(tag, lookup));
    }

    @Override
    public @Nullable ClientboundBlockEntityDataPacket getUpdatePacket() {
        return format == StateFormat.FLAT_LOCAL ? null : ClientboundBlockEntityDataPacket.create(this);
    }

    /** Some machines also need an immediate packet within 64 blocks, not just a chunk tracking update. */
    protected final void syncMachineToClient() {
        if (!(level instanceof ServerLevel server)) return;
        setChanged();
        if (!canMutate()) return;
        BlockState state = getBlockState();
        server.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        ClientboundBlockEntityDataPacket packet = null;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                    <= 64 * 64) {
                if (packet == null) packet = ClientboundBlockEntityDataPacket.create(this);
                player.connection.send(packet);
            }
        }
    }

    @Override
    protected void handleDataPacket(
            Connection net, ClientboundBlockEntityDataPacket packet, @Nullable HolderLookup.Provider lookup) {
        if (packet.getTag() != null) readUpdateTag(packet.getTag(), lookup);
    }
}
