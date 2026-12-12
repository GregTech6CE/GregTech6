package gregtech.gametest;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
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
*///?}

/**
 * Minimal client-side {@link Level} stand-in for exercising {@code Block#setPlacedBy} placement
 * previews and recording client render-refresh / dirty-marking side effects inside GameTests.
 */
final class ClientPreviewTestLevel extends Level {
    private final ServerLevel delegate;
    private BlockPos trackedPos = BlockPos.ZERO;
    private BlockState trackedState = Blocks.AIR.defaultBlockState();
    @Nullable
    private BlockEntity trackedEntity;
    private int blockUpdates;
    private int blockEntityChanges;
    private int comparatorUpdates;

    ClientPreviewTestLevel(ServerLevel delegate) {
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
    }

    void attach(BlockPos pos, BlockState state, BlockEntity entity) {
        trackedPos = pos.immutable();
        trackedState = state;
        trackedEntity = entity;
        entity.setLevel(this);
        resetCounters();
    }

    void resetCounters() {
        blockUpdates = 0;
        blockEntityChanges = 0;
        comparatorUpdates = 0;
    }

    int blockUpdates() {
        return blockUpdates;
    }

    int blockEntityChanges() {
        return blockEntityChanges;
    }

    int comparatorUpdates() {
        return comparatorUpdates;
    }

    static void applyUpdateTag(BlockEntity be, CompoundTag tag, RegistryAccess lookup) {
//? if >=1.21.1 {
        /*be.handleUpdateTag(tag, lookup);
*///?} else {
        be.handleUpdateTag(tag);
//?}
    }

    static void applyDataPacket(BlockEntity be, ClientboundBlockEntityDataPacket packet, RegistryAccess lookup) {
//? if >=1.21.1 {
        /*be.onDataPacket(null, packet, lookup);
*///?} else {
        be.onDataPacket(null, packet);
//?}
    }

    @Override
    @Nullable
    public BlockEntity getBlockEntity(BlockPos pos) {
        return pos.equals(trackedPos) ? trackedEntity : null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return pos.equals(trackedPos) ? trackedState : Blocks.AIR.defaultBlockState();
    }

    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
        if (pos.equals(trackedPos)) blockUpdates++;
    }

    @Override
    public void blockEntityChanged(BlockPos pos) {
        if (pos.equals(trackedPos)) blockEntityChanges++;
    }

    @Override
    public void updateNeighbourForOutputSignal(BlockPos pos, Block block) {
        if (pos.equals(trackedPos)) comparatorUpdates++;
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
