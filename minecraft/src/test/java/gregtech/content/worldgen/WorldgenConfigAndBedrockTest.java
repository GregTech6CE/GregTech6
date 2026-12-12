package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.GregTechConfig;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.api.mod.ModData;
import gregtech.content.material.Materials;
import gregtech.content.worldgen.GTBedrockOres.BedrockOre;
import gregtech.content.worldgen.GTBedrockOres.Depth;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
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
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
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
}
