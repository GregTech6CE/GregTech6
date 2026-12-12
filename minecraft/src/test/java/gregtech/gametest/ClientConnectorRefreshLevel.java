package gregtech.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelDataManager;
*///?} else {
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelDataManager;
//?}

/**
 * Multi-block client {@link ClientTestLevel} backed by a real {@link ModelDataManager} for
 * verifying connector neighbor model-data refreshes and dirty flags on server-style block updates.
 */
final class ClientConnectorRefreshLevel extends ClientTestLevel {
    private final ModelDataManager modelDataManager;
    private final Map<BlockPos, BlockState> states = new HashMap<>();
    private final Map<BlockPos, BlockEntity> entities = new HashMap<>();
    private final Map<BlockPos, List<Integer>> updateFlags = new HashMap<>();

    ClientConnectorRefreshLevel(ServerLevel delegate) {
        super(delegate);
        this.modelDataManager = new ModelDataManager(this);
    }

    /** Seeds an already-loaded block without running {@code onLoad()} so cached model data starts pre-populated. */
    void put(BlockPos pos, BlockState state, BlockEntity entity) {
        BlockPos key = pos.immutable();
        states.put(key, state);
        entities.put(key, entity);
        entity.setLevel(this);
        entity.clearRemoved();
        entity.requestModelDataUpdate();
    }

    /** Emulates a client block update adding a fresh block entity with {@code flags=19} (no neighbor updateShape). */
    void addFresh(BlockPos pos, BlockState state, BlockEntity entity) {
        BlockPos key = pos.immutable();
        states.put(key, state);
        entities.put(key, entity);
        entity.setLevel(this);
        entity.clearRemoved();
        entity.onLoad();
    }

    /** Updates state directly without neighbor {@code updateShape()}, emulating {@code flags=19} updates. */
    void applyServerStateUpdate(BlockPos pos, BlockState state) {
        BlockPos key = pos.immutable();
        states.put(key, state);
        BlockEntity entity = entities.get(key);
        if (entity != null) entity.setBlockState(state);
    }

    /**
     * Emulates removing a block to air on the client: mirrors {@code LevelChunk#setBlockState} by
     * writing {@link Blocks#AIR} before detaching and calling {@link BlockEntity#setRemoved()}.
     */
    void removeBlock(BlockPos pos) {
        BlockPos key = pos.immutable();
        states.put(key, Blocks.AIR.defaultBlockState());
        BlockEntity removed = entities.remove(key);
        if (removed != null) removed.setRemoved();
    }

    /**
     * Emulates chunk unloading ({@code LevelChunk#clearAllBlockEntities}): calls
     * {@link BlockEntity#onChunkUnloaded()} strictly before {@link BlockEntity#setRemoved()}.
     */
    void unloadChunkBlock(BlockPos pos) {
        BlockPos key = pos.immutable();
        BlockEntity unloaded = entities.remove(key);
        if (unloaded != null) {
            unloaded.onChunkUnloaded();
            unloaded.setRemoved();
        }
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
    public ModelDataManager getModelDataManager() {
        return modelDataManager;
    }

    @Override
    public boolean hasChunkAt(BlockPos pos) {
        return states.containsKey(pos);
    }

    @Override
    @Nullable
    public BlockEntity getBlockEntity(BlockPos pos) {
        return entities.get(pos);
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return states.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
        updateFlags.computeIfAbsent(pos.immutable(), unused -> new ArrayList<>()).add(flags);
    }
}
