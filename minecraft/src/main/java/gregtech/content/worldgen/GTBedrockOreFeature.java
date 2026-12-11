package gregtech.content.worldgen;

import gregtech.GregTechConfig;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.FluidSpringBlock;
import gregtech.content.block.OreBlock;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Independent attempts per mineral and chunk, with a shared floor for natural and special deposits. */
public final class GTBedrockOreFeature extends Feature<NoneFeatureConfiguration> {
    public GTBedrockOreFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        var dimension = level.getLevel().dimension();
        String dimensionId = dimension.location().toString();
        var ordinary = dimension == Level.OVERWORLD
                ? OreGenerationSummary.ordinarySources(dimensionId, level, context.chunkGenerator())
                : null;
        var generation = GTBedrockOreDimensions.generation(dimensionId, ordinary);
        var ores = generation.ores();
        if (ores.isEmpty()) return false;
        var chunk = new ChunkPos(context.origin());
        long seed = BedrockDepositLayout.dimensionSeed(level.getSeed(), dimensionId);
        var indicators = GregTechConfig.surfaceIndicators();
        boolean underRoof = dimension == Level.NETHER
                || (level.dimensionType() != null && level.dimensionType().hasCeiling());
        int terrainTop = level.getMaxBuildHeight() - 1;
        if (underRoof && context.chunkGenerator() instanceof NoiseBasedChunkGenerator generator)
            terrainTop = Math.min(terrainTop, generator.getMinY() + generator.getGenDepth() - 1);
        boolean placed = false;
        for (int cx = chunk.x - 1; cx <= chunk.x + 1; cx++) {
            for (int cz = chunk.z - 1; cz <= chunk.z + 1; cz++) {
                boolean local = cx == chunk.x && cz == chunk.z;
                for (var ore : ores) {
                    if (!BedrockDepositLayout.hits(seed, cx, cz, ore.name(), ore.chance(), generation.density()))
                        continue;
                    var origin = new ChunkPos(cx, cz);
                    long depositSeed = BedrockDepositLayout.depositSeed(seed, cx, cz, ore.name());
                    if (!enabledAt(level, context.chunkGenerator(), origin)) continue;
                    if (local) {
                        if (!placeVein(
                                level,
                                WorldgenRandom.of(depositSeed)::nextInt,
                                origin.getMinBlockX(),
                                origin.getMinBlockZ(),
                                ore.material())) continue;
                        placed = true;
                    } else if (!OreBlock.isBedrockFloor(level.getBlockState(new BlockPos(
                            origin.getMinBlockX() + 8, level.getMinBuildHeight(), origin.getMinBlockZ() + 8)))) {
                        continue;
                    }
                    if (indicators.effectiveBedrockDensity() > 0) {
                        placed |= BedrockIndicatorPlacement.place(
                                        level,
                                        origin,
                                        chunk,
                                        ore,
                                        BedrockDepositLayout.indicatorSeed(depositSeed),
                                        indicators,
                                        terrainTop,
                                        underRoof)
                                != 0;
                    }
                }
            }
        }
        return placed;
    }

    private static boolean enabledAt(WorldGenLevel level, ChunkGenerator generator, ChunkPos origin) {
        var center = new BlockPos(origin.getMiddleBlockX(), level.getMinBuildHeight(), origin.getMiddleBlockZ());
        for (var step :
                generator.getBiomeGenerationSettings(level.getBiome(center)).features())
            for (var holder : step)
                if (holder.value().feature().value().feature() instanceof GTBedrockOreFeature) return true;
        return false;
    }

    /** When both features roll in this chunk, reserve the floor for the deposit and its markers. */
    static boolean reservesSpringSite(WorldGenLevel level, ChunkGenerator generator, ChunkPos chunk) {
        String dimension = level.getLevel().dimension().location().toString();
        var generation = GTBedrockOreDimensions.generation(
                dimension, OreGenerationSummary.ordinarySources(dimension, level, generator));
        long seed = BedrockDepositLayout.dimensionSeed(level.getSeed(), dimension);
        for (var ore : generation.ores())
            if (BedrockDepositLayout.hits(seed, chunk.x, chunk.z, ore.name(), ore.chance(), generation.density()))
                return enabledAt(level, generator, chunk);
        return false;
    }

    /** Common placement for naturally selected, dungeon and coltan veins. */
    public static boolean placeVein(WorldGenLevel level, RandomSource random, int minX, int minZ, GTMaterial material) {
        return placeVein(level, random::nextInt, minX, minZ, material);
    }

    static boolean placeVein(WorldGenLevel level, IntUnaryOperator random, int minX, int minZ, GTMaterial material) {
        if (!GregTechConfig.Worldgen.BEDROCK_ORES.enabled() || material == null) return false;
        int floor = level.getMinBuildHeight();
        var cursor = new BlockPos.MutableBlockPos();
        BedrockOccupancy occupied = floorContents(level, cursor, minX, minZ, floor);
        if (occupied == BedrockOccupancy.SPRING) return false;
        boolean prepare = occupied == BedrockOccupancy.NONE;
        var defaultStone = level.getLevel().dimension() == Level.NETHER
                ? Blocks.NETHERRACK.defaultBlockState()
                : Blocks.DEEPSLATE.defaultBlockState();
        return BedrockDepositLayout.carve(
                minX,
                minZ,
                floor,
                Math.min(level.getSeaLevel(), level.getMaxBuildHeight()),
                prepare,
                random,
                new BedrockDepositLayout.VeinSink() {
                    @Override
                    public boolean isBedrockFloor(int x, int y, int z) {
                        return OreBlock.isBedrockFloor(level.getBlockState(cursor.set(x, y, z)));
                    }

                    @Override
                    public void prepareDrillPad(int x, int floor, int z) {
                        // The drill needs a 3x3 row directly on the basal floor.
                        for (int dx = -1; dx <= 1; dx++)
                            for (int dz = -1; dz <= 1; dz++)
                                for (int y = floor + 1; y <= floor + 4 && !level.isOutsideBuildHeight(y); y++) {
                                    var pos = cursor.set(x + dx, y, z + dz);
                                    if (level.getBlockState(pos).is(Blocks.BEDROCK))
                                        level.setBlock(pos, defaultStone, Block.UPDATE_CLIENTS);
                                }
                    }

                    @Override
                    public void prepareStone(int x, int y, int z) {
                        if (level.isOutsideBuildHeight(y)) return;
                        var pos = cursor.set(x, y, z);
                        var state = level.getBlockState(pos);
                        if (!state.hasBlockEntity()
                                && (state.isAir()
                                        || state.is(Blocks.BEDROCK)
                                        || GTOreBlockResolver.stoneOf(state) != null))
                            level.setBlock(pos, defaultStone, Block.UPDATE_CLIENTS);
                    }

                    @Override
                    public boolean bedrock(int x, int y, int z, boolean small) {
                        var pos = cursor.set(x, y, z);
                        var state = level.getBlockState(pos);
                        if (!small && state.getBlock() instanceof OreBlock ore && OreBlock.isBedrockOre(state))
                            return !ore.isSmall() && ore.material().resolve() == material.resolve();
                        return GTOreBlockResolver.placeBedrockOre(level, pos, material, small);
                    }

                    @Override
                    public boolean ore(int x, int y, int z, boolean small) {
                        return !level.isOutsideBuildHeight(y)
                                && GTOreBlockResolver.placeOre(level, cursor.set(x, y, z), material, small);
                    }
                });
    }

    static boolean canPlaceSpringField(WorldGenLevel level, int minX, int minZ) {
        int floor = level.getMinBuildHeight();
        var cursor = new BlockPos.MutableBlockPos();
        return level.getBlockState(cursor.set(minX + 8, floor, minZ + 8)).is(Blocks.BEDROCK)
                && floorContents(level, cursor, minX, minZ, floor) == BedrockOccupancy.NONE;
    }

    private static BedrockOccupancy floorContents(
            WorldGenLevel level, BlockPos.MutableBlockPos cursor, int minX, int minZ, int floor) {
        BedrockOccupancy result = BedrockOccupancy.NONE;
        // The spring crater can place outlets from x/z 3 through 12. Ore cores sit inside that footprint.
        for (int x = 3; x <= 12; x++) {
            for (int z = 3; z <= 12; z++) {
                var state = level.getBlockState(cursor.set(minX + x, floor, minZ + z));
                if (state.getBlock() instanceof FluidSpringBlock) return BedrockOccupancy.SPRING;
                if (OreBlock.isBedrockOre(state)) result = BedrockOccupancy.ORE;
            }
        }
        return result;
    }

    private enum BedrockOccupancy {
        NONE,
        ORE,
        SPRING
    }
}
