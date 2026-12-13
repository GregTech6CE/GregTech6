package gregtech.engine.machine;

import java.util.function.Consumer;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.model.data.ModelProperty;
*///?} else {
import net.minecraftforge.client.model.data.ModelProperty;
//?}

/**
 * Model data keys shared between pipe/wire block entities (common code) and the
 * client-side dynamic baked model. Forge's model-data classes are server-safe.
 */
public final class PipeModelData {

    /**
     * Per-direction neighbor half-thickness in px (indexed by Direction ordinal);
     * {@link PipeGeometry#NONE} where the neighbor is not part of the same
     * pipe/wire family.
     */
    public static final ModelProperty<float[]> NEIGHBOR_HALVES = new ModelProperty<>();

    private PipeModelData() {}

    /**
     * Client chunk-border fix: when a pipe chunk loads, connectors already baked in
     * neighbouring chunks never learn about it and keep their stale thin-into-thick
     * extensions. Poke any connector neighbour that lives in another chunk.
     */
    public static void refreshCrossChunkNeighbors(Level level, BlockPos pos) {
        refreshOnLoad(level, pos, 0);
    }

    static void refreshCrossChunkNeighbors(
            boolean clientSide,
            BlockPos pos,
            Function<BlockPos, BlockEntity> existingBe,
            Consumer<BlockPos> markDirty) {
        refreshOnLoad(clientSide, pos, 0, existingBe, markDirty);
    }

    /**
     * Client load refresh: notifies every cross-chunk neighbor (to fix chunk-load order) and
     * every same-chunk neighbor along an active connection face (for newly added connectors whose
     * server update arrived with {@code UPDATE_KNOWN_SHAPE} and bypassed {@code setBlockState}).
     */
    public static void refreshOnLoad(Level level, BlockPos pos, int activeMask) {
        if (level == null || !level.isClientSide) return;
        refreshOnLoad(
                true,
                pos,
                activeMask,
                npos -> existingBlockEntity(level, npos),
                npos -> {
                    BlockState ns = level.getBlockState(npos);
                    level.sendBlockUpdated(npos, ns, ns, 8);
                });
    }

    static void refreshOnLoad(
            boolean clientSide,
            BlockPos pos,
            int activeMask,
            Function<BlockPos, BlockEntity> existingBe,
            Consumer<BlockPos> markDirty) {
        if (!clientSide) return;
        ChunkPos myChunk = new ChunkPos(pos);
        for (Direction d : Direction.values()) {
            BlockPos npos = pos.relative(d);
            boolean active = (activeMask & (1 << d.ordinal())) != 0;
            if (!active && myChunk.equals(new ChunkPos(npos))) continue;
            refreshNeighbor(npos, existingBe, markDirty);
        }
    }

    /**
     * Client neighbor refresh: server block updates arrive with {@code UPDATE_KNOWN_SHAPE},
     * skipping {@code updateShape()} on adjoining blocks. When a connector toggles connection
     * faces, poke those adjoining connectors so thin-into-thick extensions recompute immediately.
     */
    public static void refreshNeighbors(Level level, BlockPos pos, int changedMask) {
        if (level == null || !level.isClientSide || changedMask == 0) return;
        refreshNeighbors(
                true,
                pos,
                changedMask,
                npos -> existingBlockEntity(level, npos),
                npos -> {
                    BlockState ns = level.getBlockState(npos);
                    level.sendBlockUpdated(npos, ns, ns, 8);
                });
    }

    static void refreshNeighbors(
            boolean clientSide,
            BlockPos pos,
            int changedMask,
            Function<BlockPos, BlockEntity> existingBe,
            Consumer<BlockPos> markDirty) {
        if (!clientSide || changedMask == 0) return;
        for (Direction d : Direction.values()) {
            if ((changedMask & (1 << d.ordinal())) == 0) continue;
            refreshNeighbor(pos.relative(d), existingBe, markDirty);
        }
    }

    /**
     * Reads an already-registered, non-removed block entity from a loaded chunk without
     * triggering chunk loading, pending-BE promotion, or {@code EntityCreationType.IMMEDIATE}
     * instantiation (which would re-enter {@code onLoad()} synchronously on Forge 1.20.1).
     */
    @Nullable
    static BlockEntity existingBlockEntity(Level level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) return null;
        ChunkSource source = level.getChunkSource();
        if (source == null) return null;
        LevelChunk chunk = source.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        BlockEntity be = chunk.getBlockEntities().get(pos);
        return be != null && !be.isRemoved() ? be : null;
    }

    private static void refreshNeighbor(
            BlockPos npos, Function<BlockPos, BlockEntity> existingBe, Consumer<BlockPos> markDirty) {
        BlockEntity nbe = existingBe.apply(npos);
        if (nbe == null || nbe.isRemoved()) return;
        if (nbe.getModelData().has(NEIGHBOR_HALVES)) {
            nbe.requestModelDataUpdate();
            markDirty.accept(npos);
        }
    }
}
