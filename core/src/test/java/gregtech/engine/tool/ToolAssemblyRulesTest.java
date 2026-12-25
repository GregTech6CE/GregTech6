package gregtech.engine.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComponent;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemCompositionSource;
import gregtech.engine.material.MaterialChemistry;
import gregtech.engine.material.MaterialFormItem;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ToolAssemblyRulesTest {
    private static final List<ItemCompositionSource> TEST_SOURCE =
            List.of(new ItemCompositionSource(ItemCompositionSource.Kind.EXPLICIT, "test:form", "test", "", ""));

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
            var head = resolveComposite(MaterialPrefix.toolHeadPickaxeGem, gem);
            assertNotNull(head, gem.getName() + " gem pickaxe head must resolve");
            assertEquals(MaterialPrefix.toolHeadPickaxeGem, head.prefix());
            assertEquals(gem.resolve(), head.material());

            var woodStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, wood);
            var oakStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, oak);
            var plasticStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, plastic);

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
    void gemTippedPickaxeEnforcesHeadAndHandleMaterialValidation() {
        var wood = GTMaterialRegistry.get("Wood");
        var greatwood = GTMaterialRegistry.get("Greatwood");
        var manaDiamond = GTMaterialRegistry.get("ManaDiamond");
        var coal = GTMaterialRegistry.get("Coal");

        var jadeHead = resolveComposite(MaterialPrefix.toolHeadPickaxeGem, Materials.Jade);
        var ironStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, Materials.Iron);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(jadeHead, ironStick)),
                "Jade gem pickaxe must reject metal handle sticks");

        var manaHead = resolveComposite(MaterialPrefix.toolHeadPickaxeGem, manaDiamond);
        var woodStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, wood);
        var greatwoodStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, greatwood);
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
        var coalHead = resolveComposite(MaterialPrefix.toolHeadPickaxeGem, coal);
        assertNotNull(coalHead);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(coalHead, woodStick)),
                "Gems without tool stats (Coal) must be rejected by GEM_PICK head validation");
        assertTrue(
                MaterialPrefix.toolHeadPickaxeGem.isValidFor(Materials.Glass),
                "Glass (gemFlawed && types >= 1) keeps toolHeadPickaxeGem");
        var glassHead = resolveComposite(MaterialPrefix.toolHeadPickaxeGem, Materials.Glass);
        assertNotNull(glassHead);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(glassHead, woodStick)),
                "Tier-1 gem pickaxe heads (Glass) must be rejected by GEM_PICK minToolTypes(2)");
        var emptyGemItem = formItem(MaterialPrefix.toolHeadPickaxeGem, Materials.Empty);
        assertTrue(MaterialChemistry.prefixMaterialWeights(Materials.Empty, MaterialPrefix.toolHeadPickaxeGem)
                .isEmpty());
        assertFalse(
                MaterialChemistry.matchesCompositeForm(null, emptyGemItem),
                "Empty gem pickaxe head without composition must not match");
        var syntheticEmptyGemData = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem,
                List.of(MaterialComponent.of(Materials.Iron, GTValues.U9 * 26)),
                Materials.Empty,
                TEST_SOURCE);
        assertFalse(
                MaterialChemistry.matchesCompositeForm(syntheticEmptyGemData, emptyGemItem),
                "Non-null composition with Empty primary must be rejected");
    }

    @Test
    void rejectsSpoofedOrTamperedCompositeItems() {
        var jade = Materials.Jade;
        var jadeGemData = compositeComposition(MaterialPrefix.toolHeadPickaxeGem, jade);
        var jadeGemItem = formItem(MaterialPrefix.toolHeadPickaxeGem, jade);
        var rubyArrowData = compositeComposition(MaterialPrefix.arrowGtWood, Materials.Ruby);
        var rubyArrowItem = formItem(MaterialPrefix.arrowGtWood, Materials.Ruby);

        assertTrue(MaterialPrefix.toolHeadPickaxeGem.hasEmptyForm());
        assertFalse(MaterialPrefix.toolHeadPickaxeGem.hasEmptyAmmunitionForm());
        assertTrue(MaterialChemistry.isCompositeHead(MaterialPrefix.toolHeadPickaxeGem));
        assertTrue(MaterialChemistry.hasCompositeComponents(MaterialPrefix.toolHeadPickaxeGem));
        assertFalse(MaterialChemistry.hasCompositeComponents(null));
        assertFalse(MaterialChemistry.hasCompositeComponents(MaterialPrefix.stick));
        assertFalse(MaterialChemistry.hasCompositeComponents(MaterialPrefix.ingot));
        assertFalse(MaterialChemistry.hasCompositeComponents(MaterialPrefix.toolHeadPickaxe));

        // Non-MaterialFormItem carrying a composite composition must be rejected.
        assertFalse(MaterialChemistry.matchesCompositeForm(jadeGemData, null));
        assertFalse(MaterialChemistry.matchesCompositeForm(rubyArrowData, null));
        // Single-component composite prefix (missing fixed secondary material) must be rejected.
        var missingIron = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem, List.of(MaterialComponent.of(jade, GTValues.U)), jade, TEST_SOURCE);
        assertFalse(MaterialChemistry.matchesCompositeForm(missingIron, null));
        assertFalse(MaterialChemistry.matchesCompositeForm(missingIron, jadeGemItem));
        var missingWood = new ItemComposition(
                MaterialPrefix.arrowGtWood,
                List.of(MaterialComponent.of(Materials.Ruby, GTValues.U9)),
                Materials.Ruby,
                TEST_SOURCE);
        assertFalse(MaterialChemistry.matchesCompositeForm(missingWood, rubyArrowItem));
        // Mismatched prefix or material between item and composition must be rejected.
        assertFalse(
                MaterialChemistry.matchesCompositeForm(jadeGemData, formItem(MaterialPrefix.toolHeadPickaxe, jade)));
        assertFalse(MaterialChemistry.matchesCompositeForm(
                jadeGemData, formItem(MaterialPrefix.toolHeadPickaxeGem, Materials.Ruby)));
        assertFalse(MaterialChemistry.matchesCompositeForm(
                rubyArrowData, formItem(MaterialPrefix.arrowGtPlastic, Materials.Ruby)));
        // Tampered secondary metal or damaged/scaled component weights must be rejected.
        var wrongSecondary = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem,
                List.of(
                        MaterialComponent.of(jade, GTValues.U),
                        MaterialComponent.of(Materials.Copper, GTValues.U9 * 26)),
                jade,
                TEST_SOURCE);
        assertFalse(MaterialChemistry.matchesCompositeForm(wrongSecondary, jadeGemItem));
        var wrongBulletSecondary = new ItemComposition(
                MaterialPrefix.bulletGtSmall,
                List.of(
                        MaterialComponent.of(Materials.Ruby, GTValues.U9),
                        MaterialComponent.of(Materials.Copper, GTValues.U9),
                        MaterialComponent.of(Materials.Gunpowder, GTValues.U9)),
                Materials.Ruby,
                TEST_SOURCE);
        assertFalse(MaterialChemistry.matchesCompositeForm(
                wrongBulletSecondary, formItem(MaterialPrefix.bulletGtSmall, Materials.Ruby)));
        var scaledDown = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem,
                List.of(
                        MaterialComponent.of(jade, GTValues.U2),
                        MaterialComponent.of(Materials.Iron, GTValues.U9 * 13)),
                jade,
                TEST_SOURCE);
        assertFalse(MaterialChemistry.matchesCompositeForm(scaledDown, jadeGemItem));
        // Multi-component item claiming a non-composite prefix (stick) must be rejected.
        var wood = GTMaterialRegistry.get("Wood");
        var compositeStick = new ItemComposition(
                MaterialPrefix.stick,
                List.of(MaterialComponent.of(wood, GTValues.U2), MaterialComponent.of(Materials.Iron, GTValues.U9)),
                wood,
                TEST_SOURCE);
        assertFalse(MaterialChemistry.matchesCompositeForm(compositeStick, formItem(MaterialPrefix.stick, wood)));
    }

    @Test
    void auditsOtherCompositeHeadsAndCompositeProjectiles() {
        var wood = GTMaterialRegistry.get("Wood");
        var woodStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, wood);

        for (var prefix :
                List.of(MaterialPrefix.toolHeadWrench, MaterialPrefix.toolHeadChainsaw, MaterialPrefix.toolHeadDrill)) {
            assertTrue(MaterialChemistry.isCompositeHead(prefix));
            assertTrue(MaterialChemistry.hasCompositeComponents(prefix));
            assertFalse(prefix.hasEmptyAmmunitionForm());
            for (var material : List.of(Materials.Bronze, Materials.Steel)) {
                var form = resolveComposite(prefix, material);
                assertNotNull(form, prefix.getName() + "/" + material.getName() + " must resolve");
                assertEquals(prefix, form.prefix());
                assertEquals(material.resolve(), form.material());
                // Electric tool composite heads must never accidentally match manual pickaxe or gem-pickaxe assembly.
                assertNull(ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(form, woodStick)));
                assertNull(ToolAssemblyRules.match(ToolDefinition.PICKAXE, List.of(form, woodStick)));
            }
        }

        // Composite projectiles match composite form validation (including same-material merging and 3-component
        // sorting)
        // while staying rejected by manual tool assembly.
        for (var projectile : List.of(
                new ToolAssemblyRules.Form(MaterialPrefix.arrowGtWood, Materials.Ruby),
                new ToolAssemblyRules.Form(MaterialPrefix.arrowGtWood, wood),
                new ToolAssemblyRules.Form(MaterialPrefix.arrowGtPlastic, Materials.Ruby),
                new ToolAssemblyRules.Form(MaterialPrefix.arrowGtPlastic, Materials.Plastic),
                new ToolAssemblyRules.Form(MaterialPrefix.bulletGtSmall, Materials.Ruby),
                new ToolAssemblyRules.Form(MaterialPrefix.bulletGtMedium, Materials.Brass),
                new ToolAssemblyRules.Form(MaterialPrefix.bulletGtLarge, Materials.Steel))) {
            assertFalse(MaterialChemistry.isCompositeHead(projectile.prefix()));
            assertTrue(projectile.prefix().hasEmptyAmmunitionForm());
            assertTrue(MaterialChemistry.hasCompositeComponents(projectile.prefix()));
            var form = resolveComposite(projectile.prefix(), projectile.material());
            assertNotNull(
                    form,
                    projectile.prefix().getName() + "/" + projectile.material().getName() + " must resolve");
            assertEquals(projectile.prefix(), form.prefix());
            assertEquals(projectile.material().resolve(), form.material());
            assertNull(ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(form, woodStick)));
            assertNull(ToolAssemblyRules.match(ToolDefinition.PICKAXE, List.of(form, woodStick)));
        }

        // Real Empty ammunition compositions carry secondary components with an invalid Empty primary and must be
        // rejected.
        for (var ammoPrefix : List.of(
                MaterialPrefix.arrowGtWood,
                MaterialPrefix.arrowGtPlastic,
                MaterialPrefix.bulletGtSmall,
                MaterialPrefix.bulletGtMedium,
                MaterialPrefix.bulletGtLarge)) {
            var weights = MaterialChemistry.prefixMaterialWeights(Materials.Empty, ammoPrefix);
            assertFalse(weights.isEmpty(), ammoPrefix.getName() + "/Empty must retain secondary components");
            var emptyData = new ItemComposition(ammoPrefix, weights, Materials.Empty, TEST_SOURCE);
            assertFalse(
                    MaterialChemistry.matchesCompositeForm(emptyData, formItem(ammoPrefix, Materials.Empty)),
                    ammoPrefix.getName() + "/Empty must be rejected by matchesCompositeForm");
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

    private static ToolAssemblyRules.Form resolveComposite(MaterialPrefix prefix, GTMaterial material) {
        var data = compositeComposition(prefix, material);
        var item = formItem(prefix, material);
        return MaterialChemistry.matchesCompositeForm(data, item)
                ? new ToolAssemblyRules.Form(data.prefix(), data.material())
                : null;
    }

    private static ItemComposition compositeComposition(MaterialPrefix prefix, GTMaterial material) {
        return new ItemComposition(
                prefix, MaterialChemistry.prefixMaterialWeights(material, prefix), material, TEST_SOURCE);
    }

    private static MaterialFormItem formItem(MaterialPrefix prefix, GTMaterial material) {
        return new MaterialFormItem() {
            @Override
            public MaterialPrefix getPrefix() {
                return prefix;
            }

            @Override
            public GTMaterial getMaterial() {
                return material;
            }
        };
    }
}
