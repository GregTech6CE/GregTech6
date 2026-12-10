package gregtech.content.worldgen;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreBlock;
import gregtech.content.block.RockBlock;
import gregtech.content.blockentity.RockBlockEntity;
import gregtech.content.registry.GTBlocks;
import gregtech.engine.GTWaterloggable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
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

    interface MarkerColumn {
        GroundKind groundAt(int y);

        SpaceKind spaceAbove(int y);

        boolean place(int y, boolean waterlogged);
    }

    /** Put a striped ore marker on natural ground within the vein's vertical proximity window, including lake/sea floors. */
    static boolean placeVeinMarker(
            WorldGenLevel level,
            ChunkAccess chunk,
            int x,
            int z,
            GTMaterial material,
            int veinMinY,
            int veinMaxY,
            SurfaceIndicatorSettings indicators) {
        String name = material.resolve().getName();
        var groundPos = new BlockPos.MutableBlockPos();
        return placeVeinMarker(
                level,
                chunk,
                x,
                z,
                veinMinY,
                veinMaxY,
                indicators,
                chunkColumn(level, chunk, x, z, name, RockBlock.Appearance.INDICATOR, groundPos));
    }

    /** Put a plain wall-rock pebble on natural ground within a shallow deposit's vertical proximity window. */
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
        return placeVeinMarker(
                level,
                chunk,
                x,
                z,
                depositMinY,
                depositMaxY,
                indicators,
                chunkColumn(level, chunk, x, z, hostRock, RockBlock.Appearance.MATERIAL, groundPos));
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
        // ChunkAccess#getHeight already returns heightmap.getFirstAvailable - 1 (the top solid block Y itself).
        int surfaceY = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
        int maxY = Math.min(surfaceY, veinMaxY + indicators.veinMaxHeightAbove());
        int minY = Math.max(level.getMinBuildHeight(), veinMinY - indicators.veinMaxDepthBelow());
        if (maxY < minY) return false;
        for (int y = maxY; y >= minY; y--) {
            GroundKind ground = column.groundAt(y);
            switch (ground) {
                case FARMLAND -> {
                    return false;
                }
                case FLUID, NON_STURDY -> {
                    if (y >= surfaceY) return false;
                    continue;
                }
                case IGNORE, REPLACEABLE -> {
                    continue;
                }
                case STURDY_NATURAL, STURDY_OTHER -> {}
            }
            SpaceKind space = column.spaceAbove(y);
            switch (space) {
                case OUTSIDE_BUILD_HEIGHT -> {
                    continue;
                }
                case SAME_MARKER -> {
                    return true;
                }
                case OTHER_MARKER -> {
                    return false;
                }
                case BLOCKED -> {
                    if (y >= surfaceY) return false;
                    continue;
                }
                case WATER, REPLACEABLE -> {}
            }
            if (ground != GroundKind.STURDY_NATURAL) {
                if (y >= surfaceY) return false;
                continue;
            }
            return indicators.allowsVeinMarkerAt(y, veinMinY, veinMaxY)
                    && column.place(y + 1, space == SpaceKind.WATER);
        }
        return false;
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
                BlockState ground = chunk.getBlockState(groundPos);
                if (ground.is(Blocks.FARMLAND)) return GroundKind.FARMLAND;
                if (!ground.getFluidState().isEmpty()) return GroundKind.FLUID;
                if (ground.is(BlockTags.LOGS) || ground.is(BlockTags.LEAVES) || ground.getBlock() instanceof RockBlock)
                    return GroundKind.IGNORE;
                if (!ground.isFaceSturdy(level, groundPos, Direction.UP)) {
                    return GTRocksFeature.replaceable(ground) ? GroundKind.REPLACEABLE : GroundKind.NON_STURDY;
                }
                return GTRocksFeature.rockGround(ground)
                                || GTOreBlockResolver.oreHost(ground) != null
                                || ground.getBlock() instanceof OreBlock
                                || ground.is(Blocks.CLAY)
                        ? GroundKind.STURDY_NATURAL
                        : GroundKind.STURDY_OTHER;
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
                return GTRockPlacement.place(
                        level, new BlockPos(x, y, z), name, null, false, waterlogged, appearance);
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
