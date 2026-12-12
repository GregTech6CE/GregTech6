package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import gregtech.GregTechConfig;
import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.api.mod.ModData;
import gregtech.content.material.Materials;
import gregtech.content.worldgen.GTBedrockOres.BedrockOre;
import gregtech.content.worldgen.GTBedrockOres.Depth;
import gregtech.content.worldgen.GTOreVeins.DepositKind;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.OreGenerationSummary.Dimension;
import gregtech.content.worldgen.OreSourceCatalog.Geology;
import gregtech.content.worldgen.OreSourceCatalog.Kind;
import gregtech.content.worldgen.dungeon.DungeonLayoutRules;
import gregtech.content.worldgen.dungeon.GTDungeonChunkRoomMiningBedrock;
import gregtech.content.worldgen.dungeon.GTDungeonLayout;
import gregtech.content.worldgen.dungeon.GTDungeonSharedState;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.network.PacketSyncOreGeneration;
import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for per-dimension vein/bedrock config, addon bedrock API wiring, and dungeon mine planning. */
class WorldgenConfigAndBedrockTest {
    @BeforeAll
    static void initMaterials() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM already bound loader presence.
        }
        gregtech.content.data.MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    @Test
    void veinPerDimensionToggleGatesOnlyVeinsWhileKeepingSmallOres() {
        assertTrue(GregTechConfig.Rule.VEINS_ENABLED.enabled());
        assertTrue(GregTechConfig.Rule.ROCK_POCKETS_ENABLED.enabled());
        assertTrue(GregTechConfig.Rule.DISABLE_VANILLA_ORES.enabled());
        assertFalse(GregTechConfig.Rule.DISABLE_VANILLA_DECORATIVE_STONE.enabled());
        assertTrue(GregTechConfig.disabledVeinDimensions().isEmpty());
        assertTrue(GregTechConfig.disabledBedrockDimensions().isEmpty());

        assertFalse(GregTechConfig.veinsEnabledIn(false, true, List.of(), OreVeinDeclaration.OVERWORLD));
        assertFalse(GregTechConfig.veinsEnabledIn(true, false, List.of(), OreVeinDeclaration.OVERWORLD));
        assertFalse(GregTechConfig.veinsEnabledIn(
                true, true, List.of(" Minecraft:Overworld "), OreVeinDeclaration.OVERWORLD));
        assertTrue(GregTechConfig.veinsEnabledIn(true, true, List.of("minecraft:overworld"), OreVeinDeclaration.END));
        assertFalse(GregTechConfig.veinsEnabledIn(true, true, List.of("*"), OreVeinDeclaration.END));

        var overworldWithoutVeins = new Dimension(new HeightRange(-64, 319), false, true);
        var summary = new OreGenerationSummary(
                Map.of(OreVeinDeclaration.OVERWORLD, overworldWithoutVeins), Map.of(), 0, Map.of());
        assertFalse(summary.includes(new OreSourceCatalog.Source(
                OreVeinDeclaration.OVERWORLD, Kind.VEIN, "iron", new HeightRange(-20, 40), "")));
        assertTrue(summary.includes(new OreSourceCatalog.Source(
                OreVeinDeclaration.OVERWORLD, Kind.SMALL_ORE, "small_iron", new HeightRange(-20, 40), "")));
    }

    @Test
    void oreGenerationSummaryRoundTripsOverProtocolV4WithDatapackPayload() {
        var original = new OreGenerationSummary(
                Map.of(
                        OreVeinDeclaration.OVERWORLD, new Dimension(new HeightRange(-64, 319), true, true),
                        OreVeinDeclaration.END, new Dimension(new HeightRange(0, 128), true, false)),
                Map.of(
                        OreVeinDeclaration.OVERWORLD,
                        new OreGenerationSummary.BedrockTable(-64, Map.of("iron", 2000, "gold_a", 8000))),
                100,
                Map.of(Kind.COLTAN_FIELD, new HeightRange(-16, 48)),
                135);
        var overridePatch = """
                {"veins":{"minecraft:overworld":{"lapis":[0,0,0,0]}}}""";
        var syncPayload = new WorldgenDatapackConfig.SyncPayload(Map.of(), List.of(overridePatch));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        PacketSyncOreGeneration.encode(new PacketSyncOreGeneration(original, syncPayload), buf);
        var decodedPacket = PacketSyncOreGeneration.decode(buf);
        assertEquals(original, decodedPacket.summary());
        assertEquals(syncPayload, decodedPacket.datapack());
        assertEquals(0, buf.readableBytes());

        assertTrue(OreSourceCatalog.current().veins(OreVeinDeclaration.OVERWORLD).stream()
                .anyMatch(v -> "lapis".equals(v.name())));
        try {
            decodedPacket.apply();
            assertEquals(syncPayload, WorldgenDatapackConfig.currentSyncPayload());
            assertTrue(
                    OreSourceCatalog.current().veins(OreVeinDeclaration.OVERWORLD).stream()
                            .noneMatch(v -> "lapis".equals(v.name())),
                    "Client apply() must install synced datapack overrides into OreSourceCatalog");
        } finally {
            OreGenerationSummary.acceptClientSummary(null);
            WorldgenDatapackConfig.resetToDefaults();
            OreSourceCatalog.reloadDatapack();
            GTBedrockOreDimensions.clearCache();
        }
    }

    @Test
    void bedrockDimensionsHonorConfigPriorityAndCustomAddonDimensions() {
        var catalog = OreSourceCatalog.withAdditions(
                Map.of(),
                Map.of(),
                Map.of(
                        "planets:mars",
                        List.of(new BedrockOre("adamantine", Materials.Adamantine, 8000, "planets:martian_lily"))));
        var overworldScope = new Dimension(new HeightRange(-64, 319), true, true);

        // 1. BEDROCK_ORES=false overrides everything.
        assertTrue(GTBedrockOreDimensions.resolve(
                        false,
                        100,
                        OreVeinDeclaration.OVERWORLD,
                        catalog,
                        Geology.WITH_VANILLA_ORES,
                        overworldScope,
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of("gold_a=100"))
                .ores()
                .isEmpty());
        // 2. DensityPercent=0 disables all natural bedrock ores.
        assertTrue(GTBedrockOreDimensions.resolve(
                        true,
                        0,
                        OreVeinDeclaration.OVERWORLD,
                        catalog,
                        Geology.WITH_VANILLA_ORES,
                        overworldScope,
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of())
                .ores()
                .isEmpty());
        // 3. DisabledDimensions disables only the targeted dimension.
        assertTrue(GTBedrockOreDimensions.resolve(
                        true,
                        100,
                        OreVeinDeclaration.NETHER,
                        catalog,
                        Geology.DISABLED,
                        null,
                        List.of("minecraft:the_nether"),
                        List.of(),
                        List.of(),
                        List.of())
                .ores()
                .isEmpty());
        // 4-6. DisabledOres, DisabledDepths, and deposit-over-material ChanceOverrides.
        var filtered = GTBedrockOreDimensions.resolve(
                true,
                120,
                OreVeinDeclaration.OVERWORLD,
                catalog,
                Geology.WITH_VANILLA_ORES,
                overworldScope,
                List.of("minecraft:the_nether"),
                List.of("gold_a", "coal"),
                List.of("shallow"),
                List.of("gold=20000", "gold_b=12000", "malformed"));
        assertEquals(120, filtered.density());
        assertTrue(filtered.ores().stream()
                .noneMatch(o -> o.name().equals("gold_a") || o.name().equals("coal")));
        assertTrue(filtered.ores().stream().noneMatch(o -> o.depth() == Depth.SHALLOW));
        var goldB = filtered.ores().stream()
                .filter(o -> o.name().equals("gold_b"))
                .findFirst()
                .orElseThrow();
        assertEquals(12000, goldB.chance());

        // Custom addon dimension uses declared chanceDivisor directly (no overworld depth scaling) and honors config.
        var mars = GTBedrockOreDimensions.resolve(
                true,
                100,
                "planets:mars",
                catalog,
                Geology.WITH_VANILLA_ORES,
                overworldScope,
                List.of(),
                List.of(),
                List.of(),
                List.of());
        assertEquals(1, mars.ores().size());
        assertEquals(Materials.Adamantine, mars.ores().get(0).material());
        assertEquals(8000, mars.ores().get(0).chance());
        assertEquals(Depth.NEUTRAL, mars.ores().get(0).depth());

        assertTrue(GTBedrockOreDimensions.resolve(
                        true,
                        100,
                        "planets:mars",
                        catalog,
                        Geology.DISABLED,
                        null,
                        List.of("planets:mars"),
                        List.of(),
                        List.of(),
                        List.of())
                .ores()
                .isEmpty());
        var marsOverride = GTBedrockOreDimensions.resolve(
                true,
                150,
                "planets:mars",
                catalog,
                Geology.DISABLED,
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of("adamantine=2500"));
        assertEquals(2500, marsOverride.ores().get(0).chance());

        assertEquals(
                ResourceLocation.parse("gt6ce:flower_orechid"),
                BedrockIndicatorPlacement.flowerBlockId("flower_orechid"));
        assertEquals(
                ResourceLocation.parse("planets:martian_lily"),
                BedrockIndicatorPlacement.flowerBlockId("planets:martian_lily"));
        assertNull(BedrockIndicatorPlacement.flowerBlockId(null));
    }

    @Test
    void dungeonBedrockMineRoomPlanningIsDeterministicAndRespectsConfigGate() {
        assertTrue(GTDungeonGenerator.miningBedrockEnabled(true, true));
        assertFalse(GTDungeonGenerator.miningBedrockEnabled(false, true));
        assertFalse(GTDungeonGenerator.miningBedrockEnabled(true, false));

        long worldSeed = 20260401L;
        ChunkPos anchor = new ChunkPos(27, 27);
        long foundSeed = 0L;
        ChunkPos mineChunk = null;
        GTMaterial expectedMaterial = null;
        for (long candidate = 1; candidate <= 500; candidate++) {
            var plan = GTDungeonLayout.plan(candidate);
            var layout = plan.cells();
            var shared = GTDungeonSharedState.create(layout, candidate, room -> true);
            int mineCount = 0;
            ChunkPos candidateChunk = null;
            for (int i = 1; i < layout.length - 1; i++) {
                for (int j = 1; j < layout[i].length - 1; j++) {
                    var cell = shared.cell(i, j);
                    if (cell != null && cell.chosenRoom() instanceof GTDungeonChunkRoomMiningBedrock) {
                        mineCount++;
                        candidateChunk = new ChunkPos(
                                DungeonLayoutRules.cellChunkX(anchor.x, layout.length, i),
                                DungeonLayoutRules.cellChunkZ(anchor.z, layout[i].length, j));
                    }
                }
            }
            assertTrue(mineCount <= 1, "At most one bedrock mine room per dungeon");
            if (mineCount == 1 && mineChunk == null) {
                foundSeed = candidate;
                mineChunk = candidateChunk;
                int y = GTDungeonLayout.y(-64, 320, OreVeinDeclaration.OVERWORLD, plan.offsetY());
                expectedMaterial = GTDungeonChunkRoomMiningBedrock.materialAt(
                        worldSeed, mineChunk.getMinBlockX(), y, mineChunk.getMinBlockZ());
                break;
            }
        }
        assertNotNull(mineChunk, "Expected at least one dungeon seed to schedule a bedrock mine room");
        assertTrue(SpecialOreDeposits.DUNGEON_ROLLS.contains(expectedMaterial));

        BlockPos planned = GTDungeonGenerator.plannedBedrock(
                worldSeed, -64, 320, OreVeinDeclaration.OVERWORLD, anchor, foundSeed, expectedMaterial, room -> true);
        assertEquals(new BlockPos(mineChunk.getMiddleBlockX(), -64, mineChunk.getMiddleBlockZ()), planned);
        assertNull(GTDungeonGenerator.plannedBedrock(
                worldSeed,
                -64,
                320,
                OreVeinDeclaration.OVERWORLD,
                anchor,
                foundSeed,
                expectedMaterial,
                room -> !(room instanceof GTDungeonChunkRoomMiningBedrock)));
        assertNull(GTDungeonGenerator.plannedBedrock(
                worldSeed, -64, 320, OreVeinDeclaration.OVERWORLD, anchor, foundSeed, Materials.Diamond, room -> true));
    }

    @Test
    void locateCommandTreeSupportsAllFourSubcommandsOnBothEntrypoints() {
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        dispatcher.register(
                Commands.literal("gt6ce").then(Commands.literal("worldgen").then(WorldgenLocate.command("locate"))));
        dispatcher.register(Commands.literal("locate").then(WorldgenLocate.command("gt6ce")));

        var gt6ceLocate =
                dispatcher.getRoot().getChild("gt6ce").getChild("worldgen").getChild("locate");
        var vanillaLocate = dispatcher.getRoot().getChild("locate").getChild("gt6ce");
        for (var root : List.of(gt6ceLocate, vanillaLocate)) {
            assertNotNull(root);
            assertEquals(
                    Set.of("ore", "vein", "vein_ore", "bedrock_ore"),
                    root.getChildren().stream()
                            .map(node -> node.getName())
                            .collect(java.util.stream.Collectors.toSet()));
            assertNotNull(root.getChild("vein").getChild("vein_id"));
            assertNotNull(root.getChild("vein").getChild("vein_id").getChild("radius_chunks"));
            assertNotNull(root.getChild("vein_ore").getChild("material"));
            assertNotNull(root.getChild("vein_ore").getChild("material").getChild("radius_chunks"));
        }

        var opSource = new CommandSourceStack(
                CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 2, "test", Component.empty(), null, null);
        var playerSource = new CommandSourceStack(
                CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 0, "player", Component.empty(), null, null);
        assertNull(dispatcher
                .parse("locate gt6ce vein galena_sphalerite", playerSource)
                .getContext()
                .getCommand());

        // Verify vein parses lowercase, uppercase, mixed-case, optional gt6ce: prefix (any case), and unknown
        // namespaces.
        var summary = new OreGenerationSummary(
                Map.of(OreVeinDeclaration.OVERWORLD, new Dimension(new HeightRange(-64, 319), true, true)),
                Map.of(),
                0,
                Map.of());
        var catalog = OreSourceCatalog.current();
        var expectedTokensAndTargets = Map.ofEntries(
                Map.entry("locate gt6ce vein coal", List.of("coal", "coal")),
                Map.entry("locate gt6ce vein Coal", List.of("Coal", "coal")),
                Map.entry("locate gt6ce vein gt6ce:coal 128", List.of("gt6ce:coal", "coal")),
                Map.entry("locate gt6ce vein GT6CE:Coal 128", List.of("GT6CE:Coal", "coal")),
                Map.entry("locate gt6ce vein Galena_Sphalerite", List.of("Galena_Sphalerite", "galena_sphalerite")),
                Map.entry("gt6ce worldgen locate vein Coal", List.of("Coal", "coal")),
                Map.entry("gt6ce worldgen locate vein GT6CE:Coal 128", List.of("GT6CE:Coal", "coal")),
                Map.entry(
                        "gt6ce worldgen locate vein Galena_Sphalerite 64",
                        List.of("Galena_Sphalerite", "galena_sphalerite")),
                Map.entry("locate gt6ce vein minecraft:galena", List.of("minecraft:galena", "")),
                Map.entry("locate gt6ce vein other:galena", List.of("other:galena", "")));
        for (var entry : expectedTokensAndTargets.entrySet()) {
            String cmd = entry.getKey();
            var parsed = dispatcher.parse(cmd, opSource);
            assertTrue(parsed.getExceptions().isEmpty(), "Expected clean parse for: " + cmd);
            assertNotNull(parsed.getContext().getCommand(), "Expected executable command for: " + cmd);
            String token = VeinIdArgument.getVeinId(parsed.getContext().build(cmd), "vein_id");
            assertEquals(entry.getValue().get(0), token, "Unexpected raw token for: " + cmd);
            var resolved = WorldgenLocate.target(
                    OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, token, summary, catalog);
            String expectedVeinId = entry.getValue().get(1);
            if (expectedVeinId.isEmpty()) {
                assertNull(resolved, "Expected rejected target for: " + cmd);
            } else {
                assertNotNull(resolved, "Expected resolved target for: " + cmd);
                assertEquals(expectedVeinId, resolved.veinId(), "Unexpected resolved vein ID for: " + cmd);
            }
        }

        for (String cmd : List.of(
                "gt6ce worldgen locate vein_ore Galena 64",
                "gt6ce worldgen locate ore Chromite 128",
                "locate gt6ce bedrock_ore Iron 32")) {
            var parsed = dispatcher.parse(cmd, opSource);
            assertTrue(parsed.getExceptions().isEmpty(), "Expected clean parse for: " + cmd);
            assertNotNull(parsed.getContext().getCommand(), "Expected executable command for: " + cmd);
        }

        for (String invalid : List.of(
                "locate gt6ce vein @bad",
                "locate gt6ce vein coal@bad",
                "locate gt6ce vein coal 0",
                "locate gt6ce vein coal 513")) {
            var parsed = dispatcher.parse(invalid, opSource);
            assertTrue(
                    !parsed.getExceptions().isEmpty() || parsed.getReader().canRead(),
                    "Expected syntax rejection for: " + invalid);
        }
    }

    @Test
    void locateVeinAndVeinOreDistinguishIdsAndCrossVeinMaterialsOnIsolatedCatalog() {
        var galena = GTMaterialRegistry.get("Galena").resolve();
        var sphalerite = GTMaterialRegistry.get("Sphalerite").resolve();
        var coal = GTMaterialRegistry.get("Coal").resolve();
        var alpha = new OreVein(
                "alpha",
                -32,
                32,
                10,
                3,
                16,
                galena,
                galena,
                galena,
                galena,
                HeightCoordinates.ABSOLUTE,
                128,
                List.of(),
                List.of(),
                DepositKind.VEIN);
        var alphaBeta = new OreVein(
                "alpha_beta",
                -32,
                32,
                10,
                3,
                16,
                galena,
                sphalerite,
                galena,
                sphalerite,
                HeightCoordinates.ABSOLUTE,
                128,
                List.of(),
                List.of(),
                DepositKind.VEIN);
        var gammaLayer = new OreVein(
                "gamma_layer",
                0,
                64,
                10,
                3,
                16,
                coal,
                coal,
                coal,
                coal,
                HeightCoordinates.ABSOLUTE,
                128,
                List.of(),
                List.of(),
                DepositKind.LAYER);
        var netherAlpha = new OreVein(
                "nether_alpha",
                10,
                80,
                10,
                3,
                16,
                galena,
                galena,
                galena,
                galena,
                HeightCoordinates.ABSOLUTE,
                128,
                List.of(),
                List.of(),
                DepositKind.VEIN);
        var isolated = OreSourceCatalog.fromVeins(Map.of(
                OreVeinDeclaration.OVERWORLD, List.of(alpha, alphaBeta, gammaLayer),
                OreVeinDeclaration.NETHER, List.of(netherAlpha)));
        var summary = new OreGenerationSummary(
                Map.of(
                        OreVeinDeclaration.OVERWORLD, new Dimension(new HeightRange(-64, 319), true, true),
                        OreVeinDeclaration.NETHER, new Dimension(new HeightRange(0, 127), true, true)),
                Map.of(),
                0,
                Map.of());

        assertEquals(
                Set.of("alpha", "alpha_beta", "gamma_layer"),
                WorldgenLocate.names(OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, summary, isolated));
        assertEquals(
                Set.of("nether_alpha"),
                WorldgenLocate.names(OreVeinDeclaration.NETHER, WorldgenLocate.Kind.VEIN, summary, isolated));

        var singleVein = WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "GT6CE:Alpha", summary, isolated);
        var crossVeinMaterial = WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN_ORE, "Galena", summary, isolated);
        assertNotNull(singleVein);
        assertEquals(Set.of("alpha"), WorldgenProspecting.targetVeinIds(singleVein));
        assertNotNull(crossVeinMaterial);
        assertEquals(Set.of("alpha", "alpha_beta"), WorldgenProspecting.targetVeinIds(crossVeinMaterial));

        // Tab suggestions on controlled vein set: short IDs by default, gt6ce:-prefixed on any-case gt6ce: input.
        var controlledIds = Set.of("alpha", "alpha_beta", "gamma_layer");
        var shortLower =
                WorldgenLocate.suggestVeinIds(controlledIds, new SuggestionsBuilder("beta", 0))
                        .join()
                        .getList()
                        .stream()
                        .map(s -> s.getText())
                        .toList();
        assertEquals(List.of("alpha_beta"), shortLower);

        var shortUpper =
                WorldgenLocate.suggestVeinIds(controlledIds, new SuggestionsBuilder("BETA", 0))
                        .join()
                        .getList()
                        .stream()
                        .map(s -> s.getText())
                        .toList();
        assertEquals(List.of("alpha_beta"), shortUpper);

        var prefixedUpper =
                WorldgenLocate.suggestVeinIds(controlledIds, new SuggestionsBuilder("GT6CE:BETA", 0))
                        .join()
                        .getList()
                        .stream()
                        .map(s -> s.getText())
                        .toList();
        assertEquals(List.of("gt6ce:alpha_beta"), prefixedUpper);

        assertTrue(WorldgenLocate.suggestVeinIds(controlledIds, new SuggestionsBuilder("other:alpha", 0))
                .join()
                .isEmpty());
    }

    @Test
    void locateVeinAndVeinOreResolveIdsMaterialsCollisionsNamespacesAndMessages() {
        assertFalse(WorldgenLocate.Kind.VEIN.scansLoadedChunks());
        assertFalse(WorldgenLocate.Kind.VEIN_ORE.scansLoadedChunks());
        assertTrue(WorldgenLocate.Kind.ORE.scansLoadedChunks());
        assertTrue(WorldgenLocate.Kind.BEDROCK_ORE.scansLoadedChunks());
        assertTrue(WorldgenLocate.Kind.VEIN.veinsOnly());
        assertTrue(WorldgenLocate.Kind.VEIN_ORE.veinsOnly());
        assertFalse(WorldgenLocate.Kind.ORE.veinsOnly());
        assertFalse(WorldgenLocate.Kind.BEDROCK_ORE.veinsOnly());

        assertEquals("galena_sphalerite", WorldgenLocate.normalizeVeinQuery("galena_sphalerite"));
        assertEquals("galena_sphalerite", WorldgenLocate.normalizeVeinQuery("Galena_Sphalerite"));
        assertEquals("galena_sphalerite", WorldgenLocate.normalizeVeinQuery("gt6ce:galena_sphalerite"));
        assertEquals("coal", WorldgenLocate.normalizeVeinQuery("GT6CE:Coal"));
        assertNull(WorldgenLocate.normalizeVeinQuery("minecraft:galena"));
        assertNull(WorldgenLocate.normalizeVeinQuery("other:galena"));
        assertNull(WorldgenLocate.normalizeVeinQuery("gt6ce:"));
        assertNull(WorldgenLocate.normalizeVeinQuery(""));
        assertNull(WorldgenLocate.normalizeVeinQuery(null));

        var summary = new OreGenerationSummary(
                Map.of(
                        OreVeinDeclaration.OVERWORLD, new Dimension(new HeightRange(-64, 319), true, true),
                        OreVeinDeclaration.NETHER, new Dimension(new HeightRange(0, 127), true, true)),
                Map.of(),
                0,
                Map.of());
        var catalog = OreSourceCatalog.current();

        var overworldVeins =
                WorldgenLocate.names(OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, summary, catalog);
        assertTrue(overworldVeins.contains("galena"));
        assertTrue(overworldVeins.contains("galena_sphalerite"));
        assertTrue(overworldVeins.contains("coal"));
        assertFalse(overworldVeins.contains("nether_efrine"));

        var netherVeins = WorldgenLocate.names(OreVeinDeclaration.NETHER, WorldgenLocate.Kind.VEIN, summary, catalog);
        assertTrue(netherVeins.contains("nether_efrine"));
        assertFalse(netherVeins.contains("galena_sphalerite"));

        // Name collision disambiguation: vein galena targets only "galena", while vein_ore Galena covers both veins.
        var galenaVein = WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "galena", summary, catalog);
        var galenaSphaleritePrefixed = WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "gt6ce:galena_sphalerite", summary, catalog);
        var coalLayer =
                WorldgenLocate.target(OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "Coal", summary, catalog);
        var galenaMaterial = WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN_ORE, "Galena", summary, catalog);

        assertNotNull(galenaVein);
        assertEquals("galena", galenaVein.veinId());
        assertNull(galenaVein.material());
        assertEquals(Set.of("galena"), WorldgenProspecting.targetVeinIds(galenaVein));

        assertNotNull(galenaSphaleritePrefixed);
        assertEquals("galena_sphalerite", galenaSphaleritePrefixed.veinId());
        assertNull(galenaSphaleritePrefixed.material());

        assertNotNull(coalLayer);
        assertEquals("coal", coalLayer.veinId());
        assertNull(coalLayer.material());

        var galena = GTMaterialRegistry.get("Galena").resolve();
        var sphalerite = GTMaterialRegistry.get("Sphalerite").resolve();
        assertNotNull(galenaMaterial);
        assertNull(galenaMaterial.veinId());
        assertEquals(galena, galenaMaterial.material());
        var galenaTargetVeins = WorldgenProspecting.targetVeinIds(galenaMaterial);
        var expectedActiveGalenaVeins = catalog.veins(OreVeinDeclaration.OVERWORLD).stream()
                .filter(v -> summary.includesVein(OreVeinDeclaration.OVERWORLD, v))
                .filter(v -> v.allMaterials().stream().anyMatch(m -> m.resolve() == galena))
                .map(OreVein::name)
                .collect(java.util.stream.Collectors.toSet());
        assertTrue(galenaTargetVeins.contains("galena"));
        assertTrue(galenaTargetVeins.contains("galena_sphalerite"));
        assertTrue(galenaTargetVeins.size() >= 2, "Expected vein_ore Galena to span multiple active veins");
        assertFalse(galenaTargetVeins.contains("coal"));
        assertFalse(galenaTargetVeins.contains("nether_efrine"));
        assertEquals(expectedActiveGalenaVeins, galenaTargetVeins);

        // Dimension filtering & unknown namespaces fail cleanly.
        assertNull(WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "nether_efrine", summary, catalog));
        assertNull(WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "minecraft:galena", summary, catalog));
        assertNull(WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "other:galena", summary, catalog));

        // Disabled veins dimension hides both vein and vein_ore targets.
        var veinsOffSummary = new OreGenerationSummary(
                Map.of(OreVeinDeclaration.OVERWORLD, new Dimension(new HeightRange(-64, 319), false, true)),
                Map.of(),
                0,
                Map.of());
        assertTrue(
                WorldgenLocate.names(OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, veinsOffSummary, catalog)
                        .isEmpty());
        assertTrue(WorldgenLocate.names(
                        OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN_ORE, veinsOffSummary, catalog)
                .isEmpty());
        assertNull(WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "galena", veinsOffSummary, catalog));

        // Tab suggestions on real built-in veins: short IDs by default and gt6ce:-prefixed IDs when typing gt6ce:.
        var shortSuggestions =
                WorldgenLocate.suggestVeinIds(overworldVeins, new SuggestionsBuilder("sph", 0))
                        .join()
                        .getList()
                        .stream()
                        .map(s -> s.getText())
                        .toList();
        assertTrue(shortSuggestions.contains("galena_sphalerite"));
        assertTrue(shortSuggestions.stream().noneMatch(s -> s.contains(":")));

        var prefixedSuggestions =
                WorldgenLocate.suggestVeinIds(overworldVeins, new SuggestionsBuilder("gt6ce:sph", 0))
                        .join()
                        .getList()
                        .stream()
                        .map(s -> s.getText())
                        .toList();
        assertTrue(prefixedSuggestions.contains("gt6ce:galena_sphalerite"));
        assertTrue(prefixedSuggestions.stream().allMatch(s -> s.startsWith("gt6ce:")));

        assertTrue(WorldgenLocate.suggestVeinIds(overworldVeins, new SuggestionsBuilder("other:gal", 0))
                .join()
                .isEmpty());

        // Sample filtering accepts any ore in a vein-ID search, and only the requested material in a vein_ore search.
        var gsVein = catalog.veins(OreVeinDeclaration.OVERWORLD).stream()
                .filter(v -> "galena_sphalerite".equals(v.name()))
                .findFirst()
                .orElseThrow();
        var gsBody = new OreVeinLayout.Center(
                        gsVein, 0, 0, 42L, true, OreVeinLayout.Scale.MEDIUM, OreVeinDeclaration.OVERWORLD)
                .body(new HeightRange(-40, 20));
        assertNotNull(gsBody);
        var veinMatchedMaterials = new HashSet<GTMaterial>();
        var materialMatchedMaterials = new HashSet<GTMaterial>();
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                var col = gsBody.column(dx, dz);
                if (col == null) continue;
                for (int y = gsBody.minY(); y <= gsBody.maxY(); y++) {
                    var sample = col.sample(y);
                    if (WorldgenProspecting.matchesSample(galenaSphaleritePrefixed, col, y, sample)) {
                        veinMatchedMaterials.add(col.material(y, sample));
                    }
                    if (WorldgenProspecting.matchesSample(galenaMaterial, col, y, sample)) {
                        materialMatchedMaterials.add(col.material(y, sample));
                    }
                }
            }
        }
        assertTrue(veinMatchedMaterials.contains(galena));
        assertTrue(veinMatchedMaterials.contains(sphalerite));
        assertEquals(Set.of(galena), materialMatchedMaterials);

        // Whole-rock ore layers (e.g. coal) are also matched by vein <vein_id>.
        var coalVein = catalog.veins(OreVeinDeclaration.OVERWORLD).stream()
                .filter(v -> "coal".equals(v.name()))
                .findFirst()
                .orElseThrow();
        assertTrue(coalVein.isLayer());
        var coalBody = new OreVeinLayout.Center(
                        coalVein, 0, 0, 42L, true, OreVeinLayout.Scale.MEDIUM, OreVeinDeclaration.OVERWORLD)
                .body(new HeightRange(0, 80));
        assertNotNull(coalBody);
        boolean coalLayerMatched = false;
        for (int dx = -4; dx <= 4 && !coalLayerMatched; dx++) {
            for (int dz = -4; dz <= 4 && !coalLayerMatched; dz++) {
                var col = coalBody.column(dx, dz);
                if (col == null) continue;
                for (int y = coalBody.minY(); y <= coalBody.maxY(); y++) {
                    if (WorldgenProspecting.matchesSample(coalLayer, col, y, col.sample(y))) {
                        coalLayerMatched = true;
                        break;
                    }
                }
            }
        }
        assertTrue(coalLayerMatched, "Expected vein coal target to match ore samples inside whole-rock coal layer");

        // Feedback message keys distinguish vein vs material queries and include localized names, distance & vein info.
        var origin = new BlockPos(0, 64, 0);
        var coords = Component.literal("[30, 20, 40]");
        var veinUnknown = (TranslatableContents)
                WorldgenLocate.unknownMessage(WorldgenLocate.Kind.VEIN, "missing_id", OreVeinDeclaration.OVERWORLD)
                        .getContents();
        assertEquals("commands.gt6ce.worldgen.locate.unknown_vein", veinUnknown.getKey());
        var matUnknown = (TranslatableContents)
                WorldgenLocate.unknownMessage(WorldgenLocate.Kind.VEIN_ORE, "MissingMat", OreVeinDeclaration.OVERWORLD)
                        .getContents();
        assertEquals("commands.gt6ce.worldgen.locate.unknown", matUnknown.getKey());

        var veinMissing = (TranslatableContents)
                WorldgenLocate.missingMessage(galenaVein, 64).getContents();
        assertEquals("commands.gt6ce.worldgen.locate.missing_vein", veinMissing.getKey());
        assertEquals(
                "gt6ce.jei.vein.galena",
                ((TranslatableContents) ((Component) veinMissing.getArgs()[0]).getContents()).getKey());

        var veinHit = new WorldgenLocate.Hit(
                new BlockPos(30, 20, 40),
                "planned",
                new WorldgenLocate.VeinHit("galena_sphalerite", false, OreVeinLayout.Scale.MEDIUM));
        var veinHitComponent = WorldgenLocate.hitMessage(galenaSphaleritePrefixed, origin, veinHit, coords);
        var veinHeadline = (TranslatableContents) veinHitComponent.getContents();
        assertEquals("commands.gt6ce.worldgen.locate.result", veinHeadline.getKey());
        assertEquals(
                "gt6ce.jei.vein.galena_sphalerite",
                ((TranslatableContents) ((Component) veinHeadline.getArgs()[0]).getContents()).getKey());
        assertEquals(50, veinHeadline.getArgs()[2]);

        var veinDetail =
                (TranslatableContents) WorldgenLocate.detailMessage(veinHit).getContents();
        assertEquals("commands.gt6ce.worldgen.locate.detail.planned_vein", veinDetail.getKey());
        assertEquals(
                "commands.gt6ce.worldgen.locate.tier.medium",
                ((TranslatableContents) ((Component) veinDetail.getArgs()[0]).getContents()).getKey());
        assertEquals(
                "gt6ce.jei.vein.galena_sphalerite",
                ((TranslatableContents) ((Component) veinDetail.getArgs()[1]).getContents()).getKey());

        var layerDetail = (TranslatableContents) WorldgenLocate.detailMessage(new WorldgenLocate.Hit(
                        new BlockPos(30, 20, 40),
                        "planned",
                        new WorldgenLocate.VeinHit("coal", true, OreVeinLayout.Scale.MEDIUM)))
                .getContents();
        assertEquals("commands.gt6ce.worldgen.locate.detail.planned_layer", layerDetail.getKey());
        assertEquals(
                "gt6ce.jei.vein.coal",
                ((TranslatableContents) ((Component) layerDetail.getArgs()[0]).getContents()).getKey());

        var plainPlannedDetail = (TranslatableContents)
                WorldgenLocate.detailMessage(new WorldgenLocate.Hit(new BlockPos(30, 20, 40), "planned"))
                        .getContents();
        assertEquals("commands.gt6ce.worldgen.locate.detail.planned", plainPlannedDetail.getKey());

        var blockDetail = (TranslatableContents)
                WorldgenLocate.detailMessage(new WorldgenLocate.Hit(new BlockPos(30, 20, 40), "block"))
                        .getContents();
        assertEquals("commands.gt6ce.worldgen.locate.detail.block", blockDetail.getKey());
    }

    @Test
    void veinOreReturnsNearestHostableBlockToOriginAcrossVeinAndLayer() {
        var summary = new OreGenerationSummary(
                Map.of(OreVeinDeclaration.OVERWORLD, new Dimension(new HeightRange(-64, 319), true, true)),
                Map.of(),
                0,
                Map.of());
        var catalog = OreSourceCatalog.current();
        var gsTarget = WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "galena_sphalerite", summary, catalog);
        var galenaTarget = WorldgenLocate.target(
                OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN_ORE, "Galena", summary, catalog);
        var coalTarget =
                WorldgenLocate.target(OreVeinDeclaration.OVERWORLD, WorldgenLocate.Kind.VEIN, "coal", summary, catalog);
        assertNotNull(gsTarget);
        assertNotNull(galenaTarget);
        assertNotNull(coalTarget);

        var gsVein = catalog.veins(OreVeinDeclaration.OVERWORLD).stream()
                .filter(v -> "galena_sphalerite".equals(v.name()))
                .findFirst()
                .orElseThrow();
        var gsBody = new OreVeinLayout.Center(
                        gsVein, 0, 0, 42L, true, OreVeinLayout.Scale.LARGE, OreVeinDeclaration.OVERWORLD)
                .body(new HeightRange(-40, 20));
        assertNotNull(gsBody);

        var coalVein = catalog.veins(OreVeinDeclaration.OVERWORLD).stream()
                .filter(v -> "coal".equals(v.name()))
                .findFirst()
                .orElseThrow();
        var coalBody = new OreVeinLayout.Center(
                        coalVein, 0, 0, 42L, true, OreVeinLayout.Scale.MEDIUM, OreVeinDeclaration.OVERWORLD)
                .body(new HeightRange(0, 80));
        assertNotNull(coalBody);

        // Compare veinOre against brute-force minimum horizontal distance from outside, inside, and with filters.
        WorldgenProspecting.ColumnHostFilter allHostable = (x, z) -> y -> true;
        WorldgenProspecting.ColumnHostFilter skipEasternHalf = (x, z) -> y -> x <= 5;
        for (var origin : List.of(new BlockPos(80, 0, 0), new BlockPos(-60, 10, -50), new BlockPos(4, -5, -3))) {
            var area = new WorldgenLocate.Area(origin, 16, -256, 256, -256, 256);
            assertNearestMatchesBruteForce(gsBody, gsTarget, area, Set.of(), allHostable);
            assertNearestMatchesBruteForce(gsBody, galenaTarget, area, Set.of(), allHostable);
            assertNearestMatchesBruteForce(gsBody, gsTarget, area, Set.of(), skipEasternHalf);
            assertNearestMatchesBruteForce(coalBody, coalTarget, area, Set.of(), allHostable);
        }

        // Verify outside origin picks a near-edge block strictly closer than the vein center (0, 0).
        var eastOrigin = new BlockPos(80, 0, 0);
        var eastArea = new WorldgenLocate.Area(eastOrigin, 16, -256, 256, -256, 256);
        var eastHit = WorldgenProspecting.veinOre(gsBody, gsTarget, eastArea, Set.of(), Long.MAX_VALUE, allHostable);
        assertNotNull(eastHit);
        long centerDistSq = 80L * 80L;
        long hitDistSq = distSq2d(eastHit, eastOrigin);
        assertTrue(hitDistSq < centerDistSq, "Expected near-edge block closer than vein center, got " + eastHit);

        // Checked chunks and tighter bestDistance pruning are respected.
        var checkedNearestChunk = Set.of(ChunkPos.asLong(eastHit.getX() >> 4, eastHit.getZ() >> 4));
        assertNearestMatchesBruteForce(gsBody, gsTarget, eastArea, checkedNearestChunk, allHostable);
        assertNull(WorldgenProspecting.veinOre(gsBody, gsTarget, eastArea, Set.of(), hitDistSq, allHostable));
    }

    private static void assertNearestMatchesBruteForce(
            OreVeinLayout.Body body,
            WorldgenLocate.Target target,
            WorldgenLocate.Area area,
            Set<Long> checked,
            WorldgenProspecting.ColumnHostFilter hostFilter) {
        var actual = WorldgenProspecting.veinOre(body, target, area, checked, Long.MAX_VALUE, hostFilter);
        long bruteBestDist = Long.MAX_VALUE;
        int bruteBestDy = Integer.MAX_VALUE;
        for (int x = Math.max(Math.min(body.minBlockX(), body.center().x() - body.radius() - 1), area.minX());
                x <= Math.min(Math.max(body.maxBlockX(), body.center().x() + body.radius() + 1), area.maxX());
                x++) {
            for (int z = Math.max(Math.min(body.minBlockZ(), body.center().z() - body.radius() - 1), area.minZ());
                    z <= Math.min(Math.max(body.maxBlockZ(), body.center().z() + body.radius() + 1), area.maxZ());
                    z++) {
                if (checked.contains(ChunkPos.asLong(x >> 4, z >> 4))) continue;
                var col = body.column(x, z);
                if (col == null) continue;
                var hostable = hostFilter.forColumn(x, z);
                for (int y = body.minY(); y <= body.maxY(); y++) {
                    if (!WorldgenProspecting.matchesSample(target, col, y, col.sample(y))) continue;
                    if (!hostable.test(y)) continue;
                    long dist = distSq2d(x, z, area.origin());
                    int dy = Math.abs(y - area.origin().getY());
                    if (dist < bruteBestDist || (dist == bruteBestDist && dy < bruteBestDy)) {
                        bruteBestDist = dist;
                        bruteBestDy = dy;
                    }
                }
            }
        }
        if (bruteBestDist == Long.MAX_VALUE) {
            assertNull(actual);
        } else {
            assertNotNull(actual);
            assertEquals(bruteBestDist, distSq2d(actual, area.origin()));
            assertTrue(area.contains(actual.getX(), actual.getZ()));
            assertFalse(checked.contains(ChunkPos.asLong(actual.getX() >> 4, actual.getZ() >> 4)));
            var col = body.column(actual.getX(), actual.getZ());
            assertNotNull(col);
            assertTrue(WorldgenProspecting.matchesSample(target, col, actual.getY(), col.sample(actual.getY())));
            assertTrue(hostFilter.forColumn(actual.getX(), actual.getZ()).test(actual.getY()));
        }
    }

    private static long distSq2d(BlockPos pos, BlockPos origin) {
        return distSq2d(pos.getX(), pos.getZ(), origin);
    }

    private static long distSq2d(int x, int z, BlockPos origin) {
        long dx = (long) x - origin.getX();
        long dz = (long) z - origin.getZ();
        return dx * dx + dz * dz;
    }
}
