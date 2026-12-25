package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.MaterialKey;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBinding;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.form.MaterialFormRule;
import gregtech.content.data.FluidCatalog;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.data.generated.MaterialForms;
import gregtech.content.material.MaterialDefinitions;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.recipe.RecoveryFormCatalog;
import gregtech.content.recipe.SourceLatheRules;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MaterialFormCatalogTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void paperKeepsEverySourceMultiplateRule() {
        var rules = rules("Paper");
        for (var prefix : Set.of(
                MaterialPrefix.plateDouble,
                MaterialPrefix.plateTriple,
                MaterialPrefix.plateQuadruple,
                MaterialPrefix.plateQuintuple)) {
            var rule = rule(rules, prefix.getName());
            assertEquals(MaterialFormKind.ITEM, rule.kind());
            assertEquals(prefix.getMaterialWeight(), rule.materialUnits());
        }
        assertEquals(
                MaterialPrefix.plateTiny.getMaterialWeight(),
                rule(rules, MaterialPrefix.plateTiny.getName()).materialUnits());
    }

    @Test
    void quartzFamilyKeepsGemPlateAndStickRules() {
        var rules = rules("NetherQuartz");
        for (var prefix : Set.of(MaterialPrefix.gem, MaterialPrefix.plateGem, MaterialPrefix.stick)) {
            var rule = rule(rules, prefix.getName());
            assertEquals(MaterialFormKind.ITEM, rule.kind());
            assertEquals(prefix.getMaterialWeight(), rule.materialUnits());
        }
    }

    @Test
    void projectileFormsAreAbsentButRoundsAndBoltsRemainUsable() {
        var prefixes = MaterialPrefixes.all();
        for (var name : List.of(
                "bulletGtSmall",
                "bulletGtMedium",
                "bulletGtLarge",
                "toolHeadRawArrow",
                "toolHeadArrow",
                "arrowGtWood",
                "arrowGtPlastic")) {
            assertFalse(prefixes.containsKey(name), name);
            assertNull(PrefixRegistry.byName(name), name);
            assertFalse(RecoveryFormCatalog.shredder(name), name);
            assertFalse(RecoveryFormCatalog.thermal(name), name);
        }
        assertEquals(
                List.of(MaterialPrefix.toolHeadPickaxeGem),
                MaterialItemDefinitions.candidatePrefixes().stream()
                        .filter(MaterialPrefix::hasEmptyForm)
                        .toList());
        var steel = rules("Steel");
        for (var part : List.of(MaterialPrefix.round, MaterialPrefix.bolt)) {
            var name = part.getName();
            assertEquals(MaterialFormKind.ITEM, rule(steel, name).kind());
            assertTrue(RecoveryFormCatalog.shredder(name), name);
            assertTrue(RecoveryFormCatalog.thermal(name), name);
            assertTrue(SourceLatheRules.rules().stream().anyMatch(row -> row.output() == part), name);
        }
    }

    @Test
    void metalRulesKeepItemAndBlockKindsSeparate() {
        var rules = rules("Iron");
        var ingot = rule(rules, MaterialPrefix.ingot.getName());
        assertEquals(MaterialFormKind.ITEM, ingot.kind());
        assertEquals(MaterialPrefix.ingot.getMaterialWeight(), ingot.materialUnits());

        var block = rule(rules, BlockMaterialPrefix.blockIngot.getName());
        assertEquals(MaterialFormKind.BLOCK, block.kind());
        assertEquals(BlockMaterialPrefix.blockIngot.getMaterialWeight(), block.materialUnits());
        var iron = MaterialViews.catalog().find(new MaterialKey("Iron")).orElseThrow();
        assertFalse(iron.forms().contains(new FormKey(BlockMaterialPrefix.blockIngot.getName())));
        assertFalse(iron.hasForm(new FormKey(BlockMaterialPrefix.blockIngot.getName())));
    }

    @Test
    void tantalumKeepsItsReviewedForcedGemRule() {
        var gem = rule(rules("Tantalum"), MaterialPrefix.gem.getName());
        assertEquals(MaterialFormKind.ITEM, gem.kind());
        assertEquals(MaterialPrefix.gem.getMaterialWeight(), gem.materialUnits());
    }

    @Test
    void dustRailAndCasingRulesComeFromTheirOwnFormGroups() {
        assertEquals(MaterialFormKind.ITEM, rule(rules("Graphene"), "dust").kind());
        assertEquals(
                MaterialFormKind.ITEM, rule(rules("ConstructionFoam"), "dust").kind());

        var material = GTMaterialRegistry.get("Superconductor");
        assertTrue(MaterialForms.of(material).containsAll(Set.of("DUSTS", "RAILS", "MACHINE_CASINGS")));
        var superconductor = rules(material.getName());
        assertEquals(MaterialFormKind.ITEM, rule(superconductor, "dust").kind());
        assertEquals(MaterialFormKind.ITEM, rule(superconductor, "railGt").kind());
        assertEquals(
                MaterialFormKind.BLOCK, rule(superconductor, "casingMachine").kind());
    }

    @Test
    void peroxideRulesAndBothLegacyAliasesUseTheRegisteredGas() {
        var gas = FluidCatalog.get("GenGas_HydrogenPeroxide");
        assertNotNull(gas);
        assertEquals("hydrogenperoxide", gas.registryName());
        assertTrue(gas.gas());
        assertSame(gas, FluidCatalog.get("GenLiquid_HydrogenPeroxide"));
        var phases = rules("HydrogenPeroxide").stream()
                .filter(rule -> rule.kind() == MaterialFormKind.FLUID)
                .map(MaterialFormRule::form)
                .toList();
        assertEquals(List.of(new FormKey("gas")), phases);
    }

    @Test
    void catalogDeclarationRejectsUnknownAndMiscasedForms() {
        assertDoesNotThrow(() -> MaterialDefinition.builder(1, "FormProbe")
                .forms("MACHINE_CASINGS", "plateGem")
                .build());
        for (String invalid : List.of("LENS", "MACHINE_CASING", "PLATE_GEM", "gearGt")) {
            var exception = assertThrows(
                    IllegalArgumentException.class,
                    () -> MaterialDefinition.builder(1, "FormProbe")
                            .forms(invalid)
                            .build());
            assertTrue(exception.getMessage().contains(invalid), exception.getMessage());
            assertTrue(exception.getMessage().contains("FormProbe"), exception.getMessage());
        }
    }

    @Test
    void liquidCatalogMaterialsDoNotCarryGasProperty() {
        for (var declaration : MaterialDefinitions.declarations()) {
            if (!declaration.info().relations().forms().contains("LIQUID")) continue;
            assertFalse(
                    declaration.material().properties().contains(MaterialProperty.GAS),
                    () -> declaration.name() + " declares LIQUID form but still carries MaterialProperty.GAS");
        }
        for (String name : List.of("Water", "Lava", "Diesel", "Biomass", "FreshWater", "HolyWater")) {
            var material = GTMaterialRegistry.get(name);
            assertFalse(material.has(MaterialProperty.GAS), name);
            assertTrue(material.has(MaterialProperty.LIQUID), name);
        }
    }

    @Test
    void bindingKindMustMatchAnExistingDefinitionRule() {
        assertThrows(
                IllegalArgumentException.class,
                () -> MaterialViews.publishContent(List.of(new MaterialFormBinding(
                        new MaterialKey("Iron"),
                        new FormKey(MaterialPrefix.ingot.getName()),
                        MaterialFormKind.BLOCK,
                        "gt6ce:invalid_ingot_block",
                        1))));
    }

    private static Set<MaterialFormRule> rules(String material) {
        var rules = MaterialViews.catalog()
                .find(new MaterialKey(material))
                .orElseThrow()
                .formRules();
        assertTrue(!rules.isEmpty(), material + " has no definition-time form rules");
        return rules;
    }

    private static MaterialFormRule rule(Set<MaterialFormRule> rules, String form) {
        return rules.stream()
                .filter(rule -> rule.form().equals(new FormKey(form)))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing form rule: " + form));
    }
}
