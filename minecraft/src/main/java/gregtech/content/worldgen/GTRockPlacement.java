package gregtech.content.worldgen;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.block.RockBlock;
import gregtech.content.blockentity.RockBlockEntity;
import gregtech.content.registry.GTBlocks;
import gregtech.engine.GTWaterloggable;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** Places GT6-style surface pebbles ({@link gregtech.content.block.RockBlock}). */
public final class GTRockPlacement {
    private GTRockPlacement() {}

    enum GroundKind {
        FARMLAND,
        FLUID,
        IGNORE,
        REPLACEABLE,
        NON_STURDY,
        STURDY_NATURAL,
        STURDY_OTHER
    }

    enum SpaceKind {
        OUTSIDE_BUILD_HEIGHT,
        SAME_MARKER,
        OTHER_MARKER,
        WATER,
        REPLACEABLE,
        BLOCKED
    }

    private static final int[][] FALLBACK_OFFSETS_3X3 = {
        {0, 0},
        {1, 0},
        {-1, 0},
        {0, 1},
        {0, -1},
        {1, 1},
        {-1, 1},
        {1, -1},
        {-1, -1}
    };

    interface MarkerColumn {
        GroundKind groundAt(int y);

        SpaceKind spaceAbove(int y);

        boolean place(int y, boolean waterlogged);
    }

    @FunctionalInterface
    interface ColumnFactory {
        MarkerColumn at(int x, int z);
    }

    /** Put a striped ore marker on the first cave floor or natural surface along this X-Z column (chunk-local 3x3, upward first then downward). */
    static boolean placeVeinMarker(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            GTMaterial material,
            int veinMinY,
            int veinMaxY,
            SurfaceIndicatorSettings indicators) {
        return placeVeinMarker(
                level, chunk, x, z, material, veinMinY, veinMaxY, OreVeinLayout.Scale.MEDIUM, indicators);
    }

    /** Put a striped ore marker using the vertical search window for {@code scale} with chunk-local 3x3 fallback. */
    static boolean placeVeinMarker(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            GTMaterial material,
            int veinMinY,
            int veinMaxY,
            OreVeinLayout.Scale scale,
            SurfaceIndicatorSettings indicators) {
        return placeVeinMarker(level, chunk, x, z, material, veinMinY, veinMaxY, scale, false, indicators);
    }

    /** Put a striped ore marker with optional uncapped {@code SMALL}-vein upward search and chunk-local 3x3 fallback. */
    static boolean placeVeinMarker(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            GTMaterial material,
            int veinMinY,
            int veinMaxY,
            OreVeinLayout.Scale scale,
            boolean uncappedSmall,
            SurfaceIndicatorSettings indicators) {
        String name = material.resolve().getName();
        var groundPos = new BlockPos.MutableBlockPos();
        return placeMarkerWithFallback(
                level,
                chunk,
                x,
                z,
                veinMinY,
                veinMaxY,
                indicators.veinMaxHeightAbove(scale, uncappedSmall),
                indicators.veinMaxDepthBelow(),
                (cx, cz) -> chunkColumn(level, chunk, cx, cz, name, RockBlock.Appearance.INDICATOR, groundPos));
    }

    /** Put a plain geological rock pebble within the layer search window with chunk-local 3x3 fallback. */
    static boolean placeHostPebble(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            String hostRock,
            int depositMinY,
            int depositMaxY,
            SurfaceIndicatorSettings indicators) {
        var groundPos = new BlockPos.MutableBlockPos();
        int window = indicators.layerMaxHeightAbove();
        return placeMarkerWithFallback(
                level,
                chunk,
                x,
                z,
                depositMinY,
                depositMaxY,
                window,
                window,
                (cx, cz) -> chunkColumn(level, chunk, cx, cz, hostRock, RockBlock.Appearance.MATERIAL, groundPos));
    }

    static boolean placeVeinMarker(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            int veinMinY,
            int veinMaxY,
            SurfaceIndicatorSettings indicators,
            MarkerColumn column) {
        return placeVeinMarker(level, chunk, x, z, veinMinY, veinMaxY, OreVeinLayout.Scale.MEDIUM, indicators, column);
    }

    static boolean placeVeinMarker(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            int veinMinY,
            int veinMaxY,
            OreVeinLayout.Scale scale,
            SurfaceIndicatorSettings indicators,
            MarkerColumn column) {
        return placeVeinMarker(level, chunk, x, z, veinMinY, veinMaxY, scale, false, indicators, column);
    }

