package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.OreVeinLayout.Center;
import gregtech.content.worldgen.OreVeinLayout.RegionalPlan;
import gregtech.content.worldgen.OreVeinLayout.Role;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for regional vein determinism, low-weight addon reachability, and worldgen table consistency (#391). */
class OreVeinPlanningTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void regionalPlansAreOrderIndependentAcrossOverlappingChunks() {
        var plans = OreVeinLayout.regionalPlans(OreVeinDeclaration.OVERWORLD, GTOreVeins.OVERWORLD_VEINS, List.of());
        assertEquals(1, plans.size());
        RegionalPlan plan = plans.get(0);
        long seed = 918273645L;

        // Straddle the region boundary around x/z = 384 (chunk 24).
        var chunks = new ArrayList<int[]>();
        for (int cx = 22; cx <= 26; cx++) {
            for (int cz = 22; cz <= 26; cz++) chunks.add(new int[] {cx, cz});
        }
        var forward = sampleChunks(plans, seed, chunks);
        var reversed = new ArrayList<>(chunks);
        Collections.reverse(reversed);
        var backward = sampleChunks(plans, seed, reversed);

        assertFalse(forward.isEmpty(), "Expected overlapping veins across sampled boundary chunks");
        assertEquals(forward, backward);
    }

    @Test
    void lowWeightAddonVeinsHaveBoundedGuaranteedReachabilityAndOverflowPlan() {
        var lowWeight = new OreVein(
                "rare_addon",
                -40,
                20,
                1,
                3,
                16,
                Materials.Iron,
                Materials.Copper,
                Materials.Gold,
                Materials.Tin,
                HeightCoordinates.ABSOLUTE);
        var combined = new ArrayList<>(GTOreVeins.OVERWORLD_VEINS);
        combined.add(lowWeight);
        var plans = OreVeinLayout.regionalPlans(OreVeinDeclaration.OVERWORLD, combined, List.of(lowWeight));
        assertEquals(1, plans.size());
        assertTrue(plans.get(0).includes("rare_addon"));

        long seed = 424242L;
        int regionBlocks = plans.get(0).cells() * OreVeinLayout.CELL_SIZE;
        double maxDistance = Math.hypot(regionBlocks, regionBlocks);
        for (int rx = -1; rx <= 1; rx++) {
            for (int rz = -1; rz <= 1; rz++) {
                var guaranteed = plans.get(0).centers(seed, rx, rz).stream()
                        .filter(c -> c.vein().name().equals("rare_addon") && c.guaranteed())
                        .toList();
                assertEquals(1, guaranteed.size(), "Each region must guarantee one low-weight addon vein");
                Center c = guaranteed.get(0);
                double distFromCorner = Math.hypot(c.x() - rx * regionBlocks, c.z() - rz * regionBlocks);
                assertTrue(distFromCorner <= maxDistance, "Guaranteed center must sit inside its region");
                var body = c.body(new HeightRange(-30, -30));
                assertNotNull(body);
                var roles = EnumSet.noneOf(Role.class);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        var sample = body.column(c.x() + dx, c.z() + dz).sample(-30);
                        assertNotNull(sample);
                        assertFalse(sample.small(), "Guaranteed core must place standard (non-small) ore");
                        roles.add(sample.role());
                    }
                }
                assertEquals(EnumSet.allOf(Role.class), roles);
            }
        }

        // Filling past primary empty slots creates an independent overflow RegionalPlan.
        var manyAddons = new ArrayList<OreVein>();
        for (int i = 0; i < 40; i++) {
            manyAddons.add(new OreVein(
                    "addon_vein_" + i,
                    -30,
                    30,
                    1,
                    3,
                    16,
                    Materials.Iron,
                    Materials.Iron,
                    Materials.Iron,
                    Materials.Iron,
                    HeightCoordinates.ABSOLUTE));
        }
        var all = new ArrayList<>(GTOreVeins.OVERWORLD_VEINS);
        all.addAll(manyAddons);
        var overflowPlans = OreVeinLayout.regionalPlans(OreVeinDeclaration.OVERWORLD, all, manyAddons);
        assertEquals(2, overflowPlans.size());
        for (OreVein addon : manyAddons) {
            assertTrue(
                    overflowPlans.stream().anyMatch(p -> p.includes(addon.name())),
                    () -> "Missing regional plan for " + addon.name());
        }
    }

    @Test
    void contactsAndVeinHostRocksReferenceValidActiveMaterialsAndLayers() {
        Set<String> layerMaterials = new HashSet<>();
        for (var layer : StoneLayerField.layers()) {
            layerMaterials.add(layer.material());
            for (var ore : layer.ores()) {
                if (!ore.providesOre()) continue;
                assertTrue(ore.chanceDiv() > 0);
                assertFalse(WorldgenHeights.stratumOreRange(ore).isEmpty());
                assertActiveMaterial(ore.material(), "layer " + layer.material());
            }
        }

        assertFalse(GTStoneLayersGen.CONTACTS.isEmpty());
        for (var contact : GTStoneLayersGen.CONTACTS) {
            assertTrue(
                    layerMaterials.contains(contact.materialA()),
                    () -> "Unknown contact rock A: " + contact.materialA());
            assertTrue(
                    layerMaterials.contains(contact.materialB()),
                    () -> "Unknown contact rock B: " + contact.materialB());
            assertFalse(contact.ores().isEmpty());
            for (var ore : contact.ores()) {
                assertTrue(ore.chanceDiv() > 0);
                assertFalse(WorldgenHeights.stratumOreRange(ore).isEmpty());
                if (ore.providesOre()) {
                    assertActiveMaterial(ore.material(), "contact " + contact.materialA() + "/" + contact.materialB());
                }
            }
        }

        var allVeins = new ArrayList<OreVein>();
        allVeins.addAll(GTOreVeins.OVERWORLD_VEINS);
        allVeins.addAll(GTOreVeins.END_VEINS);
        for (OreVein vein : allVeins) {
            for (GTMaterial mat : List.of(vein.top(), vein.bottom(), vein.between(), vein.spread())) {
                assertTrue(mat.resolve().isValid(), () -> "Invalid vein material in " + vein.name());
                assertFalse(
                        mat.resolve().has(MaterialProperty.HIDDEN),
                        () -> "Hidden vein material in " + vein.name() + ": " + mat.getName());
            }
            for (String rock : vein.hostRocks()) {
                assertTrue(
                        layerMaterials.contains(rock),
                        () -> "Vein " + vein.name() + " references unknown host rock layer: " + rock);
                assertFalse(
                        StoneLayerField.provincesForHostRocks(List.of(rock)).isEmpty(),
                        () -> "Vein " + vein.name() + " host rock has no geological province: " + rock);
                assertActiveMaterial(rock, "vein host " + vein.name());
            }
        }
    }

    private static void assertActiveMaterial(String name, String where) {
        GTMaterial mat = GTMaterialRegistry.get(name).resolve();
        assertTrue(mat.isValid(), () -> "Invalid material '" + name + "' in " + where);
        assertFalse(mat.has(MaterialProperty.HIDDEN), () -> "Hidden material '" + name + "' in " + where);
    }

    private static Map<String, List<String>> sampleChunks(List<RegionalPlan> plans, long seed, List<int[]> chunks) {
        var result = new HashMap<String, List<String>>();
        int reach = OreVeinLayout.MAX_REACH;
        for (int[] chunk : chunks) {
            int minX = chunk[0] << 4, maxX = minX + 15;
            int minZ = chunk[1] << 4, maxZ = minZ + 15;
            var entries = new ArrayList<String>();
            for (RegionalPlan plan : plans) {
                int side = plan.cells() * OreVeinLayout.CELL_SIZE;
                for (int rx = Math.floorDiv(minX - reach, side); rx <= Math.floorDiv(maxX + reach, side); rx++) {
                    for (int rz = Math.floorDiv(minZ - reach, side); rz <= Math.floorDiv(maxZ + reach, side); rz++) {
                        for (Center c : plan.centers(seed, rx, rz)) {
                            if (c.x() + reach < minX
                                    || c.x() - reach > maxX
                                    || c.z() + reach < minZ
                                    || c.z() - reach > maxZ) continue;
                            var body = c.body(c.vein().heights(OreVeinDeclaration.OVERWORLD));
                            if (body == null) continue;
                            int clampedX = Math.max(minX, Math.min(maxX, c.x()));
                            int clampedZ = Math.max(minZ, Math.min(maxZ, c.z()));
                            var col = body.column(clampedX, clampedZ);
                            var sample = col == null ? null : col.sample(body.centerY());
                            entries.add(c.vein().name() + "@" + c.x() + "," + body.centerY() + "," + c.z() + ":"
                                    + (sample == null ? "none" : sample.role() + "/" + sample.small()));
                        }
                    }
                }
            }
            result.put(chunk[0] + "," + chunk[1], entries);
        }
        return result;
    }
}
