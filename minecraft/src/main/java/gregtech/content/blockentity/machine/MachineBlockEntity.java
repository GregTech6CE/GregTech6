package gregtech.content.blockentity.machine;

import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.NativeMachinePorts;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.DefaultMachineRuntime;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.machine.runtime.ServerStep;
import gregtech.engine.machine.runtime.SidedPort;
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
public abstract class MachineBlockEntity extends CoveredBlockEntity {
    @Nullable
    private SidedPort<?>[] protocols;

    /** Flat saves keep published keys. FLAT mirrors them to clients; FLAT_LOCAL only mirrors structure formation. */
    protected enum StateFormat {
        FLAT,
        FLAT_LOCAL
    }

    private final StateFormat format;

    @Nullable
    private StructureLink shell;

    private final DefaultMachineRuntime runtime = new DefaultMachineRuntime(this) {
        @Override
        protected void flushChanges(Set<Change> changes) {
            if (changes.contains(Change.INVENTORY)) MachineBlockEntity.super.setChanged();
            else if (changes.contains(Change.SAVE)) level.blockEntityChanged(worldPosition);
            if (changes.contains(Change.TRACKING) && canMutate() && context().revalidate()) {
                BlockState state = getBlockState();
                level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            }
        }

        @Override
        protected void detached(ServerLevel level) {
            // A failed world check can precede the loader's unload notification.
            suspended = true;
            resumeTracking = false;
            onServerDetached(level);
        }

        @Override
        protected void invalidatePorts() {
            invalidateBlockCapabilities();
        }
    };
    protected final PartContext context = runtime.context();
    private final ServerStep step = this::tickServer;
    private boolean suspended;
    private boolean resumeTracking;
    private boolean coverDropPending;

