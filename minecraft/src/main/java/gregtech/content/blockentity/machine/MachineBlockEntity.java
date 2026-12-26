package gregtech.content.blockentity.machine;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineParts;
import gregtech.api.platform.machine.MachineRuntime;
import gregtech.api.platform.machine.MachineStates;
import gregtech.api.platform.machine.Machines;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.ServerStep;
import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Native lifecycle only. The concrete machine owns its protocols, work order and drop policy. */
public abstract class MachineBlockEntity extends GTBlockEntity {
    protected static final PortKey<GTItemHandler> ITEMS = new PortKey<>("gt6ce:items", GTItemHandler.class);
    protected static final PortKey<GTFluidHandler> FLUIDS = new PortKey<>("gt6ce:fluids", GTFluidHandler.class);

    private final MachineRuntime runtime = Machines.open(this, new MachineEffects() {
        @Override
        public void flushChanges(Set<Change> changes) {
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
        super(type, pos, state);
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

    protected final void changed(Change change) {
        if (loading || level == null || level.isClientSide) return;
        connect();
        runtime.context().changed(change);
    }

    @Override
    public final void setChanged() {
        changed(Change.INVENTORY);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        suspended = false;
        connect();
    }

    @Override
    public void onChunkUnloaded() {
        suspended = true;
        runtime.detach(DetachReason.UNLOAD);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        suspended = true;
        runtime.detach(DetachReason.UNLOAD);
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

    protected abstract void tickServer(ServerLevel level);

    @Override
    protected final @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        connect();
        return runtime.port(ITEMS, side);
    }

    @Override
    protected final @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        connect();
        return runtime.port(FLUIDS, side);
    }

    // Existing machines override both hooks to keep their published flat keys, never dual-write.
    @Override
    protected final void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeMachine(tag, lookup);
    }

    @Override
    protected final void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (loading) throw new IllegalStateException("Reentrant machine load at " + worldPosition);
        loading = true;
        try {
            readMachine(tag, lookup);
        } finally {
            loading = false;
        }
    }

    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        runtime.save(MachineStates.writer(tag, lookup));
    }

    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        runtime.load(MachineStates.reader(tag, lookup));
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        runtime.writeTracking(MachineStates.writer(tag, lookup));
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        runtime.readTracking(MachineStates.reader(tag, lookup));
    }

    @Override
    protected final void handleDataPacket(
            Connection net, ClientboundBlockEntityDataPacket packet, @Nullable HolderLookup.Provider lookup) {
        if (packet.getTag() != null) readUpdateTag(packet.getTag(), lookup);
    }
}
