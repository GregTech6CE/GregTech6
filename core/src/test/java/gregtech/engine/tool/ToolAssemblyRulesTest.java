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

        var coalHead = resolveComposite(MaterialPrefix.toolHeadPickaxeGem, coal);
        assertNotNull(coalHead);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(coalHead, woodStick)),
                "Gems without tool stats (Coal) must be rejected by GEM_PICK head validation");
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
        assertTrue(MaterialPrefix.toolHeadPickaxeGem.hasEmptyForm());
        assertTrue(MaterialChemistry.isCompositeHead(MaterialPrefix.toolHeadPickaxeGem));
        assertTrue(MaterialChemistry.hasCompositeComponents(MaterialPrefix.toolHeadPickaxeGem));
        assertFalse(MaterialChemistry.hasCompositeComponents(null));
        assertFalse(MaterialChemistry.hasCompositeComponents(MaterialPrefix.stick));
        assertFalse(MaterialChemistry.hasCompositeComponents(MaterialPrefix.ingot));
        assertFalse(MaterialChemistry.hasCompositeComponents(MaterialPrefix.toolHeadPickaxe));

        // Non-MaterialFormItem carrying a composite composition must be rejected.
        assertFalse(MaterialChemistry.matchesCompositeForm(jadeGemData, null));
        // Single-component composite prefix (missing fixed secondary material) must be rejected.
        var missingIron = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem, List.of(MaterialComponent.of(jade, GTValues.U)), jade, TEST_SOURCE);
        assertFalse(MaterialChemistry.matchesCompositeForm(missingIron, null));
        assertFalse(MaterialChemistry.matchesCompositeForm(missingIron, jadeGemItem));
        // Mismatched prefix or material between item and composition must be rejected.
        assertFalse(
                MaterialChemistry.matchesCompositeForm(jadeGemData, formItem(MaterialPrefix.toolHeadPickaxe, jade)));
        assertFalse(MaterialChemistry.matchesCompositeForm(
                jadeGemData, formItem(MaterialPrefix.toolHeadPickaxeGem, Materials.Ruby)));
        // Tampered secondary metal or damaged/scaled component weights must be rejected.
        var wrongSecondary = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem,
                List.of(
                        MaterialComponent.of(jade, GTValues.U),
                        MaterialComponent.of(Materials.Copper, GTValues.U9 * 26)),
                jade,
                TEST_SOURCE);
        assertFalse(MaterialChemistry.matchesCompositeForm(wrongSecondary, jadeGemItem));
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
    void auditsOtherCompositeHeads() {
        var wood = GTMaterialRegistry.get("Wood");
        var woodStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, wood);

        for (var prefix :
                List.of(MaterialPrefix.toolHeadWrench, MaterialPrefix.toolHeadChainsaw, MaterialPrefix.toolHeadDrill)) {
            assertTrue(MaterialChemistry.isCompositeHead(prefix));
            assertTrue(MaterialChemistry.hasCompositeComponents(prefix));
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