    protected MachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, StateFormat format) {
        super(type, pos, state);
        this.format = format;
    }

    /** Structure tracking distinguishes a chunk suspension from the subsequent native removal. */
    protected final StructureLink installStructure(TrackedMultiblock controller) {
        if (controller != this) throw new IllegalArgumentException("Structure must belong to its host");
        if (shell != null) throw new IllegalStateException("Structure already installed");
        shell = new StructureLink(controller);
        return shell;
    }

    protected final <T> void expose(ProtocolSlot<T> slot, SidedPort<T> route) {
        if (protocols == null) protocols = new SidedPort<?>[ProtocolSlot.COUNT];
        protocols[slot.index] = runtime.bindPort(route(slot), route);
    }

    // The closed slot constructor and expose() pair each index with exactly one route type.
    @SuppressWarnings("unchecked")
    private <T> @Nullable SidedPort<T> route(ProtocolSlot<T> slot) {
        return protocols == null ? null : (SidedPort<T>) protocols[slot.index];
    }

    final <T> @Nullable T protocol(ProtocolSlot<T> slot, @Nullable Direction side) {
        var route = route(slot);
        if (route == null) return null;
        // Loot can be assembled after permanent removal. This is metadata, never a live port.
        if (slot == ProtocolSlot.DROPS) return route.view(side);
        connect();
        return runtime.port(route, side);
    }

    /** Already guarded views (e.g. recipe ports) check the host and routing on every operation. */
    protected final void exposeAlreadyGuardedItems(SidedPort<GTItemHandler> route) {
        expose(ProtocolSlot.ITEMS, route);
    }

    protected final void exposeAlreadyGuardedFluids(SidedPort<GTFluidHandler> route) {
        expose(ProtocolSlot.FLUIDS, route);
    }

    protected final void exposeItems(SidedPort<GTItemHandler> route) {
        exposeAlreadyGuardedItems(NativeMachinePorts.items(context, route));
    }

    protected final void exposeFluids(SidedPort<GTFluidHandler> route) {
        exposeAlreadyGuardedFluids(NativeMachinePorts.fluids(context, route));
    }

    protected final void exposeEnergy(SidedPort<GTEnergyStorage> route) {
        expose(ProtocolSlot.FE, NativeMachinePorts.energy(context, route));
    }

    /** Called by the outer factory, never by a superclass constructor. */
    public final void seal() {
        runtime.seal();
    }

    // Placement can trigger a query before onLoad. Only onLoad may reverse a suspension.
    protected final void connect() {
        if (suspended) return;
        runtime.attach();
        // A nested load can arrive while the preceding publication still prevents attachment.
        if (resumeTracking && !runtime.busy() && canMutate()) {
            resumeTracking = false;
            if (!shell.attach()) {
                resumeTracking = !suspended;
            } else if (canMutate()) {
                onStructureAttached();
            }
        }
    }

    /** A load inside a batch may defer this controller's registration until the next connect. */
    protected void onStructureAttached() {}

    /** A passive controller has no ticker to retry a load that ran before its chunk was ready. */
    public final boolean canAttachStructure() {
        if (resumeTracking && !runtime.busy()) connect();
        return !suspended && !resumeTracking;
    }

    protected final boolean canRead() {
        return context.canRead();
    }

    protected final boolean canMutate() {
        return context.canMutate();
    }

    /** Unlike isRemoved(), this excludes reversible chunk suspension. */
    protected final boolean permanentlyRemoved() {
        return runtime.removed();
    }

    @Override
    public final void refreshPortAccess() {
        if (level instanceof ServerLevel) context.invalidatePorts();
        else super.refreshPortAccess();
    }

    /** Structure outlets can call a neighbour that unloads or replaces the controller synchronously. */
    public final boolean revalidateAfterCallback() {
        return context.revalidate();
    }

    /** Worldless GT probes keep their per-device rules, but never expose a native capability. */
    public final boolean permitsTransfer(boolean execute) {
        if (suspended || isRemoved()) return false;
        if (level == null) return !runtime.inStateIo();
        connect();
        return execute ? canMutate() && context.revalidate() : canRead();
    }

    /** Direct material ports, unlike worldless GT energy probes, require a live world. */
    protected final boolean permitsWorldTransfer(boolean execute) {
        return level != null && permitsTransfer(execute);
    }

    protected final void changed(Change change) {
        if (level == null || level.isClientSide) return;
        connect();
        context.changed(change);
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
        if (isRemoved() || runtime.removed()) return;
        reviveBlockCapabilities();
        suspended = false;
        resumeTracking = shell != null && level instanceof ServerLevel;
        connect();
        // An unload followed by another onLoad inside the callback supersedes this publication.
        // Give passive controllers one retry now; never loop on a listener that keeps unloading.
        if (resumeTracking && !runtime.busy()) connect();
    }

    @Override
    public void onChunkUnloaded() {
        try {
            suspend(true);
        } finally {
            super.onChunkUnloaded();
        }
    }

    @Override
    public void setRemoved() {
        try {
            suspend(false);
        } finally {
            super.setRemoved();
        }
    }

    private void suspend(boolean chunkUnloading) {
        suspended = true;
        resumeTracking = false;
        try {
            // Passive hosts without a contents drop have no earlier onRemove step.
            if (!chunkUnloading && coverDropPending) replaced();
            else runtime.suspend();
        } finally {
            // Failure in a capability listener must not strand the tracker or skip native teardown.
            if (shell != null) {
                if (chunkUnloading) shell.unload();
                else shell.remove();
            }
        }
    }

    @Override
    public final void beginBlockReplacement() {
        // The chunk hook runs before onRemove can release sources and close the ports.
        coverDropPending = true;
    }

    /** Only the block replacement path proves removal, not a chunk lifecycle callback. */
    public final void replaced() {
        suspended = true;
        resumeTracking = false;
        try {
            runtime.retire();
        } finally {
            if (coverDropPending) {
                coverDropPending = false;
                super.beginBlockReplacement();
            }
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MachineBlockEntity machine) {
        if (!(level instanceof ServerLevel server)
                || machine.level != server
                || machine.isRemoved()
                || !pos.equals(machine.worldPosition)) return;
        machine.connect();
        machine.runtime.nativeTick(server, machine.step);
    }

    public final void tick() {
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        connect();
        runtime.serverTick(server, step);
    }

    /** World schedulers must not reconnect a suspended host or join a previous local batch. */
    protected final void networkStep(ServerLevel level, ServerStep action) {
        runtime.serverTick(level, action);
    }

    /** Withdraw world indices before capability listeners see the detached machine. */
    protected void onServerDetached(ServerLevel level) {}

    /** Passive hosts register no ticker. Active hosts choose the order of their own steps. */
    protected void tickServer(ServerLevel level) {}

    @Override
    protected final @Nullable GTEnergyStorage getEnergyCapability(@Nullable Direction side) {
        return protocol(ProtocolSlot.FE, side);
    }

    @Override
    protected final @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return protocol(ProtocolSlot.ITEMS, side);
    }

    @Override
    protected final @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return protocol(ProtocolSlot.FLUIDS, side);
    }

    // Existing machines override both hooks to keep their published flat keys, never dual-write.
    @Override
    protected final void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeMachine(tag, lookup);
    }

    @Override
    protected final void loadDataAndAttachments(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        // A listener may immediately use the replacement handler, including its cover filter.
        runtime.loadFlat(() -> {
            readMachine(tag, lookup);
            loadAttachments(tag, lookup);
        });
    }

    @Override
    protected final void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        runtime.loadFlat(() -> readMachine(tag, lookup));
    }

    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {}

    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {}

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (format == StateFormat.FLAT) saveEntityAdditional(tag, lookup);
        ClientFormedSync.write(this, tag);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (format == StateFormat.FLAT) super.readUpdateTag(tag, lookup);
        if (this instanceof TrackedMultiblock) ClientFormedSync.read(this, tag);
    }

    @Override
    public @Nullable ClientboundBlockEntityDataPacket getUpdatePacket() {
        if (format == StateFormat.FLAT_LOCAL && !(this instanceof TrackedMultiblock)) return null;
        return ClientboundBlockEntityDataPacket.create(this);
    }

    protected final void syncMachineToClient() {
        if (!(level instanceof ServerLevel server)) return;
        setChanged();
        sendMachineUpdate(server);
    }

    protected final void syncMachineConfigToClient() {
        if (!(level instanceof ServerLevel server)) return;
        changed(Change.SAVE);
        sendMachineUpdate(server);
    }

    /** Some machines also need an immediate packet within 64 blocks, not just a chunk tracking update. */
    private void sendMachineUpdate(ServerLevel server) {
        if (!canMutate()) return;
        BlockState state = getBlockState();
        server.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        if (!context.revalidate()) return;
        ClientboundBlockEntityDataPacket packet = null;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5)
                    <= 64 * 64) {
                if (packet == null) {
                    packet = getUpdatePacket();
                    if (packet == null) return;
                }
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
