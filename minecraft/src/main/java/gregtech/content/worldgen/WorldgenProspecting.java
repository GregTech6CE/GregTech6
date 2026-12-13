package gregtech.content.worldgen;

import gregtech.GregTechConfig;
import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.OreSourceCatalog.Kind;
import gregtech.content.worldgen.OreVeinLayout.Center;
import gregtech.content.worldgen.OreVeinLayout.RegionalPlan;
import gregtech.content.worldgen.SpecialOreDeposits.ColtanCenter;
import gregtech.content.worldgen.WorldgenLocate.Area;
import gregtech.content.worldgen.WorldgenLocate.Target;
import gregtech.content.worldgen.dungeon.GTDungeonLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/** Samples the installed generation plans without reading or generating chunks. */
final class WorldgenProspecting {
    private WorldgenProspecting() {}

    record Result(BlockPos pos, WorldgenLocate.VeinHit vein) {
        static Result plain(BlockPos pos) {
            return pos == null ? null : new Result(pos, null);
        }
    }

    static Result find(ServerLevel level, OreGenerationSummary summary, Target target, Area area, Set<Long> checked) {
        String dim = level.dimension().location().toString();
        if (target.kind() == WorldgenLocate.Kind.BEDROCK_ORE)
            return Result.plain(bedrock(level, dim, summary, target, area, checked));
        var center = vein(level, dim, summary, target, area, checked);
        if (target.kind().veinsOnly()) return center;
        if (target.sources().stream().anyMatch(source -> source.kind() == Kind.COLTAN_FIELD)) {
            BlockPos existing = center == null ? null : center.pos();
            BlockPos field = coltanField(level, summary, target, area, checked, existing);
            if (field != existing) center = Result.plain(field);
        }
        return center != null ? center : Result.plain(sample(level, summary, target, area, checked));
    }

