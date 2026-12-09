package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.content.material.MaterialTestFixture;
import gregtech.content.plant.BedrockFlowers;
import gregtech.content.plant.IconPlantCatalog;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for bedrock flower integrity, floor safety, multi-ore carving, and spring exclusion (#393). */
class BedrockDepositLayoutTest {
    private static final int FLOOR = -64;

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void builtInBedrockFlowerIdsExistInCatalogRegistryListAndTextures() {
        Set<String> registeredIcons = Set.of(IconPlantCatalog.ICON_NAMES);
        for (BedrockFlowers.Flower flower : BedrockFlowers.ALL) {
            assertTrue(
                    registeredIcons.contains(flower.id()), () -> "Missing IconPlantCatalog entry for " + flower.id());
            assertNotNull(
                    BedrockDepositLayoutTest.class.getResource(
                            "/assets/gt6ce/textures/block/iconsets/" + flower.id() + ".png"),
                    () -> "Missing flower texture for " + flower.id());
        }

        var catalog = OreSourceCatalog.current();
        for (String dimension : catalog.bedrockDimensions()) {
            for (var ore : catalog.bedrockOres(dimension, OreSourceCatalog.Geology.DISABLED)) {
                if (ore.flowerId() == null) continue;
                assertNotNull(
                        BedrockFlowers.byId(ore.flowerId()),
                        () -> "Unknown indicator flower '" + ore.flowerId() + "' on bedrock ore " + ore.name());
                assertTrue(
                        registeredIcons.contains(ore.flowerId()),
                        () -> "Unregistered indicator flower '" + ore.flowerId() + "' on bedrock ore " + ore.name());
            }
        }
    }

    @Test
    void carvePreservesBasalBedrockBoundaryAndClearsDrillPadAboveCore() {
        var world = new FakeChunk(0, 0);
        var rng = new SplittableRandom(12345L);
        assertTrue(BedrockDepositLayout.carve(0, 0, FLOOR, 63, true, rng::nextInt, world.sink("gold")));

        assertNotNull(world.corePos, "Must place a basal core at Y=-64");
        assertEquals(FLOOR, world.corePos[1]);
        // Drill pad clears bedrock across Y=-63..-60 in the 3x3 column above the core, never touching Y=-64.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int x = world.corePos[0] + dx;
                int z = world.corePos[2] + dz;
                assertTrue(world.isBedrockOrOre(x, FLOOR, z), "Basal Y=-64 must remain intact");
                for (int y = FLOOR + 1; y <= FLOOR + 4; y++) {
                    int fy = y;
                    assertNotEquals(
                            "bedrock",
                            world.blocks.get(key(x, fy, z)),
                            () -> "Drill pad must clear vanilla bedrock at " + x + "," + fy + "," + z);
                }
            }
        }
        // Every non-ore basal cell stays bedrock (no hole punched into the void).
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int fx = x;
                int fz = z;
                assertTrue(world.isBedrockOrOre(fx, FLOOR, fz), () -> "Void hole at basal " + fx + "," + fz);
            }
        }
        assertTrue(world.maxOreY < 63, "Ore tails must stay below tailLimit");
    }

    @Test
    void multiOreSameChunkPreservesFirstCoreAndSkipsPrepareOnSecondDeposit() {
        var world = new FakeChunk(16, -32);
        assertTrue(BedrockDepositLayout.carve(
                16, -32, FLOOR, 63, true, new SplittableRandom(11L)::nextInt, world.sink("iron")));
        String firstCoreKey = key(world.corePos[0], FLOOR, world.corePos[2]);
        int preparedBeforeSecond = world.prepareStoneCalls;

        // Second deposit runs with prepare=false because floor already contains BedrockOccupancy.ORE.
        assertTrue(BedrockDepositLayout.carve(
                16, -32, FLOOR, 63, false, new SplittableRandom(99L)::nextInt, world.sink("copper")));
        assertEquals(
                preparedBeforeSecond,
                world.prepareStoneCalls,
                "Second deposit must not re-prepare stone and wipe the first deposit's muffin vein");
        assertEquals(
                "bedrock_ore:iron:full",
                world.blocks.get(firstCoreKey),
                "First deposit's full bedrock core must not be overwritten by another ore");
        assertTrue(
                world.blocks.values().contains("bedrock_ore:copper:full"),
                "Second deposit should place its own full bedrock core on the shared floor");
    }

    @Test
    void fluidSpringCraterOutletsStayInsideOccupancyWindowAndRespectBedrockExclusion() {
        var outlets = new HashSet<String>();
        var rng = new SplittableRandom(777L);
        boolean placed = FluidSprings.carveCrater(32, 64, rng::nextInt, new FluidSprings.CraterSink() {
            @Override
            public void filler(int x, int relativeY, int z) {}

            @Override
            public boolean fluid(int x, int relativeY, int z) {
                return true;
            }

            @Override
            public boolean bedrock(int x, int z) {
                return true;
            }

            @Override
            public boolean spring(int x, int z) {
                assertTrue(
                        x >= 35 && x <= 44 && z >= 67 && z <= 76,
                        () -> "Spring outlet outside [3..12] occupancy scan: " + x + "," + z);
                outlets.add(x + "," + z);
                return true;
            }
        });
        assertTrue(placed);
        assertFalse(outlets.isEmpty());

        // When bedrock floor is claimed (e.g. by a spring crater), BedrockDepositLayout.carve aborts cleanly.
        var occupiedFloor = new FakeChunk(0, 0);
        occupiedFloor.blocks.put(key(8, FLOOR, 8), "fluid_spring");
        assertFalse(BedrockDepositLayout.carve(
                0, 0, FLOOR, 63, true, new SplittableRandom(5L)::nextInt, occupiedFloor.sink("gold")));
    }

    private static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    private static final class FakeChunk {
        final Map<String, String> blocks = new HashMap<>();
        int[] corePos;
        int prepareStoneCalls;
        int maxOreY = Integer.MIN_VALUE;

        FakeChunk(int minX, int minZ) {
            for (int x = minX; x < minX + 16; x++) {
                for (int z = minZ; z < minZ + 16; z++) {
                    blocks.put(key(x, FLOOR, z), "bedrock");
                    for (int y = FLOOR + 1; y <= FLOOR + 4; y++) blocks.put(key(x, y, z), "bedrock");
                    for (int y = FLOOR + 5; y < 64; y++) blocks.put(key(x, y, z), "deepslate");
                }
            }
        }

        boolean isBedrockOrOre(int x, int y, int z) {
            String value = blocks.get(key(x, y, z));
            return "bedrock".equals(value) || (value != null && value.startsWith("bedrock_ore:"));
        }

        BedrockDepositLayout.VeinSink sink(String material) {
            return new BedrockDepositLayout.VeinSink() {
                @Override
                public boolean isBedrockFloor(int x, int y, int z) {
                    return y == FLOOR && isBedrockOrOre(x, y, z);
                }

                @Override
                public void prepareDrillPad(int x, int floor, int z) {
                    corePos = new int[] {x, floor, z};
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            for (int y = floor + 1; y <= floor + 4; y++) {
                                if ("bedrock".equals(blocks.get(key(x + dx, y, z + dz)))) {
                                    blocks.put(key(x + dx, y, z + dz), "deepslate");
                                }
                            }
                        }
                    }
                }

                @Override
                public void prepareStone(int x, int y, int z) {
                    prepareStoneCalls++;
                    if (y > FLOOR) blocks.put(key(x, y, z), "deepslate");
                }

                @Override
                public boolean bedrock(int x, int y, int z, boolean small) {
                    String current = blocks.get(key(x, y, z));
                    if (!small && current != null && current.startsWith("bedrock_ore:")) {
                        return current.equals("bedrock_ore:" + material + ":full");
                    }
                    if (!"bedrock".equals(current)) return false;
                    blocks.put(key(x, y, z), "bedrock_ore:" + material + (small ? ":small" : ":full"));
                    return true;
                }

                @Override
                public boolean ore(int x, int y, int z, boolean small) {
                    if (y <= FLOOR) return false;
                    if (!"deepslate".equals(blocks.get(key(x, y, z)))) return false;
                    blocks.put(key(x, y, z), "ore:" + material + (small ? ":small" : ":full"));
                    maxOreY = Math.max(maxOreY, y);
                    return true;
                }
            };
        }
    }
}
