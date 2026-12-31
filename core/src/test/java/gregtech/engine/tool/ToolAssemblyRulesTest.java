package gregtech.engine.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ToolAssemblyRulesTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void gemTippedPickaxeHeadsAssembleWithVanillaAndGtHandleSticks() {
        var wood = GTMaterialRegistry.get("Wood");
        var oak = GTMaterialRegistry.get("Oak");
        var plastic = Materials.Plastic;

        for (var gem : List.of(Materials.Jade, Materials.Diamond, Materials.Amber, Materials.Ruby)) {
            var head = FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, gem);
            var woodStick = FormIdentity.item(MaterialPrefix.stick, wood);
            var oakStick = FormIdentity.item(MaterialPrefix.stick, oak);
            var plasticStick = FormIdentity.item(MaterialPrefix.stick, plastic);

            assertEquals(
                    new ToolAssemblyRules.Inputs(gem.resolve(), wood.resolve()),
                    ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(head, woodStick)));
            assertEquals(
                    new ToolAssemblyRules.Inputs(gem.resolve(), oak.resolve()),
                    ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(oakStick, head)));
            assertEquals(
                    new ToolAssemblyRules.Inputs(gem.resolve(), plastic.resolve()),
                    ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(head, plasticStick)));
        }
    }

    @Test
    void gemPickaxeRequiresTheDeclaredIronBase() {
        var head = FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, Materials.Ruby);
        var stick = FormIdentity.item(MaterialPrefix.stick, GTMaterialRegistry.get("Wood"));
        var bare = new FormIdentity(head.key(), head.material(), Map.of(), head.prefix(), null, null);
        var wrongBase = new FormIdentity(
                head.key(), head.material(), Map.of("base", Materials.Steel), head.prefix(), null, null);
        assertEquals(Map.of("base", Materials.Iron.resolve()), head.roles());
        assertNull(ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(bare, stick)));
        assertNull(ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(wrongBase, stick)));
    }

    @Test
    void gemTippedPickaxeEnforcesHeadAndHandleMaterialValidation() {
        var wood = GTMaterialRegistry.get("Wood");
        var greatwood = GTMaterialRegistry.get("Greatwood");
        var manaDiamond = GTMaterialRegistry.get("ManaDiamond");
        var coal = GTMaterialRegistry.get("Coal");

        var jadeHead = FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, Materials.Jade);
        var ironStick = FormIdentity.item(MaterialPrefix.stick, Materials.Iron);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(jadeHead, ironStick)),
                "Jade gem pickaxe must reject metal handle sticks");

        var manaHead = FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, manaDiamond);
        var woodStick = FormIdentity.item(MaterialPrefix.stick, wood);
        var greatwoodStick = FormIdentity.item(MaterialPrefix.stick, greatwood);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(manaHead, woodStick)),
                "ManaDiamond gem pickaxe must reject ordinary wood sticks");
        assertEquals(
                new ToolAssemblyRules.Inputs(manaDiamond.resolve(), greatwood.resolve()),
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(manaHead, greatwoodStick)));

        assertFalse(MaterialPrefix.toolHeadPickaxeGem.isValidFor(coal), "Coal must not generate a gem pickaxe head");
        assertFalse(
                MaterialPrefix.toolHeadPickaxeGem.isValidFor(Materials.Redstone),
                "Non-tool transparent crystals (Redstone) must not generate a gem pickaxe head");
        var coalHead = FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, coal);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(coalHead, woodStick)),
                "Gems without tool stats (Coal) must be rejected by GEM_PICK head validation");
        assertTrue(
                MaterialPrefix.toolHeadPickaxeGem.isValidFor(Materials.Glass),
                "Glass (gemFlawed && types >= 1) keeps toolHeadPickaxeGem");
        var glassHead = FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, Materials.Glass);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(glassHead, woodStick)),
                "Tier-1 gem pickaxe heads (Glass) must be rejected by GEM_PICK minToolTypes(2)");
        var emptyHead = FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, Materials.Empty);
        assertNull(ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(emptyHead, woodStick)));
    }

    @Test
    void otherCompositeHeadsAndProjectilesCannotAssembleManualPickaxes() {
        var wood = GTMaterialRegistry.get("Wood");
        var woodStick = FormIdentity.item(MaterialPrefix.stick, wood);
        for (var prefix :
                List.of(MaterialPrefix.toolHeadWrench, MaterialPrefix.toolHeadChainsaw, MaterialPrefix.toolHeadDrill)) {
            for (var material : List.of(Materials.Bronze, Materials.Steel)) {
                var form = FormIdentity.item(prefix, material);
                assertNull(ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(form, woodStick)));
                assertNull(ToolAssemblyRules.match(ToolDefinition.PICKAXE, List.of(form, woodStick)));
            }
        }
        for (var projectile : List.of(
                FormIdentity.item(MaterialPrefix.arrowGtWood, Materials.Ruby),
                FormIdentity.item(MaterialPrefix.arrowGtWood, wood),
                FormIdentity.item(MaterialPrefix.arrowGtPlastic, Materials.Ruby),
                FormIdentity.item(MaterialPrefix.arrowGtPlastic, Materials.Plastic),
                FormIdentity.item(MaterialPrefix.bulletGtSmall, Materials.Ruby),
                FormIdentity.item(MaterialPrefix.bulletGtMedium, Materials.Brass),
                FormIdentity.item(MaterialPrefix.bulletGtLarge, Materials.Steel))) {
            assertNull(ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(projectile, woodStick)));
            assertNull(ToolAssemblyRules.match(ToolDefinition.PICKAXE, List.of(projectile, woodStick)));
        }
    }

    @Test
    void flintAndTinderWhitelistEnforcesOriginalPrefixGroups() {
        var nuggetOrRock = List.of(MaterialPrefix.nugget, MaterialPrefix.rockGt);
        var chippedOrRock = List.of(MaterialPrefix.gemChipped, MaterialPrefix.rockGt);
        var gemOrRock = List.of(MaterialPrefix.gem, MaterialPrefix.rockGt);
        var rockOnly = List.of(MaterialPrefix.rockGt);

        for (String name : List.of(
                "Steel",
                "Iron",
                "WroughtIron",
                "CastIron",
                "Knightmetal",
                "Gold",
                "Arsenic",
                "Cobalt",
                "Cobalt60",
                "Nickel",
                "Thaumium",
                "Manasteel",
                "DamascusSteel",
                "Netherite",
                "NetherizedDiamond")) {
            assertEquals(
                    nuggetOrRock,
                    gregtech.content.tool.OriginalToolMaterials.flintAndTinderPrefixes(GTMaterialRegistry.get(name)),
                    name);
        }
        for (String name : List.of("RedJasper", "OceanJasper", "TigerEye", "TigerIron", "GreenAventurine")) {
            assertEquals(
                    chippedOrRock,
                    gregtech.content.tool.OriginalToolMaterials.flintAndTinderPrefixes(GTMaterialRegistry.get(name)),
                    name);
        }
        for (String name : List.of(
                "Quartzite",
                "MilkyQuartz",
                "NetherQuartz",
                "Fluix",
                "Phosphorus",
                "RedPhosphorus",
                "Phosphorite",
                "Phosphate",
                "Phosphor",
                "Apatite")) {
            assertEquals(
                    gemOrRock,
                    gregtech.content.tool.OriginalToolMaterials.flintAndTinderPrefixes(GTMaterialRegistry.get(name)),
                    name);
        }
        for (String name : List.of(
                "Chert",
                "Pyrite",
                "Hematite",
                "Cobaltite",
                "Garnierite",
                "Pentlandite",
                "Chromite",
                "Ilmenite",
                "BrownLimonite",
                "YellowLimonite",
                "Magnetite",
                "BasalticMineralSand",
                "GraniticMineralSand",
                "Arsenopyrite",
                "Chalcopyrite")) {
            assertEquals(
                    rockOnly,
                    gregtech.content.tool.OriginalToolMaterials.flintAndTinderPrefixes(GTMaterialRegistry.get(name)),
                    name);
        }
        for (String rejected :
                List.of("Redstone", "Glowstone", "Diamond", "Lapis", "Ruby", "Copper", "Bronze", "Empty")) {
            assertTrue(
                    gregtech.content.tool.OriginalToolMaterials.flintAndTinderPrefixes(GTMaterialRegistry.get(rejected))
                            .isEmpty(),
                    rejected + " must not be accepted for flint and tinder");
        }
        long totalWhitelisted = GTMaterialRegistry.allMaterials().stream()
                .filter(m -> m.isValid() && m.resolve() == m)
                .filter(m -> !gregtech.content.tool.OriginalToolMaterials.flintAndTinderPrefixes(m)
                        .isEmpty())
                .count();
        assertEquals(67L, totalWhitelisted, "built-in flint and tinder whitelist count");
    }
}
