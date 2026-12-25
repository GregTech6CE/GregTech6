package gregtech.content.worldgen;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.OreBlock;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.mod.GregTechIdentity;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Locates known blocks or prospects unexplored terrain without requesting chunk generation. */
final class WorldgenLocate {
    private static final int DEFAULT_RADIUS = 256;
    private static final int MAX_RADIUS = 512;
    private static final String MOD_PREFIX = GregTechIdentity.MOD_ID + ":";
    private static final Set<MinecraftServer> SEARCHING = ConcurrentHashMap.newKeySet();

    enum Kind {
        ORE("ore", "material"),
        VEIN("vein", "vein_id"),
        VEIN_ORE("vein_ore", "material"),
        BEDROCK_ORE("bedrock_ore", "material");

        final String literal;
        final String argName;

        Kind(String literal, String argName) {
            this.literal = literal;
            this.argName = argName;
        }

        boolean scansLoadedChunks() {
            return this == ORE || this == BEDROCK_ORE;
        }

        boolean veinsOnly() {
            return this == VEIN || this == VEIN_ORE;
        }
    }

    record Target(
            Kind kind,
            String name,
            Set<Block> blocks,
            List<OreSourceCatalog.Source> sources,
            GTMaterial material,
            String veinId)
            implements Predicate<BlockState> {
        @Override
        public boolean test(BlockState state) {
            if (material == null) return false;
            if ((kind == Kind.BEDROCK_ORE) != OreBlock.isBedrockOre(state)) return false;
            GTMaterial ore = GTOreBlockResolver.oreMaterialOf(state.getBlock());
            return (ore != null && ore.resolve() == material) || blocks.contains(state.getBlock());
        }
    }

    record Area(BlockPos origin, int radius, int minX, int maxX, int minZ, int maxZ) {
        static Area around(ServerLevel level, BlockPos pos, int radius) {
            var border = level.getWorldBorder();
            var center = new ChunkPos(pos);
            return new Area(
                    pos,
                    radius,
                    Math.max((center.x - radius) << 4, (int) Math.ceil(border.getMinX())),
                    Math.min(((center.x + radius) << 4) + 15, (int) Math.ceil(border.getMaxX()) - 1),
                    Math.max((center.z - radius) << 4, (int) Math.ceil(border.getMinZ())),
                    Math.min(((center.z + radius) << 4) + 15, (int) Math.ceil(border.getMaxZ()) - 1));
        }

        boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    record VeinHit(String veinId, boolean layer, OreVeinLayout.Scale scale) {
        String tierKey() {
            return layer ? "layer" : scale.name().toLowerCase(Locale.ROOT);
        }
    }

    record Hit(BlockPos pos, String type, VeinHit vein) {
        Hit(BlockPos pos, String type) {
            this(pos, type, null);
        }
    }

    private WorldgenLocate() {}

    static LiteralArgumentBuilder<CommandSourceStack> command(String literalName) {
        var locate = literal(literalName).requires(source -> source.hasPermission(2));
        for (var kind : Kind.values()) {
            var radius = argument("radius_chunks", IntegerArgumentType.integer(1, MAX_RADIUS))
                    .suggests((context, builder) ->
                            SharedSuggestionProvider.suggest(List.of("32", "64", "128", "256", "512"), builder))
                    .executes(ctx -> search(ctx, kind, IntegerArgumentType.getInteger(ctx, "radius_chunks")));
            if (kind == Kind.VEIN) {
                locate.then(literal(kind.literal)
                        .then(argument(kind.argName, VeinIdArgument.veinId())
                                .suggests((ctx, builder) ->
                                        suggestVeinIds(names(ctx.getSource().getLevel(), kind), builder))
                                .executes(ctx -> search(ctx, kind, DEFAULT_RADIUS))
                                .then(radius)));
            } else {
                locate.then(literal(kind.literal)
                        .then(argument(kind.argName, StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        names(ctx.getSource().getLevel(), kind), builder))
                                .executes(ctx -> search(ctx, kind, DEFAULT_RADIUS))
                                .then(radius)));
            }
        }
        return locate;
    }

