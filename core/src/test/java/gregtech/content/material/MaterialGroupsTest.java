package gregtech.content.material;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.data.MaterialGroups;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.generated.WoodMaterials;
import gregtech.content.recipe.TechnologyIngredients;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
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
    void jasperTigerEyeAventurineAndQuartzGroupsContainBuiltInMembers() {
        MaterialTestFixture.ensureInitialized();
        var redstone = GTMaterialRegistry.get("Redstone").resolve();
        assertGroupMembers(
                MaterialGroups.Jasper,
                List.of("BlueJasper", "GreenJasper", "OceanJasper", "RainforestJasper", "RedJasper", "YellowJasper"),
                redstone);
        assertGroupMembers(
                MaterialGroups.TigerEye,
                List.of("BlackEye", "CatsEye", "DragonEye", "HawksEye", "TigerEye", "TigerIron"),
                redstone);
        assertGroupMembers(
                MaterialGroups.Aventurine,
                List.of(
                        "BlackAventurine",
                        "BlueAventurine",
                        "BrownAventurine",
                        "GreenAventurine",
                        "RedAventurine",
                        "YellowAventurine"),
                redstone);
        assertGroupMembers(
                MaterialGroups.Quartz,
                List.of(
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
                        "SunnyQuartz"),
                redstone);
    }

    private static void assertGroupMembers(
            gregtech.api.material.GTMaterial group,
            List<String> expectedNames,
            gregtech.api.material.GTMaterial excluded) {
        for (String name : expectedNames) {
            var member = GTMaterialRegistry.get(name).resolve();
            assertTrue(MaterialGroups.contains(group, member), group.getName() + " missing " + name);
        }
        assertFalse(
                MaterialGroups.contains(group, excluded), group.getName() + " must not contain " + excluded.getName());
    }
}
