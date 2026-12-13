package gregtech.content.worldgen;

import gregtech.GregTechConfig;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.block.RockBlock;
import gregtech.content.blockentity.RockBlockEntity;
import gregtech.content.worldgen.GTOreBlockResolver.IntrusionStone;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.OreVeinLayout.RegionalPlan;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.jetbrains.annotations.Nullable;

/** Consumes the portion of the planned mineral bodies, intrusion halos and surface markers belonging to this chunk. */
public final class GTOreVeinFeature extends Feature<NoneFeatureConfiguration> {
    public GTOreVeinFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!GregTechConfig.Worldgen.GEOLOGY.enabled() || !GregTechConfig.Rule.VEINS_ENABLED.enabled()) return false;
        WorldGenLevel level = context.level();
        String dimension = level.getLevel().dimension().location().toString();
        if (!GregTechConfig.veinsEnabledIn(dimension)) return false;
        ChunkPos chunkPos = new ChunkPos(context.origin());
        ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
        ChunkGenerator chunkGenerator = context.chunkGenerator();
        var catalog = OreSourceCatalog.current();
        var veins = catalog.veins(dimension);
        if (veins.isEmpty()) return false;
        var terrain = OreGenerationSummary.terrainHeights(level, chunkGenerator);
        var veinSettings = GregTechConfig.oreVeins();
        var indicators = GregTechConfig.surfaceIndicators();
        boolean placed = false;
        var scanner = new StratumShape.ColumnScanner();
        if (OreVeinLayout.usesStratifiedLayout(dimension)) {
            placed = placeStratified(
                    level, chunk, chunkGenerator, dimension, veins, terrain, veinSettings, indicators, scanner);
        }
        for (var plan : catalog.regionalPlans(dimension)) {
            placed |= placeRegionVeins(level, chunk, chunkGenerator, plan, terrain, veinSettings, indicators, scanner);
        }
        return placed;
    }

    private static boolean placeStratified(
            WorldGenLevel level,
            ChunkAccess chunk,
            ChunkGenerator generator,
            String dimension,
            List<OreVein> veins,
            HeightRange terrain,
            OreVeinSettings settings,
            SurfaceIndicatorSettings indicators,
            StratumShape.ColumnScanner scanner) {
        ChunkPos pos = chunk.getPos();
        boolean overworld = OreVeinDeclaration.OVERWORLD.equals(dimension);
        var centers = OreVeinLayout.stratifiedCentersInArea(
                level.getSeed(),
                dimension,
                veins,
                settings,
                pos.getMinBlockX(),
                pos.getMinBlockZ(),
                pos.getMaxBlockX(),
                pos.getMaxBlockZ());
        boolean placed = false;
        for (var center : centers) {
            var body = VeinTerrain.fitStratified(level, generator, center, terrain, settings);
            if (body != null && touches(body, pos)) {
                placed |= placeBody(level, chunk, body, indicators, overworld, scanner);
            }
        }
        return placed;
    }

    private static boolean placeRegionVeins(
            WorldGenLevel level,
            ChunkAccess chunk,
            ChunkGenerator generator,
            RegionalPlan plan,
            HeightRange bounds,
            OreVeinSettings settings,
            SurfaceIndicatorSettings indicators,
            StratumShape.ColumnScanner scanner) {
        ChunkPos pos = chunk.getPos();
        int side = plan.cells() * OreVeinLayout.CELL_SIZE;
        int reach = OreVeinLayout.MAX_REACH;
        boolean placed = false;
        for (int x = Math.floorDiv(pos.getMinBlockX() - reach, side);
                x <= Math.floorDiv(pos.getMaxBlockX() + reach, side);
                x++) {
            for (int z = Math.floorDiv(pos.getMinBlockZ() - reach, side);
                    z <= Math.floorDiv(pos.getMaxBlockZ() + reach, side);
                    z++) {
                var region = VeinTerrain.region(level, plan, bounds, settings, x, z);
                for (var center : region.centers()) {
                    var body = region.body(level, generator, center);
                    if (body != null && touches(body, pos))
                        placed |= placeBody(level, chunk, body, indicators, false, scanner);
                }
            }
        }
        return placed;
    }

    private static boolean touches(OreVeinLayout.Body body, ChunkPos chunk) {
        return body.intersectsArea(
                chunk.getMinBlockX(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), chunk.getMaxBlockZ());
    }

    private static boolean placeBody(
            WorldGenLevel level,
            ChunkAccess chunk,
            OreVeinLayout.Body body,
            SurfaceIndicatorSettings indicators,
            boolean overworld,
            StratumShape.ColumnScanner scanner) {
        var center = body.center();
        ChunkPos pos = chunk.getPos();
        IntrusionStone intrusion =
                body.isIntrusive() ? GTOreBlockResolver.resolveIntrusionStone(body.intrusionHost()) : null;
        int minX = Math.max(pos.getMinBlockX(), body.minBlockX());
        int minZ = Math.max(pos.getMinBlockZ(), body.minBlockZ());
        int maxX = Math.min(pos.getMaxBlockX(), body.maxBlockX());
        int maxZ = Math.min(pos.getMaxBlockZ(), body.maxBlockZ());
        int haloMinY = Math.max(level.getMinBuildHeight(), body.haloMinY());
        int haloMaxY = Math.min(level.getMaxBuildHeight() - 1, body.haloMaxY());
        var cursor = new BlockPos.MutableBlockPos();
        var above = new BlockPos.MutableBlockPos();
        boolean placedOre = false;
        boolean placedHost = false;
        boolean placedAny = false;
        long[] oreColumns = new long[4];
        long[] hostColumns = new long[4];
        boolean wholeRockLayer = body.isLayer();
        if (wholeRockLayer) {
            var layerRibbon = body.layerRibbon();
            int loY = Math.max(level.getMinBuildHeight(), body.minY());
            int hiY = Math.min(level.getMaxBuildHeight() - 1, body.maxY());
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    var core = body.guaranteedCoreRole(x, z);
                    boolean inRibbon = scanner.reset(layerRibbon, x, z, loY, hiY);
                    if (core == null && !inRibbon) continue;
                    int colLo = inRibbon ? scanner.minY() : Math.max(loY, body.centerY() - 1);
                    int colHi = inRibbon ? scanner.maxY() : Math.min(hiY, body.centerY() + 1);
                    if (core != null) {
                        colLo = Math.min(colLo, Math.max(loY, body.centerY() - 1));
                        colHi = Math.max(colHi, Math.min(hiY, body.centerY() + 1));
                    }
                    long columnSeed = 0L;
                    boolean seedReady = false;
                    for (int y = colLo; y <= colHi; y++) {
                        cursor.set(x, y, z);
                        BlockState host = chunk.getBlockState(cursor);
                        if (!GTOreBlockResolver.isNaturalIntrusionTarget(host)) continue;
                        if (!seedReady) {
                            columnSeed = WorldgenRandom.at(center.seed(), x, z);
                            seedReady = true;
                        }
                        var sample = body.sampleLayer(y, columnSeed, core, inRibbon, scanner);
                        if (sample == null) continue;
                        GTMaterial material = body.materialAt(columnSeed, y, sample);
                        if (placeOre(level, chunk, cursor, host, material, sample.small(), null, overworld)) {
                            placedOre = true;
                            placedAny = true;
                            markColumn(oreColumns, x, z);
                        }
                    }
                }
            }
        } else if (intrusion == null) {
            int loY = Math.max(level.getMinBuildHeight(), body.minY());
            int hiY = Math.min(level.getMaxBuildHeight() - 1, body.maxY());
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    var column = body.column(x, z);
                    if (column == null) continue;
                    for (int y = loY; y <= hiY; y++) {
                        cursor.set(x, y, z);
                        BlockState host = chunk.getBlockState(cursor);
                        var sample = column.sample(y);
                        if (sample == null) continue;
                        GTMaterial material = column.material(y, sample);
                        if (placeOre(level, chunk, cursor, host, material, sample.small(), null, overworld)) {
                            placedOre = true;
                            placedAny = true;
                            markColumn(oreColumns, x, z);
                        }
                    }
                }
            }
        } else {
            if (haloMinY > haloMaxY) return false;
            var hostRibbon = body.hostRibbon();
            var intrusionBlock = intrusion.state().getBlock();
            int wrapR = body.intrusionWrapRadius();
            int wrapRSq = wrapR * wrapR;
            int wrapMinY = Math.max(haloMinY, body.minY() - 3);
            int wrapMaxY = Math.min(haloMaxY, body.maxY() + 3);
            for (int x = minX; x <= maxX; x++) {
                int dxCenter = x - center.x();
                int dxCenterSq = dxCenter * dxCenter;
                for (int z = minZ; z <= maxZ; z++) {
                    var column = body.column(x, z);
                    boolean inRibbon = scanner.reset(hostRibbon, x, z, haloMinY, haloMaxY);
                    int dzCenter = z - center.z();
                    boolean inWrap = dxCenterSq + dzCenter * dzCenter <= wrapRSq;
                    if (column == null && !inRibbon && !inWrap) continue;
                    int colLo = haloMaxY + 1;
                    int colHi = haloMinY - 1;
                    if (inRibbon) {
                        colLo = scanner.minY();
                        colHi = scanner.maxY();
                    }
                    if (inWrap || column != null) {
                        if (wrapMinY < colLo) colLo = wrapMinY;
                        if (wrapMaxY > colHi) colHi = wrapMaxY;
                    }
                    if (colLo > colHi) continue;
                    boolean colHasHost = false;
                    for (int y = colLo; y <= colHi; y++) {
                        cursor.set(x, y, z);
                        BlockState host = chunk.getBlockState(cursor);
                        var sample = column != null ? column.sample(y) : null;
                        if (sample != null) {
                            GTMaterial material = column.material(y, sample);
                            if (placeOre(level, chunk, cursor, host, material, sample.small(), intrusion, overworld)) {
                                placedOre = true;
                                placedHost = true;
                                colHasHost = true;
                                placedAny = true;
                                markColumn(oreColumns, x, z);
                                markColumn(hostColumns, x, z);
                                if (GTOreBlockResolver.isNaturalIntrusionTarget(host)) {
                                    syncOverlyingPebble(level, chunk, above.set(x, y + 1, z), body.intrusionHost());
                                }
                                continue;
                            }
                        }
                        if (host.is(intrusionBlock)) {
                            if (colHasHost) continue;
                            if (body.containsIntrusion(x, y, z, inRibbon, scanner, inWrap)) {
                                placedHost = true;
                                colHasHost = true;
                                markColumn(hostColumns, x, z);
                            }
                        } else if (GTOreBlockResolver.isNaturalIntrusionTarget(host)
                                && body.containsIntrusion(x, y, z, inRibbon, scanner, inWrap)
                                && GTOreBlockResolver.setInChunk(level, chunk, cursor, intrusion.state())) {
                            placedHost = true;
                            colHasHost = true;
                            placedAny = true;
                            markColumn(hostColumns, x, z);
                            syncOverlyingPebble(level, chunk, above.set(x, y + 1, z), body.intrusionHost());
                        }
                    }
                }
            }
        }
        boolean veinIndicators = placedOre && indicators.effectiveVeinDensity() > 0;
        boolean layerIndicators = placedHost && body.isIntrusive() && indicators.effectiveLayerDensity() > 0;
        if (veinIndicators || layerIndicators) {
            var planner = new VeinIndicatorPlanner(body, indicators);
            if (veinIndicators) {
                var biomePos = overworld && center.scale() == OreVeinLayout.Scale.SMALL
                        ? new BlockPos.MutableBlockPos()
                        : null;
                int oreNeighborRadius = wholeRockLayer ? 0 : 1;
                placedAny |= planner.placeInChunk(
                                pos.x,
                                pos.z,
                                marker -> hasColumnNear(oreColumns, marker.x(), marker.z(), oreNeighborRadius)
                                        && GTRockPlacement.placeVeinMarker(
                                                level,
                                                chunk,
                                                marker.x(),
                                                marker.z(),
                                                marker.role()
                                                        .material(
                                                                center.vein(),
                                                                WorldgenRandom.at(
                                                                        center.seed(), marker.x(), marker.z())),
                                                body.minY(),
                                                body.maxY(),
                                                center.scale(),
                                                biomePos != null
                                                        && isWoodedOrHighlandSurface(
                                                                level, chunk, marker.x(), marker.z(), biomePos),
                                                indicators))
                        > 0;
            }
            if (layerIndicators) {
                placedAny |= planner.placeHostPebblesInChunk(
                                pos.x,
                                pos.z,
                                pebble -> hasColumnNear(hostColumns, pebble.x(), pebble.z(), 1)
                                        && GTRockPlacement.placeHostPebble(
                                                level,
                                                chunk,
                                                pebble.x(),
                                                pebble.z(),
                                                pebble.hostRock(),
                                                body.haloMinY(),
                                                body.haloMaxY(),
                                                indicators))
                        > 0;
            }
        }
        return placedAny;
    }

    static void markColumn(long[] bits, int worldX, int worldZ) {
        int idx = ((worldX & 15) << 4) | (worldZ & 15);
        bits[idx >>> 6] |= 1L << (idx & 63);
    }

    static boolean hasColumnNear(long[] bits, int worldX, int worldZ, int radius) {
        int lx = worldX & 15;
        int lz = worldZ & 15;
        if (hasColumn(bits, lx, lz)) return true;
        if (radius <= 0) return false;
        return (lx > 0 && hasColumn(bits, lx - 1, lz))
                || (lx < 15 && hasColumn(bits, lx + 1, lz))
                || (lz > 0 && hasColumn(bits, lx, lz - 1))
                || (lz < 15 && hasColumn(bits, lx, lz + 1));
    }

    private static boolean hasColumn(long[] bits, int lx, int lz) {
        int idx = (lx << 4) | lz;
        return (bits[idx >>> 6] & (1L << (idx & 63))) != 0L;
    }

    private static boolean isWoodedOrHighlandSurface(
            WorldGenLevel level, ChunkAccess chunk, int x, int z, BlockPos.MutableBlockPos cursor) {
        int surfaceY = Math.max(
                level.getMinBuildHeight(),
                Math.min(level.getMaxBuildHeight() - 1, chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15)));
        return GTWorldgenBiomes.isWoodedOrHighland(
                level.getBiome(cursor.set(x, surfaceY, z)), surfaceY, level.getSeaLevel());
    }

    /** If shallow intrusion replaces a surface stone directly beneath a plain rock pebble, keep the pebble in sync. */
    private static void syncOverlyingPebble(
            WorldGenLevel level, ChunkAccess chunk, BlockPos abovePos, String intrusionHost) {
        if (level.isOutsideBuildHeight(abovePos.getY())) return;
        BlockState aboveState = chunk.getBlockState(abovePos);
        if (!(aboveState.getBlock() instanceof RockBlock)
                || aboveState.getValue(RockBlock.APPEARANCE) != RockBlock.Appearance.MATERIAL) {
            return;
        }
        if (level.getBlockEntity(abovePos) instanceof RockBlockEntity rock
                && !rock.hasRawOre()
                && rock.itemId().isEmpty()) {
            rock.setMaterial(intrusionHost);
        }
    }

    private static boolean placeOre(
            WorldGenLevel level,
            ChunkAccess chunk,
            BlockPos pos,
            BlockState host,
            GTMaterial material,
            boolean small,
            @Nullable IntrusionStone intrusion,
            boolean overworld) {
        if (host.getBlock() instanceof DenseOreBlock dense) {
            return dense.material().resolve() == material;
        }
        BlockState rockOre = !small && overworld ? GTOreBlockResolver.resolveOverworldRockOre(material) : null;
        if (host.getBlock() instanceof OreBlock ore) {
            if (ore.material().resolve() != material || OreBlock.isBedrockOre(host)) return false;
            if (small || !ore.isSmall()) return true;
            if (rockOre != null) return GTOreBlockResolver.setInChunk(level, chunk, pos, rockOre);
            var upgrade = GTOreBlockResolver.resolve(OreBlock.stoneOf(host), material, false);
            return upgrade != null && GTOreBlockResolver.setInChunk(level, chunk, pos, upgrade.state());
        }
        if (rockOre != null) {
            boolean replaceable = intrusion != null
                    ? GTOreBlockResolver.canHostIntrusiveOre(host, intrusion)
                    : GTOreBlockResolver.oreHost(host) != null;
            return replaceable && GTOreBlockResolver.setInChunk(level, chunk, pos, rockOre);
        }
        if (intrusion != null) {
            if (!GTOreBlockResolver.canHostIntrusiveOre(host, intrusion)) return false;
            GTOreBlockResolver.OrePlacement placement = GTOreBlockResolver.resolve(intrusion.host(), material, small);
            return placement != null && GTOreBlockResolver.setInChunk(level, chunk, pos, placement.state());
        }
        GTOreBlockResolver.OrePlacement placement = GTOreBlockResolver.resolve(host, material, small);
        return placement != null && GTOreBlockResolver.setInChunk(level, chunk, pos, placement.state());
    }
}
