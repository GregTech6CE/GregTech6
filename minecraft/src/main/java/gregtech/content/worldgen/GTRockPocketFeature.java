package gregtech.content.worldgen;

import gregtech.GregTechConfig;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.registry.GTBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Places pure (ore-free) local GT rock bodies across the Overworld after ore veins have run.
 *
 * <p>Replaces only untouched vanilla stone and deepslate so ore veins, vein wall-rock envelopes,
 * fluids, bedrock and block entities are never overwritten. Shallow pockets also scatter a small
 * number of plain wall-rock pebbles on the surface.
 */
public final class GTRockPocketFeature extends Feature<NoneFeatureConfiguration> {
    public GTRockPocketFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!GregTechConfig.Worldgen.GEOLOGY.enabled() || !GregTechConfig.Rule.ROCK_POCKETS_ENABLED.enabled()) {
            return false;
        }
        WorldGenLevel level = context.level();
        String dimension = level.getLevel().dimension().location().toString();
        if (!OreVeinDeclaration.OVERWORLD.equals(dimension)) return false;

        ChunkPos chunkPos = new ChunkPos(context.origin());
        ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
        ChunkGenerator generator = context.chunkGenerator();
        var terrain = OreGenerationSummary.terrainHeights(level, generator);
        var indicators = GregTechConfig.surfaceIndicators();
        var centers = RockPocketLayout.centersInArea(
                level.getSeed(),
                chunkPos.getMinBlockX(),
                chunkPos.getMinBlockZ(),
                chunkPos.getMaxBlockX(),
                chunkPos.getMaxBlockZ());
        if (centers.isEmpty()) return false;

        boolean placed = false;
        var cursor = new BlockPos.MutableBlockPos();
        for (var center : centers) {
            int surfaceY = VeinTerrain.surfaceRockY(level, generator, center.x(), center.z(), terrain);
            if (surfaceY == Integer.MIN_VALUE) continue;
            var body = RockPocketLayout.fit(center, terrain, surfaceY);
            if (body == null || !touches(body, chunkPos)) continue;
            placed |= placeBody(level, chunk, body, indicators, cursor);
        }
        return placed;
    }

    /** Pure rock pockets replace only untouched vanilla stone and deepslate. */
    static boolean isPocketTarget(BlockState state) {
        return state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE);
    }

    private static boolean touches(RockPocketLayout.Body body, ChunkPos chunk) {
        return body.intersectsArea(
                chunk.getMinBlockX(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), chunk.getMaxBlockZ());
    }

    private static boolean placeBody(
            WorldGenLevel level,
            ChunkAccess chunk,
            RockPocketLayout.Body body,
            SurfaceIndicatorSettings indicators,
            BlockPos.MutableBlockPos cursor) {
        ChunkPos pos = chunk.getPos();
        var center = body.center();
        int minX = Math.max(pos.getMinBlockX(), body.minBlockX());
        int minZ = Math.max(pos.getMinBlockZ(), body.minBlockZ());
        int maxX = Math.min(pos.getMaxBlockX(), body.maxBlockX());
        int maxZ = Math.min(pos.getMaxBlockZ(), body.maxBlockZ());
        int minY = Math.max(level.getMinBuildHeight(), body.minY());
        int maxY = Math.min(level.getMaxBuildHeight() - 1, body.maxY());
        BlockState stoneState = GTBlocks.getStoneState(center.spec().stone(), StoneVariant.STONE);
        boolean placed = false;
        boolean hasRock = false;
        long[] rockColumns = new long[4];
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    cursor.set(x, y, z);
                    BlockState existing = chunk.getBlockState(cursor);
                    if (!body.contains(x, y, z)) continue;
                    if (existing.is(stoneState.getBlock())) {
                        hasRock = true;
                        GTOreVeinFeature.markColumn(rockColumns, x, z);
                    } else if (isPocketTarget(existing)
                            && GTOreBlockResolver.setInChunk(level, chunk, cursor, stoneState)) {
                        placed = true;
                        hasRock = true;
                        GTOreVeinFeature.markColumn(rockColumns, x, z);
                    }
                }
            }
        }
        if (hasRock) {
            for (var pebble : body.surfacePebbles(indicators)) {
                if ((pebble.x() >> 4) == pos.x
                        && (pebble.z() >> 4) == pos.z
                        && GTOreVeinFeature.hasColumnNear(rockColumns, pebble.x(), pebble.z(), 1)) {
                    placed |= GTRockPlacement.placeHostPebble(
                            level,
                            chunk,
                            pebble.x(),
                            pebble.z(),
                            pebble.material(),
                            body.minY(),
                            body.maxY(),
                            indicators);
                }
            }
        }
        return placed;
    }
}
