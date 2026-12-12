package gregtech.engine.machine;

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
    public static void refreshCrossChunkNeighbors(net.minecraft.world.level.Level level,
                                                  net.minecraft.core.BlockPos pos) {
        refreshOnLoad(level, pos, 0);
    }

    static void refreshCrossChunkNeighbors(net.minecraft.world.level.LevelReader level,
                                           net.minecraft.core.BlockPos pos,
                                           java.util.function.Consumer<net.minecraft.core.BlockPos> markDirty) {
        refreshOnLoad(level, pos, 0, markDirty);
    }

    /**
     * Client load refresh: notifies every cross-chunk neighbor (to fix chunk-load order) and
     * every same-chunk neighbor along an active connection face (for newly added connectors whose
     * server update arrived with {@code UPDATE_KNOWN_SHAPE} and bypassed {@code setBlockState}).
     */
    public static void refreshOnLoad(net.minecraft.world.level.Level level,
                                     net.minecraft.core.BlockPos pos,
                                     int activeMask) {
        if (level == null || !level.isClientSide) return;
        refreshOnLoad(level, pos, activeMask, npos -> {
            net.minecraft.world.level.block.state.BlockState ns = level.getBlockState(npos);
            level.sendBlockUpdated(npos, ns, ns, 8);
        });
    }

    static void refreshOnLoad(net.minecraft.world.level.LevelReader level,
                              net.minecraft.core.BlockPos pos,
                              int activeMask,
                              java.util.function.Consumer<net.minecraft.core.BlockPos> markDirty) {
        if (level == null || !level.isClientSide()) return;
        net.minecraft.world.level.ChunkPos myChunk = new net.minecraft.world.level.ChunkPos(pos);
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            net.minecraft.core.BlockPos npos = pos.relative(d);
            boolean active = (activeMask & (1 << d.ordinal())) != 0;
            if (!active && myChunk.equals(new net.minecraft.world.level.ChunkPos(npos))) continue;
            refreshNeighbor(level, npos, markDirty);
        }
    }

    /**
     * Client neighbor refresh: server block updates arrive with {@code UPDATE_KNOWN_SHAPE},
     * skipping {@code updateShape()} on adjoining blocks. When a connector toggles connection
     * faces, poke those adjoining connectors so thin-into-thick extensions recompute immediately.
     */
    public static void refreshNeighbors(net.minecraft.world.level.Level level,
                                        net.minecraft.core.BlockPos pos,
                                        int changedMask) {
        if (level == null || !level.isClientSide || changedMask == 0) return;
        refreshNeighbors(level, pos, changedMask, npos -> {
            net.minecraft.world.level.block.state.BlockState ns = level.getBlockState(npos);
            level.sendBlockUpdated(npos, ns, ns, 8);
        });
    }

    static void refreshNeighbors(net.minecraft.world.level.LevelReader level,
                                 net.minecraft.core.BlockPos pos,
                                 int changedMask,
                                 java.util.function.Consumer<net.minecraft.core.BlockPos> markDirty) {
        if (level == null || !level.isClientSide() || changedMask == 0) return;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            if ((changedMask & (1 << d.ordinal())) == 0) continue;
            refreshNeighbor(level, pos.relative(d), markDirty);
        }
    }

    private static void refreshNeighbor(net.minecraft.world.level.LevelReader level,
                                        net.minecraft.core.BlockPos npos,
                                        java.util.function.Consumer<net.minecraft.core.BlockPos> markDirty) {
        if (!level.hasChunkAt(npos)) return;
        net.minecraft.world.level.block.entity.BlockEntity nbe = level.getBlockEntity(npos);
        if (nbe == null) return;
        if (nbe.getModelData().has(NEIGHBOR_HALVES)) {
            nbe.requestModelDataUpdate();
            markDirty.accept(npos);
        }
    }
}
