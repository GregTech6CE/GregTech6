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
            var head = resolveCompositeHead(MaterialPrefix.toolHeadPickaxeGem, gem);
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

        var jadeHead = resolveCompositeHead(MaterialPrefix.toolHeadPickaxeGem, Materials.Jade);
        var ironStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, Materials.Iron);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(jadeHead, ironStick)),
                "Jade gem pickaxe must reject metal handle sticks");

        var manaHead = resolveCompositeHead(MaterialPrefix.toolHeadPickaxeGem, manaDiamond);
        var woodStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, wood);
        var greatwoodStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, greatwood);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(manaHead, woodStick)),
                "ManaDiamond gem pickaxe must reject ordinary wood sticks");
        assertEquals(
                new ToolAssemblyRules.Inputs(manaDiamond.resolve(), greatwood.resolve()),
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(manaHead, greatwoodStick)));

        var coalHead = resolveCompositeHead(MaterialPrefix.toolHeadPickaxeGem, coal);
        assertNotNull(coalHead);
        assertNull(
                ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(coalHead, woodStick)),
                "Gems without tool stats (Coal) must be rejected by GEM_PICK head validation");
        assertNull(
                ToolAssemblyRules.compositeHeadForm(null, formItem(MaterialPrefix.toolHeadPickaxeGem, Materials.Empty)),
                "Empty gem pickaxe head must not resolve");
    }

    @Test
    void rejectsSpoofedOrTamperedCompositeItems() {
        var jade = Materials.Jade;
        var jadeGemData = compositeComposition(MaterialPrefix.toolHeadPickaxeGem, jade);
        var jadeGemItem = formItem(MaterialPrefix.toolHeadPickaxeGem, jade);

        // Non-MaterialFormItem carrying a composite toolHeadPickaxeGem composition must be rejected.
        assertNull(ToolAssemblyRules.compositeHeadForm(jadeGemData, null));
        // Single-component toolHeadPickaxeGem (missing iron) must be rejected even with a matching item.
        var missingIron = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem, List.of(MaterialComponent.of(jade, GTValues.U)), jade, TEST_SOURCE);
        assertNull(ToolAssemblyRules.compositeHeadForm(missingIron, null));
        assertNull(ToolAssemblyRules.compositeHeadForm(missingIron, jadeGemItem));
        // Mismatched prefix or material between item and composition must be rejected.
        assertNull(ToolAssemblyRules.compositeHeadForm(jadeGemData, formItem(MaterialPrefix.toolHeadPickaxe, jade)));
        assertNull(ToolAssemblyRules.compositeHeadForm(
                jadeGemData, formItem(MaterialPrefix.toolHeadPickaxeGem, Materials.Ruby)));
        // Tampered secondary metal or damaged/scaled component weights must be rejected.
        var wrongSecondary = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem,
                List.of(
                        MaterialComponent.of(jade, GTValues.U),
                        MaterialComponent.of(Materials.Copper, GTValues.U9 * 26)),
                jade,
                TEST_SOURCE);
        assertNull(ToolAssemblyRules.compositeHeadForm(wrongSecondary, jadeGemItem));
        var scaledDown = new ItemComposition(
                MaterialPrefix.toolHeadPickaxeGem,
                List.of(
                        MaterialComponent.of(jade, GTValues.U2),
                        MaterialComponent.of(Materials.Iron, GTValues.U9 * 13)),
                jade,
                TEST_SOURCE);
        assertNull(ToolAssemblyRules.compositeHeadForm(scaledDown, jadeGemItem));
        // Multi-component item claiming a non-composite prefix (stick) must be rejected.
        var wood = GTMaterialRegistry.get("Wood");
        var compositeStick = new ItemComposition(
                MaterialPrefix.stick,
                List.of(MaterialComponent.of(wood, GTValues.U2), MaterialComponent.of(Materials.Iron, GTValues.U9)),
                wood,
                TEST_SOURCE);
        assertNull(ToolAssemblyRules.compositeHeadForm(compositeStick, formItem(MaterialPrefix.stick, wood)));
    }

    @Test
    void auditsOtherCompositeHeadsAndRejectsCompositeProjectiles() {
        var wood = GTMaterialRegistry.get("Wood");
        var woodStick = new ToolAssemblyRules.Form(MaterialPrefix.stick, wood);

        for (var prefix :
                List.of(MaterialPrefix.toolHeadWrench, MaterialPrefix.toolHeadChainsaw, MaterialPrefix.toolHeadDrill)) {
            assertTrue(MaterialChemistry.isCompositeHead(prefix));
            for (var material : List.of(Materials.Bronze, Materials.Steel)) {
                var form = resolveCompositeHead(prefix, material);
                assertNotNull(form, prefix.getName() + "/" + material.getName() + " must resolve");
                assertEquals(prefix, form.prefix());
                assertEquals(material.resolve(), form.material());
                // Electric tool composite heads must never accidentally match manual pickaxe or gem-pickaxe assembly.
                assertNull(ToolAssemblyRules.match(ToolDefinition.GEM_PICK, List.of(form, woodStick)));
                assertNull(ToolAssemblyRules.match(ToolDefinition.PICKAXE, List.of(form, woodStick)));
            }
        }

        // Composite projectiles are not composite tool heads and must be rejected as tool assembly inputs.
        for (var projectile : List.of(
                new ToolAssemblyRules.Form(MaterialPrefix.arrowGtWood, Materials.Ruby),
                new ToolAssemblyRules.Form(MaterialPrefix.arrowGtWood, wood),
                new ToolAssemblyRules.Form(MaterialPrefix.arrowGtPlastic, Materials.Plastic),
                new ToolAssemblyRules.Form(MaterialPrefix.bulletGtSmall, Materials.Ruby),
                new ToolAssemblyRules.Form(MaterialPrefix.bulletGtMedium, Materials.Brass),
                new ToolAssemblyRules.Form(MaterialPrefix.bulletGtLarge, Materials.Steel))) {
            var data = compositeComposition(projectile.prefix(), projectile.material());
            var item = formItem(projectile.prefix(), projectile.material());
            assertFalse(MaterialChemistry.isCompositeHead(projectile.prefix()));
            assertNull(ToolAssemblyRules.compositeHeadForm(data, item));
        }
    }

    private static ToolAssemblyRules.Form resolveCompositeHead(MaterialPrefix prefix, GTMaterial material) {
        return ToolAssemblyRules.compositeHeadForm(compositeComposition(prefix, material), formItem(prefix, material));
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
