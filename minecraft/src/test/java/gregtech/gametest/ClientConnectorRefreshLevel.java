package gregtech.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.ticks.LevelTickAccess;
//? if >=1.21.1 {
/*import net.minecraft.world.TickRateManager;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelDataManager;
*///?} else {
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelDataManager;
//?}

/**
 * Minimal client-side {@link Level} stand-in backed by a real {@link ModelDataManager} for
 * verifying connector neighbor model-data refreshes and dirty flags on server-style block updates.
 */
final class ClientConnectorRefreshLevel extends Level {
    private final ServerLevel delegate;
    private final ModelDataManager modelDataManager;
    private final Map<BlockPos, BlockState> states = new HashMap<>();
    private final Map<BlockPos, BlockEntity> entities = new HashMap<>();
    private final Map<BlockPos, List<Integer>> updateFlags = new HashMap<>();

    ClientConnectorRefreshLevel(ServerLevel delegate) {
        super(
                (WritableLevelData) delegate.getLevelData(),
                delegate.dimension(),
                delegate.registryAccess(),
                delegate.dimensionTypeRegistration(),
                delegate::getProfiler,
                true,
                delegate.isDebug(),
                0L,
                0);
        this.delegate = delegate;
        this.modelDataManager = new ModelDataManager(this);
    }

    void put(BlockPos pos, BlockState state, BlockEntity entity) {
        BlockPos key = pos.immutable();
        states.put(key, state);
        entities.put(key, entity);
        entity.setLevel(this);
        entity.requestModelDataUpdate();
    }

    /** Updates state directly without neighbor {@code updateShape()}, emulating {@code flags=19} updates. */
    void applyServerStateUpdate(BlockPos pos, BlockState state) {
        BlockPos key = pos.immutable();
        states.put(key, state);
        BlockEntity entity = entities.get(key);
        if (entity != null) entity.setBlockState(state);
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

    @Override
    @Nullable
    public MinecraftServer getServer() {
        return null;
    }

    @Override
    public RegistryAccess registryAccess() {
        return delegate.registryAccess();
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return delegate.enabledFeatures();
    }

    @Override
    public LevelTickAccess<Block> getBlockTicks() {
        return delegate.getBlockTicks();
    }

    @Override
    public LevelTickAccess<Fluid> getFluidTicks() {
        return delegate.getFluidTicks();
    }

    @Override
    public ChunkSource getChunkSource() {
        return delegate.getChunkSource();
    }

    @Override
    public void levelEvent(@Nullable Player player, int type, BlockPos pos, int data) {}

    @Override
    public void addParticle(ParticleOptions particle, double x, double y, double z, double xd, double yd, double zd) {}

    @Override
    public void playSeededSound(
            @Nullable Player player,
            double x,
            double y,
            double z,
            Holder<SoundEvent> sound,
            SoundSource source,
            float volume,
            float pitch,
            long seed) {}

    @Override
    public void playSeededSound(
            @Nullable Player player,
            Entity entity,
            Holder<SoundEvent> sound,
            SoundSource source,
            float volume,
            float pitch,
            long seed) {}

    @Override
    public String gatherChunkSourceStats() {
        return "";
    }

    @Override
    @Nullable
    public Entity getEntity(int id) {
        return null;
    }

    @Override
    public void destroyBlockProgress(int breakerId, BlockPos pos, int progress) {}

    @Override
    public Scoreboard getScoreboard() {
        return delegate.getScoreboard();
    }

    @Override
    public RecipeManager getRecipeManager() {
        return delegate.getRecipeManager();
    }

    @Override
    protected LevelEntityGetter<Entity> getEntities() {
        return delegate.getEntities();
    }

    @Override
    public List<? extends Player> players() {
        return List.of();
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return delegate.getUncachedNoiseBiome(x, y, z);
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        return 1.0F;
    }

//? if >=1.21.1 {
    /*@Override
    public void gameEvent(Holder<GameEvent> event, Vec3 pos, GameEvent.Context context) {}

    @Override
    public TickRateManager tickRateManager() {
        return delegate.tickRateManager();
    }

    @Override
    @Nullable
    public MapItemSavedData getMapData(MapId mapId) {
        return null;
    }

    @Override
    public void setMapData(MapId mapId, MapItemSavedData data) {}

    @Override
    public MapId getFreeMapId() {
        return new MapId(0);
    }

    @Override
    public PotionBrewing potionBrewing() {
        return delegate.potionBrewing();
    }

    @Override
    public void setDayTimeFraction(float dayTimeFraction) {}

    @Override
    public float getDayTimeFraction() {
        return 0.0F;
    }

    @Override
    public float getDayTimePerTick() {
        return 0.0F;
    }

    @Override
    public void setDayTimePerTick(float dayTimePerTick) {}
*///?} else {
    @Override
    public void gameEvent(GameEvent event, Vec3 pos, GameEvent.Context context) {}

    @Override
    @Nullable
    public MapItemSavedData getMapData(String mapName) {
        return null;
    }

    @Override
    public void setMapData(String mapName, MapItemSavedData data) {}

    @Override
    public int getFreeMapId() {
        return 0;
    }
//?}
}