    static boolean placeVeinMarker(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            int veinMinY,
            int veinMaxY,
            OreVeinLayout.Scale scale,
            boolean uncappedSmall,
            SurfaceIndicatorSettings indicators,
            MarkerColumn column) {
        return placeMarker(
                level,
                chunk,
                x,
                z,
                veinMinY,
                veinMaxY,
                indicators.veinMaxHeightAbove(scale, uncappedSmall),
                indicators.veinMaxDepthBelow(),
                column);
    }

    /**
     * Attempts placement across the chunk-local 3x3 neighborhood around {@code (x, z)} (center, then
     * cardinal, then diagonal; strictly clamped to {@code chunk}), trying upward scans across the 3x3
     * before falling back to downward scans.
     */
    static boolean placeMarkerWithFallback(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            int depositMinY,
            int depositMaxY,
            int maxHeightAbove,
            int maxDepthBelow,
            ColumnFactory columns) {
        int chunkMinX = x & ~15;
        int chunkMaxX = chunkMinX + 15;
        int chunkMinZ = z & ~15;
        int chunkMaxZ = chunkMinZ + 15;
        for (int[] offset : FALLBACK_OFFSETS_3X3) {
            int nx = x + offset[0];
            int nz = z + offset[1];
            if (nx < chunkMinX || nx > chunkMaxX || nz < chunkMinZ || nz > chunkMaxZ) continue;
            if (scanUpward(level, chunk, nx, nz, depositMinY, depositMaxY, maxHeightAbove, columns.at(nx, nz))) {
                return true;
            }
        }
        for (int[] offset : FALLBACK_OFFSETS_3X3) {
            int nx = x + offset[0];
            int nz = z + offset[1];
            if (nx < chunkMinX || nx > chunkMaxX || nz < chunkMinZ || nz > chunkMaxZ) continue;
            if (scanDownward(level, chunk, nx, nz, depositMinY, maxDepthBelow, columns.at(nx, nz))) {
                return true;
            }
        }
        return false;
    }

    static boolean placeMarker(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            int depositMinY,
            int depositMaxY,
            int maxHeightAbove,
            int maxDepthBelow,
            MarkerColumn column) {
        return scanUpward(level, chunk, x, z, depositMinY, depositMaxY, maxHeightAbove, column)
                || scanDownward(level, chunk, x, z, depositMinY, maxDepthBelow, column);
    }

    private static boolean scanUpward(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            int depositMinY,
            int depositMaxY,
            int maxHeightAbove,
            MarkerColumn column) {
        // ChunkAccess#getHeight already returns heightmap.getFirstAvailable - 1 (the top solid block Y itself).
        int surfaceY = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
        int startY = Math.max(level.getMinBuildHeight(), depositMinY);
        int endY = maxHeightAbove > 0 ? Math.min(surfaceY, depositMaxY + maxHeightAbove) : surfaceY;
        if (startY > endY) return false;
        for (int y = startY; y <= endY; y++) {
            int outcome = tryPlaceOn(column, y);
            if (outcome != 0) return outcome > 0;
            if (y >= surfaceY) return false;
        }
        return false;
    }

    private static boolean scanDownward(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            int depositMinY,
            int maxDepthBelow,
            MarkerColumn column) {
        int surfaceY = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
        int minBuildY = level.getMinBuildHeight();
        int floorLimit = maxDepthBelow > 0 ? Math.max(minBuildY, depositMinY - maxDepthBelow) : minBuildY;
        if (surfaceY < floorLimit) return false;
        int startY = Math.min(surfaceY, depositMinY - 1);
        if (startY < floorLimit) return false;
        for (int y = startY; y >= floorLimit; y--) {
            int outcome = tryPlaceOn(column, y);
            if (outcome != 0) return outcome > 0;
        }
        return false;
    }

    /** Returns {@code 1} when marked (or already carrying the same marker), {@code -1} on conflict, {@code 0} to keep scanning. */
    private static int tryPlaceOn(MarkerColumn column, int y) {
        GroundKind ground = column.groundAt(y);
        if (ground != GroundKind.STURDY_NATURAL) return 0;
        SpaceKind space = column.spaceAbove(y);
        return switch (space) {
            case OUTSIDE_BUILD_HEIGHT, BLOCKED -> 0;
            case SAME_MARKER -> 1;
            case OTHER_MARKER -> -1;
            case WATER, REPLACEABLE -> column.place(y + 1, space == SpaceKind.WATER) ? 1 : -1;
        };
    }

    static boolean isNaturalOreBlock(Object block) {
        return block instanceof OreBlock || block instanceof DenseOreBlock;
    }

