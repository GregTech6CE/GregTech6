package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.block.stone.StoneType;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.OreVeinLayout.Center;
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

/** Unit tests for 3D stratified vein determinism, standalone GT6 mineral coverage, and addon weight mapping. */
class OreVeinPlanningTest {
    private static final Set<String> VALID_HOSTS = buildValidHosts();

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void overworldStratifiedVeinsAreOrderIndependentAcrossChunks() {
        long seed = 918273645L;
        var chunks = new ArrayList<int[]>();
        for (int cx = 10; cx <= 16; cx++) {
            for (int cz = 10; cz <= 16; cz++) chunks.add(new int[] {cx, cz});
        }
        var forward = sampleOverworldChunks(GTOreVeins.OVERWORLD_VEINS, seed, chunks);
        var reversed = new ArrayList<>(chunks);
        Collections.reverse(reversed);
        var backward = sampleOverworldChunks(GTOreVeins.OVERWORLD_VEINS, seed, reversed);

        assertFalse(forward.isEmpty(), "Expected overlapping veins across sampled chunks");
        assertEquals(forward, backward);
    }

    @Test
    void lowWeightAddonVeinMapsToBoundedSpacingAndGuaranteedCore() {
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
        int spacing = lowWeight.effectiveSpacing(OreVeinSettings.DEFAULTS);
        assertEquals(GTOreVeins.MAX_AUTO_SPACING, spacing);

        long seed = 424242L;
        var phase = OreVeinLayout.phase(seed, lowWeight.name(), spacing);
        for (int gx = -1; gx <= 1; gx++) {
            for (int gz = -1; gz <= 1; gz++) {
                Center c = OreVeinLayout.stratifiedCenter(seed, lowWeight, spacing, phase, gx, gz);
                assertTrue(c.x() >= gx * spacing + phase.x() && c.x() < (gx + 1) * spacing + phase.x());
                assertTrue(c.z() >= gz * spacing + phase.z() && c.z() < (gz + 1) * spacing + phase.z());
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
    }

    @Test
    void allOverworldVeinsCoverAll13GTStonesAndValidActiveMaterials() {
        assertEquals(40, GTOreVeins.OVERWORLD_VEINS.size());
        var coveredStones = new HashSet<String>();
        var allVeins = new ArrayList<OreVein>();
        allVeins.addAll(GTOreVeins.OVERWORLD_VEINS);
        allVeins.addAll(GTOreVeins.END_VEINS);
        for (OreVein vein : allVeins) {
            for (GTMaterial mat : vein.allMaterials()) {
                assertTrue(mat.resolve().isValid(), () -> "Invalid vein material in " + vein.name());
                assertFalse(
                        mat.resolve().has(MaterialProperty.HIDDEN),
                        () -> "Hidden vein material in " + vein.name() + ": " + mat.getName());
            }
            for (String rock : vein.hostRocks()) {
                assertTrue(
                        VALID_HOSTS.contains(rock),
                        () -> "Vein " + vein.name() + " references unsupported wall rock: " + rock);
                coveredStones.add(rock);
            }
        }
        for (StoneType stone : StoneType.values()) {
            assertTrue(
                    coveredStones.contains(stone.material().getName()),
                    () -> "GT stone type not covered by any Overworld vein hostRocks: " + stone);
        }
    }

    @Test
    void standaloneGt6OverworldMaterialsHaveSourcesAndNikoliteIsExcluded() {
        var catalog = OreSourceCatalog.current();
        List<String> mustHaveOverworldSources = List.of(
                "Alunite",
                "Amethyst",
                "BalasRuby",
                "Biotite",
                "BlackEye",
                "BlueJasper",
                "BlueTopaz",
                "Bromargyrite",
                "CatsEye",
                "Coal",
                "Diatomite",
                "Dioptase",
                "DragonEye",
                "Ferberite",
                "GreenJasper",
                "HawksEye",
                "Lignite",
                "Mica",
                "Mirabilite",
                "Niter",
                "OceanJasper",
                "OilShale",
                "Opal",
                "Perlite",
                "Phosphorite",
                "PinkDiamond",
                "Pollucite",
                "RainforestJasper",
                "RedJasper",
                "RedPhosphorus",
                "Sapphire",
                "Sphalerite",
                "Spinel",
                "Sulfur",
                "Tanzanite",
                "TigerEye",
                "TigerIron",
                "Topaz",
                "Trona",
                "Vermiculite",
                "WhiteFluorite",
                "Wolframite",
                "YellowJasper");
        for (String name : mustHaveOverworldSources) {
            GTMaterial mat = GTMaterialRegistry.get(name).resolve();
            assertTrue(mat.isValid(), () -> "Unknown material: " + name);
            assertTrue(catalog.hasOreForm(mat), () -> "Missing GENERATE_ORE registration for " + name);
            boolean hasOverworldVein = catalog.sources(mat).stream()
                    .anyMatch(s -> s.dimension().equals(OreVeinDeclaration.OVERWORLD)
                            && s.kind() == OreSourceCatalog.Kind.VEIN);
            assertTrue(hasOverworldVein, () -> "Missing Overworld vein source for " + name);
        }
        assertTrue(
                catalog.sources(GTMaterialRegistry.get("Nikolite")).isEmpty(),
                "Nikolite is hidden in standalone GT6 and must not generate without compat mods");
    }

    @Test
    void spreadPoolProducesAllDeclaredCompanionMaterials() {
        var jasper = GTOreVeins.OVERWORLD_VEINS.stream()
                .filter(v -> v.name().equals("jasper"))
                .findFirst()
                .orElseThrow();
        var seen = new HashSet<GTMaterial>();
        for (int i = 0; i < 100; i++) {
            seen.add(Role.SPREAD.material(jasper, WorldgenRandom.step(999L, i)).resolve());
        }
        for (GTMaterial expected : jasper.spreadPool()) {
            assertTrue(seen.contains(expected.resolve()), () -> "Spread pool never selected " + expected.getName());
        }
    }

    private static Set<String> buildValidHosts() {
        var hosts = new HashSet<>(List.of("Stone", "Granite", "Diorite", "Andesite", "Basalt", "Deepslate", "Tuff"));
        for (StoneType type : StoneType.values()) hosts.add(type.material().getName());
        return hosts;
    }

    private static Map<String, List<String>> sampleOverworldChunks(
            List<OreVein> veins, long seed, List<int[]> chunks) {
        var result = new HashMap<String, List<String>>();
        for (int[] chunk : chunks) {
            int minX = chunk[0] << 4, maxX = minX + 15;
            int minZ = chunk[1] << 4, maxZ = minZ + 15;
            var entries = new ArrayList<String>();
            for (Center c : OreVeinLayout.overworldCentersInArea(
                    seed, veins, OreVeinSettings.DEFAULTS, minX, minZ, maxX, maxZ)) {
                var body = c.body(c.vein().heights(OreVeinDeclaration.OVERWORLD));
                if (body == null) continue;
                int clampedX = Math.max(minX, Math.min(maxX, c.x()));
                int clampedZ = Math.max(minZ, Math.min(maxZ, c.z()));
                var col = body.column(clampedX, clampedZ);
                var sample = col == null ? null : col.sample(body.centerY());
                entries.add(c.vein().name() + "@" + c.x() + "," + body.centerY() + "," + c.z() + ":"
                        + (sample == null ? "none" : sample.role() + "/" + sample.small()));
            }
            result.put(chunk[0] + "," + chunk[1], entries);
        }
        return result;
    }
}
