package gregtech.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
//? if >=1.21.1 {
/*import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelDataManager;
*///?} else {
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelDataManager;
//?}

/**
 * Multi-block client {@link ClientTestLevel} backed by real {@link LevelChunk} instances and a
 * real {@link ModelDataManager} for verifying connector neighbor model-data refreshes, dirty
 * flags, and read-only neighbor lookup during chunk loading.
 */
final class ClientConnectorRefreshLevel extends ClientTestLevel {
    private final ModelDataManager modelDataManager;
    private final Map<ChunkPos, LevelChunk> chunks = new HashMap<>();
    private final EmptyLevelChunk emptyChunk;
    private final Map<BlockPos, List<Integer>> updateFlags = new HashMap<>();
    private final ChunkSource chunkSource = new ChunkSource() {
        @Override
        @Nullable
        public ChunkAccess getChunk(int chunkX, int chunkZ, ChunkStatus status, boolean load) {
            LevelChunk chunk = chunks.get(new ChunkPos(chunkX, chunkZ));
            if (chunk != null) return chunk;
            return load ? emptyChunk : null;
        }

        @Override
        public void tick(BooleanSupplier hasTimeLeft, boolean tickChunks) {}

        @Override
        public String gatherStats() {
            return "";
        }

        @Override
        public int getLoadedChunksCount() {
            return chunks.size();
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return delegate.getChunkSource().getLightEngine();
        }

        @Override
        public BlockGetter getLevel() {
            return ClientConnectorRefreshLevel.this;
        }
    };

    ClientConnectorRefreshLevel(ServerLevel delegate) {
        super(delegate);
        this.modelDataManager = new ModelDataManager(this);
        this.emptyChunk = new EmptyLevelChunk(this, new ChunkPos(0, 0), delegate.getUncachedNoiseBiome(0, 0, 0));
    }

    private LevelChunk chunkFor(BlockPos pos) {
        return chunks.computeIfAbsent(new ChunkPos(pos), cp -> new LevelChunk(this, cp));
    }

    private static void writeState(LevelChunk chunk, BlockPos pos, BlockState state) {
        chunk.getSection(chunk.getSectionIndex(pos.getY()))
                .setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
    }

    /**
     * Writes only the {@link BlockState} into the chunk section without registering a block
     * entity, mirroring {@code LevelChunk#replaceWithPacketData} before BE creation runs.
     */
    void seedBlockStateOnly(BlockPos pos, BlockState state) {
        writeState(chunkFor(pos), pos, state);
    }

    /** Seeds an already-loaded block without running {@code onLoad()} so cached model data starts pre-populated. */
    void put(BlockPos pos, BlockState state, BlockEntity entity) {
        LevelChunk chunk = chunkFor(pos);
        writeState(chunk, pos, state);
        chunk.setBlockEntity(entity);
        entity.requestModelDataUpdate();
    }

    /** Emulates a client block update adding a fresh block entity with {@code flags=19} (no neighbor updateShape). */
    void addFresh(BlockPos pos, BlockState state, BlockEntity entity) {
        LevelChunk chunk = chunkFor(pos);
        writeState(chunk, pos, state);
        chunk.setBlockEntity(entity);
        entity.onLoad();
    }

    /**
     * Emulates {@code LevelChunk#replaceWithPacketData} creating one BE via
     * {@code EntityCreationType.IMMEDIATE} and firing {@code onLoad()}.
     */
    @Nullable
    BlockEntity loadFromChunkPacket(BlockPos pos) {
        LevelChunk chunk = chunks.get(new ChunkPos(pos));
        if (chunk == null) return null;
        BlockEntity be = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE);
//? if >=1.21.1 {
        /*if (be != null) be.onLoad();
*///?}
        return be;
    }

    /** Updates state directly without neighbor {@code updateShape()}, emulating {@code flags=19} updates. */
    void applyServerStateUpdate(BlockPos pos, BlockState state) {
        LevelChunk chunk = chunkFor(pos);
        writeState(chunk, pos, state);
        BlockEntity entity = chunk.getBlockEntities().get(pos);
        if (entity != null) entity.setBlockState(state);
    }

    /**
     * Emulates removing a block to air on the client: mirrors {@code LevelChunk#setBlockState} by
     * writing {@link Blocks#AIR} before detaching and calling {@link BlockEntity#setRemoved()}.
     */
    void removeBlock(BlockPos pos) {
        LevelChunk chunk = chunks.get(new ChunkPos(pos));
        if (chunk == null) return;
        writeState(chunk, pos, Blocks.AIR.defaultBlockState());
        chunk.removeBlockEntity(pos);
    }

    /**
     * Emulates chunk unloading ({@code LevelChunk#clearAllBlockEntities}): calls
     * {@link BlockEntity#onChunkUnloaded()} strictly before {@link BlockEntity#setRemoved()}.
     */
    void unloadChunkBlock(BlockPos pos) {
        LevelChunk chunk = chunks.get(new ChunkPos(pos));
        if (chunk == null) return;
        BlockEntity unloaded = chunk.getBlockEntities().remove(pos);
        if (unloaded != null) {
            unloaded.onChunkUnloaded();
            unloaded.setRemoved();
        }
    }

    @Nullable
    BlockEntity existingBlockEntity(BlockPos pos) {
        LevelChunk chunk = chunks.get(new ChunkPos(pos));
        return chunk == null ? null : chunk.getBlockEntities().get(pos);
    }

    int registeredBlockEntityCount(ChunkPos chunkPos) {
        LevelChunk chunk = chunks.get(chunkPos);
        return chunk == null ? 0 : chunk.getBlockEntities().size();
    }

    @Nullable
    ModelData cachedModelData(BlockPos pos) {
        return modelDataManager.getAt(pos);
    }

    List<Integer> recordedUpdateFlags(BlockPos pos) {
        return updateFlags.getOrDefault(pos, List.of());
    }

    void clearRecordedUpdates() {
        updateFlags.clear();
    }

    @Override
    public ChunkSource getChunkSource() {
        return chunkSource;
    }

    @Override
    public ModelDataManager getModelDataManager() {
        return modelDataManager;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        LevelChunk chunk = chunks.get(new ChunkPos(pos));
        return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
    }

    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
        updateFlags.computeIfAbsent(pos.immutable(), unused -> new ArrayList<>()).add(flags);
    }
}