    /** Universal vanilla terrain tags accepted as natural rock/indicator ground across MC 1.7.10–1.21+. */
    static boolean matchesNaturalGroundTag(Predicate<TagKey<Block>> hasTag) {
        return hasTag.test(BlockTags.DIRT)
                || hasTag.test(BlockTags.SAND)
                || hasTag.test(BlockTags.TERRACOTTA)
                || hasTag.test(BlockTags.OVERWORLD_CARVER_REPLACEABLES)
                || hasTag.test(BlockTags.SNOW)
                || hasTag.test(BlockTags.ICE);
    }

    static GroundKind classifyGround(WorldGenLevel level, ChunkAccess chunk, BlockPos groundPos) {
        BlockState ground = chunk.getBlockState(groundPos);
        if (ground.is(Blocks.FARMLAND)) return GroundKind.FARMLAND;
        if (!ground.getFluidState().isEmpty()) return GroundKind.FLUID;
        if (ground.is(BlockTags.LOGS)
                || ground.is(BlockTags.LEAVES)
                || ground.is(BlockTags.WART_BLOCKS)
                || ground.getBlock() instanceof RockBlock) return GroundKind.IGNORE;
        if (!ground.isFaceSturdy(level, groundPos, Direction.UP)) {
            return GTRocksFeature.replaceable(ground) ? GroundKind.REPLACEABLE : GroundKind.NON_STURDY;
        }
        return GTRocksFeature.rockGround(ground)
                        || ground.is(BlockTags.SCULK_REPLACEABLE)
                        || ground.is(BlockTags.NYLIUM)
                        || ground.is(BlockTags.BASE_STONE_NETHER)
                        || GTOreBlockResolver.oreHost(ground) != null
                        || isNaturalOreBlock(ground.getBlock())
                ? GroundKind.STURDY_NATURAL
                : GroundKind.STURDY_OTHER;
    }

    private static MarkerColumn chunkColumn(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            String name,
            RockBlock.Appearance appearance,
            BlockPos.MutableBlockPos groundPos) {
        return new MarkerColumn() {
            @Override
            public GroundKind groundAt(int y) {
                groundPos.set(x, y, z);
                return classifyGround(level, chunk, groundPos);
            }

            @Override
            public SpaceKind spaceAbove(int y) {
                BlockPos pos = groundPos.set(x, y, z).above();
                if (level.isOutsideBuildHeight(pos.getY())) return SpaceKind.OUTSIDE_BUILD_HEIGHT;
                BlockState space = chunk.getBlockState(pos);
                if (space.getBlock() instanceof RockBlock) {
                    return space.getValue(RockBlock.APPEARANCE) == appearance
                                    && level.getBlockEntity(pos) instanceof RockBlockEntity rock
                                    && rock.getMaterial().equals(name)
                            ? SpaceKind.SAME_MARKER
                            : SpaceKind.OTHER_MARKER;
                }
                if (space.liquid() && GTWaterloggable.isWaterForLogging(space.getFluidState())) {
                    return SpaceKind.WATER;
                }
                return GTRocksFeature.replaceable(space) ? SpaceKind.REPLACEABLE : SpaceKind.BLOCKED;
            }

            @Override
            public boolean place(int y, boolean waterlogged) {
                return GTRockPlacement.place(level, new BlockPos(x, y, z), name, null, false, waterlogged, appearance);
            }
        };
    }

    /**
     * Places GT6's lying-item rock at an exact position, carrying a material, an explicit item id
     * (GT6's {@code ST.save(NBT_VALUE, stack)}), or both. Used by the nether ground litter and by
     * {@link GTRocksFeature}'s surface rocks.
     */
    public static boolean place(WorldGenLevel level, BlockPos pos, String material, String itemId, boolean rawOre) {
        return place(
                level,
                pos,
                material,
                itemId,
                rawOre,
                false,
                "minecraft:flint".equals(itemId) ? RockBlock.Appearance.FLINT : RockBlock.Appearance.MATERIAL);
    }

    private static boolean place(
            WorldGenLevel level,
            BlockPos pos,
            String material,
            String itemId,
            boolean rawOre,
            boolean waterlogged,
            RockBlock.Appearance appearance) {
        BlockState rockState = GTBlocks.ROCK
                .get()
                .defaultBlockState()
                .setValue(RockBlock.APPEARANCE, appearance)
                .setValue(GTWaterloggable.WATERLOGGED, waterlogged);
        if (!level.setBlock(pos, rockState, 2)) return false;
        if (level.getBlockEntity(pos) instanceof RockBlockEntity rock) {
            if (material != null && !material.isEmpty()) rock.setMaterial(material);
            if (itemId != null && !itemId.isEmpty()) rock.setItemId(itemId);
            rock.setRawOre(rawOre);
        }
        return true;
    }
}
