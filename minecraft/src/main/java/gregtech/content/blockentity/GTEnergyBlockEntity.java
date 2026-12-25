package gregtech.content.blockentity;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.energy.IEnergyBlock;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Base block entity with GT6 default energy validation (GT6 {@code TileEntityBase01Root}). */
public abstract class GTEnergyBlockEntity extends GTBlockEntity implements IEnergyBlock {

    private int changeBatchDepth;
    private boolean dataChanged, inventoryChanged;

    /** Batch one synchronous machine operation; external inventory writes still notify immediately. */
    protected final void beginMachineChanges() {
        changeBatchDepth++;
    }

    protected final void endMachineChanges() {
        if (--changeBatchDepth != 0) return;
        boolean notify = inventoryChanged, save = dataChanged;
        inventoryChanged = dataChanged = false;
        if (isRemoved()) return;
        if (notify) super.setChanged();
        else if (save && level != null) level.blockEntityChanged(worldPosition);
    }

    /** Energy/progress changes need persistence, not an inventory/comparator neighbour scan. */
    protected final void markMachineDataChanged() {
        if (changeBatchDepth > 0) dataChanged = true;
        else if (level != null) level.blockEntityChanged(worldPosition);
    }

    @Override
    public void setChanged() {
        if (changeBatchDepth > 0) inventoryChanged = dataChanged = true;
        else super.setChanged();
    }

    protected GTEnergyBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** GT6 {@code TileEntityBase06Covers#isFireProof} family: an opaque cover shields its face. */
    private boolean hasOpaqueCover(@Nullable Direction side) {
        return side != null && this instanceof PanelCoverHost host && CoverItems.isOpaque(host.getCover(side));
    }

    @Override
    public boolean isFireProof(Direction side) {
        return hasOpaqueCover(side);
    }

    @Override
    public boolean isWaterProof(Direction side) {
        return hasOpaqueCover(side);
    }

    @Override
    public boolean isRainProof(Direction side) {
        return hasOpaqueCover(side);
    }

    @Override
    public boolean isThunderProof(Direction side) {
        return hasOpaqueCover(side);
    }

    @Override
    public synchronized long doEnergyInjection(
            EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doInject) {
        return IEnergyBlock.super.doEnergyInjection(energyType, side, size, amount, doInject);
    }

    @Override
    public synchronized long doEnergyExtraction(
            EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doExtract) {
        return IEnergyBlock.super.doEnergyExtraction(energyType, side, size, amount, doExtract);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return List.of();
    }

    /** Capacitor discovery follows actual storage implementations, not input/output conversion. */
    @Override
    public Collection<EnergyType> getEnergyCapacitorTypes(@Nullable Direction side) {
        return getEnergyTypes(side).stream()
                .filter(type -> getEnergyCapacity(type, side) > 0)
                .toList();
    }

    @Override
    public boolean isEnergyCapacitorType(EnergyType type, @Nullable Direction side) {
        return getEnergyCapacitorTypes(side).contains(type);
    }

    // ── Client sync ──────────────────────────────────────────────────────────

    protected void syncToClient() {
        if (level == null || level.isClientSide || !(level instanceof ServerLevel serverLevel)) return;
        setChanged();
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        ClientboundBlockEntityDataPacket packet = null;
        double x = worldPosition.getX() + 0.5;
        double y = worldPosition.getY() + 0.5;
        double z = worldPosition.getZ() + 0.5;
        double distSq = 64.0 * 64.0;
        for (ServerPlayer player : serverLevel.players()) {
            if (player.distanceToSqr(x, y, z) <= distSq) {
                // Keep the immediate delivery, but serialize only if it has a recipient.
                if (packet == null) packet = ClientboundBlockEntityDataPacket.create(this);
                player.connection.send(packet);
            }
        }
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        saveEntityAdditional(tag, lookup);
        gregtech.engine.multiblock.tracking.ClientFormedSync.write(this, tag);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void handleDataPacket(
            Connection net, ClientboundBlockEntityDataPacket pkt, @Nullable HolderLookup.Provider lookup) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) readUpdateTag(tag, lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readUpdateTag(tag, lookup);
        gregtech.engine.multiblock.tracking.ClientFormedSync.read(this, tag);
    }
}
