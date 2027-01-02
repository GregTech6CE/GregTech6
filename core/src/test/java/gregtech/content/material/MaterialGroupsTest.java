package gregtech.content.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialGroups;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.generated.GT6Materials;
import gregtech.content.material.generated.WoodMaterials;
import gregtech.content.recipe.TechnologyIngredients;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MaterialGroupsTest {

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void anyWoodAcceptsPlainWoodBoltsAndClassifiesWoodSubstitutes() {
        var family = TechnologyIngredients.FAMILIES.stream()
                .filter(candidate -> candidate.tag().equals("any_wood_bolt"))
                .findFirst()
                .orElseThrow();
        assertTrue(family.accepts(MaterialPrefix.bolt, WoodMaterials.Wood));
        assertTrue(MaterialGroups.isWoodSubstitute(WoodMaterials.Wood));
        assertTrue(MaterialGroups.isWoodSubstitute(GT6Materials.Woods.Bamboo));
        assertFalse(MaterialGroups.isWoodSubstitute(GTMaterialRegistry.get("Steel")));
        assertFalse(MaterialGroups.isWoodSubstitute(null));
    }

    @Test
    void clayRecipeFamilyAcceptsEveryVariantWithoutMergingMaterials() {
        var ordinary = GTMaterialRegistry.get("Clay").resolve();
        assertTrue(MaterialGroups.contains(MaterialGroups.Clay, ordinary));
        for (String name : List.of("ClayBrown", "ClayRed", "Bentonite", "Palygorskite", "Kaolinite")) {
            var variant = GTMaterialRegistry.get(name).resolve();
            assertTrue(MaterialGroups.contains(MaterialGroups.Clay, variant), name);
            assertNotSame(ordinary, variant, name);
        }
        assertFalse(MaterialGroups.contains(MaterialGroups.Clay, GTMaterialRegistry.get("Ceramic")));
        assertFalse(MaterialGroups.contains(MaterialGroups.Clay, GTMaterialRegistry.get("Stone")));
        assertFalse(MaterialGroups.contains(MaterialGroups.Clay, null));
    }

    @Test
    void builtInGroupsExposeCanonicalMembersMatchingReRegistrations() {
        List<GTMaterial> groups = List.of(
                MaterialGroups.Diamond,
                MaterialGroups.Sapphire,
                MaterialGroups.Emerald,
                MaterialGroups.Garnet,
                MaterialGroups.Amber,
                MaterialGroups.Jasper,
                MaterialGroups.TigerEye,
                MaterialGroups.Aventurine,
                MaterialGroups.Quartz,
                MaterialGroups.SiO2,
                MaterialGroups.C,
                MaterialGroups.Coal,
                MaterialGroups.Grains,
                MaterialGroups.Flour,
                MaterialGroups.FlourGrains,
                MaterialGroups.Wax,
                MaterialGroups.Blaze,
                MaterialGroups.Glowstone,
                MaterialGroups.Clay,
                MaterialGroups.Wood);
        for (GTMaterial group : groups) {
            Set<GTMaterial> members = MaterialGroups.members(group);
            assertEquals(
                    members,
                    group.getReRegistrations(),
                    "Canonical view members diverged from re-registrations for " + group.getName());
            for (GTMaterial member : members) {
                assertTrue(member.isValid(), group.getName() + " contains invalid member " + member.getName());
                assertSame(
                        member, member.resolve(), group.getName() + " contains unresolved alias " + member.getName());
                assertTrue(
                        MaterialGroups.contains(group, member), group.getName() + " must contain " + member.getName());
            }
            assertFalse(MaterialGroups.contains(group, null), group.getName() + " must reject null");
        }
    }

    @Test
    void hierarchicalGroupsPreserveSubsetAndExclusionSemantics() {
        Set<GTMaterial> quartz = MaterialGroups.members(MaterialGroups.Quartz);
        Set<GTMaterial> silica = MaterialGroups.members(MaterialGroups.SiO2);
        assertFalse(quartz.isEmpty(), "Quartz group must not be empty");
        assertTrue(silica.containsAll(quartz), "SiO2 group must include every Quartz member");
        assertTrue(silica.size() > quartz.size(), "SiO2 group must include non-quartz silica materials");
        assertTrue(MaterialGroups.contains(MaterialGroups.Quartz, GTMaterialRegistry.get("NetherQuartz")));
        assertTrue(MaterialGroups.contains(MaterialGroups.SiO2, GTMaterialRegistry.get("Flint")));
        assertFalse(MaterialGroups.contains(MaterialGroups.Quartz, GTMaterialRegistry.get("Flint")));

        Set<GTMaterial> carbon = MaterialGroups.members(MaterialGroups.C);
        Set<GTMaterial> coal = MaterialGroups.members(MaterialGroups.Coal);
        assertFalse(carbon.isEmpty(), "Carbon group must not be empty");
        assertTrue(coal.containsAll(carbon), "Coal group must include every Carbon member");
        assertTrue(coal.size() > carbon.size(), "Coal group must include non-pure-carbon coals");
        assertTrue(MaterialGroups.contains(MaterialGroups.Coal, GTMaterialRegistry.get("Coal")));
        assertFalse(MaterialGroups.contains(MaterialGroups.C, GTMaterialRegistry.get("Coal")));

        Set<GTMaterial> grains = MaterialGroups.members(MaterialGroups.Grains);
        Set<GTMaterial> flour = MaterialGroups.members(MaterialGroups.Flour);
        Set<GTMaterial> flourGrains = MaterialGroups.members(MaterialGroups.FlourGrains);
        assertFalse(grains.isEmpty(), "Grains group must not be empty");
        assertTrue(flour.containsAll(grains), "Flour group must include every Grain member");
        assertTrue(flourGrains.containsAll(flour), "FlourGrains group must include every Flour member");
        assertTrue(MaterialGroups.contains(MaterialGroups.Flour, GTMaterialRegistry.get("Potato")));
        assertFalse(MaterialGroups.contains(MaterialGroups.Grains, GTMaterialRegistry.get("Potato")));
    }

    @Test
    void gemAndRecipeGroupsContainRepresentativeMembersAndExcludeUnrelatedMaterials() {
        GTMaterial iron = GTMaterialRegistry.get("Iron");
        assertRepresentativeGroup(MaterialGroups.Diamond, List.of("Diamond", "DiamondIndustrial"), iron);
        assertRepresentativeGroup(MaterialGroups.Sapphire, List.of("Sapphire", "Ruby"), iron);
        assertRepresentativeGroup(MaterialGroups.Emerald, List.of("Emerald", "Aquamarine"), iron);
        assertRepresentativeGroup(MaterialGroups.Garnet, List.of("Almandine", "Pyrope"), iron);
        assertRepresentativeGroup(MaterialGroups.Jasper, List.of("RedJasper", "BlueJasper"), iron);
        assertRepresentativeGroup(MaterialGroups.TigerEye, List.of("TigerEye", "CatsEye"), iron);
        assertRepresentativeGroup(MaterialGroups.Aventurine, List.of("GreenAventurine", "BlueAventurine"), iron);
        assertRepresentativeGroup(MaterialGroups.Wax, List.of("Wax", "WaxBee"), iron);
        assertRepresentativeGroup(MaterialGroups.Blaze, List.of("Blaze", "Blizz"), iron);
        assertRepresentativeGroup(MaterialGroups.Glowstone, List.of("Glowstone"), iron);
        // Plain Amber supplies the group's appearance rather than a re-registration.
        assertTrue(MaterialGroups.members(MaterialGroups.Amber).isEmpty());
    }

    private static void assertRepresentativeGroup(GTMaterial group, List<String> expectedPresent, GTMaterial excluded) {
        assertFalse(MaterialGroups.members(group).isEmpty(), group.getName() + " must not be empty");
        for (String name : expectedPresent) {
            assertTrue(
                    MaterialGroups.contains(group, GTMaterialRegistry.get(name)),
                    group.getName() + " missing representative member " + name);
        }
        assertFalse(MaterialGroups.contains(group, excluded), group.getName() + " must exclude " + excluded.getName());
    }
}
