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

            // Vanilla stick (non-MaterialFormItem) and GT wood/plastic sticks all match.
            var vanillaStick = ToolAssemblyRules.resolveForm(pureComposition(MaterialPrefix.stick, wood), null);
            var oakStick = ToolAssemblyRules.resolveForm(
                    pureComposition(MaterialPrefix.stick, oak), formItem(MaterialPrefix.stick, oak));
            var plasticStick = ToolAssemblyRules.resolveForm(
                    pureComposition(MaterialPrefix.stick, plastic), formItem(MaterialPrefix.stick, plastic));

            assertEquals(
                    new ToolAssemblyRules.Inputs(gem.resolve(), wood.resolve()),
                    ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(head, vanillaStick)));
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
        var ironStick = ToolAssemblyRules.resolveForm(
                pureComposition(MaterialPrefix.stick, Materials.Iron), formItem(MaterialPrefix.stick, Materials.Iron));
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(jadeHead, ironStick)),
                "Jade gem pickaxe must reject metal handle sticks");

        var manaHead = resolveComposite(MaterialPrefix.toolHeadPickaxeGem, manaDiamond);
        var vanillaStick = ToolAssemblyRules.resolveForm(pureComposition(MaterialPrefix.stick, wood), null);
        var greatwoodStick = ToolAssemblyRules.resolveForm(
                pureComposition(MaterialPrefix.stick, greatwood), formItem(MaterialPrefix.stick, greatwood));
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(manaHead, vanillaStick)),
                "ManaDiamond gem pickaxe must reject ordinary wood sticks");
        assertEquals(
                new ToolAssemblyRules.Inputs(manaDiamond.resolve(), greatwood.resolve()),
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(manaHead, greatwoodStick)));

        var coalHead = resolveComposite(MaterialPrefix.toolHeadPickaxeGem, coal);
        assertNotNull(coalHead);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(coalHead, vanillaStick)),
                "Gems without tool stats (Coal) must be rejected by GEM_PICK head validation");
        assertNull(
                ToolAssemblyRules.resolveForm(null, formItem(MaterialPrefix.toolHeadPickaxeGem, Materials.Empty)),
                "Empty gem pickaxe head must not resolve");
    }

    @Test
    void rejectsSpoofedOrTamperedCompositeItems() {
        var jade = Materials.Jade;
        var jadeGemData = compositeComposition(MaterialPrefix.toolHeadPickaxeGem, jade);
        var jadeGemItem = formItem(MaterialPrefix.toolHeadPickaxeGem, jade);

        // Non-MaterialFormItem carrying a composite toolHeadPickaxeGem composition must be rejected.
        assertNull(ToolAssemblyRules.resolveForm(jadeGemData, null));
        // Non-MaterialFormItem claiming single-component toolHeadPickaxeGem (missing iron) must also be rejected.
        assertNull(ToolAssemblyRules.resolveForm(pureComposition(MaterialPrefix.toolHeadPickaxeGem, jade), null));
        // Mismatched prefix or material between item and composition must be rejected.
        assertNull(ToolAssemblyRules.resolveForm(jadeGemData, formItem(MaterialPrefix.toolHeadPickaxe, jade)));
        assertNull(ToolAssemblyRules.resolveForm(
                jadeGemData, formItem(MaterialPrefix.toolHeadPickaxeGem, Materials.Ruby)));
        // Tampered secondary metal or damaged/scaled component weights must be rejected.
        var wrongSecondary = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem,
                List.of(
                        MaterialComponent.of(jade, GTValues.U),
                        MaterialComponent.of(Materials.Copper, GTValues.U9 * 26)),
                jade,
                TEST_SOURCE);
        assertNull(ToolAssemblyRules.resolveForm(wrongSecondary, jadeGemItem));
        var scaledDown = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem,
                List.of(
                        MaterialComponent.of(jade, GTValues.U2),
                        MaterialComponent.of(Materials.Iron, GTValues.U9 * 13)),
                jade,
                TEST_SOURCE);
        assertNull(ToolAssemblyRules.resolveForm(scaledDown, jadeGemItem));
        // Multi-component item claiming a single-component prefix (stick or regular pickaxe head) must be rejected.
        var compositeStick = new ItemComposition(
                MaterialPrefix.stick,
                List.of(
                        MaterialComponent.of(GTMaterialRegistry.get("Wood"), GTValues.U2),
                        MaterialComponent.of(Materials.Iron, GTValues.U9)),
                GTMaterialRegistry.get("Wood"),
                TEST_SOURCE);
        assertNull(ToolAssemblyRules.resolveForm(
                compositeStick, formItem(MaterialPrefix.stick, GTMaterialRegistry.get("Wood"))));
    }

    @Test
    void auditsOtherCompositeHeadsAndProjectilesAcrossMaterialChemistry() {
        var vanillaStick = ToolAssemblyRules.resolveForm(
                pureComposition(MaterialPrefix.stick, GTMaterialRegistry.get("Wood")), null);

        for (var prefix :
                List.of(MaterialPrefix.toolHeadWrench, MaterialPrefix.toolHeadChainsaw, MaterialPrefix.toolHeadDrill)) {
            assertTrue(MaterialChemistry.isCompositeHead(prefix));
            for (var material : List.of(Materials.Bronze, Materials.Steel)) {
                var form = resolveComposite(prefix, material);
                assertNotNull(form, prefix.getName() + "/" + material.getName() + " must resolve");
                assertEquals(prefix, form.prefix());
                assertEquals(material.resolve(), form.material());
                // Electric tool composite heads must never accidentally match manual pickaxe or gem-pickaxe assembly.
                assertNull(ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(form, vanillaStick)));
                assertNull(ToolAssemblyRules.match(ToolDefinition.PICKAXE, List.of(form, vanillaStick)));
            }
        }

        // Composite projectiles match MaterialChemistry.matchesCompositeForm (including same-material merges)
        // while staying rejected as tool assembly inputs.
        var wood = GTMaterialRegistry.get("Wood");
        for (var entry : List.of(
                new Object[] {MaterialPrefix.arrowGtWood, Materials.Ruby},
                new Object[] {MaterialPrefix.arrowGtWood, wood},
                new Object[] {MaterialPrefix.arrowGtPlastic, Materials.Plastic},
                new Object[] {MaterialPrefix.bulletGtSmall, Materials.Ruby},
                new Object[] {MaterialPrefix.bulletGtMedium, Materials.Brass},
                new Object[] {MaterialPrefix.bulletGtLarge, Materials.Steel})) {
            var prefix = (MaterialPrefix) entry[0];
            var material = (GTMaterial) entry[1];
            var data = compositeComposition(prefix, material);
            var item = formItem(prefix, material);
            assertFalse(MaterialChemistry.isCompositeHead(prefix));
            assertTrue(MaterialChemistry.hasCompositeComponents(prefix));
            assertTrue(MaterialChemistry.matchesCompositeForm(data, item), prefix.getName() + "/" + material.getName());
            assertNull(ToolAssemblyRules.resolveForm(data, item));
        }
    }

    private static ToolAssemblyRules.Form resolveComposite(MaterialPrefix prefix, GTMaterial material) {
        return ToolAssemblyRules.resolveForm(compositeComposition(prefix, material), formItem(prefix, material));
    }

    private static ItemComposition pureComposition(MaterialPrefix prefix, GTMaterial material) {
        return new ItemComposition(
                prefix, List.of(MaterialComponent.of(material, prefix.getMaterialWeight())), material, TEST_SOURCE);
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