    static CompletableFuture<Suggestions> suggestVeinIds(Set<String> veinIds, SuggestionsBuilder builder) {
        String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);
        if (remaining.contains(":")) {
            if (remaining.startsWith(MOD_PREFIX)) {
                String path = remaining.substring(MOD_PREFIX.length());
                for (String id : veinIds) {
                    if (SharedSuggestionProvider.matchesSubStr(path, id.toLowerCase(Locale.ROOT))) {
                        builder.suggest(MOD_PREFIX + id);
                    }
                }
            }
            return builder.buildFuture();
        }
        return SharedSuggestionProvider.suggest(veinIds, builder);
    }

    static String normalizeVeinQuery(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) return null;
        int colon = trimmed.indexOf(':');
        if (colon < 0) return trimmed;
        String namespace = trimmed.substring(0, colon);
        String path = trimmed.substring(colon + 1);
        if (!GregTechIdentity.MOD_ID.equals(namespace) || path.isEmpty() || path.contains(":")) return null;
        return path;
    }

    private static boolean bedrock(OreSourceCatalog.Kind kind) {
        return kind == OreSourceCatalog.Kind.BEDROCK
                || kind == OreSourceCatalog.Kind.COLTAN_BEDROCK
                || kind == OreSourceCatalog.Kind.DUNGEON_BEDROCK;
    }

    private static boolean active(
            OreSourceCatalog.Source source, Kind kind, String dimension, OreGenerationSummary summary) {
        if (!source.dimension().equals(dimension) || !summary.includes(source)) return false;
        return switch (kind) {
            case BEDROCK_ORE -> bedrock(source.kind());
            case VEIN, VEIN_ORE -> source.kind() == OreSourceCatalog.Kind.VEIN;
            case ORE -> !bedrock(source.kind());
        };
    }

    private static Set<String> names(ServerLevel level, Kind kind) {
        return names(
                level.dimension().location().toString(),
                kind,
                OreGenerationSummary.capture(level.getServer()),
                OreSourceCatalog.current());
    }

    static Set<String> names(String dimension, Kind kind, OreGenerationSummary summary, OreSourceCatalog catalog) {
        var result = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        if (kind == Kind.VEIN) {
            for (var vein : catalog.veins(dimension)) {
                if (summary.includesVein(dimension, vein)) result.add(vein.name());
            }
            return result;
        }
        for (var material : catalog.materialsWithSources())
            if (catalog.sources(material).stream().anyMatch(source -> active(source, kind, dimension, summary)))
                result.add(material.getName());
        return result;
    }

    private static Target target(ServerLevel level, Kind kind, String query, OreGenerationSummary summary) {
        return target(level.dimension().location().toString(), kind, query, summary, OreSourceCatalog.current());
    }

    static Target target(
            String dimension, Kind kind, String query, OreGenerationSummary summary, OreSourceCatalog catalog) {
        if (kind == Kind.VEIN) {
            String normalized = normalizeVeinQuery(query);
            if (normalized == null) return null;
            for (var vein : catalog.veins(dimension)) {
                if (vein.name().equalsIgnoreCase(normalized) && summary.includesVein(dimension, vein)) {
                    return new Target(kind, vein.name(), Set.of(), List.of(), null, vein.name());
                }
            }
            return null;
        }
        var blocks = new HashSet<Block>();
        for (var material : catalog.materialsWithSources()) {
            if (!material.getName().equalsIgnoreCase(query)) continue;
            var sources = catalog.sources(material).stream()
                    .filter(source -> active(source, kind, dimension, summary))
                    .toList();
            if (sources.isEmpty()) return null;
            if (kind.scansLoadedChunks()) {
                for (var source : sources) {
                    if (source.blockId().isEmpty()) continue;
                    var id = source.blockId();
                    var block = Mc.block(id.contains(":") ? Mc.parseId(id) : Mc.gregtechId(id));
                    if (block != null && block != Blocks.AIR) blocks.add(block);
                }
            }
            return new Target(kind, material.getName(), blocks, sources, material.resolve(), null);
        }
        return null;
    }

    private static int search(CommandContext<CommandSourceStack> ctx, Kind kind, int radius) {
        var source = ctx.getSource();
        var level = source.getLevel();
        var server = level.getServer();
        String query = kind == Kind.VEIN
                ? VeinIdArgument.getVeinId(ctx, kind.argName)
                : StringArgumentType.getString(ctx, kind.argName);
        var summary = OreGenerationSummary.capture(server);
        var target = target(level, kind, query, summary);
        if (target == null) {
            source.sendFailure(
                    unknownMessage(kind, query, level.dimension().location().toString()));
            return 0;
        }
        if (!SEARCHING.add(server)) {
            source.sendFailure(message("busy"));
            return 0;
        }
        var area = Area.around(level, BlockPos.containing(source.getPosition()), radius);
        var checked = new HashSet<Long>();
        try {
            if (kind.scansLoadedChunks()) {
                var local = loaded(level, area, target, checked);
                if (local != null) {
                    SEARCHING.remove(server);
                    report(source, target, area.origin(), new Hit(local, "block"));
                    return 1;
                }
            }
            source.sendSuccess(
                    () -> message("searching", displayName(target), radius).withStyle(ChatFormatting.GRAY), false);
            CompletableFuture.supplyAsync(
                            () -> {
                                var result = WorldgenProspecting.find(level, summary, target, area, checked);
                                return result == null
                                        ? new Hit(null, "missing")
                                        : new Hit(result.pos(), "planned", result.vein());
                            },
                            Util.backgroundExecutor())
                    .whenComplete((result, error) -> {
                        SEARCHING.remove(server);
                        if (!server.isRunning()) return;
                        server.execute(() -> {
                            if (error != null) {
                                Mc.logger()
                                        .warn(
                                                "Could not locate {} in {}",
                                                target.name(),
                                                level.dimension().location(),
                                                error);
                                source.sendFailure(message("error"));
                            } else if (result.pos() == null) {
                                source.sendFailure(missingMessage(target, radius));
                            } else {
                                report(source, target, area.origin(), result);
                            }
                        });
                    });
        } catch (RuntimeException ex) {
            SEARCHING.remove(server);
            throw ex;
        }
        return 1;
    }

    private static BlockPos loaded(ServerLevel level, Area area, Target target, Set<Long> checked) {
        var origin = area.origin();
        var center = new ChunkPos(origin);
        int reach = Math.min(area.radius(), 3);
        var cursor = new BlockPos.MutableBlockPos();
        BlockPos best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (var offset : BlockPos.spiralAround(BlockPos.ZERO, reach, Direction.EAST, Direction.SOUTH)) {
            int cx = center.x + offset.getX(), cz = center.z + offset.getZ();
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            checked.add(chunk.getPos().toLong());
            int minX = cx << 4, minZ = cz << 4;
            int nearX = Mth.clamp(origin.getX(), minX, minX + 15);
            int nearZ = Mth.clamp(origin.getZ(), minZ, minZ + 15);
            var sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) {
                int baseY = level.getSectionYFromSectionIndex(i) << 4;
                int nearY = Mth.clamp(origin.getY(), baseY, baseY + 15);
                if (origin.distToLowCornerSqr(nearX, nearY, nearZ) >= distance) continue;
                var section = sections[i];
                if (section.hasOnlyAir() || !section.maybeHas(target)) continue;
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            cursor.set(minX + x, baseY + y, minZ + z);
                            double next = cursor.distSqr(origin);
                            if (next >= distance
                                    || !area.contains(cursor.getX(), cursor.getZ())
                                    || !target.test(section.getBlockState(x, y, z))) continue;
                            best = cursor.immutable();
                            distance = next;
                            if (distance == 0) return best;
                        }
                    }
                }
            }
        }
        return best;
    }

    private static MutableComponent message(String suffix, Object... args) {
        return Component.translatable("commands.gt6ce.worldgen.locate." + suffix, args);
    }

    static MutableComponent veinDisplayName(String veinId) {
        return Component.translatableWithFallback("gt6ce.jei.vein." + veinId, veinId);
    }

    static Component displayName(Target target) {
        if (target.kind() == Kind.VEIN) {
            return veinDisplayName(target.veinId());
        }
        return target.material() != null
                ? MaterialPresentation.name(target.material())
                : Component.literal(target.name());
    }

    static Component unknownMessage(Kind kind, String query, String dimension) {
        return message(kind == Kind.VEIN ? "unknown_vein" : "unknown", query, dimension);
    }

    static Component missingMessage(Target target, int radius) {
        return message(target.kind().veinsOnly() ? "missing_vein" : "missing", displayName(target), radius);
    }

    static MutableComponent detailMessage(Hit hit) {
        return detailMessage(hit, false);
    }

    private static MutableComponent detailMessage(Hit hit, boolean withHover) {
        if ("block".equals(hit.type())) {
            return message("detail.block").withStyle(ChatFormatting.GRAY);
        }
        MutableComponent detail;
        if (hit.vein() != null) {
            var vein = hit.vein();
            var veinName = veinDisplayName(vein.veinId()).withStyle(ChatFormatting.WHITE);
            if (withHover) {
                veinName = veinName.withStyle(style -> style.withHoverEvent(
                        new HoverEvent(HoverEvent.Action.SHOW_TEXT, message("vein_id_tooltip", vein.veinId()))));
            }
            detail = vein.layer()
                    ? message("detail.planned_layer", veinName)
                    : message("detail.planned_vein", message("tier." + vein.tierKey()), veinName);
        } else {
            detail = message("detail.planned");
        }
        detail = detail.withStyle(ChatFormatting.GRAY);
        if (withHover) {
            detail = detail.withStyle(style ->
                    style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, message("candidate_tooltip"))));
        }
        return detail;
    }

    static Component hitMessage(Target target, BlockPos origin, Hit hit, Component coordinates) {
        return hitMessage(target, origin, hit, coordinates, false);
    }

    private static Component hitMessage(
            Target target, BlockPos origin, Hit hit, Component coordinates, boolean withHover) {
        int distance =
                Mth.floor(Math.hypot(hit.pos().getX() - origin.getX(), hit.pos().getZ() - origin.getZ()));
        var name = displayName(target).copy().withStyle(ChatFormatting.GOLD);
        if (withHover && target.kind() == Kind.VEIN) {
            name = name.withStyle(style -> style.withHoverEvent(
                    new HoverEvent(HoverEvent.Action.SHOW_TEXT, message("vein_id_tooltip", target.veinId()))));
        }
        var headline = message("result", name, coordinates, distance);
        return headline.append(Component.literal("\n")).append(detailMessage(hit, withHover));
    }

    private static void report(CommandSourceStack source, Target target, BlockPos origin, Hit hit) {
        var pos = hit.pos();
        String tpArgs = "%d %d %d".formatted(pos.getX(), pos.getY(), pos.getZ());
        var coordinates = ComponentUtils.wrapInSquareBrackets(
                        Component.translatable("chat.coordinates", pos.getX(), pos.getY(), pos.getZ()))
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + tpArgs))
                        .withHoverEvent(new HoverEvent(
                                HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.coordinates.tooltip"))));
        source.sendSuccess(() -> hitMessage(target, origin, hit, coordinates, true), false);
    }
}
