package gregtech.content.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialGroups;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.generated.WoodMaterials;
import gregtech.content.recipe.TechnologyIngredients;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class MaterialGroupsTest {
    @Test
    void anyWoodAcceptsPlainWoodBolts() {
        MaterialTestFixture.ensureInitialized();
        var family = TechnologyIngredients.FAMILIES.stream()
                .filter(candidate -> candidate.tag().equals("any_wood_bolt"))
                .findFirst()
                .orElseThrow();
        assertTrue(family.accepts(MaterialPrefix.bolt, WoodMaterials.Wood));
    }

    @Test
    void clayRecipeFamilyAcceptsEveryVariantWithoutMergingMaterials() {
        MaterialTestFixture.ensureInitialized();
        var ordinary = GTMaterialRegistry.get("Clay").resolve();
        assertTrue(MaterialGroups.contains(MaterialGroups.Clay, ordinary));
        for (String name : List.of("ClayBrown", "ClayRed", "Bentonite", "Palygorskite", "Kaolinite")) {
            var variant = GTMaterialRegistry.get(name).resolve();
            assertTrue(MaterialGroups.contains(MaterialGroups.Clay, variant), name);
            assertNotSame(ordinary, variant, name);
        }
        assertFalse(MaterialGroups.contains(MaterialGroups.Clay, GTMaterialRegistry.get("Ceramic")));
        assertFalse(MaterialGroups.contains(MaterialGroups.Clay, GTMaterialRegistry.get("Stone")));
    }

    @Test
    void gemGroupsIncludeFactoryMembersAndExplicitRegistrations() {
        MaterialTestFixture.ensureInitialized();
        assertGroupMembers(
                MaterialGroups.Diamond,
                Set.of(
                        "BlueDiamond",
                        "Diamond",
                        "DiamondIndustrial",
                        "GreenDiamond",
                        "ManaDiamond",
                        "PinkDiamond",
                        "RedDiamond",
                        "YellowDiamond"));
        assertGroupMembers(
                MaterialGroups.Sapphire,
                Set.of(
                        "Sapphire",
                        "Ruby",
                        "BlueSapphire",
                        "GreenSapphire",
                        "PurpleSapphire",
                        "YellowSapphire",
                        "OrangeSapphire"));
        assertGroupMembers(
                MaterialGroups.Emerald,
                Set.of("Emerald", "Aquamarine", "Morganite", "Heliodor", "Goshenite", "Bixbite", "Maxixe"));
        assertGroupMembers(
                MaterialGroups.Garnet,
                Set.of("Almandine", "Grossular", "Pyrope", "Spessartine", "Andradite", "Uvarovite"));
        // Plain Amber supplies the group's appearance, not a re-registration.
        assertGroupMembers(MaterialGroups.Amber, Set.of());
        assertGroupMembers(
                MaterialGroups.Jasper,
                Set.of("BlueJasper", "GreenJasper", "OceanJasper", "RainforestJasper", "RedJasper", "YellowJasper"));
        assertGroupMembers(
                MaterialGroups.TigerEye,
                Set.of("BlackEye", "CatsEye", "DragonEye", "HawksEye", "TigerEye", "TigerIron"));
        assertGroupMembers(
                MaterialGroups.Aventurine,
                Set.of(
                        "BlackAventurine",
                        "BlueAventurine",
                        "BrownAventurine",
                        "GreenAventurine",
                        "RedAventurine",
                        "YellowAventurine"));
    }

    @Test
    void silicaIncludesEveryQuartzButQuartzExcludesOtherSilica() {
        MaterialTestFixture.ensureInitialized();
        var quartz = Set.of(
                "BlazeQuartz",
                "CertusQuartz",
                "ChargedCertusQuartz",
                "ElvenQuartz",
                "Fluix",
                "MilkyQuartz",
                "NetherQuartz",
                "Quartzite",
                "RedQuartz",
                "SmokeyQuartz",
                "SunnyQuartz");
        assertGroupMembers(MaterialGroups.Quartz, quartz);
        var silica = new HashSet<>(quartz);
        silica.addAll(Set.of("Flint", "Glass", "RedSand", "Sand", "SiliconDioxide"));
        assertGroupMembers(MaterialGroups.SiO2, silica);
    }

    @Test
    void recipeGroupsExposeTheirExactBuiltInMembers() {
        MaterialTestFixture.ensureInitialized();
        assertGroupMembers(MaterialGroups.C, Set.of("Carbon", "Graphene", "Graphite"));
        assertGroupMembers(
                MaterialGroups.Coal, Set.of("Carbon", "Charcoal", "Coal", "CoalCoke", "Graphene", "Graphite"));
        assertGroupMembers(MaterialGroups.Grains, Set.of("Rye", "Wheat"));
        assertGroupMembers(MaterialGroups.Flour, Set.of("Potato", "Rye", "Wheat"));
        assertGroupMembers(MaterialGroups.FlourGrains, Set.of("Potato", "Rye", "Wheat"));
        assertGroupMembers(MaterialGroups.Wax, Set.of("Wax", "WaxBee", "WaxParaffin", "WaxPlant"));
        assertGroupMembers(MaterialGroups.Blaze, Set.of("Basalz", "Blaze", "Blitz", "Blizz", "Breeze"));
        assertGroupMembers(MaterialGroups.Glowstone, Set.of("Glowstone"));
    }

    private static void assertGroupMembers(GTMaterial group, Set<String> expected) {
        var members = MaterialGroups.members(group);
        assertEquals(expected, members.stream().map(GTMaterial::getName).collect(Collectors.toSet()), group.getName());
        assertEquals(members, group.getReRegistrations(), group.getName());
    }
}