    private static BlockPos coltanField(
            ServerLevel level,
            OreGenerationSummary summary,
            Target target,
            Area area,
            Set<Long> checked,
            BlockPos best) {
        long seed = level.getSeed();
        var field = SpecialOreDeposits.coltanCenter(seed);
        int radius = SpecialOreDeposits.COLTAN_RADIUS;
        // The generator measures the field radius from each chunk's minimum block coordinates.
        int minX = Math.max(area.minX() >> 4, (field.x() - radius + 15) >> 4);
        int minZ = Math.max(area.minZ() >> 4, (field.z() - radius + 15) >> 4);
        int maxX = Math.min(area.maxX() >> 4, (field.x() + radius) >> 4);
        int maxZ = Math.min(area.maxZ() >> 4, (field.z() + radius) >> 4);
        if (minX > maxX || minZ > maxZ) return best;

        var chunks = ChunkPos.rangeClosed(new ChunkPos(minX, minZ), new ChunkPos(maxX, maxZ))
                .filter(chunk -> !checked.contains(chunk.toLong()))
                .sorted(Comparator.comparingLong(chunk -> horizontalDistance(chunk, area)))
                .toList();
        var band = summary.specialDeposits().get(Kind.COLTAN_FIELD);
        long bestDistance = best == null ? Long.MAX_VALUE : horizontalDistance(best.getX(), best.getZ(), area);
        var rolls = new LinkedHashMap<BlockPos, GTMaterial>();
        for (var chunk : chunks) {
            if (horizontalDistance(chunk, area) >= bestDistance) break;
            int x = chunk.getMinBlockX(), z = chunk.getMinBlockZ();
            rolls.clear();
            SpecialOreDeposits.scatterColtan(
                    SpecialOreDeposits.coltanFieldSeed(seed, x, z),
                    field,
                    x,
                    z,
                    band,
                    (bx, y, bz, material, small) ->
                            area.contains(bx, bz) && rolls.putIfAbsent(new BlockPos(bx, y, bz), material) == null);
            for (var roll : rolls.entrySet()) {
                if (roll.getValue().resolve() != target.material()) continue;
                var pos = roll.getKey();
                long distance = horizontalDistance(pos.getX(), pos.getZ(), area);
                if (distance < bestDistance && acceptsOre(level, pos.getX(), pos.getY(), pos.getZ())) {
                    best = pos;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    private static long horizontalDistance(ChunkPos chunk, Area area) {
        int x = Mth.clamp(area.origin().getX(), chunk.getMinBlockX(), chunk.getMaxBlockX());
        int z = Mth.clamp(area.origin().getZ(), chunk.getMinBlockZ(), chunk.getMaxBlockZ());
        return horizontalDistance(x, z, area);
    }

    private static BlockPos bedrock(
            ServerLevel level, String dim, OreGenerationSummary summary, Target target, Area area, Set<Long> checked) {
        long seed = level.getSeed();
        var table = summary.bedrock().get(dim);
        var names = new ArrayList<String>();
        BlockPos best = null;
        boolean dungeon = false;
        for (var source : target.sources()) {
            if (source.kind() == Kind.BEDROCK && table != null) names.add(source.name());
            if (source.kind() == Kind.DUNGEON_BEDROCK) dungeon = true;
            if (source.kind() == Kind.COLTAN_BEDROCK) {
                var p = SpecialOreDeposits.coltanCenter(seed);
                int floor = summary.specialDeposits().get(source.kind()).min();
                best = closer(best, new BlockPos((p.x() & ~15) + 8, floor, (p.z() & ~15) + 8), area, checked);
            }
        }
        if (!names.isEmpty()) best = naturalBedrock(seed, dim, summary, area, checked, table, names, best);
        return dungeon ? dungeonMine(level, target, area, checked, best) : best;
    }

    private static BlockPos naturalBedrock(
            long seed,
            String dim,
            OreGenerationSummary summary,
            Area area,
            Set<Long> checked,
            OreGenerationSummary.BedrockTable table,
            List<String> names,
            BlockPos best) {
        long salted = BedrockDepositLayout.dimensionSeed(seed, dim);
        var origin = new ChunkPos(area.origin());
        for (var offset : BlockPos.spiralAround(BlockPos.ZERO, area.radius(), Direction.EAST, Direction.SOUTH)) {
            int ring = Math.max(Math.abs(offset.getX()), Math.abs(offset.getZ()));
            int lowerBound = Math.max(0, ring * 16 - 8);
            if (best != null && horizontalDistance(best.getX(), best.getZ(), area) < (long) lowerBound * lowerBound)
                break;
            int cx = origin.x + offset.getX(), cz = origin.z + offset.getZ();
            if (checked.contains(ChunkPos.asLong(cx, cz))) continue;
            for (String name : names) {
                if (BedrockDepositLayout.hits(
                        salted, cx, cz, name, table.divisors().get(name), summary.bedrockDensity())) {
                    best = closer(best, new BlockPos((cx << 4) + 8, table.floor(), (cz << 4) + 8), area, checked);
                    break;
                }
            }
        }
        return best;
    }

    /** Structure placement, room layout and ore selection can all be sampled without requesting a chunk. */
    private static BlockPos dungeonMine(ServerLevel level, Target target, Area area, Set<Long> checked, BlockPos best) {
        var state = level.getChunkSource().getGeneratorState();
        var biomeSource = level.getChunkSource().getGenerator().getBiomeSource();
        var sampler = level.getChunkSource().randomState().sampler();
        var settings = GTDungeonLayout.settings();
        var origin = new ChunkPos(area.origin());
        int reach = area.radius() + settings.half();
        for (var holder : state.possibleStructureSets()) {
            var set = holder.value();
            var dungeons = set.structures().stream()
                    .map(entry -> entry.structure().value())
                    .filter(GTDungeonStructure.class::isInstance)
                    .toList();
            if (dungeons.isEmpty()) continue;
            var placement = set.placement();
            int step = placement instanceof GTDungeonPlacement
                    ? settings.period()
                    : placement instanceof RandomSpreadStructurePlacement spread ? spread.spacing() : 1;
            int rx = Math.floorDiv(origin.x, step), rz = Math.floorDiv(origin.z, step);
            for (var offset :
                    BlockPos.spiralAround(BlockPos.ZERO, (reach + step - 1) / step, Direction.EAST, Direction.SOUTH)) {
                int ring = Math.max(Math.abs(offset.getX()), Math.abs(offset.getZ()));
                long minDistance = Math.max(0, (ring - 1) * step - settings.half()) * 16L;
                if (best != null && minDistance * minDistance > horizontalDistance(best.getX(), best.getZ(), area))
                    break;
                int cx = (rx + offset.getX()) * step, cz = (rz + offset.getZ()) * step;
                var anchor = placement instanceof RandomSpreadStructurePlacement spread
                        ? spread.getPotentialStructureChunk(level.getSeed(), cx, cz)
                        : new ChunkPos(cx, cz);
                if (!GTDungeonLayout.passesAnchorClearance(anchor)) continue;
                long seed = GTDungeonLayout.seedFor(level.getSeed(), anchor);
                if (!GTDungeonLayout.passesProbability(seed) || !placement.isStructureChunk(state, anchor.x, anchor.z))
                    continue;
                var biome = biomeSource.getNoiseBiome(
                        anchor.getMiddleBlockX() >> 2,
                        level.getMinBuildHeight() >> 2,
                        anchor.getMiddleBlockZ() >> 2,
                        sampler);
                if (dungeons.stream().noneMatch(structure -> structure.biomes().contains(biome))) continue;
                var mine = GTDungeonGenerator.plannedBedrock(level, anchor, seed, target.material());
                if (mine != null) best = closer(best, mine, area, checked);
            }
        }
        return best;
    }

    private record Site(
            Center center,
            RegionalPlan plan,
            int regionX,
            int regionZ,
            long minPossibleDistance,
            long centerDistance) {}

    static Set<String> targetVeinIds(Target target) {
        var types = new HashSet<String>();
        if (target.veinId() != null) {
            types.add(target.veinId());
        } else {
            for (var source : target.sources()) if (source.kind() == Kind.VEIN) types.add(source.name());
        }
        return types;
    }

    static boolean matchesSample(Target target, OreVeinLayout.Column column, int y, OreVeinLayout.Sample ore) {
        return ore != null && (target.material() == null || column.material(y, ore) == target.material());
    }

    private static Result vein(
            ServerLevel level, String dim, OreGenerationSummary summary, Target target, Area area, Set<Long> checked) {
        var types = targetVeinIds(target);
        if (types.isEmpty()) return null;
        var dimension = summary.dimensions().get(dim);
        if (dimension == null || !dimension.veins()) return null;
        var terrain = dimension.heights();
        var catalog = OreSourceCatalog.current();
        var regions = catalog.regionalPlans(dim);
        var veins = catalog.veins(dim);
        var veinSettings = GregTechConfig.oreVeins();
        long seed = level.getSeed();
        int reach = OreVeinLayout.MAX_REACH;
        var sites = new ArrayList<Site>();
        boolean stratified = OreVeinLayout.usesStratifiedLayout(dim);
        if (stratified) {
            var matching = veins.stream().filter(v -> types.contains(v.name())).toList();
            for (var center : OreVeinLayout.stratifiedCentersInArea(
                    seed, dim, matching, veinSettings, area.minX(), area.minZ(), area.maxX(), area.maxZ())) {
                addSite(sites, center, null, 0, 0, types, area, reach);
            }
        } else {
            for (var plan : regions) {
                int side = OreVeinLayout.CELL_SIZE * plan.cells();
                for (int rx = Math.floorDiv(area.minX() - reach, side);
                        rx <= Math.floorDiv(area.maxX() + reach, side);
                        rx++) {
                    for (int rz = Math.floorDiv(area.minZ() - reach, side);
                            rz <= Math.floorDiv(area.maxZ() + reach, side);
                            rz++) {
                        for (var center : plan.centers(seed, rx, rz))
                            addSite(sites, center, plan, rx, rz, types, area, reach);
                    }
                }
            }
        }
        sites.sort(Comparator.comparingLong(Site::minPossibleDistance).thenComparingLong(Site::centerDistance));
        Result best = null;
        long bestDistance = Long.MAX_VALUE;
        for (var site : sites) {
            if (best != null && site.minPossibleDistance() >= bestDistance) break;
            var center = site.center();
            var body = stratified
                    ? VeinTerrain.fitStratified(
                            level, level.getChunkSource().getGenerator(), center, terrain, veinSettings)
                    : VeinTerrain.region(level, site.plan(), terrain, veinSettings, site.regionX(), site.regionZ())
                            .body(level, level.getChunkSource().getGenerator(), center);
            if (body == null) continue;
            BlockPos candidate = veinOre(level, body, target, area, checked, bestDistance);
            if (candidate == null) continue;
            long distance = horizontalDistance(candidate.getX(), candidate.getZ(), area);
            if (distance < bestDistance) {
                best = new Result(
                        candidate,
                        new WorldgenLocate.VeinHit(
                                body.center().vein().name(),
                                body.isLayer(),
                                body.center().scale()));
                bestDistance = distance;
            }
        }
        return best;
    }

    @FunctionalInterface
    interface ColumnHostFilter {
        IntPredicate forColumn(int x, int z);
    }

    private static BlockPos veinOre(
            ServerLevel level,
            OreVeinLayout.Body body,
            Target target,
            Area area,
            Set<Long> checked,
            long bestDistance) {
        boolean wholeRockLayer = body.isLayer();
        var intrusion = body.isIntrusive() ? GTOreBlockResolver.resolveIntrusionStone(body.intrusionHost()) : null;
        return veinOre(body, target, area, checked, bestDistance, (x, z) -> {
            NoiseColumn terrain = terrain(level, x, z);
            return y -> {
                var host = terrain.getBlock(y);
                return wholeRockLayer
                        ? GTOreBlockResolver.isNaturalIntrusionTarget(host)
                        : intrusion != null
                                ? GTOreBlockResolver.canHostIntrusiveOre(host, intrusion)
                                : GTOreBlockResolver.oreHost(host) != null;
            };
        });
    }

    static BlockPos veinOre(
            OreVeinLayout.Body body,
            Target target,
            Area area,
            Set<Long> checked,
            long bestDistance,
            ColumnHostFilter hostFilter) {
        var center = body.center();
        int bodyMinX = body.isLayer() ? Math.min(body.minBlockX(), center.x() - 1) : center.x() - body.radius();
        int bodyMaxX = body.isLayer() ? Math.max(body.maxBlockX(), center.x() + 1) : center.x() + body.radius();
        int bodyMinZ = body.isLayer() ? Math.min(body.minBlockZ(), center.z() - 1) : center.z() - body.radius();
        int bodyMaxZ = body.isLayer() ? Math.max(body.maxBlockZ(), center.z() + 1) : center.z() + body.radius();
        int minX = Math.max(bodyMinX, area.minX());
        int maxX = Math.min(bodyMaxX, area.maxX());
        int minZ = Math.max(bodyMinZ, area.minZ());
        int maxZ = Math.min(bodyMaxZ, area.maxZ());
        if (minX > maxX || minZ > maxZ) return null;

        int originX = area.origin().getX();
        int originY = area.origin().getY();
        int originZ = area.origin().getZ();
        int anchorX = Mth.clamp(originX, minX, maxX);
        int anchorZ = Mth.clamp(originZ, minZ, maxZ);
        long dx0 = Math.abs((long) anchorX - originX);
        long dz0 = Math.abs((long) anchorZ - originZ);
        if (dx0 * dx0 + dz0 * dz0 >= bestDistance) return null;

        int maxRing = Math.max(Math.max(anchorX - minX, maxX - anchorX), Math.max(anchorZ - minZ, maxZ - anchorZ));
        BlockPos best = null;
        long limit = bestDistance;
        for (int ring = 0; ring <= maxRing; ring++) {
            long ringMinX = (dx0 + ring) * (dx0 + ring) + dz0 * dz0;
            long ringMinZ = dx0 * dx0 + (dz0 + ring) * (dz0 + ring);
            if (Math.min(ringMinX, ringMinZ) >= limit) break;
            if (ring == 0) {
                BlockPos hit = veinOreColumn(body, target, area, checked, hostFilter, anchorX, anchorZ, originY, limit);
                if (hit != null) {
                    best = hit;
                    limit = horizontalDistance(hit.getX(), hit.getZ(), area);
                }
                continue;
            }
            int xLo = Math.max(minX, anchorX - ring);
            int xHi = Math.min(maxX, anchorX + ring);
            for (int side = -1; side <= 1; side += 2) {
                int z = anchorZ + side * ring;
                if (z < minZ || z > maxZ) continue;
                for (int x = xLo; x <= xHi; x++) {
                    BlockPos hit = veinOreColumn(body, target, area, checked, hostFilter, x, z, originY, limit);
                    if (hit != null) {
                        best = hit;
                        limit = horizontalDistance(hit.getX(), hit.getZ(), area);
                    }
                }
            }
            int innerZLo = Math.max(minZ, anchorZ - ring + 1);
            int innerZHi = Math.min(maxZ, anchorZ + ring - 1);
            for (int side = -1; side <= 1; side += 2) {
                int x = anchorX + side * ring;
                if (x < minX || x > maxX) continue;
                for (int z = innerZLo; z <= innerZHi; z++) {
                    BlockPos hit = veinOreColumn(body, target, area, checked, hostFilter, x, z, originY, limit);
                    if (hit != null) {
                        best = hit;
                        limit = horizontalDistance(hit.getX(), hit.getZ(), area);
                    }
                }
            }
        }
        return best;
    }

    private static BlockPos veinOreColumn(
            OreVeinLayout.Body body,
            Target target,
            Area area,
            Set<Long> checked,
            ColumnHostFilter hostFilter,
            int x,
            int z,
            int originY,
            long limit) {
        if (horizontalDistance(x, z, area) >= limit || checked.contains(ChunkPos.asLong(x >> 4, z >> 4))) {
            return null;
        }
        var column = body.column(x, z);
        if (column == null) return null;
        IntPredicate hostable = null;
        int minY = body.minY();
        int maxY = body.maxY();
        int startY = Mth.clamp(originY, minY, maxY);
        int maxDy = Math.max(startY - minY, maxY - startY);
        for (int dy = 0; dy <= maxDy; dy++) {
            int up = startY + dy;
            if (up <= maxY) {
                var ore = column.sample(up);
                if (matchesSample(target, column, up, ore)) {
                    if (hostable == null) hostable = hostFilter.forColumn(x, z);
                    if (hostable.test(up)) return new BlockPos(x, up, z);
                }
            }
            if (dy > 0) {
                int down = startY - dy;
                if (down >= minY) {
                    var ore = column.sample(down);
                    if (matchesSample(target, column, down, ore)) {
                        if (hostable == null) hostable = hostFilter.forColumn(x, z);
                        if (hostable.test(down)) return new BlockPos(x, down, z);
                    }
                }
            }
        }
        return null;
    }

    private static boolean acceptsOre(ServerLevel level, int x, int y, int z) {
        return GTOreBlockResolver.oreHost(terrain(level, x, z).getBlock(y)) != null;
    }

    private static NoiseColumn terrain(ServerLevel level, int x, int z) {
        var source = level.getChunkSource();
        return source.getGenerator().getBaseColumn(x, z, level, source.randomState());
    }

    private static void addSite(
            List<Site> sites,
            Center center,
            RegionalPlan plan,
            int rx,
            int rz,
            Set<String> types,
            Area area,
            int reach) {
        if (center == null || !types.contains(center.vein().name())) return;
        int minX, maxX, minZ, maxZ;
        if (plan == null) {
            minX = center.x() - reach;
            maxX = center.x() + reach;
            minZ = center.z() - reach;
            maxZ = center.z() + reach;
            if (maxX < area.minX() || minX > area.maxX() || maxZ < area.minZ() || minZ > area.maxZ()) return;
        } else {
            int side = plan.cells() * OreVeinLayout.CELL_SIZE;
            int boxMinX = rx * side;
            int boxMinZ = rz * side;
            int boxMaxX = boxMinX + side - 1;
            int boxMaxZ = boxMinZ + side - 1;
            minX = boxMinX - reach;
            maxX = boxMaxX + reach;
            minZ = boxMinZ - reach;
            maxZ = boxMaxZ + reach;
        }
        int nearX = Mth.clamp(area.origin().getX(), minX, maxX);
        int nearZ = Mth.clamp(area.origin().getZ(), minZ, maxZ);
        long minPossible = horizontalDistance(nearX, nearZ, area);
        long centerDist = horizontalDistance(center.x(), center.z(), area);
        sites.add(new Site(center, plan, rx, rz, minPossible, centerDist));
    }

    private static BlockPos sample(
            ServerLevel level, OreGenerationSummary summary, Target target, Area area, Set<Long> checked) {
        String dimension = level.dimension().location().toString();
        var active = summary.dimensions().get(dimension);
        if (active == null || !active.smallOres()) return null;
        var smallOres = OreSourceCatalog.current().smallOres(dimension).stream()
                .filter(ore -> ore.material().resolve() == target.material())
                .toList();
        if (smallOres.isEmpty()) return null;
        var center = new ChunkPos(area.origin());
        // Sample every nearby chunk, then spread the remaining columns across the requested radius.
        int farStep = Math.max(1, (area.radius() + 31) / 32);
        for (int pass = 0; pass < 2; pass++) {
            int step = pass == 0 ? 1 : farStep;
            int rings = pass == 0 ? Math.min(area.radius(), 8) : area.radius() / step;
            BlockPos best = null;
            long bestDistance = Long.MAX_VALUE;
            for (var offset : BlockPos.spiralAround(BlockPos.ZERO, rings, Direction.EAST, Direction.SOUTH)) {
                int dx = offset.getX() * step, dz = offset.getZ() * step;
                if (pass == 1 && Math.max(Math.abs(dx), Math.abs(dz)) <= 8) continue;
                if (pass == 0 && best != null) {
                    int ring = Math.max(Math.abs(offset.getX()), Math.abs(offset.getZ()));
                    long minRingDist = Math.max(0L, ring * 16L - 16L);
                    if (minRingDist * minRingDist >= bestDistance) break;
                }
                int cx = center.x + dx, cz = center.z + dz;
                if (checked.contains(ChunkPos.asLong(cx, cz))) continue;
                int x = Mth.clamp((cx << 4) + 8, area.minX(), area.maxX());
                int z = Mth.clamp((cz << 4) + 8, area.minZ(), area.maxZ());
                if ((x >> 4) != cx || (z >> 4) != cz || !area.contains(x, z)) continue;
                if (pass == 0 && horizontalDistance(new ChunkPos(cx, cz), area) >= bestDistance) continue;
                for (var ore : smallOres) {
                    if (pass == 0) {
                        var bestInChunk = new BlockPos.MutableBlockPos();
                        long[] limit = {bestDistance};
                        if (ore.scatter(
                                level.getSeed(),
                                dimension,
                                cx << 4,
                                cz << 4,
                                active.heights(),
                                (bx, y, bz, material, small) -> {
                                    if (!area.contains(bx, bz)) return false;
                                    long dist = horizontalDistance(bx, bz, area);
                                    if (dist >= limit[0] || !acceptsOre(level, bx, y, bz)) return false;
                                    limit[0] = dist;
                                    bestInChunk.set(bx, y, bz);
                                    return true;
                                })) {
                            best = bestInChunk.immutable();
                            bestDistance = limit[0];
                        }
                    } else {
                        var found = new BlockPos.MutableBlockPos();
                        if (ore.scatter(
                                level.getSeed(),
                                dimension,
                                cx << 4,
                                cz << 4,
                                active.heights(),
                                (bx, y, bz, material, small) -> {
                                    if (!area.contains(bx, bz) || !acceptsOre(level, bx, y, bz)) return false;
                                    found.set(bx, y, bz);
                                    return true;
                                })) return found.immutable();
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static BlockPos closer(BlockPos best, BlockPos pos, Area area, Set<Long> checked) {
        if (!area.contains(pos.getX(), pos.getZ()) || checked.contains(new ChunkPos(pos).toLong())) return best;
        return best == null
                        || horizontalDistance(pos.getX(), pos.getZ(), area)
                                < horizontalDistance(best.getX(), best.getZ(), area)
                ? pos
                : best;
    }

    private static long horizontalDistance(int x, int z, Area area) {
        return new ColtanCenter(area.origin().getX(), area.origin().getZ()).distanceSquaredTo(x, z);
    }
}
